use crate::browser::{
    starts_with_ascii_case_insensitive, BookmarkToggle, BrowserState, Entry, Preferences,
    DEFAULT_TEXT_SIZE, SEARCH_ENGINES,
};
use jni::objects::{JObject, JString, JValue};
use jni::sys::{jboolean, jfloat, jint, jlong};
use jni::{errors::Result as JniResult, JNIEnv};
use serde::Serialize;
use std::panic::{catch_unwind, AssertUnwindSafe};

const PREFS: &str = "helium_browser"; // Keep the existing store name so Osmium upgrades retain settings.
const PREF_TABS: &str = "tabs";
const PREF_ACTIVE_TAB: &str = "active_tab";
const PREF_TAB_DESKTOP_MODES: &str = "tab_desktop_modes";
const PREF_TAB_GROUPS: &str = "tab_groups";
const PREF_HISTORY: &str = "history";
const PREF_BOOKMARKS: &str = "bookmarks";
const PREF_SEARCH_ENGINE: &str = "search_engine";
const PREF_TRACKING_PROTECTION: &str = "tracking_protection";
const PREF_FULL_ACCESSIBILITY_TREE: &str = "full_accessibility_tree";
const PREF_TEXT_SIZE: &str = "text_size";
const PREF_THEME: &str = "theme";
const PROJECT_REPOSITORY: &str = "https://github.com/sajadxdp0/osmium-android";
const RELEASE_PREFIX: &str = "https://github.com/sajadxdp0/osmium-android/releases/";

#[derive(Clone, Debug, Default)]
struct FindState {
    visible: bool,
    query: String,
    active: i32,
    total: i32,
}

impl FindState {
    fn is_active(&self) -> bool {
        self.visible && !self.query.is_empty()
    }

    fn apply_result(&mut self, value: Option<&str>, total: i32) {
        self.total = total.max(0);
        self.active = value
            .and_then(|value| value.parse::<i32>().ok())
            .unwrap_or(0);
    }

    fn advance(&mut self, forward: bool) {
        if self.total <= 0 {
            self.active = 0;
        } else if forward {
            self.active = if self.active < 1 || self.active >= self.total {
                1
            } else {
                self.active + 1
            };
        } else {
            self.active = if self.active <= 1 {
                self.total
            } else {
                self.active - 1
            };
        }
    }
}

struct NativeApp {
    browser: BrowserState,
    preferences: Preferences,
    version: String,
    find: FindState,
    update_status: String,
    release_url: Option<String>,
    checking_updates: bool,
    bookmark_status_cache: Option<(String, bool)>,
}

impl NativeApp {
    fn new(browser: BrowserState, preferences: Preferences, version: String) -> Self {
        Self {
            browser,
            preferences,
            version,
            find: FindState::default(),
            update_status: String::new(),
            release_url: None,
            checking_updates: false,
            bookmark_status_cache: None,
        }
    }

    fn current_is_bookmarked(&mut self) -> bool {
        let Some(url) = self.browser.current().map(|tab| tab.url.as_str()) else {
            return false;
        };
        if let Some((cached_url, bookmarked)) = self.bookmark_status_cache.as_ref() {
            if cached_url == url {
                return *bookmarked;
            }
        }
        let bookmarked = self.browser.is_bookmarked(url);
        self.bookmark_status_cache = Some((url.to_owned(), bookmarked));
        bookmarked
    }

    fn toggle_bookmark(&mut self) -> BookmarkToggle {
        let result = self.browser.toggle_bookmark();
        if result != BookmarkToggle::Unavailable {
            self.bookmark_status_cache = None;
        }
        result
    }

    fn remove_bookmark(&mut self, url: &str) -> bool {
        let removed = self.browser.remove_bookmark(url);
        if removed {
            self.bookmark_status_cache = None;
        }
        removed
    }

    fn reset_finder(&mut self) {
        self.find = FindState::default();
    }

    fn new_tab(&mut self, group: Option<&str>) -> String {
        self.reset_finder();
        let id = self.browser.new_tab().id.clone();
        if group.is_some() {
            self.browser.set_tab_group(&id, group);
        }
        id
    }

    fn select_tab(&mut self, id: &str) -> bool {
        let switched = self.browser.active_id != id;
        if self.browser.select_tab(id) {
            if switched {
                self.reset_finder();
            }
            true
        } else {
            false
        }
    }

    fn close_tab(&mut self, id: &str) -> bool {
        let was_active = self.browser.active_id == id;
        if self.browser.close_tab(id) {
            if was_active {
                self.reset_finder();
            }
            true
        } else {
            false
        }
    }

    fn navigate(&mut self, input: &str) -> Option<String> {
        let url = self.browser.navigate(input)?;
        self.reset_finder();
        Some(url)
    }

    fn open_link(&mut self, input: &str) -> Option<String> {
        let url = self.browser.open_link(input)?;
        self.reset_finder();
        Some(url)
    }

    fn go_home(&mut self) {
        self.browser.go_home();
        self.reset_finder();
    }

    fn close_all_tabs(&mut self) {
        self.browser.close_all_tabs();
        self.reset_finder();
    }

    fn prepare_navigation(&mut self) {
        self.browser.reset_current_page_state();
        self.reset_finder();
    }

    // True only when persisted data changed. Loading, errors and paint are
    // reflected in the UI but never stored in SharedPreferences.
    fn apply_page_event_state(&mut self, event: &PageEvent) -> bool {
        let Some(index) = self
            .browser
            .tabs
            .iter()
            .position(|tab| tab.id == event.tab_id)
        else {
            return false;
        };
        match event.kind {
            1 | 7 => {
                let tab = &mut self.browser.tabs[index];
                let new_url = event.value.as_ref().filter(|url| {
                    **url != tab.url && (url.as_str() != "about:blank" || tab.url.is_empty())
                });
                if let Some(url) = new_url {
                    tab.url.clone_from(url);
                }
                if event.kind == 1 {
                    tab.loading = true;
                    tab.reset_page_state();
                    if event.tab_id == self.browser.active_id {
                        self.reset_finder();
                    }
                }
                new_url.is_some()
            }
            3 => {
                self.browser.tabs[index].loading = false;
                if event.flag {
                    self.browser.record_visit(&event.tab_id);
                }
                event.flag
            }
            4 => {
                let Some(title) = &event.value else {
                    return false;
                };
                self.browser.tabs[index].title.clone_from(title);
                self.browser.update_saved_titles(&event.tab_id)
            }
            5 => {
                self.browser.tabs[index].can_go_back = event.flag;
                false
            }
            6 => {
                self.browser.tabs[index].can_go_forward = event.flag;
                false
            }
            9 => {
                self.browser.tabs[index].loading = false;
                self.browser.tabs[index].error = event
                    .value
                    .clone()
                    .filter(|error| !error.is_empty())
                    .unwrap_or_else(|| "Could not load this page.".to_owned());
                false
            }
            10 => {
                self.browser.tabs[index].rendered = true;
                false
            }
            11 => {
                if event.tab_id == self.browser.active_id && self.find.visible {
                    self.find.apply_result(event.value.as_deref(), event.number);
                }
                false
            }
            12 => {
                let tab = &mut self.browser.tabs[index];
                tab.loading = false;
                tab.rendered = false;
                tab.can_go_back = false;
                tab.can_go_forward = false;
                tab.error = event
                    .value
                    .clone()
                    .filter(|error| !error.is_empty())
                    .unwrap_or_else(|| "This page crashed. Reload to try again.".to_owned());
                if event.tab_id == self.browser.active_id {
                    self.reset_finder();
                }
                false
            }
            _ => false,
        }
    }
}

