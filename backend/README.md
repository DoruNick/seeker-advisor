> For build 11 see [isolated Preview limits and tester access](../DAILY-CHECK-IN.md). The v1 limits below apply to the legacy Worker.

# Seeker Advisor market gateway

Run with Node.js 24 LTS (24.2 or newer). No npm packages are required.

From the repository root, run `node --test backend/server.test.mjs` for offline tests. Start with `node backend/server.mjs`. The process binds only to 127.0.0.1:8787. GET /health checks liveness. Market requests return 503 without the server environment variable named in [.env.example](.env.example). Supply it via a private process environment or a server-only secret store. Never supply it to Gradle or Android CI.

## Read-only API

- GET /v1/global and /v1/markets (USD prices for BTC, ETH and SOL)
- GET /v1/solana/{mint}/quote, /info, /pools or /holders (each suffix follows the mint)

Use a base58 Solana mint, never a private key. Price and onchain data refer to public markets independently of Devnet wallet testing. Responses wrap CoinGecko JSON in data alongside fetchedAt (UTC retrieval time, not trade time). Attribute the provider next to the rendered data. Missing metrics are unknown. Holder coverage is limited to the top 40 addresses on Solana.

The gateway rejects arbitrary paths, query strings and redirects. It coalesces requests and caches successes for 60 seconds. Limits per process are four simultaneous upstream requests, 20 per rolling minute and 500 per rolling day. Counters reset on restart. These limits are not a billing guarantee. Keep overages disabled and stay within the complimentary plan. No persistent or public deployment is configured. Before external access, require HTTPS, client authentication, per-client throttling and shared quota enforcement. Never forward provider errors or log request headers.

## Cloudflare Workers Free

The Node server above stays local. Only deploy the Worker specified in
[wrangler.jsonc](../wrangler.jsonc). Both adapters share the provider allowlist
and response validation. Never expose the local Node server.

1. In [Workers & Pages](https://dash.cloudflare.com/?to=/:account/workers-and-pages)
   select Create application and GitHub. Grant access only to DoruNick/seeker-advisor.
   Use Worker name seeker-advisor and the repository root. Select development
   for the production branch, disable previews, leave build command blank and
   use `npx wrangler deploy`. The initial migration creates the SQLite-backed
   Budget Durable Object. No custom domain or paid plan is required.
2. Check Settings → Build → Branch control before adding secrets. Only trusted
   commits should reach development, as production pushes can read runtime secrets.
   Never send credentials to build variables, repository files or chat.
3. In Worker Settings → Variables and Secrets add runtime values of type Secret.
   Use COINGECKO_API_KEY and independent password-manager-generated OWNER_CODE
   and JURY_CODE values (32–64 random ASCII letters, digits, hyphens or underscores).
   At least one code must be enabled. Deploy. The health path only reports liveness.
4. Send only the public hostname to the Android builder. Deliver JURY_CODE privately
   to the panel, never in the APK or a public submission. Keep OWNER_CODE private.
   Deleting a code revokes that role. Rotate to a new random value for a new
   enrollment window. Never reuse old values, which could reactivate old keys.

### Access and budgets

POST /v1/enroll has an empty body. The client signs SA1, host, HTTP method,
path, Unix milliseconds, random nonce and base64 SPKI, separated by LF.
Signatures use P-256 SHA-256 in raw r||s format. Enrollment additionally proves
knowledge of a role code by HMAC-SHA256 over the same message. The phone retains
the Keystore key, not the invitation. GET requests require that enrolled key,
a fresh nonce and a clock within 60 seconds. Enrollment proves possession,
not hardware attestation or the identity of an individual judge.

One owner key and up to 40 jury keys per code. Jury access expires 30 days
after first enrollment. Each device gets 20 requests/minute and 100/day for
jury or 500/day for owner, including activation and cache hits. Upstream attempts
including failures count before dispatch. Shared limits are 4 concurrent, 20/minute,
500/day and 9,000 over the current UTC day plus the prior 31 days. Jury traffic
alone is capped at 400/day and 7,500 in that same extended window. The shared
cache lasts 60 seconds. Limits count calls, not actual provider billing credits.
Confirm the provider plan and disable overages before enabling the Worker.
Other clients using the same API key are outside these counters. Free-tier
exhaustion can interrupt service. Avoid logging headers or request bodies.

### Checks

From the repository root on Node 24, run `npm ci`, `npm test` and
`npx wrangler deploy --dry-run`. Tests use isolated keys and a controlled
outbound transport in Miniflare. No Cloudflare login or provider key is needed.
Verify real HTTPS access after deployment, including rejection of unsigned
market requests, activation on Seeker and all four modules.
