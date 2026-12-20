use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_TRUE};
use jni::JNIEnv;
use std::collections::HashSet;
use std::fs;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{OnceLock, RwLock};

const MAX_CUSTOM_RULES: usize = 50_000;
const HOME_URL: &str = "https://lite.duckduckgo.com/lite/";

const DEFAULT_DOMAINS: &[&str] = &[
    // Redes publicitarias y subastas RTB
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "google-analytics.com",
    "googletagmanager.com",
    "googletagservices.com",
    "adservice.google.com",
    "2mdn.net",
    "amazon-adsystem.com",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "mgid.com",
    "adnxs.com",
    "rubiconproject.com",
    "pubmatic.com",
    "openx.net",
    "casalemedia.com",
    "advertising.com",
    "adsrvr.org",
    "adform.net",
    "media.net",
    "revcontent.com",
    "zedo.com",
    "bidswitch.net",
    "smartadserver.com",
    "teads.tv",
    "sharethrough.com",
    "spotxchange.com",
    "yieldmo.com",
    "indexww.com",
    "triplelift.com",
    "sovrn.com",
    "lijit.com",
    "kargo.com",
    "gumgum.com",
    "33across.com",
    "adroll.com",
    "1rx.io",
    "adsymptotic.com",
    "adcolony.com",
    "unityads.unity3d.com",
    "applovin.com",
    "chartboost.com",
    "vungle.com",
    "inmobi.com",
    "mopub.com",
    // Popunders, acortadores agresivos y redirects
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "exoclick.com",
    "juicyads.com",
    "trafficjunky.net",
    "adsterra.com",
    "highperformanceformat.com",
    "effectivegatecpm.com",
    "profitabledisplaynetwork.com",
    "hilltopads.net",
    "clickadu.com",
    "admaven.com",
    "monetag.com",
    "shorte.st",
    "adf.ly",
    "ouo.io",
    "cuty.io",
    // Rastreadores, analítica y píxeles
    "scorecardresearch.com",
    "quantserve.com",
    "moatads.com",
    "hotjar.com",
    "clarity.ms",
    "mouseflow.com",
    "fullstory.com",
    "api.segment.io",
    "mixpanel.com",
    "amplitude.com",
    "heapanalytics.com",
    "newrelic.com",
    "nr-data.net",
    "bugsnag.com",
    "appsflyer.com",
    "adjust.com",
    "kochava.com",
    "singular.net",
    "chartbeat.com",
    "parsely.com",
    "omtrdc.net",
    "demdex.net",
    "krxd.net",
    "bluekai.com",
    "exelator.com",
    "rlcdn.com",
    "tapad.com",
    "crwdcntrl.net",
    "mathtag.com",
    "turn.com",
    "agkn.com",
    "everesttech.net",
    "adobedtm.com",
    "onesignal.com",
    "pushengage.com",
    "statcounter.com",
    "histats.com",
    "liveinternet.ru",
    "mc.yandex.ru",
    "an.yandex.ru",
    "ads.tiktok.com",
    "analytics.tiktok.com",
    "ads-api.tiktok.com",
    "pixel.facebook.com",
    "an.facebook.com",
    "connect.facebook.net",
    "ads.twitter.com",
    "analytics.twitter.com",
    "static.ads-twitter.com",
    "bat.bing.com",
    "flurry.com",
    "crashlytics.com",
    "app-measurement.com",
    "imrworldwide.com",
    "comscore.com",
    "nielsen.com",
    "bkrtx.com",
    "addthis.com",
    "sharethis.com",
    // Mineros de criptomonedas
    "coinhive.com",
    "coin-hive.com",
    "cryptoloot.pro",
    "jsecoin.com",
    "minero.cc",
];
const AD_PATH_MARKERS: &[&str] = &[
    "/pagead/",
    "/adsbygoogle",
    "/gpt/pubads",
    "/adserver",
    "/adservice",
    "/adunit",
    "/ads.js",
    "/popunder",
    "/popads",
    "/pixel.gif",
    "/pixel.png",
    "/beacon?",
    "/prebid",
    "/analytics.js",
    "/gtag/js",
    "/fbevents.js",
    "/collect?",
    "/api/stats/ads",
    "/youtubei/v1/player/ad_break",
];

const TRACKING_PARAMS: &[&str] = &[
    "fbclid",
    "gclid",
    "dclid",
    "gbraid",
    "wbraid",
    "yclid",
    "msclkid",
    "mc_eid",
    "mc_cid",
    "igshid",
    "si",
    "ref_src",
    "ref_url",
    "spm",
    "_hsenc",
    "_hsmi",
    "mkt_tok",
    "vero_id",
    "oly_enc_id",
    "oly_anon_id",
];