fn java_string<'local>(env: &mut JNIEnv<'local>, value: &str) -> JniResult<JString<'local>> {
    env.new_string(value)
}

fn read_optional_string(env: &mut JNIEnv<'_>, value: JString<'_>) -> Option<String> {
    if value.is_null() {
        None
    } else {
        env.get_string(&value).ok().map(|s| s.into())
    }
}

fn call_void(
    env: &mut JNIEnv<'_>,
    object: &JObject<'_>,
    method: &str,
    signature: &str,
    args: &[JValue<'_, '_>],
) -> JniResult<()> {
    env.call_method(object, method, signature, args)?;
    Ok(())
}

fn call_string_method(
    env: &mut JNIEnv<'_>,
    activity: &JObject<'_>,
    method: &str,
    value: &str,
) -> JniResult<()> {
    let value = java_string(env, value)?;
    call_void(
        env,
        activity,
        method,
        "(Ljava/lang/String;)V",
        &[JValue::Object(value.as_ref())],
    )
}

fn preference_store<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
) -> JniResult<JObject<'local>> {
    let name = java_string(env, PREFS)?;
    env.call_method(
        activity,
        "getSharedPreferences",
        "(Ljava/lang/String;I)Landroid/content/SharedPreferences;",
        &[JValue::Object(name.as_ref()), JValue::Int(0)],
    )?
    .l()
}

fn preference_string(
    env: &mut JNIEnv<'_>,
    prefs: &JObject<'_>,
    key: &str,
    default: &str,
) -> String {
    (|| -> JniResult<String> {
        let key = java_string(env, key)?;
        let default_java = java_string(env, default)?;
        let value = env
            .call_method(
                prefs,
                "getString",
                "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
                &[
                    JValue::Object(key.as_ref()),
                    JValue::Object(default_java.as_ref()),
                ],
            )?
            .l()?;
        if value.is_null() {
            Ok(default.to_owned())
        } else {
            Ok(env.get_string(&JString::from(value))?.into())
        }
    })()
    .unwrap_or_else(|_| default.to_owned())
}

fn preference_int(env: &mut JNIEnv<'_>, prefs: &JObject<'_>, key: &str, default: i32) -> i32 {
    (|| -> JniResult<i32> {
        let key = java_string(env, key)?;
        env.call_method(
            prefs,
            "getInt",
            "(Ljava/lang/String;I)I",
            &[JValue::Object(key.as_ref()), JValue::Int(default)],
        )?
        .i()
    })()
    .unwrap_or(default)
}

fn preference_bool(env: &mut JNIEnv<'_>, prefs: &JObject<'_>, key: &str, default: bool) -> bool {
    (|| -> JniResult<bool> {
        let key = java_string(env, key)?;
        env.call_method(
            prefs,
            "getBoolean",
            "(Ljava/lang/String;Z)Z",
            &[
                JValue::Object(key.as_ref()),
                JValue::Bool(default as jboolean),
            ],
        )?
        .z()
    })()
    .unwrap_or(default)
}

fn preference_float(env: &mut JNIEnv<'_>, prefs: &JObject<'_>, key: &str, default: f32) -> f32 {
    (|| -> JniResult<f32> {
        let key = java_string(env, key)?;
        env.call_method(
            prefs,
            "getFloat",
            "(Ljava/lang/String;F)F",
            &[JValue::Object(key.as_ref()), JValue::Float(default)],
        )?
        .f()
    })()
    .unwrap_or(default)
}

fn persist<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    app: &NativeApp,
) -> JniResult<()> {
    let prefs = preference_store(env, activity)?;
    let editor = env
        .call_method(
            &prefs,
            "edit",
            "()Landroid/content/SharedPreferences$Editor;",
            &[],
        )?
        .l()?;
    let urls = app
        .browser
        .tabs
        .iter()
        .map(|t| t.url.as_str())
        .collect::<Vec<_>>();
    let desktop_modes = app
        .browser
        .tabs
        .iter()
        .map(|t| t.desktop_mode)
        .collect::<Vec<_>>();
    let tab_groups = app
        .browser
        .tabs
        .iter()
        .map(|tab| tab.group_name.as_deref())
        .collect::<Vec<_>>();
    for (key, value) in [
        (
            PREF_TABS,
            serde_json::to_string(&urls).unwrap_or_else(|_| "[]".to_owned()),
        ),
        (
            PREF_TAB_DESKTOP_MODES,
            serde_json::to_string(&desktop_modes).unwrap_or_else(|_| "[]".to_owned()),
        ),
        (
            PREF_TAB_GROUPS,
            serde_json::to_string(&tab_groups).unwrap_or_else(|_| "[]".to_owned()),
        ),
        (
            PREF_BOOKMARKS,
            serde_json::to_string(&app.browser.bookmarks).unwrap_or_else(|_| "[]".to_owned()),
        ),
        (
            PREF_HISTORY,
            serde_json::to_string(&app.browser.history).unwrap_or_else(|_| "[]".to_owned()),
        ),
        (PREF_THEME, app.preferences.theme.as_str().to_owned()),
    ] {
        let key = java_string(env, key)?;
        let value = java_string(env, &value)?;
        env.call_method(
            &editor,
            "putString",
            "(Ljava/lang/String;Ljava/lang/String;)Landroid/content/SharedPreferences$Editor;",
            &[JValue::Object(key.as_ref()), JValue::Object(value.as_ref())],
        )?;
    }
    for (key, value) in [
        (PREF_ACTIVE_TAB, app.browser.active_index() as i32),
        (PREF_SEARCH_ENGINE, app.browser.search_engine as i32),
    ] {
        let key = java_string(env, key)?;
        env.call_method(
            &editor,
            "putInt",
            "(Ljava/lang/String;I)Landroid/content/SharedPreferences$Editor;",
            &[JValue::Object(key.as_ref()), JValue::Int(value)],
        )?;
    }
    let key = java_string(env, PREF_TRACKING_PROTECTION)?;
    env.call_method(
        &editor,
        "putBoolean",
        "(Ljava/lang/String;Z)Landroid/content/SharedPreferences$Editor;",
        &[
            JValue::Object(key.as_ref()),
            JValue::Bool(app.preferences.tracking_protection as jboolean),
        ],
    )?;
    let key = java_string(env, PREF_FULL_ACCESSIBILITY_TREE)?;
    env.call_method(
        &editor,
        "putBoolean",
        "(Ljava/lang/String;Z)Landroid/content/SharedPreferences$Editor;",
        &[
            JValue::Object(key.as_ref()),
            JValue::Bool(app.preferences.full_accessibility_tree as jboolean),
        ],
    )?;
    let key = java_string(env, PREF_TEXT_SIZE)?;
    env.call_method(
        &editor,
        "putFloat",
        "(Ljava/lang/String;F)Landroid/content/SharedPreferences$Editor;",
        &[
            JValue::Object(key.as_ref()),
            JValue::Float(app.preferences.text_size),
        ],
    )?;
    call_void(env, &editor, "apply", "()V", &[])
}

