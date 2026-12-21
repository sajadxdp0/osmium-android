use serde::{Deserialize, Serialize};

#[derive(Clone, Debug, Deserialize, Serialize, PartialEq, Eq)]
pub struct Entry {
    pub title: String,
    pub url: String,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Tab {
    pub id: String,
    pub url: String,
    pub title: String,
    pub loading: bool,
    pub can_go_back: bool,
    pub can_go_forward: bool,
    pub error: String,
    pub rendered: bool,
    pub desktop_mode: bool,
    pub group_name: Option<String>,
    // Live window relationship only. A restored URL has no script opener.
    pub(crate) return_to: Option<String>,
}

impl Tab {
    fn new(id: String, url: String) -> Self {
        Self {
            id,
            url,
            title: String::new(),
            loading: false,
            can_go_back: false,
            can_go_forward: false,
            error: String::new(),
            rendered: false,
            desktop_mode: false,
            group_name: None,
            return_to: None,
        }
    }

    fn start_navigation(&mut self, url: &str) {
        self.url.clear();
        self.url.push_str(url);
        self.title.clear();
        self.loading = true;
        self.reset_page_state();
    }

    pub(crate) fn reset_page_state(&mut self) {
        self.error.clear();
        self.rendered = false;
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct SearchEngine {
    pub name: &'static str,
    pub template: &'static str,
}

pub const SEARCH_ENGINES: [SearchEngine; 4] = [
    SearchEngine {
        name: "DuckDuckGo",
        template: "https://duckduckgo.com/?q=%s",
    },
    SearchEngine {
        name: "Kagi",
        template: "https://kagi.com/search?q=%s",
    },
    SearchEngine {
        name: "Brave Search",
        template: "https://search.brave.com/search?q=%s",
    },
    SearchEngine {
        name: "Startpage",
        template: "https://www.startpage.com/sp/search?query=%s",
    },
];

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum BookmarkToggle {
    Added,
    Removed,
    Unavailable,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Theme {
    System,
    Light,
    Dark,
}

impl Theme {
    pub fn parse(value: &str) -> Option<Self> {
        match value {
            "system" => Some(Self::System),
            "light" => Some(Self::Light),
            "dark" => Some(Self::Dark),
            _ => None,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::System => "system",
            Self::Light => "light",
            Self::Dark => "dark",
        }
    }
}

pub const MIN_TEXT_SIZE: f32 = 0.85;
pub const MAX_TEXT_SIZE: f32 = 1.5;
pub const DEFAULT_TEXT_SIZE: f32 = 1.0;

#[derive(Clone, Debug, PartialEq)]
pub struct Preferences {
    pub tracking_protection: bool,
    pub full_accessibility_tree: bool,
    pub text_size: f32,
    pub theme: Theme,
}

impl Default for Preferences {
    fn default() -> Self {
        Self {
            tracking_protection: true,
            full_accessibility_tree: false,
            text_size: DEFAULT_TEXT_SIZE,
            theme: Theme::System,
        }
    }
}

impl Preferences {
    pub fn restore(
        tracking_protection: bool,
        full_accessibility_tree: bool,
        text_size: f32,
        theme: &str,
    ) -> Self {
        Self {
            tracking_protection,
            full_accessibility_tree,
            text_size: if text_size.is_finite() {
                text_size.clamp(MIN_TEXT_SIZE, MAX_TEXT_SIZE)
            } else {
                DEFAULT_TEXT_SIZE
            },
            theme: Theme::parse(theme).unwrap_or(Theme::System),
        }
    }

    pub fn set_text_size(&mut self, value: &str) -> Option<f32> {
        let size = value
            .trim()
            .parse::<f32>()
            .ok()
            .filter(|size| size.is_finite())?
            .clamp(MIN_TEXT_SIZE, MAX_TEXT_SIZE);
        self.text_size = size;
        Some(size)
    }

    pub fn set_theme(&mut self, value: &str) -> bool {
        let Some(theme) = Theme::parse(value) else {
            return false;
        };
        self.theme = theme;
        true
    }
}

#[derive(Debug)]
pub struct BrowserState {
    pub tabs: Vec<Tab>,
    pub active_id: String,
    pub bookmarks: Vec<Entry>,
    pub history: Vec<Entry>,
    pub search_engine: usize,
    next_tab_id: u64,
}

impl BrowserState {
    pub fn restore(
        tabs: Vec<String>,
        active_index: usize,
        bookmarks: Vec<Entry>,
        mut history: Vec<Entry>,
        search_engine: usize,
    ) -> Self {
        history.truncate(100);
        let mut index = 0;
        while index < history.len() {
            let duplicate = history[..index]
                .iter()
                .any(|entry| same_page_url(&entry.url, &history[index].url));
            if duplicate {
                history.remove(index);
            } else {
                index += 1;
            }
        }
        let mut state = Self {
            tabs: Vec::with_capacity(tabs.len().max(1)),
            active_id: String::new(),
            bookmarks,
            history,
            search_engine: search_engine.min(SEARCH_ENGINES.len() - 1),
            next_tab_id: 1,
        };
        for url in tabs {
            let id = state.allocate_tab_id();
            state.tabs.push(Tab::new(id, url));
        }
        if state.tabs.is_empty() {
            state.new_tab();
        } else {
            let index = active_index.min(state.tabs.len() - 1);
            state.active_id.clone_from(&state.tabs[index].id);
        }
        state
    }

    pub fn current(&self) -> Option<&Tab> {
        self.tabs.iter().find(|tab| tab.id == self.active_id)
    }

    pub fn current_mut(&mut self) -> Option<&mut Tab> {
        self.tabs.iter_mut().find(|tab| tab.id == self.active_id)
    }

    fn allocate_tab_id(&mut self) -> String {
        let id = format!("tab-{}", self.next_tab_id);
        self.next_tab_id = self.next_tab_id.wrapping_add(1).max(1);
        id
    }

    pub fn new_tab(&mut self) -> &Tab {
        let id = self.allocate_tab_id();
        self.tabs.push(Tab::new(id.clone(), String::new()));
        self.active_id = id;
        self.tabs.last().expect("just inserted a tab")
    }

    pub fn select_tab(&mut self, id: &str) -> bool {
        if self.tabs.iter().any(|tab| tab.id == id) {
            self.active_id.clear();
            self.active_id.push_str(id);
            true
        } else {
            false
        }
    }

    pub fn close_tab(&mut self, id: &str) -> bool {
        let Some(index) = self.tabs.iter().position(|tab| tab.id == id) else {
            return false;
        };
        let was_active = self.active_id == id;
        let removed = self.tabs.remove(index);
        Self::unlink_children(&mut self.tabs, id);
        if self.tabs.is_empty() {
            self.new_tab();
        } else if was_active {
            self.active_id = removed
                .return_to
                .unwrap_or_else(|| self.tabs[index.min(self.tabs.len() - 1)].id.clone());
        }
        true
    }

    pub fn navigate(&mut self, input: &str) -> Option<String> {
        let url = resolve_address(input, SEARCH_ENGINES[self.search_engine].template);
        if url.is_empty() {
            return None;
        }
        let tab = self.current_mut()?;
        tab.start_navigation(&url);
        Some(url)
    }

    pub fn search(&mut self, input: &str) -> Option<String> {
        let query = input.trim();
        if query.is_empty() {
            return None;
        }
        let url = resolve_search(query, SEARCH_ENGINES[self.search_engine].template);
        let tab = self.current_mut()?;
        tab.start_navigation(&url);
        Some(url)
    }

    fn unlink_children(tabs: &mut [Tab], parent: &str) {
        for tab in tabs {
            if tab.return_to.as_deref() == Some(parent) {
                tab.return_to = None;
            }
        }
    }

    pub fn go_home(&mut self) {
        Self::unlink_children(&mut self.tabs, &self.active_id);
        if let Some(tab) = self.current_mut() {
            tab.return_to = None;
            tab.url.clear();
            tab.title.clear();
            tab.loading = false;
            tab.can_go_back = false;
            tab.can_go_forward = false;
            tab.reset_page_state();
        }
    }

    pub(crate) fn reset_current_page_state(&mut self) {
        if let Some(tab) = self.current_mut() {
            tab.reset_page_state();
        }
    }

    pub fn set_desktop_mode(&mut self, enabled: bool) -> bool {
        let Some(tab) = self.current_mut() else {
            return false;
        };
        tab.desktop_mode = enabled;
        true
    }

    pub fn set_tab_group(&mut self, tab_id: &str, group_name: Option<&str>) -> bool {
        let Some(index) = self.tabs.iter().position(|tab| tab.id == tab_id) else {
            return false;
        };
        let group_name = match group_name {
            Some(name) => {
                let Some(name) = normalize_tab_group_name(name) else {
                    return false;
                };
                Some(
                    self.tabs
                        .iter()
                        .filter_map(|tab| tab.group_name.as_deref())
                        .find(|existing| existing.eq_ignore_ascii_case(&name))
                        .unwrap_or(&name)
                        .to_owned(),
                )
            }
            None => None,
        };
        if self.tabs[index].group_name == group_name {
            return false;
        }
        self.tabs[index].group_name = group_name;
        true
    }

    pub fn close_all_tabs(&mut self) {
        self.tabs.clear();
        self.active_id.clear();
        self.new_tab();
    }

    pub fn open_link(&mut self, input: &str) -> Option<String> {
        let url = validate_link(input)?;
        if !self.current().is_some_and(|tab| tab.url.trim().is_empty()) {
            self.new_tab();
        }
        self.current_mut()?.start_navigation(&url);
        Some(url)
    }

    pub fn open_link_new_tab(&mut self, input: &str) -> Option<String> {
        let url = validate_link(input)?;
        self.new_tab();
        self.current_mut()?.start_navigation(&url);
        Some(url)
    }

    pub(crate) fn open_window(&mut self, input: &str) -> bool {
        let url = if input.is_empty() || input == "about:blank" {
            "about:blank".to_owned()
        } else if let Some(url) = validate_link(input) {
            url
        } else {
            return false;
        };
        let parent = self.active_id.clone();
        self.new_tab();
        let child = self.tabs.last_mut().expect("just inserted a tab");
        child.return_to = Some(parent);
        child.url = url;
        child.loading = true;
        true
    }

    pub fn toggle_bookmark(&mut self) -> BookmarkToggle {
        let Some(tab) = self.current() else {
            return BookmarkToggle::Unavailable;
        };
        if tab.url.is_empty() {
            return BookmarkToggle::Unavailable;
        }
        if let Some(index) = self
            .bookmarks
            .iter()
            .position(|entry| same_page_url(&entry.url, &tab.url))
        {
            self.bookmarks.remove(index);
            return BookmarkToggle::Removed;
        }
        let entry = Entry {
            title: if tab.title.is_empty() {
                tab.url.clone()
            } else {
                tab.title.clone()
            },
            url: tab.url.clone(),
        };
        self.bookmarks.insert(0, entry);
        BookmarkToggle::Added
    }

    pub fn is_bookmarked(&self, url: &str) -> bool {
        self.bookmarks
            .iter()
            .any(|entry| same_page_url(&entry.url, url))
    }

    pub fn remove_bookmark(&mut self, url: &str) -> bool {
        let old_len = self.bookmarks.len();
        self.bookmarks.retain(|entry| entry.url != url);
        self.bookmarks.len() != old_len
    }

    pub fn remove_history(&mut self, url: &str) -> bool {
        let old_len = self.history.len();
        self.history.retain(|entry| entry.url != url);
        self.history.len() != old_len
    }

    pub fn clear_history(&mut self) {
        self.history.clear();
    }

    pub fn record_visit(&mut self, tab_id: &str) {
        let Some(tab) = self.tabs.iter().find(|tab| tab.id == tab_id) else {
            return;
        };
        if tab.url.is_empty() || tab.url == "about:blank" {
            return;
        }
        if let Some(index) = self
            .history
            .iter()
            .position(|entry| same_page_url(&entry.url, &tab.url))
        {
            self.history.remove(index);
        }
        self.history.insert(
            0,
            Entry {
                title: if tab.title.is_empty() {
                    tab.url.clone()
                } else {
                    tab.title.clone()
                },
                url: tab.url.clone(),
            },
        );
        self.history.truncate(100);
    }
    pub fn update_saved_titles(&mut self, tab_id: &str) -> bool {
        let Some(tab) = self.tabs.iter().find(|tab| tab.id == tab_id) else {
            return false;
        };
        let url = &tab.url;
        let title = &tab.title;
        if title.is_empty() {
            return false;
        }

        let mut updated = false;
        for entry in self.history.iter_mut().chain(self.bookmarks.iter_mut()) {
            if same_page_url(&entry.url, url) && entry.title != *title {
                entry.title.clone_from(title);
                updated = true;
            }
        }
        updated
    }

    pub fn active_index(&self) -> usize {
        self.tabs
            .iter()
            .position(|tab| tab.id == self.active_id)
            .unwrap_or(0)
    }
}

pub fn validate_link(input: &str) -> Option<String> {
    let url = input.trim();
    if url.is_empty()
        || url
            .chars()
            .any(|ch| ch.is_whitespace() || ch.is_control() || ch == '\\')
    {
        return None;
    }
    let (scheme, rest) = url.split_once(':')?;
    if scheme.is_empty()
        || !scheme.as_bytes()[0].is_ascii_alphabetic()
        || !scheme
            .bytes()
            .skip(1)
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'+' | b'-' | b'.'))
        || !(scheme.eq_ignore_ascii_case("http") || scheme.eq_ignore_ascii_case("https"))
    {
        return None;
    }
    let authority = rest
        .strip_prefix("//")?
        .split(['/', '?', '#'])
        .next()
        .unwrap_or_default();
    if !valid_authority(authority) {
        return None;
    }
    Some(url.to_owned())
}

fn valid_authority(authority: &str) -> bool {
    if authority.is_empty() || authority.contains('@') {
        return false;
    }
    if let Some(address) = authority.strip_prefix('[') {
        let Some(end) = address.find(']') else {
            return false;
        };
        if address[..end].parse::<std::net::Ipv6Addr>().is_err() {
            return false;
        }
        return match &address[end + 1..] {
            "" => true,
            port => port.strip_prefix(':').is_some_and(valid_port),
        };
    }
    let (host, port) = match authority.split_once(':') {
        Some((host, port)) => (host, Some(port)),
        None => (authority, None),
    };
    valid_host(host) && port.is_none_or(valid_port)
}

fn valid_port(port: &str) -> bool {
    !port.is_empty()
        && port.bytes().all(|byte| byte.is_ascii_digit())
        && port.parse::<u16>().is_ok()
}

fn valid_host(host: &str) -> bool {
    if host.is_empty() || host.len() > 253 || host.parse::<std::net::IpAddr>().is_ok() {
        return !host.is_empty() && host.len() <= 253;
    }
    if host.eq_ignore_ascii_case("localhost") {
        return true;
    }
    host.split('.').all(|label| {
        !label.is_empty()
            && label.len() <= 63
            && !label.starts_with('-')
            && !label.ends_with('-')
            && label.chars().all(|ch| ch.is_alphanumeric() || ch == '-')
    })
}

fn same_page_url(left: &str, right: &str) -> bool {
    fn without_root_slash(url: &str) -> &str {
        let Some((_, authority_and_path)) = url.split_once("://") else {
            return url;
        };
        if authority_and_path
            .split_once('/')
            .is_some_and(|(_, path)| path.is_empty())
        {
            &url[..url.len() - 1]
        } else {
            url
        }
    }

    without_root_slash(left) == without_root_slash(right)
}

fn normalize_tab_group_name(name: &str) -> Option<String> {
    let name = name
        .chars()
        .filter(|character| !character.is_control())
        .take(24)
        .collect::<String>();
    let name = name.trim();
    (!name.is_empty()).then(|| name.to_owned())
}

const SEARCH_BANGS: &[(&str, &str)] = &[
    ("!w", "https://en.wikipedia.org/w/index.php?search=%s"),
    ("!wiki", "https://en.wikipedia.org/w/index.php?search=%s"),
    ("!yt", "https://www.youtube.com/results?search_query=%s"),
    (
        "!youtube",
        "https://www.youtube.com/results?search_query=%s",
    ),
    ("!gh", "https://github.com/search?q=%s"),
    ("!github", "https://github.com/search?q=%s"),
    ("!r", "https://www.reddit.com/search/?q=%s"),
    ("!reddit", "https://www.reddit.com/search/?q=%s"),
    ("!mdn", "https://developer.mozilla.org/en-US/search?q=%s"),
    ("!so", "https://stackoverflow.com/search?q=%s"),
    ("!stackoverflow", "https://stackoverflow.com/search?q=%s"),
];

fn search_bang_template(bang: &str) -> Option<&'static str> {
    SEARCH_BANGS
        .iter()
        .find_map(|(name, template)| name.eq_ignore_ascii_case(bang).then_some(*template))
}

fn resolve_bang_search(query: &str) -> Option<String> {
    let (bang, template) = query
        .split_whitespace()
        .find_map(|word| search_bang_template(word).map(|template| (word, template)))?;
    let mut terms = String::with_capacity(query.len());
    let mut removed_bang = false;
    for word in query.split_whitespace() {
        if !removed_bang && word.eq_ignore_ascii_case(bang) {
            removed_bang = true;
            continue;
        }
        if !terms.is_empty() {
            terms.push(' ');
        }
        terms.push_str(word);
    }
    if terms.is_empty() {
        return None;
    }
    Some(template.replace("%s", &encode_query(&terms)))
}

fn resolve_search(query: &str, search_template: &str) -> String {
    resolve_bang_search(query)
        .unwrap_or_else(|| search_template.replace("%s", &encode_query(query)))
}

pub fn resolve_address(input: &str, search_template: &str) -> String {
    let query = input.trim();
    if query.is_empty() {
        return String::new();
    }
    if starts_with_ascii_case_insensitive(query, "http://")
        || starts_with_ascii_case_insensitive(query, "https://")
        || starts_with_ascii_case_insensitive(query, "about:")
    {
        return query.to_owned();
    }
    if is_local_address(query) {
        return format!("http://{query}");
    }
    if query.chars().any(char::is_whitespace) || !query.contains('.') {
        return resolve_search(query, search_template);
    }
    format!("https://{query}")
}

fn is_local_address(query: &str) -> bool {
    let authority = query.split(['/', '?', '#']).next().unwrap_or(query);
    let host = if let Some(address) = authority.strip_prefix('[') {
        match address.find(']') {
            Some(end) => &address[..end],
            None => return false,
        }
    } else {
        authority.split(':').next().unwrap_or("")
    };
    host.eq_ignore_ascii_case("localhost")
        || host
            .parse::<std::net::IpAddr>()
            .is_ok_and(|address| match address {
                std::net::IpAddr::V4(address) => {
                    address.is_loopback() || address.is_private() || address.is_link_local()
                }
                std::net::IpAddr::V6(address) => {
                    let first = address.segments()[0];
                    address.is_loopback() || first & 0xfe00 == 0xfc00 || first & 0xffc0 == 0xfe80
                }
            })
}

pub(crate) fn starts_with_ascii_case_insensitive(value: &str, prefix: &str) -> bool {
    value
        .get(..prefix.len())
        .is_some_and(|start| start.eq_ignore_ascii_case(prefix))
}

fn encode_query(query: &str) -> String {
    let mut encoded = String::with_capacity(query.len());
    for byte in query.bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'*' => {
                encoded.push(byte as char)
            }
            b' ' => encoded.push('+'),
            _ => {
                const HEX: &[u8; 16] = b"0123456789ABCDEF";
                encoded.push('%');
                encoded.push(HEX[(byte >> 4) as usize] as char);
                encoded.push(HEX[(byte & 0x0F) as usize] as char);
            }
        }
    }
    encoded
}

