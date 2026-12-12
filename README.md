# Seeker Advisor

Monitor. Analyze. Protect.

Native Android project for the [Long Tail Seeker Mobile Apps track](https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data). Stage 2 is a development build. The four destinations describe planned tools. No quotes, scans, portfolio analytics or notifications are live.

## Install and test

Use JDK 21, Android command-line tools, Android SDK 37.0 and an Android 8+ device. Set ANDROID_HOME and add platform-tools and cmdline-tools/latest/bin to PATH.

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "build-tools;37.0.0" platform-tools
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
```

The [Android workflow](https://github.com/DoruNick/seeker-advisor/actions/workflows/android.yml) is configured to upload a debug APK as Seeker-Advisor-Devnet. After a successful build, download and unzip the artifact. A public release link is still required for submission. Builds signed with different debug keys require uninstalling the previous build first, which clears local data.

Open each module and use Back to return home. The UI test covers these routes. For manual wallet testing, use a test account and [Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) on an isolated Android device or emulator. Never import a real seed. Connect, compare the account, select Sign message and check the exact text “Seeker Advisor Devnet wallet test” before approving. Check the signature response, repeat with rejection, disconnect and relaunch to verify the account is cleared. No transfer or transaction signing is requested.

## How Solana Mobile is used

Generated with `npx solana-mobile@latest create seeker-advisor -t kotlin-compose-minimal --skip-git` (CLI 0.7.0). Seeker Connect routes authorization and message signing through Mobile Wallet Adapter on solana:devnet. The owner confirmed the original connect, sign and disconnect flow on a physical Seeker. The added Ed25519 verification still needs a device retest. The repository URL identifies this development build. It does not establish verified domain ownership. Configure Digital Asset Links on a controlled domain before distribution.

## How CoinGecko API is used

Planned source: [Data by CoinGecko API](https://www.coingecko.com/en/api). Android does not call the gateway yet. The Android MarketGateway interface is for our future backend. The local [gateway](backend/README.md) implements restricted read-only routes. Only the server may read COINGECKO_API_KEY from its environment (see [empty example](backend/.env.example)). Never put credentials in Android resources, Gradle properties, logs or version control. The backend must constrain inputs, cache results and send only market data to the app. Place linked attribution next to each dataset.

## Work since December 1, 2026

The native scaffold, Devnet wallet UI and four feature packages were added during the build window. Crypto Radar will monitor price, volume and liquidity. Token Guard will scan QR codes and assess token risk. Recovery will model cost basis, P&L and break-even scenarios. Market Pulse will cover market cap, BTC dominance and BTC, ETH and SOL trends.

Before submission, complete the live integrations and device checks, link the installable APK, add two to four screenshots or GIFs and link a public demo of up to three minutes showing the wallet flow.