fn create_app<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    version: String,
) -> JniResult<()> {
    if env.get_field(activity, "nativeHandle", "J")?.j()? != 0 {
        return Ok(());
    }
    let prefs = preference_store(env, activity)?;
    let tabs =
        serde_json::from_str::<Vec<String>>(&preference_string(env, &prefs, PREF_TABS, "[]"))
            .unwrap_or_default();
    let bookmarks =
        serde_json::from_str::<Vec<Entry>>(&preference_string(env, &prefs, PREF_BOOKMARKS, "[]"))
            .unwrap_or_default();
    let history =
        serde_json::from_str::<Vec<Entry>>(&preference_string(env, &prefs, PREF_HISTORY, "[]"))
            .unwrap_or_default();
    let mut browser = BrowserState::restore(
        tabs,
        preference_int(env, &prefs, PREF_ACTIVE_TAB, 0).max(0) as usize,
        bookmarks,
        history,
        preference_int(env, &prefs, PREF_SEARCH_ENGINE, 0).max(0) as usize,
    );
    let tab_groups = serde_json::from_str::<Vec<Option<String>>>(&preference_string(
        env,
        &prefs,
        PREF_TAB_GROUPS,
        "[]",
    ))
    .unwrap_or_default();
    for (index, group_name) in tab_groups.into_iter().enumerate() {
        let Some(id) = browser.tabs.get(index).map(|tab| tab.id.clone()) else {
            break;
        };
        browser.set_tab_group(&id, group_name.as_deref());
    }
    let desktop_modes = serde_json::from_str::<Vec<bool>>(&preference_string(
        env,
        &prefs,
        PREF_TAB_DESKTOP_MODES,
        "[]",
    ))
    .unwrap_or_default();
    for (tab, desktop_mode) in browser.tabs.iter_mut().zip(desktop_modes) {
        tab.desktop_mode = desktop_mode;
    }
    let preferences = Preferences::restore(
        preference_bool(env, &prefs, PREF_TRACKING_PROTECTION, true),
        preference_bool(env, &prefs, PREF_FULL_ACCESSIBILITY_TREE, false),
        preference_float(env, &prefs, PREF_TEXT_SIZE, DEFAULT_TEXT_SIZE),
        &preference_string(env, &prefs, PREF_THEME, "system"),
    );
    let pointer = Box::into_raw(Box::new(NativeApp::new(browser, preferences, version)));
    if let Err(error) = env.set_field(
        activity,
        "nativeHandle",
        "J",
        JValue::Long(pointer as jlong),
    ) {
        unsafe {
            drop(Box::from_raw(pointer));
        }
        return Err(error);
    }
    Ok(())
}