#[cfg(test)]
mod tests {
    use super::{
        resolve_address, validate_link, BookmarkToggle, BrowserState, Entry, Preferences, Theme,
        DEFAULT_TEXT_SIZE, MAX_TEXT_SIZE, MIN_TEXT_SIZE,
    };

    const SEARCH: &str = "https://search.example/?q=%s";

    #[test]
    fn restores_at_least_one_tab_and_clamps_the_selection() {
        let empty = BrowserState::restore(vec![], 9, vec![], vec![], 0);
        assert_eq!(empty.tabs.len(), 1);
        let state = BrowserState::restore(
            vec!["https://one.test".into(), "https://two.test".into()],
            9,
            vec![],
            vec![],
            99,
        );
        assert_eq!(state.current().unwrap().url, "https://two.test");
        assert_eq!(state.search_engine, 3);
    }

    #[test]
    fn restore_deduplicates_history_preserving_newest_entry() {
        let state = BrowserState::restore(
            vec![],
            0,
            vec![],
            vec![
                Entry {
                    title: "Newest".into(),
                    url: "https://one.test".into(),
                },
                Entry {
                    title: "Second".into(),
                    url: "https://two.test".into(),
                },
                Entry {
                    title: "Older".into(),
                    url: "https://one.test/".into(),
                },
            ],
            0,
        );
        assert_eq!(state.history.len(), 2);
        assert_eq!(state.history[0].title, "Newest");
        assert_eq!(state.history[1].url, "https://two.test");
    }

