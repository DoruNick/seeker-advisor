# Seeker Advisor

## 1.8 (12) · Seeker review candidate

- Scroll to Investment from a saved holding card, its title or Analyze / Edit. Consolidate portfolio freshness and keep unavailable prices unknown.
- Defer the first automatic Fast Mode check after starting or saving a rule. Preserve manual checks, six thresholds and rearming. Request rescheduling of interrupted standard jobs when still enabled.
- Update English documentation, tester instructions, submission description and 29-second script. No backend or check-in protocol changes.

## 1.8 (11) · Seeker validation

- Separate tester enrollment, gateway and upstream limits, bound signed traffic, and group SPL alert quotes.
- Decode nested Solana multi-token results, recover missing prices by mint, preserve unknown costs and identify imported holdings.
- Add adaptive display precision, token labels and detection time in alerts, Watchlist navigation and bilingual Check-in Demo.
- Mainnet check-in remains disabled. No storage reset. Seeker retest required.

## 1.8 (10) · Isolated Preview validation

- Route this APK exclusively to commercial-v1-8 Preview with separate Durable Object storage and limited market traffic.
- Public routing, secrets and physical wallet validation pending. Mainnet payments remain disabled.

## 1.8 (9) · Daily Check-in test build

- Added a single bilingual access screen for the four existing modules, free tester enrollment, an explicitly simulated payment demo and wallet ownership verification for the developer.
- Added signed v2 gateway routes, isolated sessions, server-clock expiry, persistent receipts and check-in recovery. The legacy gateway remains available for 1.7.
- Suspended automatic monitoring when access ends. Saved rules, investments, favorites and settings remain on device.
- Disabled Mainnet payments in Android and the Worker pending approval and commercial rights verification. See [the acceptance checklist](DAILY-CHECK-IN.md).

## 1.7 (8) · Test release

- Explore real price and capitalization histories with time-scaled grids, five Y labels, touch inspection, local timestamps and observed ranges. A period can contain partial history. Missing values are never filled with synthetic quotes.
- Open the English or Romanian User Guide in Settings. Expand ⓘ in each module for definitions and cautions.
- Compare Radar thresholds with the current metric. Check Alerts Now requests the latest available quote, respecting the shared cache. Saving an enabled rule can trigger immediately. A valid reading outside the condition re-arms it. Missing readings leave its last crossing intact. Editing a threshold or disabling and enabling a rule can start a new crossing.
- Use Settings or Radar for notification permission and background checks. Standard checks use a persisted network job with a minimum 15-minute period. Fast mode uses a foreground data-sync service with a separate ongoing notification, targeting 60, 120 or 300 seconds. Stop Fast Mode retains rules and periodic checks. Android power limits, quotas, connectivity and service timeouts can delay checks. Reopen after force stop. After reboot, allow Android to reschedule periodic checks and manually restart fast mode.
- Native SOL has its own market identity and separate saved balances. Token Guard explicitly inspects the Wrapped SOL mint. There is no native SOL pool reserve threshold data.
- Compare Recovery targets with observed prices and break-even. Examples, including hypothetical additions based on known cost, are optional calculations. No trading or predictions.
- Expand BTC, ETH or SOL for 90-day change and independent chart periods. Global and Solana movers support 1h, 24h, 7d, 30d and 1y. The global 90-day ranking was rejected by the provider. Trending pool details distinguish pool and base-token addresses. Favorites share a persistent watchlist with on-demand charts.
- The existing signed Worker accepts bounded major-coin charts, longer token histories and additional mover windows. Existing quotas, credentials, Durable Object and Android signing flow are unchanged. Histories use a five-minute cache. Market snapshots use one minute. One continuously polled uncached asset at 60 seconds could require 1,440 calls per day, exceeding the shared 500/day budget. Use short fast-mode sessions.

### Device acceptance

Install the signed GitHub pre-release over 1.6 without uninstalling. Check retained favorites and positions, both languages, both themes and currency switching. Compare SOL and WSOL in all modules. Inspect sparse and full histories. Test a crossing, repeated checks, a reset and a second crossing. Repeat with other tabs, a locked screen, temporary lack of connectivity, stopping fast mode, task dismissal, reboot and force stop. Verify QR, wallet identity and Devnet message verification on Seeker.