unsafe fn app_mut<'a>(env: &mut JNIEnv<'_>, activity: &JObject<'_>) -> Option<&'a mut NativeApp> {
    let pointer = env
        .get_field(activity, "nativeHandle", "J")
        .ok()?
        .j()
        .ok()? as *mut NativeApp;
    pointer.as_mut()
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct Snapshot<'a> {
    active_tab_id: &'a str,
    url: &'a str,
    title: &'a str,
    loading: bool,
    can_go_back: bool,
    can_go_forward: bool,
    error: &'a str,
    rendered: bool,
    desktop_mode: bool,
    tracking_protection: bool,
    full_accessibility_tree: bool,
    text_size: f32,
    theme: &'static str,
    find_visible: bool,
    find_query: &'a str,
    find_active: i32,
    find_total: i32,
    checking_updates: bool,
    bookmarked: bool,
    search_engine: &'static str,
    update_status: &'a str,
    version: &'a str,
    #[serde(skip_serializing_if = "Option::is_none")]
    tabs: Option<Vec<TabSnapshot<'a>>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    bookmarks: Option<&'a [Entry]>,
    #[serde(skip_serializing_if = "Option::is_none")]
    history: Option<&'a [Entry]>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct TabSnapshot<'a> {
    id: &'a str,
    title: &'a str,
    url: &'a str,
    active: bool,
    desktop_mode: bool,
    group_name: &'a str,
    #[serde(skip_serializing_if = "Option::is_none")]
    return_to: Option<&'a str>,
    loading: bool,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Collections {
    None,
    Tabs,
    All,
}

fn snapshot(app: &mut NativeApp, collections: Collections) -> String {
    let bookmarked = app.current_is_bookmarked();
    let current = app.browser.current();
    let engine = SEARCH_ENGINES[app.browser.search_engine];
    let value = Snapshot {
        active_tab_id: &app.browser.active_id,
        url: current.map_or("", |tab| tab.url.as_str()),
        title: current.map_or("", |tab| {
            if tab.title.is_empty() {
                tab.url.as_str()
            } else {
                tab.title.as_str()
            }
        }),
        loading: current.is_some_and(|tab| tab.loading),
        can_go_back: current.is_some_and(|tab| tab.can_go_back),
        can_go_forward: current.is_some_and(|tab| tab.can_go_forward),
        error: current.map_or("", |tab| tab.error.as_str()),
        rendered: current.is_some_and(|tab| tab.rendered),
        desktop_mode: current.is_some_and(|tab| tab.desktop_mode),
        tracking_protection: app.preferences.tracking_protection,
        full_accessibility_tree: app.preferences.full_accessibility_tree,
        text_size: app.preferences.text_size,
        theme: app.preferences.theme.as_str(),
        find_visible: app.find.visible,
        find_query: &app.find.query,
        find_active: app.find.active,
        find_total: app.find.total,
        checking_updates: app.checking_updates,
        bookmarked,
        search_engine: engine.name,
        update_status: &app.update_status,
        version: &app.version,
        tabs: (collections != Collections::None).then(|| {
            app.browser
                .tabs
                .iter()
                .map(|tab| TabSnapshot {
                    id: &tab.id,
                    title: if tab.title.is_empty() {
                        &tab.url
                    } else {
                        &tab.title
                    },
                    url: &tab.url,
                    active: tab.id == app.browser.active_id,
                    desktop_mode: tab.desktop_mode,
                    group_name: tab.group_name.as_deref().unwrap_or(""),
                    return_to: tab.return_to.as_deref(),
                    loading: tab.loading,
                })
                .collect()
        }),
        bookmarks: (collections == Collections::All).then_some(app.browser.bookmarks.as_slice()),
        history: (collections == Collections::All).then_some(app.browser.history.as_slice()),
    };
    serde_json::to_string(&value).unwrap_or_else(|_| "{}".to_owned())
}

fn configure_gecko_tab(
    env: &mut JNIEnv<'_>,
    activity: &JObject<'_>,
    app: &NativeApp,
) -> JniResult<()> {
    let Some(tab) = app.browser.current() else {
        return Ok(());
    };
    let id = java_string(env, &tab.id)?;
    // Global settings are applied on startup and on preference changes, not
    // on every navigation (which would update all open Gecko sessions).
    call_void(
        env,
        activity,
        "setDesktopModeGecko",
        "(Ljava/lang/String;Z)V",
        &[
            JValue::Object(id.as_ref()),
            JValue::Bool(tab.desktop_mode as jboolean),
        ],
    )
}

fn clear_gecko_finder(env: &mut JNIEnv<'_>, activity: &JObject<'_>, id: &str) -> JniResult<()> {
    call_string_method(env, activity, "clearGeckoFinder", id)
}

fn call_gecko_navigation(
    env: &mut JNIEnv<'_>,
    activity: &JObject<'_>,
    app: &NativeApp,
    url: &str,
) -> JniResult<()> {
    if let Some(tab) = app.browser.current() {
        configure_gecko_tab(env, activity, app)?;
        let id = java_string(env, &tab.id)?;
        let url = java_string(env, url)?;
        call_void(
            env,
            activity,
            "activateGeckoTab",
            "(Ljava/lang/String;)V",
            &[JValue::Object(id.as_ref())],
        )?;
        call_void(
            env,
            activity,
            "navigateGecko",
            "(Ljava/lang/String;Ljava/lang/String;)V",
            &[JValue::Object(id.as_ref()), JValue::Object(url.as_ref())],
        )?;
    }
    Ok(())
}

fn ensure_gecko_tab(
    env: &mut JNIEnv<'_>,
    activity: &JObject<'_>,
    id: &str,
    url: &str,
) -> JniResult<()> {
    let id = java_string(env, id)?;
    let url = java_string(env, url)?;
    call_void(
        env,
        activity,
        "ensureGeckoTab",
        "(Ljava/lang/String;Ljava/lang/String;)V",
        &[JValue::Object(id.as_ref()), JValue::Object(url.as_ref())],
    )
}

fn close_tab<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    app: &mut NativeApp,
    id: &str,
) -> JniResult<()> {
    let was_active = app.browser.active_id == id;
    let had_finder = was_active && app.find.is_active();
    if had_finder {
        clear_gecko_finder(env, activity, id)?;
    }
    call_string_method(env, activity, "closeGeckoTab", id)?;
    if app.close_tab(id) {
        if was_active {
            configure_gecko_tab(env, activity, app)?;
            let url = app.browser.current().map_or("", |tab| tab.url.as_str());
            ensure_gecko_tab(env, activity, &app.browser.active_id, url)?;
        }
        persist(env, activity, app)?;
    }
    Ok(())
}

fn parse_bool_payload(value: &str) -> Option<bool> {
    if value.eq_ignore_ascii_case("true") {
        Some(true)
    } else if value.eq_ignore_ascii_case("false") {
        Some(false)
    } else {
        None
    }
}

fn invoke_action<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    app: &mut NativeApp,
    action: &str,
    payload: Option<&str>,
) -> JniResult<()> {
    let id = app.browser.active_id.clone();
    match action {
        "navigate" | "open_entry" | "search" => {
            let had_finder = app.find.is_active();
            let url = payload.and_then(|value| {
                if action == "search" {
                    app.browser.search(value)
                } else {
                    app.navigate(value)
                }
            });
            if let Some(url) = url {
                if had_finder {
                    clear_gecko_finder(env, activity, &id)?;
                }
                app.reset_finder();
                call_gecko_navigation(env, activity, app, &url)?;
                persist(env, activity, app)?;
            }
        }
        "back" | "system_back" => {
            if action == "system_back" && app.find.visible {
                if app.find.is_active() {
                    clear_gecko_finder(env, activity, &id)?;
                }
                app.reset_finder();
            } else if app.browser.current().is_some_and(|tab| tab.can_go_back) {
                if app.find.is_active() {
                    clear_gecko_finder(env, activity, &id)?;
                }
                app.prepare_navigation();
                call_string_method(env, activity, "backGecko", &id)?;
            } else if app
                .browser
                .current()
                .is_some_and(|tab| tab.return_to.is_some())
            {
                close_tab(env, activity, app, &id)?;
            } else if let Some(tab) = app.browser.current().filter(|tab| !tab.url.is_empty()) {
                if app.find.is_active() {
                    clear_gecko_finder(env, activity, &tab.id)?;
                }
                call_string_method(env, activity, "closeGeckoTab", &tab.id)?;
                app.go_home();
                persist(env, activity, app)?;
            } else if app.browser.tabs.len() > 1 {
                close_tab(env, activity, app, &id)?;
            }
        }
        "forward" => {
            if app.browser.current().is_some() {
                if app.find.is_active() {
                    clear_gecko_finder(env, activity, &id)?;
                }
                app.prepare_navigation();
                call_string_method(env, activity, "forwardGecko", &id)?;
            }
        }
        "home" => {
            if app.find.is_active() {
                clear_gecko_finder(env, activity, &id)?;
            }
            // The start page has no web history. Stopping a load leaves the old
            // document alive and lets Back resurrect it after the next navigation.
            call_string_method(env, activity, "closeGeckoTab", &id)?;
            app.go_home();
            persist(env, activity, app)?;
        }
        "reload" => {
            if let Some(loading) = app.browser.current().map(|tab| tab.loading) {
                if loading {
                    call_string_method(env, activity, "stopGecko", &id)?;
                } else {
                    if app.find.is_active() {
                        clear_gecko_finder(env, activity, &id)?;
                    }
                    app.prepare_navigation();
                    call_string_method(env, activity, "reloadGecko", &id)?;
                }
            }
        }
        "toggle_bookmark" => {
            let message = match app.toggle_bookmark() {
                BookmarkToggle::Added => "Bookmark saved",
                BookmarkToggle::Removed => "Bookmark removed",
                BookmarkToggle::Unavailable => "Cannot bookmark a blank page",
            };
            call_string_method(env, activity, "showToast", message)?;
            persist(env, activity, app)?;
        }
        "remove_bookmark" => {
            if let Some(url) = payload {
                app.remove_bookmark(url);
                persist(env, activity, app)?;
            }
        }
        "remove_history" => {
            if let Some(url) = payload {
                app.browser.remove_history(url);
                persist(env, activity, app)?;
            }
        }
        "clear_history" => {
            app.browser.clear_history();
            persist(env, activity, app)?;
        }
        "new_tab" => {
            if app.find.is_active() {
                clear_gecko_finder(env, activity, &id)?;
            }
            let id = app.new_tab(payload);
            configure_gecko_tab(env, activity, app)?;
            call_string_method(env, activity, "activateGeckoTab", &id)?;
            persist(env, activity, app)?;
        }
        "select_tab" => {
            if let Some(id) = payload {
                let previous = app.browser.active_id.clone();
                let had_finder = previous != id && app.find.is_active();
                if had_finder {
                    clear_gecko_finder(env, activity, &previous)?;
                }
                if previous != id && app.select_tab(id) {
                    configure_gecko_tab(env, activity, app)?;
                    let url = app.browser.current().map_or("", |tab| tab.url.as_str());
                    ensure_gecko_tab(env, activity, id, url)?;
                    persist(env, activity, app)?;
                }
            }
        }
        "close_tab" => {
            if let Some(id) = payload {
                close_tab(env, activity, app, id)?;
            }
        }
        "reader_mode" => {
            let Some((tab_id, url)) = app
                .browser
                .current()
                .filter(|tab| {
                    starts_with_ascii_case_insensitive(&tab.url, "http://")
                        || starts_with_ascii_case_insensitive(&tab.url, "https://")
                })
                .map(|tab| (tab.id.clone(), tab.url.clone()))
            else {
                return Ok(());
            };
            let tab_id = java_string(env, &tab_id)?;
            let url = java_string(env, &url)?;
            call_void(
                env,
                activity,
                "openReaderModeGecko",
                "(Ljava/lang/String;Ljava/lang/String;)V",
                &[
                    JValue::Object(tab_id.as_ref()),
                    JValue::Object(url.as_ref()),
                ],
            )?;
        }
        "set_tab_group" => {
            let Some(value) =
                payload.and_then(|value| serde_json::from_str::<serde_json::Value>(value).ok())
            else {
                return Ok(());
            };
            let Some(tab_id) = value.get("tabId").and_then(|value| value.as_str()) else {
                return Ok(());
            };
            let group_name = value.get("groupName").and_then(|value| value.as_str());
            if app.browser.set_tab_group(tab_id, group_name) {
                persist(env, activity, app)?;
            }
        }
        "close_all_tabs" => {
            if app.find.is_active() {
                clear_gecko_finder(env, activity, &id)?;
            }
            let ids = app
                .browser
                .tabs
                .iter()
                .map(|tab| tab.id.clone())
                .collect::<Vec<_>>();
            app.close_all_tabs();
            for tab_id in ids {
                call_string_method(env, activity, "closeGeckoTab", &tab_id)?;
            }
            configure_gecko_tab(env, activity, app)?;
            call_string_method(env, activity, "activateGeckoTab", &app.browser.active_id)?;
            persist(env, activity, app)?;
        }
        "find" => app.find.visible = true,
        "find_query" => {
            if let Some(query) = payload.filter(|_| app.find.visible) {
                let had_finder = app.find.is_active();
                app.find.query.clear();
                app.find.query.push_str(query);
                app.find.active = 0;
                app.find.total = if query.is_empty() { 0 } else { -1 };
                if query.is_empty() {
                    if had_finder {
                        clear_gecko_finder(env, activity, &id)?;
                    }
                } else {
                    let tab_id = java_string(env, &id)?;
                    let query = java_string(env, query)?;
                    call_void(
                        env,
                        activity,
                        "findGecko",
                        "(Ljava/lang/String;Ljava/lang/String;)V",
                        &[
                            JValue::Object(tab_id.as_ref()),
                            JValue::Object(query.as_ref()),
                        ],
                    )?;
                }
            }
        }
        "find_next" => {
            let forward = match payload {
                Some("forward") => true,
                Some("back") => false,
                _ => return Ok(()),
            };
            if app.find.is_active() {
                app.find.advance(forward);
                let tab_id = java_string(env, &id)?;
                call_void(
                    env,
                    activity,
                    "findNextGecko",
                    "(Ljava/lang/String;Z)V",
                    &[
                        JValue::Object(tab_id.as_ref()),
                        JValue::Bool(forward as jboolean),
                    ],
                )?;
            }
        }
        "find_close" => {
            if app.find.is_active() {
                clear_gecko_finder(env, activity, &id)?;
            }
            app.reset_finder();
        }
        "desktop_mode" => {
            if let Some(enabled) = payload.and_then(parse_bool_payload) {
                if app.browser.set_desktop_mode(enabled) {
                    let tab_id = java_string(env, &app.browser.active_id)?;
                    call_void(
                        env,
                        activity,
                        "setDesktopModeGecko",
                        "(Ljava/lang/String;Z)V",
                        &[
                            JValue::Object(tab_id.as_ref()),
                            JValue::Bool(enabled as jboolean),
                        ],
                    )?;
                    persist(env, activity, app)?;
                }
            }
        }
        "tracking_protection" => {
            if let Some(enabled) = payload.and_then(parse_bool_payload) {
                app.preferences.tracking_protection = enabled;
                call_void(
                    env,
                    activity,
                    "setTrackingProtectionGecko",
                    "(Z)V",
                    &[JValue::Bool(enabled as jboolean)],
                )?;
                persist(env, activity, app)?;
            }
        }
        "full_accessibility_tree" => {
            if let Some(enabled) = payload.and_then(parse_bool_payload) {
                app.preferences.full_accessibility_tree = enabled;
                call_void(
                    env,
                    activity,
                    "setFullAccessibilityTreeGecko",
                    "(Z)V",
                    &[JValue::Bool(enabled as jboolean)],
                )?;
                persist(env, activity, app)?;
            }
        }
        "text_size" => {
            if let Some(value) = payload {
                if let Some(size) = app.preferences.set_text_size(value) {
                    call_void(
                        env,
                        activity,
                        "setTextSizeGecko",
                        "(F)V",
                        &[JValue::Float(size as jfloat)],
                    )?;
                    persist(env, activity, app)?;
                }
            }
        }
        "theme" => {
            if let Some(value) = payload {
                if app.preferences.set_theme(value) {
                    call_string_method(
                        env,
                        activity,
                        "setWebThemeGecko",
                        app.preferences.theme.as_str(),
                    )?;
                    persist(env, activity, app)?;
                }
            }
        }
        "open_window" => {
            // Gecko owns this navigation. Replaying the URI here would discard
            // the form body and disconnect the new window from its opener.
            if let Some(uri) = payload {
                if app.browser.open_window(uri) {
                    if app.find.is_active() {
                        clear_gecko_finder(env, activity, &id)?;
                    }
                    app.reset_finder();
                    call_string_method(env, activity, "activateGeckoTab", &app.browser.active_id)?;
                    persist(env, activity, app)?;
                }
            }
        }
        "open_link" | "open_link_new_tab" => {
            let had_finder = app.find.is_active();
            let url = if action == "open_link_new_tab" {
                app.browser.open_link_new_tab(payload.unwrap_or_default())
            } else {
                app.open_link(payload.unwrap_or_default())
            };
            if let Some(url) = url {
                if had_finder {
                    clear_gecko_finder(env, activity, &id)?;
                }
                app.reset_finder();
                call_gecko_navigation(env, activity, app, &url)?;
                persist(env, activity, app)?;
            }
        }
        "share" => {
            let url = payload.filter(|url| !url.is_empty()).or_else(|| {
                app.browser
                    .current()
                    .map(|tab| tab.url.as_str())
                    .filter(|url| !url.is_empty())
            });
            if let Some(url) = url {
                call_string_method(env, activity, "shareAddress", url)?;
            }
        }
        "clear_data" => {
            if app.find.is_active() {
                clear_gecko_finder(env, activity, &id)?;
            }
            let ids = app
                .browser
                .tabs
                .iter()
                .map(|tab| tab.id.clone())
                .collect::<Vec<_>>();
            for tab_id in ids {
                call_string_method(env, activity, "closeGeckoTab", &tab_id)?;
            }
            app.browser.clear_history();
            app.close_all_tabs();
            persist(env, activity, app)?;
            call_void(env, activity, "clearGeckoData", "()V", &[])?;
        }
        "check_updates" => {
            if !app.checking_updates {
                app.checking_updates = true;
                app.update_status = "Checking GitHub Releases…".to_owned();
                call_void(env, activity, "checkForUpdates", "()V", &[])?;
            }
        }
        "open_repository" => call_string_method(env, activity, "openExternal", PROJECT_REPOSITORY)?,
        "open_release" => {
            let url = payload
                .filter(|url| {
                    app.release_url.as_deref() == Some(*url) && url.starts_with(RELEASE_PREFIX)
                })
                .or(app.release_url.as_deref())
                .unwrap_or("https://github.com/sajadxdp0/osmium-android/releases/latest");
            call_string_method(env, activity, "openExternal", url)?;
        }
        "search_engine" => {
            if let Some(index) = payload
                .and_then(|name| SEARCH_ENGINES.iter().position(|engine| engine.name == name))
            {
                app.browser.search_engine = index;
                persist(env, activity, app)?;
            }
        }
        _ => {}
    }
    Ok(())
}

