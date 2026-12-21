//! Bloqueo de anuncios/trackers: listas embebidas, decisión por URL.

const BLOCKED_DOMAINS: &[&str] = &[
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagmanager.com",
    "google-analytics.com",
    "analytics.google.com",
    "adservice.google.com",
    "pagead2.googlesyndication.com",
    "tpc.googlesyndication.com",
    "securepubads.g.doubleclick.net",
    "ads.yahoo.com",
    "advertising.yahoo.com",
    "ads.twitter.com",
    "analytics.twitter.com",
    "ads.facebook.com",
    "connect.facebook.net",
    "graph.facebook.com",
    "pixel.facebook.com",
    "ads.linkedin.com",
    "snap.licdn.com",
    "ads.tiktok.com",
    "analytics.tiktok.com",
    "business-api.tiktok.com",
    "ads.pinterest.com",
    "ct.pinterest.com",
    "ads.reddit.com",
    "events.reddit.com",
    "amazon-adsystem.com",
    "aax.amazon-adsystem.com",
    "c.amazon-adsystem.com",
    "adnxs.com",
    "ib.adnxs.com",
    "secure.adnxs.com",
    "rubiconproject.com",
    "ads.rubiconproject.com",
    "pubmatic.com",
    "ads.pubmatic.com",
    "openx.net",
    "ads.openx.net",
    "casalemedia.com",
    "ads.casalemedia.com",
    "criteo.com",
    "static.criteo.net",
    "bidswitch.net",
    "ads.bidswitch.net",
    "smartadserver.com",
    "ads.smartadserver.com",
    "teads.tv",
    "ads.teads.tv",
    "outbrain.com",
    "widgets.outbrain.com",
    "taboola.com",
    "cdn.taboola.com",
    "mgid.com",
    "ads.mgid.com",
    "adcolony.com",
    "ads.adcolony.com",
    "applovin.com",
    "ads.applovin.com",
    "unityads.unity3d.com",
    "ads.unityads.unity3d.com",
    "vungle.com",
    "ads.vungle.com",
    "chartboost.com",
    "ads.chartboost.com",
    "inmobi.com",
    "ads.inmobi.com",
    "mopub.com",
    "ads.mopub.com",
    "smaato.com",
    "ads.smaato.com",
    "tapjoy.com",
    "ads.tapjoy.com",
    "ironrc.com",
    "ads.ironsrc.com",
    "hotjar.com",
    "static.hotjar.com",
    "mixpanel.com",
    "api.mixpanel.com",
    "segment.io",
    "api.segment.io",
    "amplitude.com",
    "api.amplitude.com",
    "fullstory.com",
    "edge.fullstory.com",
    "clarity.ms",
    "www.clarity.ms",
    "quantserve.com",
    "pixel.quantserve.com",
    "scorecardresearch.com",
    "sb.scorecardresearch.com",
    "chartbeat.com",
    "static.chartbeat.com",
    "parsely.com",
    "cdn.parsely.com",
    "newrelic.com",
    "js-agent.newrelic.com",
    "sentry.io",
    "browser.sentry-cdn.com",
    "bugsnag.com",
    "d2wy8f7a9ursnm.cloudfront.net",
    "onesignal.com",
    "cdn.onesignal.com",
    "pushwoosh.com",
    "api.pushwoosh.com",
    "braze.com",
    "sdk.iad-01.braze.com",
    "appboy.com",
    "iterable.com",
    "api.iterable.com",
    "adjust.com",
    "app.adjust.com",
    "appsflyer.com",
    "t.appsflyer.com",
    "branch.io",
    "api2.branch.io",
    "kochava.com",
    "control.kochava.com",
    "singular.net",
    "sdk-api-v1.singular.net",
    "yandex.ru",
    "mc.yandex.ru",
    "metrika.yandex.ru",
    "baidu.com",
    "hm.baidu.com",
    "cnzz.com",
    "s11.cnzz.com",
    "umeng.com",
    "msg.umeng.com",
    "growingio.com",
    "api.growingio.com",
    "sensorsdata.cn",
    "track.sensorsdata.cn",
    "adroll.com",
    "d.adroll.com",
    "quantcast.com",
    "pixel.quantcast.com",
    "lotame.com",
    "ads.lotame.com",
    "bluekai.com",
    "tags.bluekai.com",
    "demdex.net",
    "dpm.demdex.net",
    "everesttech.net",
    "pixel.everesttech.net",
    "turn.com",
    "ads.turn.com",
    "mathtag.com",
    "pixel.mathtag.com",
    "krxd.net",
    "cdn.krxd.net",
    "exelator.com",
    "loadm.exelator.com",
    "adform.net",
    "track.adform.net",
    "flashtalking.com",
    "cdn.flashtalking.com",
    "sizmek.com",
    "bs.serving-sys.com",
    "serving-sys.com",
    "moatads.com",
    "z.moatads.com",
    "doubleverify.com",
    "cdn.doubleverify.com",
    "integralads.com",
    "pixel.integralads.com",
    "adsafeprotected.com",
    "static.adsafeprotected.com",
    "conatix.com",
    "cdn.conatix.com",
    "revcontent.com",
    "trends.revcontent.com",
    "contentad.net",
    "api.contentad.net",
    "zergnet.com",
    "www.zergnet.com",
    "popads.net",
    "c1.popads.net",
    "popcash.net",
    "cdn.popcash.net",
    "propellerads.com",
    "ads.propellerads.com",
    "exoclick.com",
    "ads.exoclick.com",
    "trafficjunky.com",
    "ads.trafficjunky.com",
    "juicyads.com",
    "ads.juicyads.com",
    "hilltopads.com",
    "ads.hilltopads.com",
    "adsterra.com",
    "ads.adsterra.com",
    "monetag.com",
    "ads.monetag.com",
    "richads.com",
    "ads.richads.com",
    "clickadu.com",
    "ads.clickadu.com",
    "evadav.com",
    "ads.evadav.com",
    "pushground.com",
    "ads.pushground.com",
    "datspush.com",
    "ads.datspush.com",
    "rollerads.com",
    "ads.rollerads.com",
    "galaksion.com",
    "ads.galaksion.com",
];

