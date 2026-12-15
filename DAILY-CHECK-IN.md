# SKR Daily Check-in · 1.8 (12)

Seeker Advisor — Check in whenever you need it.

**6 SKR. Unlock 24 hours of full access.**

No subscription. No automatic renewal.

SKR gives Seeker users a way to unlock a day of market tools when needed. The test APK disables commercial transfers. Do not send funds manually. A direct transfer without an authenticated request cannot activate access.

## Free Access for Submission Testers

Use the single signed Android APK. On the Daily Check-in screen tap **Submission Tester Access** and enter the invitation supplied privately by the organizer. Never enter wallet secrets. The Worker verifies the invitation proof and grants the device access to all four tools. No wallet or check-in is required for testers. Use Settings → Daily Check-in → Check-in Demo to simulate approval and refusal. This dialog cannot invoke a wallet, create a receipt, send assets or extend access. The emulator walkthrough uses an injected tester status only in the instrumentation tests. Its video is a simulated presentation.

## Check-in Architecture

The approved recipient is deceneus.skr, wallet `YH3dnvKBzD2pPgNDoh8ew6Cw1VTZnwZm1hh8mbmx5tS`. The app uses Devnet for the existing MWA identity session and separate Mainnet authorization for the disabled check-in path. A fresh, short-lived server message proves control of the same public key. The server verifies Ed25519 before granting developer access or retrieving wallet receipts. Developer verification can be renewed without a fee. The application never needs private keys.

A voluntary order checks Solana Mainnet genesis, SPL account ownership, balance and the fee quote. One pending reference per payer prevents parallel requests. Android constructs a single checked transfer of 6,000,000 base units with a read-only reference, using the fixed destination. Network fees are shown in SOL before the optional wallet prompt. The application takes no surcharge. A rejected or interrupted prompt leaves the order available for reconciliation until the blockhash expires. Use Refresh access before any new attempt.

## Security and Transaction Verification

- Mint `SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3`, six decimals. SPL Token program `TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA`. Recipient SKR account `F38AZXe6vpnDDkJVKWSw5tHke8JZ9uBVZBnuEjBS9qnc`.
- The Worker checks finalized RPC results, the exact message and signature, genesis, account owners, mint, program and both balance deltas. An atomic SQLite transaction in Budget stores unique signature and reference, creates an 86,400,000 ms entitlement from successful server confirmation and closes the order. The clock continues across app closure. An interrupted attempt can be recovered by reference after verifying the same wallet. The server retains check-in records after local deletion or reinstall. Uninstalling still removes local investments and preferences.
- Keystore signs the path, wallet context, timestamp and nonce. The v2 session is device-bound. Legacy credentials cannot unlock v2. Both versions share provider cache and global quotas. Access is checked before cached market delivery. Tester registration uses a separate campaign namespace, 40 devices and 30 days from first activation. The existing per-device, daily and monthly budgets still apply.
- Control paths under /v2 are status, challenge, prove, logout, enroll, order and recover. Only enroll uses POST. All require a signed device request. Market routes mirror /v1 under /v2. Unauthenticated status should return HTTP 401. HTTP 404 means this revision is absent. Monitoring uses elapsed time, checks the server before resuming after process death and periodically revalidates. Expiry suspends monitoring while retaining local rules.
- With check-ins disabled, both order and recover reject commercial calls. Enabling requires explicit owner approval, confirmed commercial data rights, a review of public RPC availability, verified domain ownership, a fresh recipient check and funded test-network validation. Both Android BuildConfig and the Worker constant must stay false until then.

## Seeker acceptance

1. Confirm the compatible Worker is deployed before upgrading. Keep v1.7 available. A downgrade in place is normally blocked by Android. Do not uninstall if you rely on local data.
2. Install the same-certificate APK over build 11. Verify English, Romanian, light, dark and the locked screen. Settings, User Guide and check-in history must remain reachable.
3. Exercise tester activation and Check-in Demo. Check favorites, positions, all four modules and existing alert rules. Do not share the invitation in screenshots.
4. On a device without tester access, connect the developer wallet and verify the check-in message. Test cancellation, reconnection, another account and a restart. No real transfer prompt should appear.
5. The successful check-in, duplicate, expiry and recovery tests use synthetic signed messages and local SQLite. The Devnet test uses an unfunded ephemeral payer and test USDC. It cannot demonstrate a successful SKR transfer. Never use live funds for this acceptance run.

## Build 12 · isolated Preview

Only https://commercial-v1-8-seeker-advisor.potoroacadorunicolae.workers.dev serves this build. Separate Durable Object storage and invitations. No legacy fallback. A 30-day evaluator campaign starts at first enrollment and admits up to 40 device keys.

Preview caps signed traffic at 60 requests per minute per device and 240 in aggregate. The current UTC hour and preceding 24 hours allow 2,400 per device and 8,000 total. Shared upstream caps are 60 per minute, 4,000 over the same hourly buckets and 90,000 over 32 UTC dates. Production retains separate 20/500/9,000 limits. These are ceilings, not reservations. In-flight requests for an identical path share one provider call. Short-lived quotes use 60 seconds, history and metadata up to five minutes. A provider throttle pauses upstream traffic for a minute. Cached hits still require valid access.

One group of SPL alerts at 60 seconds could use 1,440 calls in 24 hours. Six hours could use 360 plus access checks. Separate native SOL prices may double market requests. Shared limits can still bind during intensive multi-device testing. Recheck API rights and limits before the reported Analyst expiry on 31 December 2026.

## Build 12 review

The check-in protocol, signing identity, access policy, recipient and Mainnet flags are unchanged from the physically tested build 11. Tester access and developer access remain separate. Use the private invitation off camera. The check-in demo is a local simulation without a wallet. There is no automatic transfer. The signed release is available in [one package](https://github.com/DoruNick/seeker-advisor/releases/tag/v1.8-rc12).
