# Checklist audit — 2026-12-30

A review of this Android client against the two checklists it was given:

- **100-point performance checklist** ("Before you launch your app or website", prepared
  2 December 2026) — checks 1–100.
- **103 Things Developers Should Know Before Shipping to Production** (VikasBuilds,
  reviewed 29 November 2026) — items 1–103.

**Scope.** The Android client in this repository. The Ace ID service behind it (database,
hosting, email, payments) is out of scope: those rows are marked N/A and say so.

**Method.** Each check was read against the source and the CI configuration. This
sandbox has no JDK, no Android SDK and no device, so a check that needs a measurement
(release build on a device, network conditions, a profiler) is **Not verified** rather
than passed — a missing test is not a pass.

**Legend:** ✅ done · ⚠️ needs work · — not applicable · 🔬 not verified here

---

## 100-point performance checklist

### UI & frontend (1–12)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 01 | Show loading skeletons | ✅ | `AceListSkeleton` with a shimmer sweep (`AceSkeleton`), and `AceMorph` resizes the skeleton into the loaded cards as one element (Home). Reduced motion leaves the bars flat |
| 02 | Progressive content loading | ✅ | Home renders each of its three cards from its own result as the parallel loads land (`HomeViewModel`) |
| 03 | Optimistic UI with rollback | ✅ | Local preferences (theme, haptics, app lock) apply instantly; profile save waits for the server because the POST is not idempotent |
| 04 | Avoid unnecessary re-renders | ✅ | `StateFlow` + `collectAsStateWithLifecycle`; the graph paper writes draw-phase state only, so pointer moves recompose nothing |
| 05 | Virtualize large lists | ✅ | Activity log is a `LazyColumn` with stable `key = { it.id }` |
| 06 | Prevent layout shifts | ✅ | Compose; skeletons and cards reserve their own space, no late-arriving layout |
| 07 | Code splitting | — | One APK; R8 removes what is unused |
| 08 | Remove unused code and dependencies | ✅ | `tools/check-unused-dependencies.py` runs in `verify-build.sh --static`: every catalog alias and version entry must be referenced by a module; R8 strips unused code |
| 09 | Move heavy work off the UI thread | ✅ | Every repository call is `withContext(Dispatchers.IO)` |
| 10 | Optimize animations and transitions | ✅ | Spring page transitions; press squash and tab pop read `AceMotion.animationsEnabled()` so the system animator scale turns them off; graph paper animates a draw phase, not a composition |
| 11 | Defer non-critical third-party scripts | — | No third-party SDKs or scripts |
| 12 | Smart prefetching | — | No predictive prefetch; the shared claim cache removes the repeat fetch instead |

### Images, videos & fonts (13–20)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 13 | WebP or AVIF | — | No raster images in the app; all artwork is vector |
| 14 | Responsive image sizes | — | No raster images |
| 15 | Lazy-load offscreen images | — | No raster images |
| 16 | Prioritize critical visible images | — | No raster images |
| 17 | Compress videos | — | No video |
| 18 | Optimize fonts, weights and subsets | ✅ | Geist Pixel subset to the codepoints the app's strings and the Latin range use (329 of 421 in the face; kerning, marks and stylistic sets kept): 843 KB → 664 KB. CS Asena Pixel (32 KB) left whole. Licence (OFL 1.1) has no Reserved Font Name, so a subset is a permitted Modified Version |
| 19 | Use SVG for suitable icons | ✅ | Vector drawables: 39 Solar glyphs in linear + bold cuts, plus the brand marks |
| 20 | Avoid unnecessary autoplay media | — | No media |

### API & network (21–35)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 21 | Prevent duplicate API calls | ✅ | `ClaimCache` coalesces in-flight `GET /me`; pull-to-refresh is guarded by `refreshing` / `loading` |
| 22 | Debounce search and autocomplete | — | No search field in the app (search lives on the web page the Activity screen links to) |
| 23 | Cancel outdated API requests | ✅ | Requests run in `viewModelScope`; a reload is refused while one is in flight |
| 24 | API pagination | ✅ | Keyset cursor paging with the page number beside it, depth-capped (`ActivityViewModel`) |
| 25 | Run independent requests in parallel | ✅ | Home loads `me`, `connected-apps` and the health probe with `async` |
| 26 | Eliminate unnecessary API waterfalls | ✅ | The claim cache serves the account to every screen; no screen waits on another's fetch |
| 27 | Configure API timeouts | ✅ | 10 s connect / read / write (`ApiFactory`) |
| 28 | Limited retries with backoff and jitter | ✅ | Two retries, 400 ms then 1200 ms, with up to 50% jitter added in this pass; `Retry-After` honoured as sent |
| 29 | Batch compatible API requests | — | The API has no batch endpoint; each read is one request |
| 30 | Minimize API response payloads | — | Server-side; the client caps a body at 512 KiB |
| 31 | Reduce unnecessary polling | ✅ | No polling: refresh on return to foreground and on returning to Home |
| 32 | WebSockets or SSE | — | Nothing in the API is real-time |
| 33 | Enable Brotli or Gzip | ✅ | OkHttp sends `Accept-Encoding: gzip` by default |
| 34 | API rate limiting | — | Server-side |
| 35 | Idempotent critical operations | ✅ | `POST /api/me` is never retried; retries are GET-only |

