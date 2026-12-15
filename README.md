<p align="center">
  <img src="app/src/main/res/drawable-nodpi/seeker_advisor_official_logo.webp" width="320" alt="Seeker Advisor — Monitor. Analyze. Protect." />
</p>

# Seeker Advisor

Monitor. Analyze. Protect.

Developed by Deceneus

Native Android project for the [Long Tail Seeker Mobile Apps track](https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data). Android uses a signed HTTPS gateway for live market tools. See the [Worker setup](backend/README.md).

## SKR Daily Check-in

**Seeker Advisor — Check in whenever you need it.**

6 SKR. Unlock 24 hours of full access.

No subscription. No automatic renewal.

Version 1.8 (12) is a test build with commercial Mainnet check-ins disabled. Read [Check-in Architecture, Security and Transaction Verification, and Free Access for Submission Testers](DAILY-CHECK-IN.md). [1.7](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.7) remains the hackathon backup.

[Submission description](SUBMISSION.md) · [29-second demo script](VIDEO.md) · [All release files](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.8-rc12)

## Install on Seeker · Submission Tester Access

[Repository](https://github.com/DoruNick/seeker-advisor/tree/commercial-v1.8) · [Test APK](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk) · [SHA-256](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk.sha256) · [Review guide and demo](REVIEW.md)

1. Download build 12 on Android. Choose Update over the signed build 11. Do not uninstall or clear storage. A downgrade may require removing local data.
2. Select **Submission Tester Access**. Enter the private invitation supplied separately. No wallet or transfer is needed. A previously activated device may already have access.
3. Open **Market Pulse**, then try a Solana mint in **Crypto Radar**. Use **Wallet & Settings → Daily Check-in → Check-in Demo** to simulate confirmation or decline. The demo creates no receipt, grants no time and sends no funds.
4. A real check-in would voluntarily send 6 SKR to deceneus.skr plus any network fee. Transfers are irreversible. Mainnet check-in is disabled in this build.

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

## Build 12 field checks

Tap a saved Recovery position or **Analyze / Edit** to scroll to Investment. Portfolio overview groups update information and shows the oldest quote time. Unknown quotes stay out of totals. The local simulator and cost calculations are unchanged.

Fast Mode waits the selected interval after starting and after saving an alert. A new threshold does not postpone other active rules. The manual check remains available. Standard mode uses Android JobScheduler independently. Check notification permission, sound settings for the Crypto Radar channel and battery restrictions on the device. Doze can defer network and CPU access. No server stores alert thresholds or sends push notifications.

The owner validated build 11 on a physical Solana Seeker, including tester access, wallet identity and live data in all modules. Build 12 needs a physical retest of scrolling and timing. Automated UI checks use an offline emulator. The signed HTTPS check runs separately.
