#!/usr/bin/env python3
"""Build the public repository assets from a signed Gradle release, offline keys only."""

import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

import qrcode
import yaml

ROOT = Path(__file__).resolve().parents[1]
RELEASE = ROOT / 'app/build/outputs/apk/release'
SIGNER = Path.home() / '.local/share/osmium-fdroid'
PACKAGE = 'computer.helium.mobile'
APP_KEY = 'bad316442d7fddcf0e83853f1fdd8bf07e0172a6a253e951e733d241c91ec5f1'
INDEX_KEY = '4206A35559936502113D25F4148F5BB704F94FE3592480BDE67BF49FE3F57928'
SOURCE = 'https://github.com/sajadxdp0/osmium-android'
ADDRESS = 'https://sajadxdp0.github.io/osmium-android/fdroid/repo'
LINK = f'{ADDRESS}?fingerprint={INDEX_KEY}'
ABIS = {'armeabi-v7a': 1, 'arm64-v8a': 2, 'x86_64': 3}


def check_apks(repo):
    metadata = json.loads((RELEASE / 'output-metadata.json').read_text())
    if metadata['applicationId'] != PACKAGE or metadata['variantName'] != 'release':
        raise SystemExit('Expected the Osmium release variant')
    versions = set()
    for item in metadata['elements']:
        abi = next(f['value'] for f in item['filters'] if f['filterType'] == 'ABI')
        code, suffix = divmod(item['versionCode'], 10)
        name = f'app-{abi}-release.apk'
        if suffix != ABIS[abi] or item['outputFile'] != name:
            raise SystemExit(f'Invalid ABI version or filename for {abi}')
        apk = RELEASE / name
        certs = subprocess.check_output(['apksigner', 'verify', '--print-certs', apk], text=True)
        if re.findall(r'^Signer #\d+ certificate SHA-256 digest: (\w+)$', certs, re.M) != [APP_KEY]:
            raise SystemExit(f'Unexpected release certificate on {name}')
        versions.add((item['versionName'], code))
        shutil.copyfile(apk, repo / name)
    if len(versions) != 1 or len(list(repo.glob('*.apk'))) != len(ABIS):
        raise SystemExit('Build one complete release with all three architectures')
    return versions.pop()


def make_index(work, repo, version, base_code):
    # Only fdroidserver reads the signing credentials. No key material enters repo/.
    shutil.copyfile(SIGNER / 'config.yml', work / 'config.yml')
    (work / 'keystore.p12').symlink_to(SIGNER / 'keystore.p12')
    with (work / 'config.yml').open('a') as config:
        config.write('\n')
        yaml.safe_dump({
            'repo_url': ADDRESS, 'repo_name': 'Osmium Browser', 'repo_icon': 'osmium.png',
            'repo_description': 'Developer-signed releases of Osmium Browser for Android.',
            'archive_older': 0, 'make_current_version_link': False,
        }, config)
    shutil.copyfile(ROOT / 'fastlane/metadata/android/en-US/images/icon.png', work / 'osmium.png')
    shutil.copytree(ROOT / 'fastlane', work / 'build' / PACKAGE / 'fastlane')
    (work / 'metadata').mkdir()
    (work / 'metadata' / f'{PACKAGE}.yml').write_text(yaml.safe_dump({
        'Categories': ['Browser'], 'License': 'GPL-3.0-only', 'AuthorName': 'sajadxdp0',
        'SourceCode': SOURCE, 'IssueTracker': f'{SOURCE}/issues', 'Changelog': f'{SOURCE}/releases',
        'Name': 'Osmium Browser', 'AllowedAPKSigningKeys': [APP_KEY],
        # fdroidserver attaches Fastlane changelogs to build records in index-v2.
        'Builds': [{'versionName': version, 'versionCode': base_code * 10 + suffix}
                   for suffix in ABIS.values()],
        'CurrentVersion': version, 'CurrentVersionCode': base_code * 10 + max(ABIS.values()),
    }))
    subprocess.run(['fdroid', 'update', '--clean'], cwd=work, check=True)
    entry = repo / 'entry.jar'
    subprocess.run(['jarsigner', '-verify', entry], check=True, stdout=subprocess.DEVNULL)
    signer = subprocess.check_output(['keytool', '-J-Duser.language=en', '-printcert', '-jarfile', entry], text=True)
    if INDEX_KEY not in signer.replace(':', '').upper():
        raise SystemExit('Unexpected repository key. Restore the original repository signer.')
    with ZipFile(entry) as jar:
        expected = json.loads(jar.read('entry.json'))['index']['sha256']
    data = (repo / 'index-v2.json').read_bytes()
    if hashlib.sha256(data).hexdigest() != expected:
        raise SystemExit('Index differs from the signed entry')
    app = json.loads(data)['packages'][PACKAGE]
    actual = {(v['manifest']['versionCode'], v['manifest']['versionName'], tuple(v['manifest']['nativecode']))
              for v in app['versions'].values()}
    if actual != {(base_code * 10 + n, version, (abi,)) for abi, n in ABIS.items()}:
        raise SystemExit(f'Wrong APKs in index: {actual}')
    if not app['metadata'].get('screenshots') or not app['metadata'].get('description'):
        raise SystemExit('Missing store description or screenshots')
    for build in app['versions'].values():
        if not build.get('whatsNew', {}).get('en-US', '').strip():
            raise SystemExit(f"Missing Fastlane changelog for {build['manifest']['versionCode']}")


def publish_assets(repo):
    qrcode.make(LINK, box_size=8, border=4).save(repo / 'add.png')
    page = (ROOT / 'tools/fdroid.html').read_text().replace('REPOSITORY_LINK', LINK).replace('PUBLIC_KEY', INDEX_KEY)
    (repo / 'index.html').write_text(page)
    destination = RELEASE / 'fdroid-repo.zip'
    with ZipFile(destination.with_suffix('.tmp'), 'w', compression=ZIP_DEFLATED) as archive:
        for path in sorted(repo.rglob('*')):
            if path.is_file() and not path.is_symlink() and path.suffix in {'.jar', '.json', '.png', '.jpg', '.xml', '.html'}:
                archive.write(path, 'fdroid/repo/' + path.relative_to(repo).as_posix())
        archive.writestr('index.html', page)
    destination.with_suffix('.tmp').replace(destination)
    print(destination)


if __name__ == '__main__':
    os.umask(0o077)
    with tempfile.TemporaryDirectory(dir=SIGNER) as temp:
        workspace = Path(temp)
        public = workspace / 'repo'
        public.mkdir()
        make_index(workspace, public, *check_apks(public))
        publish_assets(public)