// Script compacto que quita animaciones pesadas, banners flotantes y avisos de cookies.
const LITE_INJECT_JS: &str = r##"(function(){if(document.getElementById('__rtv_css'))return;var s=document.createElement('style');s.id='__rtv_css';s.textContent='*{animation:none!important;transition:none!important}';(document.head||document.documentElement).appendChild(s);})();"##;

struct AdBlockEngine {
    domains: HashSet<Box<str>>,
    custom_added: usize,
}
impl AdBlockEngine {
    fn with_defaults() -> Self {
        let mut domains = HashSet::with_capacity(DEFAULT_DOMAINS.len() + 64);
        for d in DEFAULT_DOMAINS {
            domains.insert((*d).into());
        }
        Self {
            domains,
            custom_added: 0,
        }
    }

    fn add_rules_text(&mut self, raw: &str) -> usize {
        let mut added = 0usize;
        for line in raw.lines() {
            if self.custom_added >= MAX_CUSTOM_RULES {
                break;
            }
            if let Some(domain) = parse_rule_line(line) {
                if self.domains.insert(domain.into_boxed_str()) {
                    self.custom_added += 1;
                    added += 1;
                }
            }
        }
        added
    }

    fn should_block(&self, url: &str, block_media: bool) -> i32 {
        let trimmed = url.trim();
        if starts_with_ignore_case(trimmed, "data:")
            || starts_with_ignore_case(trimmed, "about:")
            || starts_with_ignore_case(trimmed, "blob:")
            || starts_with_ignore_case(trimmed, "file:")
        {
            return 0;
        }

        let (host_raw, path_raw) = extract_host_and_path(trimmed);
        if host_raw.is_empty() {
            return 0;
        }

        let host = host_raw.to_ascii_lowercase();
        if host_matches(&host, &self.domains) {
            return 1;
        }

        let path_lc = path_raw.to_ascii_lowercase();
        for marker in AD_PATH_MARKERS {
            if path_lc.contains(marker) {
                return 1;
            }
        }

        if block_media {
            let path_only = match path_lc.split_once('?') {
                Some((p, _)) => p,
                None => path_lc.as_str(),
            };
            let path_clean = match path_only.split_once('#') {
                Some((p, _)) => p,
                None => path_only,
            };
            if path_clean.ends_with(".woff2")
                || path_clean.ends_with(".woff")
                || path_clean.ends_with(".ttf")
                || path_clean.ends_with(".otf")
                || path_clean.ends_with(".eot")
            {
                return 2;
            }
        }

        0
    }
}

static BLOCKED_COUNT: AtomicU64 = AtomicU64::new(0);
static ENGINE: OnceLock<RwLock<AdBlockEngine>> = OnceLock::new();

fn engine() -> &'static RwLock<AdBlockEngine> {
    ENGINE.get_or_init(|| RwLock::new(AdBlockEngine::with_defaults()))
}

fn starts_with_ignore_case(s: &str, prefix: &str) -> bool {
    match s.get(..prefix.len()) {
        Some(head) => head.eq_ignore_ascii_case(prefix),
        None => false,
    }
}

fn extract_host_and_path(url: &str) -> (&str, &str) {
    let rest = match url.split_once("://") {
        Some((_, after)) => after,
        None => url,
    };

    let split_idx = rest
        .find(|c| c == '/' || c == '?' || c == '#')
        .unwrap_or(rest.len());
    let authority = &rest[..split_idx];
    let path = &rest[split_idx..];

    let after_user = match authority.rfind('@') {
        Some(idx) => &authority[idx + 1..],
        None => authority,
    };

    let host = if after_user.starts_with('[') {
        match after_user.find(']') {
            Some(end) => &after_user[..=end],
            None => after_user,
        }
    } else {
        match after_user.split_once(':') {
            Some((h, _)) => h,
            None => after_user,
        }
    };

    (host, path)
}

fn host_matches(host: &str, domains: &HashSet<Box<str>>) -> bool {
    let mut cur = host;
    loop {
        if domains.contains(cur) {
            return true;
        }
        match cur.find('.') {
            Some(idx) => {
                let next = &cur[idx + 1..];
                if !next.contains('.') {
                    return false;
                }
                cur = next;
            }
            None => return false,
        }
    }
}

