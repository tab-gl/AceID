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
| 18 | Optimize fonts, weights and subsets | ✅ | Two faces only: Geist Pixel 843 KB → 644 KB (subset to Basic Latin + Latin-1/Extended-A + punctuation + currency + every character the six locale string files use) and CS Asena Pixel 32 KB kept whole (A–Z a–z and space). Geist Mono was removed entirely; identifiers are Geist Pixel with tabular figures. No Reserved Font Name in the OFL, so the subset ships under the same licence |
| 19 | Use SVG for suitable icons | ✅ | Vector drawables: 40 Hugeicons glyphs in linear + bold cuts, plus the brand marks |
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
| 67 | Minimize unnecessary background activity | ✅ | One WorkManager job (`ActivityCheckWorker`) every six hours, and it returns immediately unless the Settings switch is on |
| 68 | Offline support and local storage | ✅ | Offline banner, cached claims, DataStore preferences, a failed refresh keeps the rows on screen |
| 69 | Optimize background data synchronization | ✅ | No background sync; refresh happens on foreground return. The alert worker reads one page of 25 entries per six hours and only while enabled |
| 70 | Enable production build optimizations | ✅ | Release: R8 minify + resource shrinking + `proguard-android-optimize.txt` |
| 71 | Android Baseline and Startup Profiles | ⚠️ | None yet; generating one needs a device or emulator, which this sandbox does not have. The command is recorded in "Performance budget" |
| 72 | Delay non-critical SDK initialization | ✅ | Everything in `AppContainer` is `lazy`; `Application.onCreate` builds the container only |
| 73 | Find ANRs, UI hangs and dropped frames | ✅ | Debug builds enable `StrictMode` (`detectAll` and leak detection, log-only) in `AceIdApplication`. Measured frame and ANR numbers still need a device (🔬 in row 85) |
| 74 | Optimize GPS, camera and sensor usage | ✅ | No GPS or sensors. The camera is bound only while the QR scanner screen is composed and unbound on dispose (`ScanScreen`) |

### AI-powered applications (75–84)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 75–84 | Streaming, model choice, prompt tokens, caching, tool calls, cancellation | — | No AI feature in this app |

### Testing & monitoring (85–100)

| # | Check | Status | Evidence |
| --- | --- | --- | --- |
| 85 | Measure performance before optimization | 🔬 | Needs a release build on a device |
| 86 | Set performance budgets | ✅ | Written in "Performance budget" below: APK size enforced in CI (debug 32 MB, release 16 MB), startup and frame-time targets recorded for a device run |
| 87 | Audit Core Web Vitals | — | Not a website |
| 88 | Measure API p50, p95 and p99 | — | Server-side telemetry |
| 89 | Test on low-end mobile devices | 🔬 | No device here |
| 90 | Test on slow and unstable networks | 🔬 | No device here; the offline path is covered by unit tests |
| 91 | Analyze app size | ✅ | The "APK size budget" CI step records the built debug and release APK sizes in the run summary and fails over budget |
| 92 | Test with realistic large datasets | ✅ | Activity paging tested at the contract's page-depth cap; cursor and page fixtures |
| 93 | Load, stress and spike tests | — | Server-side |
| 94 | Long-duration soak testing | 🔬 | Not run |
| 95 | Measure real users with RUM | ✅ | No RUM SDK, by design: the app tracks nothing. The one number it keeps is the last cold-start time (`CrashGuard.recordStart`, shown in Settings → Share diagnostics), and it leaves the device only when the person shares it |
| 96 | Trace requests across services | — | Server-side (OpenTelemetry) |
| 97 | Monitor CPU, RAM, database and error rates | ✅ | Crash class and last start time are recorded locally (`CrashGuard`); Settings → Share diagnostics hands them to the share sheet. No upload, no account identifier in the payload |
| 98 | Test production or release builds | ✅ | CI runs `assembleRelease` on every push (`android.yml`) |
| 99 | Performance regression testing | ⚠️ | No benchmark or macrobenchmark module — a macrobenchmark needs a device/emulator to run and record, which this sandbox does not have. The measurement plan is in "Performance budget" |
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
| 39 | Error boundaries | ✅ | `CrashGuard` installs a default uncaught-exception handler that records the crash class, then hands on to Android's own handler (nothing swallowed). The next launch shows one line saying the app closed unexpectedly; a screen failure already falls back to its error state |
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
| 68 | Dev vs prod | ✅ | Debug uses `app.tab.aid.debug` and its own redirect scheme; release values are separate |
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
| 85 | Data export | ✅ | Settings → Export my data (`DataExport.build`) writes the account document, devices and activity (paged up to 1,000 rows, with `activity_truncated` when capped) as JSON and hands it to the share sheet |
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

