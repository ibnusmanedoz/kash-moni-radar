# Kash Moni Radar — project state

Alerts-only trade companion (technical analysis + journal + risk tools). Kotlin/Compose, modules
`:core` (pure JVM engine) / `:data` (feeds) / `:app` (Android) / `:server` (JVM alert runner).
Repo: github.com/ibnusmanedoz/kash-moni-radar (public). Local clone on the phone:
`~/KashMoniProjects/kash-moni-radar`.

## Build / verify
- Locally (Termux, no Android SDK): `./gradlew :core:test` and `:server:test :server:compileKotlin`.
  Use `GRADLE_OPTS="-Xmx1400m" ./gradlew --no-daemon --max-workers=2
  -Pkotlin.compiler.execution.strategy=in-process --rerun-tasks --no-build-cache` — the default
  2 GB daemon gets OOM-killed on the phone mid-build.
- `:app` needs the Android SDK → only verifiable in GitHub Actions.
- CI: `.github/workflows/build.yml` runs `:core:test`, `:server:test :server:fatJar`,
  `:app:assembleRelease :app:bundleRelease`, publishes APK + PDFs to the rolling `latest` release.
- Never write to `/tmp` on Termux; use repo-local log files (they are gitignored via `*.log`).

## Version
- 2.1.0 / versionCode 34 (2026-12-11). **Live**: CI run 86 green, APK 7,739,572 B on the rolling
  `latest` release (verified versionName 2.1.0 inside the APK). Copy on the phone:
  `~/storage/downloads/KashMoniRadar-2.1.0.apk`.
- Server: droplet 134.209.20.82 (sslip.io, `ssh vps`) redeployed to 2.1.0 the same day —
  journal says "server alerts free"; `RADAR_BETA` removed from `/etc/radar/radar.env`
  (backup `/root/radar.env.bak-*`). Deploy = `ssh vps bash /opt/radar/dist/update.sh`.

## Recent changes (newest first)
- 2026-12-11 — **v2.1.0: Google Play payment removed.** Deleted `billing/Billing.kt`,
  `ui/ProSheet.kt`, `ui/ProSettings.kt` (cards moved to new `ui/ServerSettings.kt`),
  `server/PlayVerifier.kt`, the `/v1/pro` endpoint and all Pro fields in `AlertRule`/`AppSettings`/
  `User`. Server alerts and phone alerts are both free; `Runner.eligible()` = active + Telegram
  connected. Play Billing dependency dropped from `app/build.gradle.kts` and `libs.versions.toml`.
  `:core:test`, `:server:test`, `:server:compileKotlin` all green locally; app module verified by CI.
- 2026-12-08 — v2.0.0 server alerts, v1.10.x trend meter/journal/plan work (see README changelog).

## Known problems
- `MeReply.proUntil` is kept (defaulted to 0) on purpose so 2.0.x builds still parse `/v1/me`.
- The app module has no local compile check; watch the CI run after every push.

## Next steps / pending
- USER: in Play Console remove the `radar_pro_monthly` subscription + IAP declaration and decide
  what to do about existing subscribers (cancel / refund).
- USER: move `GITHUB_TOKEN` out of `~/.bashrc` into `~/.kashmoni/secrets.env`.
- Done 2026-12-11: droplet redeployed to 2.1.0 and the old Play env vars retired.
- Check Play Console > Monetise: the `radar_pro_monthly` product must be gone before the next
  bundle upload, or Play review will still ask for the billing declaration.