fn parse_rule_line(line: &str) -> Option<String> {
    let t = line.trim();
    if t.is_empty()
        || t.starts_with('#')
        || t.starts_with('!')
        || t.starts_with('[')
        || t.starts_with("@@")
        || t.starts_with('/')
        || t.starts_with('$')
    {
        return None;
    }

    let mut parts = t.split_whitespace();
    let first = parts.next()?;
    let candidate = if first == "0.0.0.0"
        || first == "127.0.0.1"
        || first == "::1"
        || first == "::"
    {
        parts.next()?
    } else {
        first
    };

    let mut d = candidate;
    if let Some(after) = d.strip_prefix("||") {
        d = after;
    }
    if let Some(after) = d.strip_prefix("*.") {
        d = after;
    }
    let cut = d
        .find(|c| c == '^' || c == '/' || c == '$' || c == '*' || c == ':')
        .unwrap_or(d.len());
    d = d[..cut].trim_matches('.');

    if d.len() < 4 || d.len() > 253 || !d.contains('.') || d.contains("..") {
        return None;
    }
    if d.starts_with('-') || d.ends_with('-') {
        return None;
    }
    if !d.bytes()
        .all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
    {
        return None;
    }

    Some(d.to_ascii_lowercase())
}

fn is_local_host(host: &str) -> bool {
    let h = host.to_ascii_lowercase();
    if h == "localhost" || h.starts_with("127.") || h.starts_with("192.168.") || h.starts_with("10.")
    {
        return true;
    }
    if let Some(rest) = h.strip_prefix("172.") {
        if let Some((second, _)) = rest.split_once('.') {
            if let Ok(n) = second.parse::<u8>() {
                if (16..=31).contains(&n) {
                    return true;
                }
            }
        }
    }
    false
}
fn is_likely_host_input(s: &str) -> bool {
    if s.chars().any(char::is_whitespace) {
        return false;
    }
    let (host, _) = extract_host_and_path(s);
    if host.eq_ignore_ascii_case("localhost") {
        return true;
    }
    if !host.contains('.') || host.starts_with('.') || host.ends_with('.') {
        return false;
    }
    host.bytes()
        .all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
}

fn url_encode_query(s: &str) -> String {
    let mut out = String::with_capacity(s.len() * 2);
    for &b in s.as_bytes() {
        if b.is_ascii_alphanumeric() || b == b'-' || b == b'_' || b == b'.' || b == b'~' {
            out.push(b as char);
        } else if b == b' ' {
            out.push('+');
        } else {
            out.push('%');
            let hi = b >> 4;
            let lo = b & 0x0f;
            out.push(char::from(if hi < 10 { b'0' + hi } else { b'A' + (hi - 10) }));
            out.push(char::from(if lo < 10 { b'0' + lo } else { b'A' + (lo - 10) }));
        }
    }
    out
}

fn strip_tracking_params(url: &str) -> String {
    let (no_frag, frag) = match url.split_once('#') {
        Some((a, b)) => (a, Some(b)),
        None => (url, None),
    };
    let (base, query) = match no_frag.split_once('?') {
        Some((b, q)) => (b, q),
        None => return url.to_string(),
    };

    let mut kept: Vec<&str> = Vec::new();
    let mut dropped_any = false;
    for pair in query.split('&') {
        if pair.is_empty() {
            continue;
        }
        let key = match pair.split_once('=') {
            Some((k, _)) => k,
            None => pair,
        };
        let key_lc = key.to_ascii_lowercase();
        let is_tracker = key_lc.starts_with("utm_")
            || TRACKING_PARAMS.iter().any(|p| *p == key_lc);
        if is_tracker {
            dropped_any = true;
        } else {
            kept.push(pair);
        }
    }

    if !dropped_any {
        return url.to_string();
    }

    let mut out = String::with_capacity(url.len());
    out.push_str(base);
    if !kept.is_empty() {
        out.push('?');
        out.push_str(&kept.join("&"));
    }
    if let Some(f) = frag {
        out.push('#');
        out.push_str(f);
    }
    out
}

