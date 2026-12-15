<p align="center">
  <img src="app/src/main/res/drawable-nodpi/seeker_advisor_official_logo.webp" width="320" alt="Seeker Advisor — Monitor. Analyze. Protect." />
</p>

# Seeker Advisor

Monitor. Analyze. Protect.

Developed by Deceneus

**CoinGecko × Superteam · Long Tail Seeker Mobile Apps · Android 1.8 (12)**

Two tokens can share a ticker. Seeker Advisor follows the Solana mint from a price chart to a risk check and a break-even calculation. You can try the entire flow without connecting a wallet.

[Watch the 2:55 demo on YouTube](https://youtu.be/1OXRVDxJIbI) · [Download the HD video](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/Seeker-Advisor-HD.mp4) · [Install the APK](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk) · [Release files](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.8-rc12)

[Public repository](https://github.com/DoruNick/seeker-advisor) · [Build 12 source](https://github.com/DoruNick/seeker-advisor/tree/v1.8-rc12) · [Project description](SUBMISSION.md)

## On Solana Seeker

| Home | Crypto Radar | Token Guard |
| :---: | :---: | :---: |
| ![Home showing active tester access and a disconnected wallet](media/home.png) | ![SKR seven-day chart with a selected quote](media/radar.png) | ![Holder distribution and an unknown honeypot result](media/guard.png) |

| Recovery | Market Pulse | Check-in Demo |
| :---: | :---: | :---: |
| ![Target price slider and simulated return](media/recovery.png) | ![Global volume and market dominance](media/pulse.png) | ![Simulation confirmation without a transfer](media/demo.png) |

Frames from the owner's Seeker recordings. Recovery is cropped to the simulator. Quotes are snapshots from the recording date.

## Submission Tester Access

1. On Seeker, enable automatic date and time and connect to the internet. Download the [signed test APK](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk) and compare its [SHA-256](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk.sha256). The package is `com.seeker_advisor`, version 1.8, build 12.
2. Open the APK from Downloads. If Android asks, allow installation from that source only for this install, then turn the permission off. Choose **Update** over signed build 11 to keep local data. Do not uninstall or clear storage.
3. Open **Submission Tester Access** on the Daily Check-in screen and enter the private invitation supplied separately. If **Access Active** already appears, continue to Home. Testers get all four modules and the demo for free. No wallet, signature, SKR or SOL is required for this path.
4. Check **Market access** on Home. If data is unavailable, check the network and device time, then retry after any displayed cooldown. An expired invitation or a full device allocation requires organizer assistance. Never post an invitation, wallet details or private screenshots in an issue.

### Follow SKR through the four modules

Use the public Seeker mint `SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`.

1. **Crypto Radar** — paste the mint or scan its QR code. Check price, 24-hour volume and reserves. Change chart periods, drag the cursor and save SKR as a favorite. For an optional alert test, allow notifications, save a threshold and select **Check Alerts Now**.
2. **Token Guard** — choose **Open in Guard**. Compare the GeckoTerminal score with mint and freeze authorities, holder concentration and pool liquidity. Unknown means the signal is unavailable. Even a high score cannot guarantee safety.
3. **Recovery** — open the same token, enter a hypothetical quantity and cost manually, then move the target price slider. Compare future value with break-even. A missing quote leaves the total partial. Unknown acquisition costs cannot produce a reliable return.
4. **Market Pulse** — compare dominance, movers and trending searches. Select SKR in **Watchlist** to reopen its mint in Radar. Search popularity and price performance measure different things.

See the [tester guide](REVIEW.md) for additional checks.

## Daily Check-in

**Check in whenever you need it.** A real check-in would voluntarily transfer 6 SKR to deceneus.skr for 24 hours of access from confirmation. Network fees may apply and transfers are irreversible. No subscription. No automatic renewal.

**Mainnet check-ins are disabled in this build.** With tester access active, open **Wallet & Settings → Daily Check-in → Check-in Demo**. Choose **Simulate check-in** or **Decline**. Neither action signs a transaction, moves funds, adds a history entry or changes real access.

[Daily Check-in architecture and security](DAILY-CHECK-IN.md) · [Backup release 1.7](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.7)

## Validation and limitations

- **Physical Solana Seeker, build 11** — the owner confirmed upgrade and data retention, wallet-free tester access to live data in all four modules, wallet signing and sync, SPL and manual position valuation, editing and deleting local positions, Watchlist navigation, Check-in Demo and immediate alerts for a satisfied condition.
- **Physical Solana Seeker, build 12** — the recordings show tester access, charts, token analysis, Recovery, market data and the simulation. They do not establish locked-screen delivery times. Repeat the upgrade and fresh enrollment tests, Recovery auto-scroll and the first Fast Mode interval on the target device.
- **Build 12 automation** — 49 Android unit tests and 32 backend tests passed. [Android and offline emulator checks](https://github.com/DoruNick/seeker-advisor/actions/runs/49538038062) and [signed Preview HTTPS checks](https://github.com/DoruNick/seeker-advisor/actions/runs/49538038074) ran separately. No real SKR transfer was tested.

## Build and test

Use JDK 21, Android command-line tools, Android SDK 37.0 and an Android 8+ device. Set ANDROID_HOME and add platform-tools and cmdline-tools/latest/bin to PATH.

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "build-tools;37.0.0" platform-tools
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
```

The [Android workflow](https://github.com/DoruNick/seeker-advisor/actions/workflows/android.yml) builds and tests the project. Use the original signing certificate for upgrades. Verify the SHA-256 before installation.

Open each module and use Back to return home. The UI test covers these routes. For manual wallet testing, use a test account and [Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) on an isolated Android device or emulator. Never import a real seed. Connect, compare the account, select Sign message and check the exact text “Seeker Advisor Devnet wallet test” before approving. Check the signature response, repeat with rejection, disconnect and relaunch to verify the account is cleared. No transfer or transaction signing is requested.

## How Solana Mobile is used

Generated with `npx solana-mobile@latest create seeker-advisor -t kotlin-compose-minimal --skip-git` (CLI 0.7.0). Seeker Connect routes authorization and message signing through Mobile Wallet Adapter on solana:devnet. The owner confirmed the original connect, sign and disconnect flow on a physical Seeker. Retest verification after updating the app. The repository URL identifies this development build. It does not establish verified domain ownership. Configure Digital Asset Links on a controlled domain before distribution.

## How CoinGecko API is used

[Powered by CoinGecko API](https://www.coingecko.com/en/api) is delivered through the [Cloudflare Worker](backend/README.md). Only the backend process may receive COINGECKO_API_KEY. Keep it out of Android, Gradle, CI and logs. Keep overages disabled.

### Test over HTTPS

The app uses the fixed HTTPS host `commercial-v1-8-seeker-advisor.potoroacadorunicolae.workers.dev`. Rotate exposed invitation codes in Workers Secrets before distribution. Never include invitations in builds.

Use **Submission Tester Access** from Daily Check-in for the private invitation. Keep automatic date and time enabled. Developer access requires verification of wallet ownership. The updated Worker must serve /v2 routes before testing.

Select **Refresh market data** in each module. For a public wrapped SOL mint use `So11111111111111111111111111111111111111112`. Never enter private keys or seed phrases.

- Crypto Radar supports six price, volume and reserve conditions. Settings controls Android notifications and optional background monitoring.
- Token Guard scans plain Solana mint QR codes. Verify the mint and network. Holder addresses may include pools and protocols. A GeckoTerminal score cannot guarantee safety.
- Recovery saves investments locally. The read-only Mainnet import sends the public wallet address and transaction identifiers to Solana RPC. Native SOL uses the CoinGecko ID `solana`. Estimated and unknown costs require review. Simulations do not submit trades.
- Market Pulse shows market data, movers, trends and favorites. A category or symbol alone cannot establish a Solana mint. Expand a market entry and check its platform mapping before opening a module.

## Radar monitoring on Android

Enable notifications and **Background monitoring** in Settings. Allow notifications on the lock screen in Android if desired. Private notification content follows the device's privacy settings. The Android scheduler requires a network connection and requests a persisted check every 15 minutes. It can run after normal task dismissal and reboot. Doze, connectivity and battery restrictions can defer it.

**Start fast mode** while the app is visible to run a data-sync foreground service with an ongoing notification. It targets 60, 120 or 300 seconds between checks. Processing takes extra time. Android can suspend the CPU or network with the screen off. Android 15 and later generally limit background data-sync services to six hours per 24 hours for this target SDK. After timeout, process termination or reboot, the periodic job remains scheduled and fast mode needs manual restart. Stopping fast mode leaves periodic monitoring enabled. Disable background monitoring to stop both. After Force Stop, reopen the app to restore scheduling. Neither mode works with the device off.

Checks share cached quotes with Radar, rotate through up to four enabled mints per cycle and pause on quota errors. SPL alerts share one grouped quote per cycle. Native SOL uses a separate market request. Use longer intervals or periodic mode to conserve quota. Checks also verify the access session and can include the authenticated public wallet address. Thresholds and trigger history remain local. A triggered condition re-arms when a valid reading no longer meets the threshold.

Install an update signed with the same certificate to keep local data and device authorization. The GitHub Actions runner signs its own debug builds separately.

In build 12, tapping a saved Recovery card or **Analyze / Edit** should scroll to Investment. Fast Mode waits the selected interval after starting or saving a rule. **Check Alerts Now** remains immediate. Standard monitoring runs independently of Fast Mode.