### Database (36–45)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 36–45 | N+1, indexes, columns, EXPLAIN, joins, pooling, cursors, batching, transactions, precomputation | — | The app has no local database; these belong to the Ace ID service. The client's only local store is DataStore preferences |

### Caching & content delivery (46–53)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 46 | Browser caching for static files | — | No web assets; the APK is the delivery |
| 47 | Client-side data caching | ✅ | `ClaimCache` holds the account for every screen |
| 48 | Server-side caching (Redis) | — | Server-side |
| 49 | Cache expiry and invalidation rules | ✅ | TTL on the claim cache, invalidated on sign-out and account switch |
| 50 | CDN | — | Server-side |
| 51 | Versioned or hashed static files | — | No web assets |
| 52 | Prevent cache stampedes | ✅ | One in-flight fetch is shared by every caller (`ClaimCache`) |
| 53 | User-specific cache isolation | ✅ | A generation counter refuses a stale fetch after sign-out or an account switch; the shell is keyed by subject |

### Backend, hosting & scalability (54–62)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 54–60 | Job queues, server placement, regions, cold starts, rendering mode, load balancing, autoscaling | — | Server-side (the service) |
| 61 | Optimize CPU- and memory-intensive operations | ✅ | JSON parsing off the main thread; bodies capped at 512 KiB; R8 in release |
| 62 | Limit excessive logging in production | ✅ | `VERBOSE_HTTP_LOGS` is false in release; debug logs method and URL only, with headers redacted |

### Mobile apps: Android & iOS (63–74)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 63 | Improve cold and warm app startup | ✅ | Splash holds until the session is restored (`MainActivity`); the dependency graph is lazy |
| 64 | Reduce app download size | ✅ | `isMinifyEnabled` + `isShrinkResources`; vector icons; opt-in per-ABI splits |
| 65 | Detect and fix memory leaks | ✅ | LeakCanary 2.14 on `debugImplementation` only (`app/build.gradle.kts`); listeners are disposed and the Activity is held by a weak reference (`ActivityProvider`). Reports appear on a debug device |
| 66 | Optimize battery consumption | ✅ | No sensors, no wake locks, no polling |
| 67 | Minimize unnecessary background activity | ✅ | One WorkManager job (`ActivityCheckWorker`) every six hours, with a `NetworkType.CONNECTED` constraint so it never wakes the device offline; it returns immediately unless the Settings switch is on |
| 68 | Offline support and local storage | ✅ | Offline banner, cached claims, DataStore preferences, a failed refresh keeps the rows on screen |
| 69 | Optimize background data synchronization | ✅ | No background sync; refresh happens on foreground return. The alert worker reads one page of 25 entries per six hours and only while enabled |
| 70 | Enable production build optimizations | ✅ | Release: R8 minify + resource shrinking + `proguard-android-optimize.txt` |
| 71 | Android Baseline and Startup Profiles | ⚠️ | None yet; generating one needs a device or emulator, which this sandbox does not have |
| 72 | Delay non-critical SDK initialization | ✅ | Everything in `AppContainer` is `lazy`; `Application.onCreate` builds the container only |
| 73 | Find ANRs, UI hangs and dropped frames | ✅ | Debug builds enable `StrictMode` (`detectAll` and leak detection, log-only) in `AceIdApplication`. No profiler run here, so measured frame and ANR numbers are still 🔬 |
| 74 | Optimize GPS, camera and sensor usage | ✅ | No GPS or sensors. The camera is bound only while the QR scanner screen is composed and unbound on dispose (`ScanScreen`) |

### AI-powered applications (75–84)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 75–84 | Streaming, model choice, prompt tokens, caching, tool calls, cancellation | — | No AI feature in this app |

