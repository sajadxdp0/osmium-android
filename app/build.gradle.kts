import com.android.build.api.variant.FilterConfiguration

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Published ABI suffixes are permanent. Prefer arm64 on devices that also run ARMv7.
val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86_64" to 3)
val buildAbis = providers.gradleProperty("osmiumAbi").orNull?.let {
    require(it in abiCodes) { "Unsupported osmiumAbi: $it" }
    listOf(it)
} ?: abiCodes.keys.toList()
val rustJniLibs = layout.buildDirectory.dir("rustJniLibs")
val signingKeystore = System.getenv("OSMIUM_KEYSTORE") ?: System.getenv("HELIUM_KEYSTORE")
val signingStorePassword = System.getenv("OSMIUM_STORE_PASSWORD") ?: System.getenv("HELIUM_STORE_PASSWORD")
val signingKeyAlias = System.getenv("OSMIUM_KEY_ALIAS") ?: System.getenv("HELIUM_KEY_ALIAS")
val signingKeyPassword = System.getenv("OSMIUM_KEY_PASSWORD") ?: System.getenv("HELIUM_KEY_PASSWORD")

tasks.register<Exec>("buildRustCore") {
    val outputDirectory = rustJniLibs.get().asFile
    inputs.files(fileTree(rootProject.file("native")) {
        exclude("target/**")
    })
    inputs.file(rootProject.file("rust-toolchain.toml"))
    inputs.property("abis", buildAbis)
    val cargoHome = System.getenv("CARGO_HOME") ?: "${System.getProperty("user.home")}/.cargo"
    environment("CARGO_ENCODED_RUSTFLAGS", listOf(
        "--remap-path-prefix=${rootProject.projectDir}=/osmium",
        "--remap-path-prefix=$cargoHome=/cargo",
    ).joinToString("\u001f"))
    val ndk = androidComponents.sdkComponents.ndkDirectory
    environment(
        "CARGO_TARGET_DIR",
        layout.buildDirectory.dir("rustTarget").get().asFile.absolutePath,
    )
    workingDir(rootProject.file("native"))
    doFirst {
        environment("ANDROID_NDK_HOME", ndk.get().asFile.absolutePath)
        outputDirectory.deleteRecursively()
    }
    commandLine(listOf("cargo", "ndk") + buildAbis.flatMap { listOf("-t", it) } +
        listOf("--platform", "28", "-o", outputDirectory.absolutePath, "build", "--locked", "--release"))
}

tasks.named("preBuild").configure {
    dependsOn("buildRustCore")
}

android {
    sourceSets.getByName("main").jniLibs.directories.add(rustJniLibs.get().asFile.absolutePath)
    namespace = "com.sajadxdp.osmium"
    compileSdk = 37
    compileSdkMinor = 2
    ndkVersion = "29.0.14206865"
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    defaultConfig {
        // Keep the installed-package identity stable so existing users can upgrade without losing app data.
        applicationId = "computer.helium.mobile"
        minSdk = 28
        targetSdk = 37
        versionCode = 22
        versionName = "0.10.0"
    }
    splits {
        abi {
            isEnable = true
            reset()
            include(*buildAbis.toTypedArray())
            isUniversalApk = false
        }
    }

    // Release signing: credentials come from the environment so no secrets
    // are stored in the repository. The existing ~/.config/helium-android/signing.env remains supported.
    signingConfigs {
        create("release") {
            if (signingKeystore != null) {
                storeFile = file(signingKeystore)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".dev"
        }
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

}

androidComponents.onVariants { variant ->
    val baseCode = requireNotNull(android.defaultConfig.versionCode)
    variant.outputs.forEach { output ->
        val abi = output.filters.single { it.filterType == FilterConfiguration.FilterType.ABI }
        output.versionCode.set(baseCode * 10 + abiCodes.getValue(abi.identifier))
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0")
    val localGecko = providers.gradleProperty("osmiumGecko").orNull
    if (localGecko != null) {
        // F-Droid builds GeckoView and its microG dependencies from source.
        implementation("org.mozilla.geckoview:$localGecko")
    } else {
        implementation("org.mozilla.geckoview:geckoview:162.0.20261218144139") {
            exclude(group = "com.google.android.gms")
        }
        implementation("org.microg.gms:play-services-fido:0.3.14.250932")
    }
    testImplementation("junit:junit:4.13.2")
}