## What the 2027-01-01 pass changed

- **18 (font subsetting):** the two Geist faces were subset to the glyphs the app and
  its six locale string files actually use; `tools/check-fonts.py` still verifies names,
  weights and the table directory.
- **66 / 67 (background work):** the alert worker now carries a `NetworkType.CONNECTED`
  constraint, so the system holds the run until there is a connection instead of waking
  the phone to fail.
- **69 / 73 (blocking work):** `NotificationMarker` reads and writes its cursor with
  suspend functions — no `runBlocking` on a worker thread.
- **86 (performance budgets):** the written budget below.

## Performance budget

| Measure | Budget | Checked by |
| --- | --- | --- |
| Release APK | ≤ 16 MB | CI "APK size budget" step (fails over budget); last measured 3.1 MB |
| Debug APK | ≤ 32 MB | Same step; last measured 22.2 MB |
| Cold start to first frame | ≤ 1.5 s on a mid-range device (Pixel 6a class) | Not measured in CI — needs a device |
| Frame time while scrolling Activity | p95 ≤ 16.7 ms | Not measured in CI — needs a device |
| Alert worker | one 25-entry page per 6 h, only while the switch is on, only on a network | `ActivityCheckWorker`, unit-tested scheduling constraints |

## What the 2027-01-01 (later) pass changed

- **39 (error boundaries):** `CrashGuard` — a default uncaught-exception handler that
  records the crash class and re-throws to Android's handler; the next launch shows the
  "closed unexpectedly" line.
- **85 (data export):** Settings → Export my data — profile, devices and activity as JSON
  in the share sheet.
- **95 / 97 (RUM, crash and performance monitoring):** kept tracking-free; the last
  cold-start time and the crash record are local and leave the device only through
  Settings → Share diagnostics.
- **Geist Mono removed:** the app sets two faces, CS Asena Pixel for headings and Geist
  Pixel for everything else (identifiers use Geist Pixel with tabular figures).

Still open, and each needs a device rather than a code change: baseline profiles (71),
a macrobenchmark (99), the before-and-after measurement (85, 100), low-end device and
slow-network runs (89, 90) and a soak test (94).

## Review against the "sign in with a code" spec (2027-01-01)

Checked line by line; the gaps found and closed in this pass:

- **Notification on approval (spec 4):** `SignInApprovedNotifier` posts "Sign-in approved,
  tap to continue" (channel `ace-signin`, `ic_stat_activity`, PendingIntent to
  `MainActivity`, auto-cancel) when a device sign-in lands and the app is not in front of
  the person (`AceForeground`, tracked in `AceIdApplication`'s activity callbacks). It is
  raised only when the poll actually succeeded — a code that expired, was denied or failed
  says nothing. `AppViewModel.resumeDeviceSignIn` calls it after a resumed approval;
  `AppViewModelTest` covers both the approved and the failed case.
- **Screen test (spec tests):** `DeviceCodeSheetTest` renders the sheet body (split out as
  `DeviceCodeSheetContent` so Robolectric does not need the modal sheet): the code is shown
  grouped as `ABCD-1234`, the countdown reads `m:ss` (`2:05` for 125 s), the copy button
  calls back, and an expired code offers "Get a new code" instead of the code.
- **Typography test (spec 9):** `DesignSystemTest.aHeadingDigitRendersInGeistPixel` asserts
  that `aceHeading("Your Ace ID 2")` sets the digit in `GeistPixelFamily` and leaves the
  words unsplit in the heading face.
- **Deviations kept, deliberately:** process death is survived through a DataStore record
  of the pending authorization (`DeviceAuthorizationStore`) rather than a
  `SavedStateHandle` — it also covers the case where the process is killed while the sheet
  is closed; the expiry failure has its own `FailureKind.CodeExpired` with copy in six
  locales rather than being folded into an existing kind, because "that code has expired"
  is the one thing the person must be told to understand why the screen offers a new code.

Still unverified: the flow on a device against the live provider — no device here.