const BLOCKED_PATHS: &[&str] = &[
    "/ads/",
    "/ad/",
    "/advert",
    "/banner",
    "/popunder",
    "/popup",
    "pagead",
    "adsense",
    "adserver",
    "adservice",
    "/track",
    "tracking",
    "analytics",
    "pixel.gif",
    "beacon",
    "/collect?",
    "gtag/js",
];

pub fn host_of(url: &str) -> Option<String> {
    let rest = url.split("://").nth(1)?;
    let authority = rest.split(['/', '?', '#']).next()?;
    let hostport = authority.rsplit('@').next()?;
    let host = hostport.split(':').next()?.trim().to_ascii_lowercase();
    if host.is_empty() {
        None
    } else {
        Some(host)
    }
}

fn domain_matches(host: &str, domain: &str) -> bool {
    host == domain || host.ends_with(&format!(".{domain}"))
}

/// true = bloquear la petición. `page_url` permite no romper recursos del
/// mismo sitio salvo dominios publicitarios conocidos.
pub fn should_block(url: &str, page_url: &str) -> bool {
    let Some(host) = host_of(url) else {
        return false;
    };
    if BLOCKED_DOMAINS.iter().any(|d| domain_matches(&host, d)) {
        return true;
    }
    let same_site = host_of(page_url).is_some_and(|p| p == host);
    if same_site {
        return false;
    }
    let lower = url.to_ascii_lowercase();
    BLOCKED_PATHS.iter().any(|p| lower.contains(p))
}

pub fn blocked_domain_count() -> usize {
    BLOCKED_DOMAINS.len()
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn blocks_known_ad_domains_and_subdomains() {
        assert!(should_block(
            "https://pagead2.googlesyndication.com/x",
            "https://example.com/"
        ));
        assert!(should_block(
            "https://sub.doubleclick.net/x",
            "https://example.com/"
        ));
        assert!(should_block(
            "https://www.google-analytics.com/collect",
            "https://example.com/"
        ));
    }
    #[test]
    fn allows_first_party_and_normal_resources() {
        assert!(!should_block(
            "https://example.com/ads/banner.png",
            "https://example.com/"
        ));
        assert!(!should_block(
            "https://cdn.example.com/video.mp4",
            "https://example.com/"
        ));
        assert!(!should_block(
            "https://example.com/style.css",
            "https://example.com/"
        ));
    }
    #[test]
    fn blocks_third_party_ad_paths() {
        assert!(should_block(
            "https://cdn.other.net/ads/banner.js",
            "https://example.com/"
        ));
        assert!(should_block(
            "https://tracker.other.net/pixel.gif",
            "https://example.com/"
        ));
    }
}
