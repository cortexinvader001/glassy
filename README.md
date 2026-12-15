# Glass Launcher (MVP)

Minimalist iPhone‑inspired glass home launcher. Kotlin · Jetpack Compose · MVVM · Room · DataStore · min SDK 31 (Android 12+).

## Build & run
1. Open this folder in **Android Studio (Koala / 2024.1+ or newer)**; let Gradle sync (JDK 17).
2. Run on a device/emulator with Android 12+.
3. Press **Home** → choose **Glass Launcher** → *Always*.

## First‑run setup
* **Notification access** (for music): tap the "tap to enable music controls" pill → enable Glass Launcher. Android requires this to read active media sessions.
* **Wallpaper access**: a one‑time photos/media prompt lets glass surfaces show a blurred copy of your wallpaper. If you decline (or use a live wallpaper) the glass falls back to a translucent tint.

## Gestures
| Gesture | Action |
|---|---|
| Swipe up | App drawer (follows finger, springs open/closed) |
| Swipe down | AI assistant bar — keyboard opens; ask questions or give commands (alarm, timer, reminder, open app, settings, dock) |
| Tap dock icon | Launch |
| Long‑press dock, slide along arc, release | Fan‑out arc; release on an app to launch, elsewhere to cancel |
| Long‑press empty home | Dock editor (add / remove / reorder, 24h clock, stats toggle) |
| Long‑press drawer icon | Add/remove from dock, App info, Uninstall |

## Notes
* CPU: Android 8+ blocks `/proc/stat` for apps. When blocked, the stat line is labelled `cpu·app` and shows this launcher's own usage.
* Dock arrangement is stored in Room (`pinned_apps`); preferences in DataStore.
* Structure: `data/` (repositories, Room), `LauncherViewModel`, `ui/` (Glass primitives, Dock + arc, Drawer, Overlays, LauncherScreen).

## Assistant setup (Agnes AI)
Open **Settings** (gear in the drawer, or long-press empty home) → **assistant**:
* Paste one or more API keys. Requests rotate round‑robin across enabled keys and fail over if a key is rate‑limited (429), rejected (401/403) or the server errors. Keys are stored encrypted with the Android Keystore.
* Default endpoint `https://apihub.agnes-ai.com/v1` (OpenAI‑compatible `/chat/completions`), default model `agnes-1.5-flash` (alternative: `agnes-2.0-flash`). Both are editable.
* Navigation actions (open app / settings page) run immediately; alarms, timers, reminders, dock and launcher-setting changes ask for **Confirm** first.
* Reminders are scheduled by the launcher itself and fire as notifications (a notification permission prompt appears the first time).
