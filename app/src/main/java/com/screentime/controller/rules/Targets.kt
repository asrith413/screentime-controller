package com.screentime.controller.rules

/*
 * What a limit can cover, written as text so today's use can be stored under it:
 * an app's package name, "web:" and a website, or "part:" and a section inside an app.
 */
private const val WEB = "web:"
private const val PART = "part:"

fun webTarget(host: String) = WEB + host
fun partTarget(part: Part) = PART + part.id

/** The website this target stands for, or null if it is something else. */
val String.site: String? get() = if (startsWith(WEB)) removePrefix(WEB) else null

/** The app section this target stands for, or null if it is something else. */
val String.part: Part? get() = if (startsWith(PART)) PARTS.firstOrNull { it.id == removePrefix(PART) } else null

val String.isApp: Boolean get() = !startsWith(WEB) && !startsWith(PART)

/** A service that people use both as an app and in a browser. */
class Web(val name: String, val hosts: List<String>, val apps: List<String>)

private fun web(name: String, hosts: String, vararg apps: String) = Web(name, hosts.split(" "), apps.toList())

val WEBS = listOf(
    web("Instagram", "instagram.com", "com.instagram.android", "com.instagram.lite"),
    web("YouTube", "youtube.com", "com.google.android.youtube"),
    web("Facebook", "facebook.com fb.com", "com.facebook.katana", "com.facebook.lite"),
    web("X", "x.com twitter.com", "com.twitter.android"),
    web("Reddit", "reddit.com", "com.reddit.frontpage"),
    web("TikTok", "tiktok.com", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
    web("Snapchat", "snapchat.com", "com.snapchat.android"),
    web("Threads", "threads.com threads.net", "com.instagram.barcelona"),
    web("Pinterest", "pinterest.com", "com.pinterest"),
    web("LinkedIn", "linkedin.com", "com.linkedin.android"),
    web("WhatsApp", "web.whatsapp.com", "com.whatsapp"),
    web("Telegram", "web.telegram.org", "org.telegram.messenger"),
    web("Discord", "discord.com", "com.discord"),
    web("Quora", "quora.com", "com.quora.android"),
    web("Tumblr", "tumblr.com", "com.tumblr"),
    web("9GAG", "9gag.com", "com.ninegag.android.app"),
    web("Netflix", "netflix.com", "com.netflix.mediaclient"),
    web("Prime Video", "primevideo.com", "com.amazon.avod.thirdpartyclient"),
    web("Hotstar", "hotstar.com", "in.startv.hotstar"),
    web("Twitch", "twitch.tv", "tv.twitch.android.app"),
    web("Spotify", "open.spotify.com", "com.spotify.music"),
    web(
        "Amazon", "amazon.com amazon.in amazon.co.uk amazon.de",
        "com.amazon.mShop.android.shopping", "in.amazon.mShop.android.shopping",
    ),
    web("Flipkart", "flipkart.com", "com.flipkart.android"),
    web("Myntra", "myntra.com", "com.myntra.android"),
)

/** Websites that offer the same thing as [apps], so an app's limit cannot be dodged in a browser. */
fun sitesOf(apps: Collection<String>): List<String> =
    WEBS.filter { web -> web.apps.any { it in apps } }.flatMap { it.hosts }

/**
 * A short-video section inside an app. [viewIds] are the names the app itself gives that screen, so an update
 * to the app can break them. [urls] are the same section in a browser.
 */
class Part(
    val id: String, val name: String, val appName: String, val apps: List<String>,
    val viewIds: List<String>, val urls: List<String>,
)

val PARTS = listOf(
    Part(
        "reels", "Reels", "Instagram", listOf("com.instagram.android"),
        listOf("clips_viewer_view_pager", "clips_viewer_view_pager2", "root_clips_layout"), listOf("instagram.com/reel"),
    ),
    Part(
        "shorts", "Shorts", "YouTube", listOf("com.google.android.youtube"),
        listOf("reel_player_page_container", "reel_recycler", "reel_watch_player", "shorts_player_view_container"),
        listOf("youtube.com/shorts"),
    ),
    // Facebook hides its names, so this one is recognised by its layout.
    Part("fbreels", "Facebook Reels", "Facebook", listOf("com.facebook.katana"), emptyList(), listOf("facebook.com/reel")),
    Part(
        "spotlight", "Spotlight", "Snapchat", listOf("com.snapchat.android"),
        listOf("spotlight_container"), listOf("snapchat.com/spotlight"),
    ),
)
