# Seeker Advisor

Monitor. Analyze. Protect.

Native Android project for the [Long Tail Seeker Mobile Apps track](https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data). Android uses a signed HTTPS gateway for live market tools. See the [Worker setup](backend/README.md).

## Install and test

Use JDK 21, Android command-line tools, Android SDK 37.0 and an Android 8+ device. Set ANDROID_HOME and add platform-tools and cmdline-tools/latest/bin to PATH.

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "build-tools;37.0.0" platform-tools
./gradlew -PmarketHost=seeker-advisor.YOUR-SUBDOMAIN.workers.dev testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest
```

The [Android workflow](https://github.com/DoruNick/seeker-advisor/actions/workflows/android.yml) is configured to upload a debug APK as Seeker-Advisor-Devnet. After a successful build, download and unzip the artifact. A public release link is still required for submission. Builds signed with different debug keys require uninstalling the previous build first, which clears local data.

Open each module and use Back to return home. The UI test covers these routes. For manual wallet testing, use a test account and [Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) on an isolated Android device or emulator. Never import a real seed. Connect, compare the account, select Sign message and check the exact text “Seeker Advisor Devnet wallet test” before approving. Check the signature response, repeat with rejection, disconnect and relaunch to verify the account is cleared. No transfer or transaction signing is requested.

## How Solana Mobile is used

Generated with `npx solana-mobile@latest create seeker-advisor -t kotlin-compose-minimal --skip-git` (CLI 0.7.0). Seeker Connect routes authorization and message signing through Mobile Wallet Adapter on solana:devnet. The owner confirmed the original connect, sign and disconnect flow on a physical Seeker. The added Ed25519 verification still needs a device retest. The repository URL identifies this development build. It does not establish verified domain ownership. Configure Digital Asset Links on a controlled domain before distribution.

## How CoinGecko API is used

[Data by CoinGecko API](https://www.coingecko.com/en/api) is delivered through the [local gateway](backend/README.md). Only the backend process may receive COINGECKO_API_KEY. Keep it out of Android, Gradle, CI and logs. Keep overages disabled.

### Test over HTTPS

Replace YOUR-SUBDOMAIN with the deployed lowercase Cloudflare account subdomain before building. Only the public host belongs in the build. With no marketHost the build supports offline checks only. Do not distribute that build for evaluation.

Open **Market access** on Home, enter the private invitation once and select **Activate**. Use automatic date and time. The device signs future requests with Android Keystore. Reinstalling can consume another invitation slot. No USB, wallet or wallet signature is required for markets.

Select **Refresh market data** in each module. For a public wrapped SOL mint use `So11111111111111111111111111111111111111112`. Never enter private keys or seed phrases.

- Crypto Radar refreshes every minute while visible. Set upper price or lower volume/reserve thresholds to see on-screen alerts. No background notifications.
- Token Guard accepts a plain mint via camera QR or paste. Verify the address before refreshing. Authority flags, GeckoTerminal score and holder concentration are partial indicators, not a safety guarantee.
- Recovery uses manually entered quantity and total cost in USD. The optional target price models a sale before future fees. Inputs are local and temporary.
- Market Pulse shows USD market cap, BTC dominance and three assets with 24h and 7d changes. Timestamps denote gateway fetch time.

Wallet testing stays on Devnet. Market prices are independent of wallet balances.
