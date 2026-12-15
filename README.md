# Focus Gate

An Android app that closes **Instagram, X and YouTube** once your total screen time for the day passes a limit (3 hours by default).
WhatsApp, the home screen and Focus Gate itself don't count, and WhatsApp is never blocked. The block lifts at midnight.

- Opening a blocked app after the limit sends you to the home screen and shows a "closed for today" page. It has no unblock button.
- instagram.com, x.com and youtube.com are closed too, in Chrome, Brave, Edge, Firefox and Samsung Internet.
- Lowering the limit applies immediately. Raising it only applies the next day.
- Optional uninstall protection (device admin).
- Everything stays on the phone. The app has no internet permission.

## Install
1. Download `FocusGate-apk` from the latest **Build APK** run under the GitHub Actions tab, and unzip it to get `app-debug.apk`.
2. Copy it to your phone and open it. Allow "Install unknown apps" for your file manager when asked.
3. Open Focus Gate and complete the 4 setup steps:
   - **Usage access**: Focus Gate → Allow.
   - **Accessibility**: Focus Gate blocker → On. On Android 13 and later, if it says *Restricted setting*, go to Settings → Apps → Focus Gate → ⋮ → **Allow restricted settings**, then try again.
   - **Uninstall protection** (recommended).
   - **Battery**: set to *Unrestricted* so the phone doesn't stop the blocker.

## How it works
- `Gate.kt`: adds up today's foreground time from Android's `UsageStatsManager` and stores the limit.
- `BlockerService.kt`: an accessibility service that notices when a blocked app or website comes to the front.
- `BlockActivity.kt`: the "closed for today" screen.
- `MainActivity.kt`: today's usage, setup checklist, limit and top apps.

To block other apps, edit `Config.BLOCKED_APPS` in `Gate.kt`.