fn sanitize_url_internal(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return HOME_URL.to_string();
    }
    if starts_with_ignore_case(trimmed, "about:blank") {
        return "about:blank".to_string();
    }
    if starts_with_ignore_case(trimmed, "http://") || starts_with_ignore_case(trimmed, "https://") {
        return strip_tracking_params(trimmed);
    }
    if starts_with_ignore_case(trimmed, "javascript:")
        || starts_with_ignore_case(trimmed, "data:")
        || starts_with_ignore_case(trimmed, "file:")
    {
        return HOME_URL.to_string();
    }
    if is_likely_host_input(trimmed) {
        let (host, _) = extract_host_and_path(trimmed);
        let scheme = if is_local_host(host) {
            "http://"
        } else {
            "https://"
        };
        let full = format!("{}{}", scheme, trimmed);
        return strip_tracking_params(&full);
    }
    format!(
        "https://lite.duckduckgo.com/lite/?q={}",
        url_encode_query(trimmed)
    )
}

fn read_meminfo_mb() -> (u64, u64) {
    let content = match fs::read_to_string("/proc/meminfo") {
        Ok(c) => c,
        Err(_) => return (0, 0),
    };
    let mut total_kb = 0u64;
    let mut avail_kb = 0u64;
    let mut free_kb = 0u64;
    let mut buffers_kb = 0u64;
    let mut cached_kb = 0u64;

    for line in content.lines() {
        let mut parts = line.split_whitespace();
        let key = match parts.next() {
            Some(k) => k,
            None => continue,
        };
        let val = match parts.next().and_then(|v| v.parse::<u64>().ok()) {
            Some(v) => v,
            None => continue,
        };
        match key {
            "MemTotal:" => total_kb = val,
            "MemAvailable:" => avail_kb = val,
            "MemFree:" => free_kb = val,
            "Buffers:" => buffers_kb = val,
            "Cached:" => cached_kb = val,
            _ => {}
        }
    }

    if avail_kb == 0 {
        avail_kb = free_kb + buffers_kb + cached_kb;
    }
    (avail_kb / 1024, total_kb / 1024)
}

fn jstr_to_string(env: &mut JNIEnv, s: &JString) -> String {
    if s.is_null() {
        return String::new();
    }
    match env.get_string(s) {
        Ok(js) => js.into(),
        Err(_) => String::new(),
    }
}

fn string_to_jstr(env: &JNIEnv, s: &str) -> jstring {
    match env.new_string(s) {
        Ok(js) => js.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_initEngine<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) {
    let _ = engine();
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_shouldBlockRequest<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    url: JString<'local>,
    _page_host: JString<'local>,
    block_media: jboolean,
) -> jint {
    let url_str = jstr_to_string(&mut env, &url);
    if url_str.is_empty() {
        return 0;
    }
    let result = match engine().read() {
        Ok(guard) => guard.should_block(&url_str, block_media == JNI_TRUE),
        Err(_) => 0,
    };
    if result > 0 {
        BLOCKED_COUNT.fetch_add(1, Ordering::Relaxed);
    }
    result
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_sanitizeUrl<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    raw_input: JString<'local>,
) -> jstring {
    let raw = jstr_to_string(&mut env, &raw_input);
    let clean = sanitize_url_internal(&raw);
    string_to_jstr(&env, &clean)
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_extractHost<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    url: JString<'local>,
) -> jstring {
    let url_str = jstr_to_string(&mut env, &url);
    let (host, _) = extract_host_and_path(&url_str);
    string_to_jstr(&env, &host.to_ascii_lowercase())
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_addCustomRules<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    raw_rules: JString<'local>,
) -> jint {
    let rules = jstr_to_string(&mut env, &raw_rules);
    if rules.is_empty() {
        return 0;
    }
    match engine().write() {
        Ok(mut guard) => guard.add_rules_text(&rules) as jint,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_getBlockedCount<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jlong {
    BLOCKED_COUNT.load(Ordering::Relaxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_getRuleCount<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jint {
    match engine().read() {
        Ok(guard) => guard.domains.len() as jint,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_getMemoryLevel<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jint {
    let (avail_mb, total_mb) = read_meminfo_mb();
    if total_mb == 0 {
        return 0;
    }
    if avail_mb < 110 {
        2
    } else if avail_mb < 180 {
        1
    } else {
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_getMemoryStats<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let (avail_mb, total_mb) = read_meminfo_mb();
    let blocked = BLOCKED_COUNT.load(Ordering::Relaxed);
    let txt = if total_mb > 0 {
        format!("{}MB libre   {} bloq", avail_mb, blocked)
    } else {
        format!("Rust OK   {} bloq", blocked)
    };
    string_to_jstr(&env, &txt)
}

#[no_mangle]
pub extern "system" fn Java_com_rusttv_browser_RustCore_getLiteScript<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    string_to_jstr(&env, LITE_INJECT_JS)
}