    #[test]
    fn root_slash_variants_share_bookmark_and_history_identity() {
        let entry = Entry {
            title: "Old".into(),
            url: "https://one.test/".into(),
        };
        let mut state = BrowserState::restore(
            vec!["https://one.test".into()],
            0,
            vec![entry.clone()],
            vec![entry],
            0,
        );
        assert!(state.is_bookmarked("https://one.test"));

        let tab_id = state.active_id.clone();
        state.record_visit(&tab_id);
        assert_eq!(state.history.len(), 1);

        state.tabs[0].title = "Updated".into();
        assert!(state.update_saved_titles(&tab_id));
        assert_eq!(state.history[0].title, "Updated");
        assert_eq!(state.bookmarks[0].title, "Updated");
    }

    #[test]
    fn selecting_unknown_tab_does_not_change_current() {
        let mut state =
            BrowserState::restore(vec!["https://one.test".into()], 0, vec![], vec![], 0);
        let id = state.active_id.clone();
        assert!(!state.select_tab("missing"));
        assert_eq!(state.active_id, id);
    }

    #[test]
    fn closing_active_tab_selects_neighbor_and_never_leaves_zero_tabs() {
        let mut state =
            BrowserState::restore(vec!["one".into(), "two".into()], 0, vec![], vec![], 0);
        let active = state.active_id.clone();
        state.close_tab(&active);
        assert_eq!(state.tabs.len(), 1);
        assert_eq!(state.current().unwrap().url, "two");
        let last = state.active_id.clone();
        state.close_tab(&last);
        assert_eq!(state.tabs.len(), 1);
        assert_eq!(state.current().unwrap().url, "");
    }