### Testing & monitoring (85–100)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 85 | Measure performance before optimization | 🔬 | Needs a release build on a device |
| 86 | Set performance budgets | ✅ | Size budget enforced in CI; startup, frame and network budgets are written in `docs/performance-budgets.md` as targets. They are not measured yet (🔬 in row 85) |
| 87 | Audit Core Web Vitals | — | Not a website |
| 88 | Measure API p50, p95 and p99 | — | Server-side telemetry |
| 89 | Test on low-end mobile devices | 🔬 | No device here |
| 90 | Test on slow and unstable networks | 🔬 | No device here; the offline path is covered by unit tests |
| 91 | Analyze app size | ✅ | The "APK size budget" CI step records the built debug and release APK sizes in the run summary and fails over budget |
| 92 | Test with realistic large datasets | ✅ | Activity paging tested at the contract's page-depth cap; cursor and page fixtures |
| 93 | Load, stress and spike tests | — | Server-side |
| 94 | Long-duration soak testing | 🔬 | Not run |
| 95 | Measure real users with RUM | ⚠️ | No analytics or performance reporting in the app (deliberate: no tracking) |
| 96 | Trace requests across services | — | Server-side (OpenTelemetry) |
| 97 | Monitor CPU, RAM, database and error rates | ⚠️ | No crash or error reporting in the app |
| 98 | Test production or release builds | ✅ | CI runs `assembleRelease` on every push (`android.yml`) |
| 99 | Performance regression testing | ⚠️ | No benchmark or macrobenchmark module |
| 100 | Before-and-after performance report | ⚠️ | No measurement record; this audit is a code review, not a measurement |

---

## 103 Things Before Shipping to Production

### Database & data management (1–14)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 1–14 | Indexes, N+1, pooling, migrations, rollbacks, backups, restores, transactions, races, row locks, constraints, foreign keys, soft deletes, pagination | — | Server-side. The client's only persistence is DataStore preferences and it pages the activity log (14) with a keyset cursor |

### Performance & infrastructure (15–36)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 15 | Timezones | ✅ | Timestamps parsed as instants and rendered in the device's zone; the profile keeps its own timezone field |
| 16–20 | Caching, invalidation, load testing, cold starts, timeouts | ✅ / — | Client: claim cache with TTL (16, 17) and 10 s timeouts (20); load testing and cold starts are server-side (18, 19) |
| 21 | Retries with backoff | ✅ | Two retries with backoff and jitter (`AceAccountRepository`) |
| 22 | Idempotency | ✅ | Only GETs are retried; the profile POST is single-attempt |
| 23–28 | Queues, background jobs, dead letters, cron, webhooks, webhook retries | — | Server-side; the app sends no webhooks and runs no jobs |
| 29 | Debouncing | — | No search field in the app |
| 30–36 | Autoscaling, CDN, image optimization, bundle size, error tracking, structured logs, uptime monitoring | ✅ / — | Bundle size: R8 + resource shrinking (33); error tracking (34) and uptime monitoring (36) are not in the app; the rest is server-side |

### Reliability & system management (37–47)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 37–38 | Alerts, health checks | — | Server-side; the app reads `/health/live` and `/health/ready` on Home |
| 39 | Error boundaries | ⚠️ | No global uncaught-exception surface; a screen failure falls back to the error state, a crash is a crash |
| 40 | Friendly error pages | ✅ | `AceErrorState` / `AceNotice` with the service's own message, mapped by `AceErrorMapper` |
| 41–47 | Status page, rollbacks, feature flags, kill switches, circuit breakers, fallbacks, postmortems | ✅ / — | Fallbacks (46): cached claims + offline banner; the rest is server-side or process |

### Security (48–58)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 48–53 | Input validation, SQL injection, XSS, CSRF, CORS, SSRF | — | Server-side. The app sends only typed JSON through Retrofit |
| 54 | Password hashing | — | Server-side; the app never sees a password (Custom Tabs OIDC) |
| 55 | Session expiry | ✅ | The SDK expires and refreshes the session; sign-out revokes (best-effort RFC 7009) |
| 56 | Token rotation | ✅ | Refresh token in the Android Keystore through the SDK; a rejected token ends the session |
| 57 | OAuth scopes | ✅ | `openid profile email offline_access`, PKCE, no client secret in the APK |
| 58 | 2FA | ✅ | Handled by the service's own sign-in page in the Custom Tab |

### Deployment & development workflow (59–75)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 59 | Webhook signatures | — | No webhooks |
| 60 | Upload limits | — | No uploads |
| 61 | Dependency updates | ✅ | Dependabot for Gradle and GitHub Actions, added in this pass (`.github/dependabot.yml`) |
| 62 | Least privilege | ✅ | Public OIDC client only; no secret or privileged key in the APK; CI runs with `contents: read` |
| 63 | Git branches | ⚠️ | This repository commits straight to `main` by choice |
| 64 | Code review | ⚠️ | Same: no second reviewer on `main` |
| 65 | Tests | ✅ | 27 test files, 245 tests: domain, data, design system, ViewModels, Robolectric screen tests |
| 66 | CI/CD | ✅ | `.github/workflows/android.yml`: static checks, tests, lint, debug + release builds on every push |
| 67 | Staging | ✅ | The issuer is a Gradle property, so a staging issuer is a build, not a code change |
| 68 | Dev vs prod | ✅ | Debug uses `tab.aid.app.debug` and its own redirect scheme; release values are separate |
| 69 | Preview deploys | — | Android app; no preview URL |
| 70 | Seed data | — | No local database |
| 71 | Versioning | ✅ | `versionName 1.0.0`, `versionCode 1` |
| 72 | Changelogs | ✅ | `CHANGELOG.md`, Keep a Changelog format |
| 73 | Infrastructure as code | — | The client has no infrastructure |
| 74 | DNS | — | Server-side |
| 75 | SSL renewal | — | Server-side; the app requires HTTPS (`network_security_config` forbids cleartext) |

