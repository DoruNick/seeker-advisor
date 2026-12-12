# Seeker Advisor market gateway

Run with Node.js 24 LTS (24.2 or newer). No npm packages are required.

From the repository root, run `node --test backend/server.test.mjs` for offline tests. Start with `node backend/server.mjs`. The process binds only to 127.0.0.1:8787. GET /health checks liveness. Market requests return 503 without the server environment variable named in [.env.example](.env.example). Supply it via a private process environment or a server-only secret store. Never supply it to Gradle or Android CI.

## Read-only API

- GET /v1/global and /v1/markets (USD prices for BTC, ETH and SOL)
- GET /v1/solana/{mint}/quote, /info, /pools or /holders (each suffix follows the mint)

Use a base58 Solana mint, never a private key. Price and onchain data refer to public markets independently of Devnet wallet testing. Responses wrap CoinGecko JSON in data alongside fetchedAt (UTC retrieval time, not trade time). Attribute the provider next to the rendered data. Missing metrics are unknown. Holder coverage is limited to the top 40 addresses on Solana.

The gateway rejects arbitrary paths, query strings and redirects. It coalesces requests and caches successes for 60 seconds. Limits per process are four simultaneous upstream requests, 20 per rolling minute and 500 per rolling day. Counters reset on restart. These limits are not a billing guarantee. Keep overages disabled and stay within the complimentary plan. No persistent or public deployment is configured. Before external access, require HTTPS, client authentication, per-client throttling and shared quota enforcement. Never forward provider errors or log request headers.