struct PageEvent {
    tab_id: String,
    kind: i32,
    value: Option<String>,
    number: i32,
    flag: bool,
}

fn page_event<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    app: &mut NativeApp,
    event: PageEvent,
) -> JniResult<()> {
    if matches!(event.kind, 1 | 12) && event.tab_id == app.browser.active_id && app.find.is_active()
    {
        clear_gecko_finder(env, activity, &event.tab_id)?;
    }
    if event.kind == 8 {
        close_tab(env, activity, app, &event.tab_id)?;
    } else if app.apply_page_event_state(&event) {
        persist(env, activity, app)?;
    }
    Ok(())
}

fn compare_versions(first: &str, second: &str) -> Option<std::cmp::Ordering> {
    let first: Vec<u64> = first
        .trim_start_matches('v')
        .split('.')
        .map(str::parse)
        .collect::<Result<_, _>>()
        .ok()?;
    let second: Vec<u64> = second
        .trim_start_matches('v')
        .split('.')
        .map(str::parse)
        .collect::<Result<_, _>>()
        .ok()?;
    for i in 0..first.len().max(second.len()) {
        match first
            .get(i)
            .copied()
            .unwrap_or(0)
            .cmp(&second.get(i).copied().unwrap_or(0))
        {
            std::cmp::Ordering::Equal => {}
            ordering => return Some(ordering),
        }
    }
    Some(std::cmp::Ordering::Equal)
}

