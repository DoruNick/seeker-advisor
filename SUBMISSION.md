# Seeker Advisor

**Monitor. Analyze. Protect.**  
Developed by Deceneus for Solana Seeker

## Short description

Seeker Advisor helps Solana users follow a token from a mint address or QR scan to live market data, risk checks, alerts and a personal break-even simulation.

## Project description

Two Solana tokens can share a symbol. Seeker Advisor keeps the selected mint consistent as you move between tools, so a chart, a risk report and an investment scenario refer to the same asset.

Crypto Radar tracks price, volume and reserves with configurable alerts. Token Guard shows GeckoTerminal scores, authorities, liquidity and holder concentration, keeping unknown signals visible. Recovery uses manual entries or read-only Mainnet balances to calculate value and break-even when the required data is available. Market Pulse connects global context, Solana trends and a shared Watchlist.

The native Kotlin and Jetpack Compose app uses the CoinGecko API through a signed Cloudflare Worker. Batched requests and shared caching reduce repeat lookups. Android Keystore protects the device key. Solana Mobile Wallet Adapter supports account identification and message verification. Personal investment costs and simulations stay on the device.

Daily Check-in demonstrates a voluntary use for SKR. A real check-in would transfer 6 SKR to deceneus.skr, plus any network fee, for 24 hours of access from confirmation. No subscription or automatic renewal. Mainnet check-in is disabled. Submission testers have free access with a private invitation and can try the clearly labeled Check-in Demo without signing or transferring funds.

## Links

- [Repository](https://github.com/DoruNick/seeker-advisor/tree/commercial-v1.8)
- [Build 12 and review materials](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.8-rc12)
- [APK](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/seeker-advisor-v1.8.apk)
- [Tester guide](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/REVIEW.md)
- [Short emulator demonstration of Check-in Demo](https://github.com/DoruNick/seeker-advisor/releases/download/v1.8-rc12/Check-in-demo.mp4)

Powered by CoinGecko API, GeckoTerminal and Solana Mobile. This is a monitoring and simulation tool. It does not provide investment advice.