    #[test]
    fn bookmarks_are_deduplicated_and_history_is_bounded() {
        let mut state =
            BrowserState::restore(vec!["https://site.test".into()], 0, vec![], vec![], 0);
        let tab = state.active_id.clone();
        state.tabs[0].title = "Site".into();
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Added);
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Removed);
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Added);
        for index in 0..102 {
            state.tabs[0].url = format!("https://{index}.test");
            state.record_visit(&tab);
        }
        assert_eq!(state.history.len(), 100);
        assert_eq!(state.history[0].url, "https://101.test");
        assert_eq!(
            state.bookmarks,
            vec![Entry {
                title: "Site".into(),
                url: "https://site.test".into()
            }]
        );
    }

    #[test]
    fn revisiting_a_history_entry_moves_it_to_the_front_without_duplicates() {
        let mut state =
            BrowserState::restore(vec!["https://first.test".into()], 0, vec![], vec![], 0);
        let tab_id = state.active_id.clone();
        state.record_visit(&tab_id);
        state.tabs[0].url = "https://second.test".into();
        state.record_visit(&tab_id);
        state.tabs[0].url = "https://first.test".into();
        state.record_visit(&tab_id);

        assert_eq!(state.history.len(), 2);
        assert_eq!(state.history[0].url, "https://first.test");
        assert_eq!(state.history[1].url, "https://second.test");
    }

    #[test]
    fn page_title_updates_existing_bookmark_and_history_entries() {
        let url = "https://site.test";
        let mut state = BrowserState::restore(vec![url.into()], 0, vec![], vec![], 0);
        let tab_id = state.active_id.clone();
        state.record_visit(&tab_id);
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Added);
        state.tabs[0].title = "Readable title".into();

        assert!(state.update_saved_titles(&tab_id));
        assert_eq!(state.history[0].title, "Readable title");
        assert_eq!(state.bookmarks[0].title, "Readable title");
        assert!(!state.update_saved_titles(&tab_id));
    }

    #[test]
    fn address_resolution_preserves_supported_schemes_and_encodes_search() {
        assert_eq!(
            resolve_address("  https://example.test/path ", SEARCH),
            "https://example.test/path"
        );
        assert_eq!(
            resolve_address("localhost:3000", SEARCH),
            "http://localhost:3000"
        );
        assert_eq!(
            resolve_address("10.0.2.2:8765", SEARCH),
            "http://10.0.2.2:8765"
        );
        assert_eq!(
            resolve_address("private & café", SEARCH),
            "https://search.example/?q=private+%26+caf%C3%A9"
        );
        assert_eq!(resolve_address("", SEARCH), "");
    }

    #[test]
    fn explicit_search_keeps_dotted_input_in_the_query() {
        let mut state = BrowserState::restore(vec![], 0, vec![], vec![], 0);
        assert_eq!(
            state.search("example.com"),
            Some("https://duckduckgo.com/?q=example.com".to_owned())
        );
        assert_eq!(
            state.current().unwrap().url,
            "https://duckduckgo.com/?q=example.com"
        );
        assert_eq!(state.search("   "), None);
    }

    #[test]
    fn local_bangs_route_searches_to_the_named_site() {
        assert_eq!(
            resolve_address("!W rust ownership", SEARCH),
            "https://en.wikipedia.org/w/index.php?search=rust+ownership"
        );
        assert_eq!(
            resolve_address("systems !gh browser", SEARCH),
            "https://github.com/search?q=systems+browser"
        );
        assert_eq!(
            resolve_address("!yt café & tea", SEARCH),
            "https://www.youtube.com/results?search_query=caf%C3%A9+%26+tea"
        );
        assert_eq!(
            resolve_address("!unknown phrase", SEARCH),
            "https://search.example/?q=%21unknown+phrase"
        );
        assert_eq!(
            resolve_address("!w", SEARCH),
            "https://search.example/?q=%21w"
        );

        let mut state = BrowserState::restore(vec![], 0, vec![], vec![], 0);
        assert_eq!(
            state.search("Rust !mdn ownership"),
            Some("https://developer.mozilla.org/en-US/search?q=Rust+ownership".to_owned())
        );
    }

    #[test]
    fn tab_groups_are_local_canonical_and_bounded() {
        let mut state = BrowserState::restore(
            vec!["https://one.test".into(), "https://two.test".into()],
            0,
            vec![],
            vec![],
            0,
        );
        let first = state.tabs[0].id.clone();
        let second = state.tabs[1].id.clone();

        assert!(state.set_tab_group(&first, Some("  Work  ")));
        assert_eq!(state.tabs[0].group_name.as_deref(), Some("Work"));
        assert!(state.set_tab_group(&second, Some("work")));
        assert_eq!(state.tabs[1].group_name.as_deref(), Some("Work"));
        assert!(!state.set_tab_group("missing", Some("Other")));
        assert!(!state.set_tab_group(&first, Some(" \n ")));
        assert!(state.set_tab_group(&first, None));
        assert_eq!(state.tabs[0].group_name, None);
        assert_eq!(state.tabs[1].group_name.as_deref(), Some("Work"));
        assert!(!state.set_tab_group(&second, Some("Work")));
        let long_name = "🧭".repeat(30);
        assert!(state.set_tab_group(&second, Some(&long_name)));
        assert_eq!(
            state.tabs[1].group_name.as_deref().unwrap().chars().count(),
            24
        );
    }

    #[test]
    fn toggle_bookmark_adds_and_removes_using_page_identity() {
        let mut state =
            BrowserState::restore(vec!["https://site.test".into()], 0, vec![], vec![], 0);
        state.tabs[0].title = "Site".into();
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Added);
        assert!(state.is_bookmarked("https://site.test/"));
        state.tabs[0].url = "https://site.test/".into();
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Removed);
        assert!(state.bookmarks.is_empty());

        state.tabs[0].url.clear();
        assert_eq!(state.toggle_bookmark(), BookmarkToggle::Unavailable);
    }

    #[test]
    fn desktop_mode_is_per_tab_and_new_tabs_use_the_default() {
        let mut state =
            BrowserState::restore(vec!["https://one.test".into()], 0, vec![], vec![], 0);
        assert!(state.set_desktop_mode(true));
        assert!(state.current().unwrap().desktop_mode);
        let first = state.active_id.clone();
        state.new_tab();
        assert!(!state.current().unwrap().desktop_mode);
        assert!(
            state
                .tabs
                .iter()
                .find(|tab| tab.id == first)
                .unwrap()
                .desktop_mode
        );
    }

    #[test]
    fn close_all_tabs_leaves_one_blank_default_tab() {
        let mut state = BrowserState::restore(
            vec!["https://one.test".into(), "https://two.test".into()],
            0,
            vec![],
            vec![],
            0,
        );
        state.tabs[0].error = "failed".into();
        state.tabs[0].rendered = true;
        state.tabs[0].desktop_mode = true;
        state.close_all_tabs();
        assert_eq!(state.tabs.len(), 1);
        let tab = state.current().unwrap();
        assert_eq!(tab.url, "");
        assert!(tab.error.is_empty());
        assert!(!tab.rendered);
        assert!(!tab.desktop_mode);
        assert!(!tab.loading);
        assert_eq!(tab.group_name, None);
    }

    #[test]
    fn navigation_and_home_clear_error_and_rendered_content() {
        let mut state =
            BrowserState::restore(vec!["https://one.test".into()], 0, vec![], vec![], 0);
        state.tabs[0].error = "failed".into();
        state.tabs[0].rendered = true;
        state.navigate("https://two.test");
        assert!(state.current().unwrap().error.is_empty());
        assert!(!state.current().unwrap().rendered);
        assert!(state.current().unwrap().loading);

        state.tabs[0].error = "failed again".into();
        state.tabs[0].rendered = true;
        state.go_home();
        assert!(state.current().unwrap().error.is_empty());
        assert!(!state.current().unwrap().rendered);
        assert!(!state.current().unwrap().loading);
    }

    #[test]
    fn preferences_clamp_text_and_validate_theme() {
        let mut preferences = Preferences::default();
        assert!(preferences.tracking_protection);
        assert!(!preferences.full_accessibility_tree);
        assert_eq!(preferences.text_size, DEFAULT_TEXT_SIZE);
        assert_eq!(preferences.theme, Theme::System);
        assert_eq!(preferences.set_text_size("0.1"), Some(MIN_TEXT_SIZE));
        assert_eq!(preferences.set_text_size("2"), Some(MAX_TEXT_SIZE));
        assert_eq!(preferences.set_text_size("1.2"), Some(1.2));
        assert_eq!(preferences.set_text_size("NaN"), None);
        assert_eq!(preferences.set_text_size("inf"), None);
        assert_eq!(preferences.text_size, 1.2);
        assert!(preferences.set_theme("dark"));
        assert_eq!(preferences.theme, Theme::Dark);
        assert!(!preferences.set_theme("sepia"));
        assert_eq!(preferences.theme, Theme::Dark);

        let restored = Preferences::restore(false, true, f32::NAN, "invalid");
        assert!(!restored.tracking_protection);
        assert!(restored.full_accessibility_tree);
        assert_eq!(restored.text_size, DEFAULT_TEXT_SIZE);
        assert_eq!(restored.theme, Theme::System);
    }

    #[test]
    fn open_link_reuses_blank_tab_or_creates_one_and_rejects_unsafe_urls() {
        let mut state = BrowserState::restore(vec![], 0, vec![], vec![], 0);
        let blank_id = state.active_id.clone();
        assert_eq!(
            state.open_link("  https://one.test/path  "),
            Some("https://one.test/path".into())
        );
        assert_eq!(state.active_id, blank_id);
        assert_eq!(state.tabs.len(), 1);

        assert_eq!(
            state.open_link("http://localhost:8080/two"),
            Some("http://localhost:8080/two".into())
        );
        assert_eq!(state.tabs.len(), 2);
        assert_ne!(state.active_id, blank_id);

        for invalid in [
            "",
            "   ",
            "javascript:alert(1)",
            "data:text/html,test",
            "file:///etc/passwd",
            "https://",
            "https://user:pass@one.test",
            "https://one.test:99999",
            "https://one.test\\@evil.test",
        ] {
            let before = state
                .tabs
                .iter()
                .map(|tab| tab.url.clone())
                .collect::<Vec<_>>();
            assert_eq!(state.open_link(invalid), None, "{invalid}");
            assert_eq!(
                state
                    .tabs
                    .iter()
                    .map(|tab| tab.url.clone())
                    .collect::<Vec<_>>(),
                before
            );
        }
        assert_eq!(
            validate_link("https://[::1]:8080/a"),
            Some("https://[::1]:8080/a".into())
        );
    }

    #[test]
    fn open_link_new_tab_always_creates_a_tab() {
        let mut state = BrowserState::restore(vec![], 0, vec![], vec![], 0);
        let blank_id = state.active_id.clone();
        assert_eq!(
            state.open_link_new_tab("https://one.test"),
            Some("https://one.test".into())
        );
        assert_eq!(state.tabs.len(), 2);
        assert_ne!(state.active_id, blank_id);
        assert_eq!(state.open_link_new_tab("javascript:alert(1)"), None);
        assert_eq!(state.tabs.len(), 2);
    }

    #[test]
    fn exact_removals_are_idempotent_and_clear_history_keeps_other_data() {
        let entry = Entry {
            title: "Site".into(),
            url: "https://site.test/".into(),
        };
        let mut state = BrowserState::restore(
            vec!["https://site.test".into()],
            0,
            vec![entry.clone()],
            vec![entry.clone()],
            0,
        );
        assert!(!state.remove_bookmark("https://site.test"));
        assert!(state.remove_bookmark("https://site.test/"));
        assert!(!state.remove_bookmark("https://site.test/"));
        assert!(!state.remove_history("https://site.test"));
        assert!(state.remove_history("https://site.test/"));
        assert!(!state.remove_history("https://site.test/"));

        state.history.push(Entry {
            title: "Other".into(),
            url: "https://other.test".into(),
        });
        state.clear_history();
        assert!(state.history.is_empty());
        assert_eq!(state.tabs.len(), 1);
    }
}