fn update_result(
    app: &mut NativeApp,
    tag: Option<String>,
    url: Option<String>,
    error: Option<String>,
) {
    app.checking_updates = false;
    if let Some(error) = error {
        app.update_status = format!("Could not check for updates: {error}");
        app.release_url = None;
    } else if let (Some(tag), Some(url)) = (tag, url) {
        let latest = tag.trim_start_matches('v');
        let version = &app.version;
        match compare_versions(latest, version) {
            Some(std::cmp::Ordering::Greater) if url.starts_with(RELEASE_PREFIX) => {
                app.update_status = format!("Version {latest} is available (installed {version}).");
                app.release_url = Some(url);
            }
            Some(std::cmp::Ordering::Greater) => {
                app.update_status = "The release URL is invalid.".to_owned();
                app.release_url = None;
            }
            Some(std::cmp::Ordering::Equal) => {
                app.update_status = format!("You’re up to date · {version}.");
                app.release_url = None;
            }
            Some(std::cmp::Ordering::Less) => {
                app.update_status = format!(
                    "Installed {version} is ahead of the latest published release ({latest})."
                );
                app.release_url = None;
            }
            None => {
                app.update_status = "The release version is invalid.".to_owned();
                app.release_url = None;
            }
        }
    }
}

fn result_string<'local>(env: &mut JNIEnv<'local>, value: String) -> JString<'local> {
    env.new_string(value)
        .unwrap_or_else(|_| JObject::null().into())
}