### Email, payments & billing (76–83)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 76–83 | SPF/DKIM/DMARC, Stripe webhooks, failed payments, refunds, proration, tax, invoices, usage limits | — | Not in this app; the service owns email and billing |

### User data & privacy (84–90)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 84 | Account deletion | ✅ | Settings links to the service's delete-my-ID page |
| 85 | Data export | ⚠️ | No in-app export; the account data is shown and the web account surface has the export |
| 86 | Privacy policy | ✅ | Settings links to the privacy page and the terms |
| 87 | Cookie consent | — | No cookies or web views in the app |
| 88 | Analytics | ✅ | None: no tracker, no identifier, no event leaves the device |
| 89 | Accessibility | ✅ | Icon-only controls carry `contentDescription`; decorative glyphs are null-labelled; 48dp touch targets; theme-aware contrast |
| 90 | SEO basics | — | Not a website |

### AI application development (91–102)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 91–102 | Prompt injection, token costs, spend caps, context limits, fallbacks, streaming, rate limits, evals, hallucination checks, embeddings, vector search, AI caching | — | No AI feature in this app |

### Bonus (103)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 103 | Disaster recovery drills | — | Server-side; the app holds no data of its own |

---

## What the 2026-12-30 pass changed

- **Checklist 28 (jitter):** retry delays now add up to 50% jitter
  (`AceAccountRepository.jittered`); `Retry-After` is still honoured as sent.
- **Item 61 (dependency updates):** `.github/dependabot.yml` for Gradle and GitHub
  Actions, weekly, grouped.

## What the 2026-12-31 pass changed

- **08 (unused dependencies):** `tools/check-unused-dependencies.py`, wired into
  `verify-build.sh --static`; it fails on a catalog alias or version entry no module uses.
- **65 (memory leaks):** LeakCanary 2.14, debug builds only.
- **86 / 91 (size budget, app size):** the "APK size budget" step in `android.yml`
  measures both APKs, writes them to the run summary and fails over budget.
- **01 (skeletons):** the skeleton shimmers and morphs into the loaded content through one
  `AceMorph` container instead of being swapped for it.
- **67 / 69 (background work):** the periodic sign-in alert worker — six-hourly, opt-in,
  one 25-entry page per run.
- **74 (camera):** the QR scanner binds the camera only while its screen is composed.

Still open, each needing a device or a product decision rather than a code change:
baseline profiles (71), a startup/frame budget (86), RUM and crash reporting (95, 97),
benchmarks (99), and any before-and-after measurement (85, 100).

## What the 2027-01-01 pass changed

- **66 / 67 (battery, background work):** the sign-in alert worker now requires a network
  connection, so a run is never scheduled just to fail offline.
- **69 / 73 (background sync, thread use):** `NotificationMarker` reads and writes its cursor
  with suspend functions instead of `runBlocking`, so the worker does not park a WorkManager
  thread during DataStore I/O.

Not changed in this pass, and why:

- **18 (font subsetting):** needs a licence-reviewed subset of the brand faces and glyph
  coverage checks for all six locales; a separate change.
- **71, 85, 99, 100 (baseline profiles, measurements, benchmarks):** need a release build on a
  device. This sandbox has no JDK, Android SDK or device, so the two changes above were
  checked by reading, not compiled. CI's `assembleDebug` and unit tests are the verification.

## What the 2027-01-02 pass changed

- **18 (fonts):** Geist Pixel subset, 843 KB → 664 KB, with every character the app uses
  checked against the subset. Run `tools/check-fonts.py` after any font change.
- **73 (UI hangs):** debug-only `StrictMode` logging for main-thread I/O and leaks.
- **86 (budgets):** `docs/performance-budgets.md` writes the startup, frame, network and size
  targets down, so a measurement has something to be judged against.

Still open, each blocked on something this sandbox does not have:

- **71 / 99 / 100 / 85:** baseline profiles, benchmark module, before-and-after numbers
  need a release build on a device, with JDK and Android SDK.
- **95 / 97 (RUM, crash reporting):** needs a reporting service and a product decision on
  opt-in. Neither exists yet.
- **85 (data export, ship list):** needs a service export endpoint; the documented
  `/me/logs` is read-only for this client.

