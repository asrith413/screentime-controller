# Screentime

<img src="app/src/main/res/drawable-nodpi/widget_preview.png" width="420" alt="Screentime's home screen widget: 2h 42m of screen time today, and the time left for three limits">

An Android app that helps you spend less time on your phone.

- **Daily limits for your apps** by time, by opens or both. When one runs out, the app is blocked until midnight.
- **A question before you open them:** how long do you need, and why?
- **More to limit:** groups of apps, websites, Reels and Shorts.
- **Help to stay on track:** a focus timer, sleep hours, graphs, streaks and a home screen widget.

Screentime has no internet access, so everything it records stays on your phone.

[Download the one-minute video](https://github.com/asrith413/screentime-controller/raw/refs/heads/main/Screentime-video.mp4) (13 MB) to see it in action.

## Install it

You need a phone with **Android 13 or newer**. There is no iPhone version.

1. Open this page in Chrome on your phone and tap **[Download Screentime 0.3](https://github.com/asrith413/screentime-controller/raw/refs/heads/main/Screentime-0.3.apk)** (3 MB). Chrome warns about app files in general, so if it says the file might be harmful, tap **Download anyway**.
2. Open the downloaded file. The first time, your phone stops you because the app isn't from the Play Store. Tap **Settings**, turn on **Allow from this source** and go back.
3. Tap **Install**. If Play Protect offers to scan the app, tap **Scan app**.
4. Open Screentime and set it up as described below.

The wording can differ a little from phone to phone. Only install Screentime from this page.

## Set it up

Screentime starts with a short list of settings. Tap **Open** next to each one:

1. **Accessibility:** under *Downloaded apps* (*Installed apps* on Samsung), tap Screentime and turn it on. This is how it sees which app is open, so it can ask first and block it.
2. **Usage access:** turn it on for Screentime, so it can read your screen time.
3. **Battery:** allow it, so your phone doesn't close Screentime in the background.
4. **Autostart:** only for Xiaomi, Redmi and POCO phones. Turn it on for Screentime, so limits keep working after a restart.
5. **Notification access:** optional. It lets the focus timer hold back notifications from the apps you limit.

Tap **Continue**. Then tap one of your top apps, or **+** to limit another app, a group, a website or short videos. Scroll to the limit you want and tap **Save limit**.

### Is Accessibility greyed out?

Android does this with apps from outside the Play Store. To allow it:

1. Try to turn it on once, and close the message that appears.
2. Go back to Screentime and tap **Open app info**.
3. Tap the menu at the top right, then **Allow restricted settings**, and confirm.
4. Go back to Accessibility and turn Screentime on.

## If your phone won't install it

### Samsung: Auto Blocker

Auto Blocker stops apps from outside the app stores. Go to **Settings > Security and privacy > Auto Blocker**, turn it off, install Screentime, then turn it back on.

### "App blocked to protect your device"

In some countries, including India, Play Protect can block an app that uses Accessibility when you install it from a browser, a chat or a file manager. Scam apps misuse that setting, so the rule catches harmless apps too. Installing from a computer usually works:

1. On the phone, open **Settings > About phone** and tap **Build number** seven times. On Xiaomi phones, tap the **OS version** or **MIUI version** instead.
2. Search the phone's settings for **USB debugging** and turn it on. On Xiaomi phones, also turn on **Install via USB**.
3. On the computer, download [Screentime](https://github.com/asrith413/screentime-controller/raw/refs/heads/main/Screentime-0.3.apk) and Google's [platform tools](https://developer.android.com/tools/releases/platform-tools). Unzip the tools and put the Screentime file in the same folder as `adb`.
4. Connect the phone with a USB cable and tap **Allow** when it asks about USB debugging.
5. Open a terminal in that folder and run one of these:
   - Windows: `.\adb install Screentime-0.3.apk`
   - Mac or Linux: `./adb install Screentime-0.3.apk`
6. Turn USB debugging off again.

## Update or remove it

- **Update:** install the newer version from this page over the old one. Your limits stay.
- **Remove:** uninstall it like any other app.

## Good to know

- Blocking Reels and Shorts depends on how those apps are built. After Instagram or YouTube updates, it can stop working until Screentime is updated too.
- Website limits work in browsers, but not on pages that open inside another app.