fn app_result<'local>(
    env: &mut JNIEnv<'local>,
    activity: &JObject<'local>,
    collections: Collections,
    run: impl FnOnce(&mut JNIEnv<'local>, &JObject<'local>, &mut NativeApp) -> JniResult<()>,
) -> JString<'local> {
    let state = catch_unwind(AssertUnwindSafe(|| unsafe {
        let Some(app) = app_mut(env, activity) else {
            return "{}".to_owned();
        };
        if let Err(error) = run(env, activity, app) {
            eprintln!("Osmium bridge error: {error}");
        }
        snapshot(app, collections)
    }))
    .unwrap_or_else(|_| "{}".to_owned());
    result_string(env, state)
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnCreate<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
    version: JString<'local>,
) -> JString<'local> {
    match catch_unwind(AssertUnwindSafe(|| {
        let version = env.get_string(&version)?.into();
        create_app(&mut env, &activity, version)
    })) {
        Ok(Ok(())) => {}
        Ok(Err(error)) => eprintln!("Osmium startup failed: {error}"),
        Err(_) => eprintln!("Osmium startup panicked"),
    }
    let state = catch_unwind(AssertUnwindSafe(|| unsafe {
        app_mut(&mut env, &activity)
            .map(|app| snapshot(app, Collections::All))
            .unwrap_or_else(|| "{}".to_owned())
    }))
    .unwrap_or_else(|_| "{}".to_owned());
    result_string(&mut env, state)
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnResume(
    _env: JNIEnv<'_>,
    _activity: JObject<'_>,
) {
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnPause<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| unsafe {
        if let Some(app) = app_mut(&mut env, &activity) {
            if let Err(error) = persist(&mut env, &activity, app) {
                eprintln!("Osmium persistence failed: {error}");
            }
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnDestroy(
    mut env: JNIEnv<'_>,
    activity: JObject<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| unsafe {
        if let Ok(value) = env.get_field(&activity, "nativeHandle", "J") {
            if let Ok(pointer) = value.j() {
                if pointer != 0 {
                    let _ = env.set_field(&activity, "nativeHandle", "J", JValue::Long(0));
                    drop(Box::from_raw(pointer as *mut NativeApp));
                }
            }
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnAction<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
    action: JString<'local>,
    payload: JString<'local>,
) -> JString<'local> {
    let action = read_optional_string(&mut env, action).unwrap_or_default();
    let payload = read_optional_string(&mut env, payload);
    let collections = match action.as_str() {
        "toggle_bookmark" | "remove_bookmark" | "remove_history" | "clear_history"
        | "clear_data" => Collections::All,
        "navigate" | "open_entry" | "search" | "back" | "system_back" | "home" | "new_tab"
        | "select_tab" | "close_tab" | "close_all_tabs" | "set_tab_group" | "desktop_mode"
        | "open_link" | "open_link_new_tab" | "open_window" => Collections::Tabs,
        _ => Collections::None,
    };
    app_result(
        &mut env,
        &activity,
        collections,
        move |env, activity, app| invoke_action(env, activity, app, &action, payload.as_deref()),
    )
}

fn event_collections(kind: i32) -> Collections {
    match kind {
        3 | 4 => Collections::All, // Visits and late titles can update the Library.
        1 | 7 | 8 | 9 | 12 => Collections::Tabs,
        _ => Collections::None,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnPageEvent<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
    tab_id: JString<'local>,
    event: jint,
    value: JString<'local>,
    number: jint,
    flag: jboolean,
) -> JString<'local> {
    let tab_id = read_optional_string(&mut env, tab_id).unwrap_or_default();
    let value = read_optional_string(&mut env, value);
    app_result(
        &mut env,
        &activity,
        event_collections(event),
        move |env, activity, app| {
            page_event(
                env,
                activity,
                app,
                PageEvent {
                    tab_id,
                    kind: event,
                    value,
                    number,
                    flag: flag != 0,
                },
            )
        },
    )
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnClearDataComplete<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
    success: jboolean,
) -> JString<'local> {
    app_result(
        &mut env,
        &activity,
        Collections::All,
        move |env, activity, app| {
            app.browser.clear_history();
            app.reset_finder();
            configure_gecko_tab(env, activity, app)?;
            call_string_method(env, activity, "activateGeckoTab", &app.browser.active_id)?;
            call_string_method(
                env,
                activity,
                "showToast",
                if success != 0 {
                    "Browsing data cleared"
                } else {
                    "Could not clear all site data"
                },
            )?;
            persist(env, activity, app)
        },
    )
}

#[no_mangle]
pub extern "system" fn Java_com_sajadxdp_osmium_MainActivity_nativeOnUpdateResult<'local>(
    mut env: JNIEnv<'local>,
    activity: JObject<'local>,
    tag: JString<'local>,
    url: JString<'local>,
    error: JString<'local>,
) -> JString<'local> {
    let tag = read_optional_string(&mut env, tag);
    let url = read_optional_string(&mut env, url);
    let error = read_optional_string(&mut env, error);
    app_result(
        &mut env,
        &activity,
        Collections::None,
        move |_env, _activity, app| {
            update_result(app, tag, url, error);
            Ok(())
        },
    )
}

#[cfg(test)]
mod tests {
    use super::{compare_versions, event_collections, snapshot, Collections, NativeApp, PageEvent};
    use crate::browser::{BrowserState, Entry, Preferences};
    use std::cmp::Ordering;

    #[test]
    fn compares_release_versions_numerically() {
        assert_eq!(compare_versions("0.10.0", "0.9.9"), Some(Ordering::Greater));
        assert_eq!(compare_versions("0.5.1", "0.5.1"), Some(Ordering::Equal));
        assert_eq!(compare_versions("invalid", "0.5.1"), None);
    }

    fn test_app(urls: &[&str]) -> NativeApp {
        NativeApp::new(
            BrowserState::restore(
                urls.iter().map(|url| (*url).to_owned()).collect(),
                0,
                vec![],
                vec![],
                0,
            ),
            Preferences::default(),
            "1.2.3".into(),
        )
    }

    fn event(kind: i32, value: Option<&str>, number: i32, flag: bool) -> PageEvent {
        PageEvent {
            tab_id: String::new(),
            kind,
            value: value.map(str::to_owned),
            number,
            flag,
        }
    }

    fn show_finder(app: &mut NativeApp) {
        app.find.visible = true;
        app.find.query.push_str("needle");
        app.find.active = 2;
        app.find.total = 5;
    }

    #[test]
    fn finder_results_parse_ordinals_and_preserve_minus_one() {
        let mut app = test_app(&["https://one.test"]);
        show_finder(&mut app);
        let mut result = event(11, Some("4"), 5, false);
        result.tab_id.clone_from(&app.browser.active_id);
        assert!(!app.apply_page_event_state(&result));
        assert_eq!(app.find.active, 4);
        assert_eq!(app.find.total, 5);

        result.value = Some("-1".into());
        result.number = 0;
        app.apply_page_event_state(&result);
        assert_eq!(app.find.active, -1);
        assert_eq!(app.find.total, 0);
    }

    #[test]
    fn finder_resets_on_navigation_and_active_tab_changes() {
        let mut app = test_app(&["https://one.test", "https://two.test"]);
        let first = app.browser.active_id.clone();
        show_finder(&mut app);
        assert!(app.navigate("https://three.test").is_some());
        assert!(!app.find.visible);
        assert!(app.find.query.is_empty());

        show_finder(&mut app);
        let new_id = app.new_tab(None);
        assert!(!app.find.visible);
        show_finder(&mut app);
        assert!(app.select_tab(&first));
        assert!(!app.find.visible);

        show_finder(&mut app);
        assert!(app.close_tab(&first));
        assert!(!app.find.visible);
        assert_ne!(app.browser.active_id, new_id);

        show_finder(&mut app);
        app.go_home();
        assert!(!app.find.visible);
        show_finder(&mut app);
        app.close_all_tabs();
        assert!(!app.find.visible);
        assert_eq!(app.browser.tabs.len(), 1);
        assert!(app.browser.current().unwrap().url.is_empty());
    }

    #[test]
    fn page_events_track_errors_rendering_and_crashes() {
        let mut app = test_app(&["https://one.test"]);
        let id = app.browser.active_id.clone();
        app.browser.tabs[0].error = "old error".into();
        app.browser.tabs[0].rendered = true;
        let mut start = event(1, Some("https://two.test"), 0, false);
        start.tab_id.clone_from(&id);
        assert!(app.apply_page_event_state(&start));
        assert!(app.browser.current().unwrap().loading);
        assert!(app.browser.current().unwrap().error.is_empty());
        assert!(!app.browser.current().unwrap().rendered);

        let mut stop = event(3, None, 0, true);
        stop.tab_id.clone_from(&id);
        assert!(app.apply_page_event_state(&stop));
        assert!(!app.browser.current().unwrap().loading);
        assert!(!app.browser.current().unwrap().rendered);

        let mut composite = event(10, None, 0, false);
        composite.tab_id.clone_from(&id);
        app.apply_page_event_state(&composite);
        assert!(app.browser.current().unwrap().rendered);

        app.browser.tabs[0].loading = true;
        let mut load_error = event(9, Some("Network unavailable"), 0, false);
        load_error.tab_id.clone_from(&id);
        app.apply_page_event_state(&load_error);
        assert!(!app.browser.current().unwrap().loading);
        assert_eq!(app.browser.current().unwrap().error, "Network unavailable");
        app.browser.tabs[0].can_go_back = true;
        app.browser.tabs[0].can_go_forward = true;

        show_finder(&mut app);
        let mut crash = event(12, None, 0, false);
        crash.tab_id.clone_from(&id);
        app.apply_page_event_state(&crash);
        assert!(!app.browser.current().unwrap().rendered);
        assert!(!app.browser.current().unwrap().can_go_back);
        assert!(!app.browser.current().unwrap().can_go_forward);
        assert_eq!(
            app.browser.current().unwrap().error,
            "This page crashed. Reload to try again."
        );
        assert!(!app.find.visible);
    }

    #[test]
    fn snapshots_keep_scalars_when_collections_are_omitted() {
        let mut app = test_app(&["https://one.test"]);
        let tab_id = app.browser.active_id.clone();
        app.browser.set_tab_group(&tab_id, Some("Reading"));
        app.browser.tabs[0].desktop_mode = true;
        app.browser.tabs[0].loading = true;
        app.preferences.tracking_protection = false;
        app.preferences.full_accessibility_tree = true;
        app.preferences.set_text_size("1.4");
        app.preferences.set_theme("light");
        show_finder(&mut app);
        app.checking_updates = true;

        let full: serde_json::Value =
            serde_json::from_str(&snapshot(&mut app, Collections::All)).unwrap();
        assert!(full["tabs"].is_array());
        assert!(full["bookmarks"].is_array());
        assert!(full["history"].is_array());
        assert_eq!(full["tabs"][0]["desktopMode"], true);
        assert_eq!(full["tabs"][0]["groupName"], "Reading");
        assert_eq!(full["tabs"][0]["loading"], true);
        assert_eq!(full["trackingProtection"], false);
        assert_eq!(full["fullAccessibilityTree"], true);
        assert!((full["textSize"].as_f64().unwrap() - 1.4).abs() < 0.000001);
        assert_eq!(full["theme"], "light");
        assert_eq!(full["checkingUpdates"], true);

        let minimal: serde_json::Value =
            serde_json::from_str(&snapshot(&mut app, Collections::None)).unwrap();
        for collection in ["tabs", "bookmarks", "history"] {
            assert!(minimal.get(collection).is_none());
        }
        for scalar in [
            "activeTabId",
            "url",
            "title",
            "loading",
            "canGoBack",
            "canGoForward",
            "error",
            "rendered",
            "desktopMode",
            "trackingProtection",
            "fullAccessibilityTree",
            "textSize",
            "theme",
            "findVisible",
            "findQuery",
            "findActive",
            "findTotal",
            "checkingUpdates",
            "bookmarked",
            "searchEngine",
            "updateStatus",
            "version",
        ] {
            assert!(minimal.get(scalar).is_some(), "{scalar}");
        }
    }

    #[test]
    fn repeated_locations_skip_writes_and_failed_loads_stop_tab_spinners() {
        let mut app = test_app(&["https://one.test"]);
        let mut location = event(7, Some("https://one.test"), 0, false);
        location.tab_id.clone_from(&app.browser.active_id);
        assert!(!app.apply_page_event_state(&location));
        location.value = Some("https://two.test".into());
        assert!(app.apply_page_event_state(&location));
        assert_eq!(app.browser.current().unwrap().url, "https://two.test");
        for kind in [9, 12] {
            app.browser.tabs[0].loading = true;
            let mut failed = event(kind, Some("Stopped"), 0, false);
            failed.tab_id.clone_from(&app.browser.active_id);
            app.apply_page_event_state(&failed);
            let delta: serde_json::Value =
                serde_json::from_str(&snapshot(&mut app, event_collections(kind))).unwrap();
            assert_eq!(delta["tabs"][0]["loading"], false);
            assert!(delta.get("history").is_none());
            assert!(delta.get("bookmarks").is_none());
        }
    }

    #[test]
    fn bookmark_status_cache_tracks_current_page_and_mutations() {
        let mut app = test_app(&["https://one.test", "https://two.test"]);
        let bookmarked = |app: &mut NativeApp| {
            let snapshot: serde_json::Value =
                serde_json::from_str(&snapshot(app, Collections::None)).unwrap();
            snapshot["bookmarked"].as_bool().unwrap()
        };

        assert!(!bookmarked(&mut app));
        assert_eq!(app.toggle_bookmark(), super::BookmarkToggle::Added);
        assert!(bookmarked(&mut app));
        assert!(app.remove_bookmark("https://one.test"));
        assert!(!bookmarked(&mut app));

        assert_eq!(app.toggle_bookmark(), super::BookmarkToggle::Added);
        assert!(bookmarked(&mut app));
        let second_tab = app.browser.tabs[1].id.clone();
        assert!(app.select_tab(&second_tab));
        assert!(!bookmarked(&mut app));
        assert_eq!(app.toggle_bookmark(), super::BookmarkToggle::Added);
        assert!(bookmarked(&mut app));
    }

    #[test]
    fn child_windows_return_to_the_actual_opener_not_the_previous_tab() {
        let mut app = test_app(&["https://editor.test", "https://other.test"]);
        let original = app.browser.active_id.clone();
        assert!(!app.browser.open_window("javascript:alert(1)"));
        assert_eq!(app.browser.tabs.len(), 2);
        assert!(app.browser.open_window("https://review.test/confirm"));
        let review = app.browser.active_id.clone();
        let delta: serde_json::Value =
            serde_json::from_str(&snapshot(&mut app, Collections::Tabs)).unwrap();
        assert_eq!(delta["tabs"][2]["returnTo"], original);
        assert!(app.browser.open_window("about:blank"));
        let nested = app.browser.active_id.clone();
        assert!(app.close_tab(&nested));
        assert_eq!(app.browser.active_id, review);
        assert!(app.close_tab(&review));
        assert_eq!(app.browser.active_id, original);
    }

    #[test]
    fn closing_or_resetting_a_parent_severs_live_window_links() {
        for reset in [true, false] {
            let mut app = test_app(&["https://editor.test", "https://other.test"]);
            let parent = app.browser.active_id.clone();
            assert!(app.browser.open_window("https://review.test"));
            let child = app.browser.active_id.clone();
            if reset {
                app.select_tab(&parent);
                app.go_home();
                app.select_tab(&child);
            } else {
                app.close_tab(&parent);
            }
            assert!(app.browser.current().unwrap().return_to.is_none());
            app.close_tab(&child);
            assert_eq!(app.browser.current().unwrap().url, "https://other.test");
        }
    }

    #[test]
    fn grouped_creation_does_not_change_the_next_ungrouped_tab() {
        let mut app = test_app(&["https://one.test"]);
        let first = app.browser.active_id.clone();
        app.browser.set_tab_group(&first, Some("Reading"));
        let grouped = app.new_tab(Some("reading"));
        assert_eq!(
            app.browser.current().unwrap().group_name.as_deref(),
            Some("Reading")
        );
        app.new_tab(None);
        assert!(app.browser.current().unwrap().group_name.is_none());
        assert!(app.select_tab(&grouped));
        assert_eq!(
            app.browser.current().unwrap().group_name.as_deref(),
            Some("Reading")
        );
    }

    #[test]
    fn update_check_compares_against_the_installed_apk_version() {
        let mut app = test_app(&[]);
        let release = format!("{}tag/v1.2.3", super::RELEASE_PREFIX);
        super::update_result(&mut app, Some("v1.2.3".into()), Some(release), None);

        let state: serde_json::Value =
            serde_json::from_str(&snapshot(&mut app, Collections::None)).unwrap();
        assert_eq!(state["version"], "1.2.3");
        assert_eq!(state["updateStatus"], "You’re up to date · 1.2.3.");
        assert!(app.release_url.is_none());
    }

    #[test]
    fn exact_history_removal_and_update_status_are_pure_state_changes() {
        let entry = Entry {
            title: "Site".into(),
            url: "https://site.test".into(),
        };
        let mut app = NativeApp::new(
            BrowserState::restore(
                vec![entry.url.clone()],
                0,
                vec![entry.clone()],
                vec![entry],
                0,
            ),
            Preferences::default(),
            "1.2.3".into(),
        );
        assert!(app.browser.remove_history("https://site.test"));
        assert!(!app.browser.remove_history("https://site.test"));
        assert_eq!(app.browser.bookmarks.len(), 1);
        app.browser.clear_history();
        assert_eq!(app.browser.tabs.len(), 1);

        app.checking_updates = true;
        super::update_result(&mut app, None, None, Some("offline".into()));
        assert!(!app.checking_updates);
        assert!(app.update_status.contains("offline"));
    }
}
