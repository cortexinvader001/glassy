# Glass Launcher

A minimalist, iPhone‑inspired **glass home launcher** for Android 12+. Frosted translucent surfaces over your own wallpaper, a gesture‑driven arc dock, a smooth app drawer and a built‑in AI assistant.

<p align="center">
  <img src="docs/screenshots/overview.png" alt="Glass Launcher: arc dock, AI assistant and settings" width="100%">
</p>

<p align="center"><sub>Left: arc dock fanned out · Middle: swipe‑down AI assistant · Right: settings sheet</sub></p>

## Features

- **Glass UI** – frosted panels that blur your actual wallpaper, soft spring animations, nothing boxed in.
- **Home screen** – small clock and date in miniature small‑caps type, plain‑text system stats (battery, temperature, RAM, storage, CPU, network, uptime).
- **Arc dock** – five icons in a floating glass dock; long‑press, slide along the arc and release to launch. Pin as many apps as you like.
- **App drawer** – swipe up. Recent Apps, A–Z scroller, bubble‑style scrolling, glass icon tiles, adjustable columns and sizes.
- **Music pill** – artwork, title, artist, progress and controls for whatever is playing (uses Android media sessions; appears only while music plays).
- **AI assistant** – swipe down, the keyboard opens. Ask questions or give commands: alarms, timers, reminders, open apps or settings pages, change the dock. Changes ask for confirmation first.
- **Theming** – choose the colour of the home text; resize the drawer.

## Install

1. Download `GlassLauncher.apk` from the latest [Release](../../releases/latest).
2. Allow "install unknown apps" for your browser or file manager and install it.
3. Press Home and pick **Glass Launcher** as the default.

**Auto‑updates:** add this repository's URL to [Obtainium](https://github.com/ImranR98/Obtainium) and it will offer each new release.

Requires **Android 12 or newer**.

## First‑run setup

| What | Why |
|---|---|
| **Notification access** – tap the "tap to enable music controls" pill | Lets the music pill see what is playing. On sideloaded installs you may first need **App info ⋮ → Allow restricted settings**. |
| **Photos/media permission** (asked once) | Lets glass surfaces blur your wallpaper. If declined, or with a live wallpaper, they fall back to a translucent tint. |
| **Notifications** (asked when you set your first reminder) | Reminders arrive as notifications. |

## Gestures

| Gesture | Action |
|---|---|
| Swipe up | App drawer (follows your finger, springs open/closed) |
| Swipe down | AI assistant bar with keyboard |
| Tap a dock icon | Launch |
| Long‑press dock → slide → release | Arc dock; release on an app to launch, elsewhere to cancel |
| Long‑press empty home | Settings |
| Long‑press a drawer icon | Add/remove from dock · App info · Uninstall |
| Drawer gear (top right) | Settings |

## AI assistant

Open **Settings → assistant**:

- Paste one or more API keys. Requests rotate across enabled keys and fail over if a key is rate‑limited (429), rejected (401/403) or the server errors. Keys are stored encrypted with the Android Keystore.
- Default endpoint `https://apihub.agnes-ai.com/v1` (OpenAI‑compatible `/chat/completions`), default model `agnes-1.5-flash` (alternative `agnes-2.0-flash`). Both can be edited.
- Opening apps or settings pages runs immediately. Alarms, timers, reminders, dock changes and launcher settings show a **Confirm** card first.
- Android doesn't let apps flip Wi‑Fi/Bluetooth/mobile data; the assistant opens the right settings page instead.

## Appearance

**Settings → appearance:** home text colour (presets or any `#RRGGBB`), drawer columns (3–6), icon size, label size, and an optional glass tile behind drawer icons.

## Tech

Kotlin · Jetpack Compose · MVVM · Room (dock arrangement) · DataStore (preferences) · PackageManager · MediaSessionManager / MediaController · OpenAI‑compatible chat API.

```
app/src/main/java/com/glass/launcher/
├─ data/        repositories, Room, DataStore, Keystore‑backed API key store
├─ assistant/   AI client with key routing, reply parser, view model
└─ ui/          glass primitives, dock + arc, drawer, assistant panel, settings
```

## Build from source

**Android Studio:** open the folder, let Gradle sync (JDK 17), then *Build → Build APK(s)*.

**GitHub Actions:** every push builds a signed release APK and publishes it as a Release (`v1.0.<build number>`, file `GlassLauncher.apk`). Add the repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, and `KEY_PASSWORD` under *Settings → Secrets and variables → Actions*. `KEY_ALIAS` is optional; the workflow uses the configured alias when present and otherwise detects the alias in the keystore. The version code is the build number, so updates always install over older versions.

## Notes

- The CPU line shows system load only where Android allows; otherwise it is labelled `cpu·app` (this launcher's own usage).
- Alarms and timers go through your Clock app; some Clock apps still show their own screen.
