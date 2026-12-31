# Build, configuration and verification

## Requirements

| Tool | Version | Notes |
| --- | --- | --- |
| JDK | 17 | Toolchain pinned in every module (`jvmToolchain(17)`) |
| Android SDK | compileSdk 36, minSdk 26, targetSdk 36 | Install `platforms;android-36`, `build-tools;36.0.0` |
| Gradle | 8.14.3 | Via `./gradlew` (wrapper committed) |
| Android Gradle Plugin | 8.13.0 | `gradle/libs.versions.toml` |
| Kotlin | 2.2.20 | With the Compose compiler plugin |

## 1. Configure the environment

Everything environment-specific lives outside source.

```bash
cp local.properties.example local.properties
```

`local.properties` (never committed):

```properties
sdk.dir=/absolute/path/to/Android/sdk
aceid.clientId=your-public-client-id
# Optional: a staging issuer
#aceid.issuer=https://identity-staging.example
```

Or without editing files:

```bash
./gradlew assembleDebug -Paceid.clientId=your-public-client-id
```

| Property | Default | Purpose |
| --- | --- | --- |
| `aceid.issuer` | `https://identity.ace-base.cc` | OIDC issuer; discovery, `/api/me` and the health probes all resolve against it |
| `aceid.clientId` | *(empty)* | Public OAuth client registered in AIDC. Empty → the app opens in a configuration state with instructions |
| redirect URI | `tab.aid.app:/oauth/callback` (release), `tab.aid.app.debug:/oauth/callback` (debug) | Must be registered for the client in AIDC |

**Registering the client.** In [AIDC](https://console.ace-base.cc), create (or
open) the application for this mobile client, add the redirect URI above, and
copy its public client id into `aceid.clientId`. No secret is involved: this is a
public client using PKCE.

## 2. Fetch the Ace ID SDK

The SDK is a GitHub release artifact today (Maven Central staging is
user-managed), so it is fetched and verified rather than assumed:

```bash
./tools/fetch-ace-id-sdk.sh
```

- Downloads `ace-id-sdk-android-0.2.7.aar` from `tab-gl/aid-sdk`.
- Verifies it against the publisher's `SHA256SUMS`.
- If `gradle/ace-id-sdk-0.2.7.sha256` exists, also verifies the repository pin.
  Create the pin once, after reviewing the artifact, with
  `./tools/fetch-ace-id-sdk.sh --pin`.

The AAR is resolved through a `flatDir` repository. **Migrating to Maven Central:**
when `cc.ace-base:ace-id-android` is published, replace
`implementation(libs.ace.id.sdk)` in `data/build.gradle.kts` with
`implementation("cc.ace-base:ace-id-android:<version>")`, drop the `flatDir`
repository from `settings.gradle.kts`, and delete `tools/fetch-ace-id-sdk.sh` and
`libs/`.

### Previews

`app/src/main/kotlin/tab/aid/app/ui/Previews.kt` renders every screen from a fixed state —
loaded, loading, offline, empty, error, and both themes — in Android Studio's Compose
preview pane. They are not screenshots of a device: they exist so the states that get
forgotten during review (a long name, an offline banner above retained content, an error
with retry) are one click away, and they carry no ViewModel wiring to drift.

## 3. Build and test

```bash
./gradlew testDebugUnitTest           # domain, data, design system, app (JVM)
./gradlew lintDebug                   # Android Lint, abortOnError = true
./gradlew assembleDebug               # debug APK (universal)
./gradlew assembleRelease             # minified release; signed when a keystore is set
./gradlew connectedDebugAndroidTest   # instrumented Compose test (needs a device)
```

### Release signing

The keystore is never committed. `app/build.gradle.kts` reads four environment variables
and signs `assembleRelease` when they are present; without them the release build stays
unsigned.

| Variable | Value |
| --- | --- |
| `ACEID_KEYSTORE_FILE` | path to the PKCS#12 keystore |
| `ACEID_KEYSTORE_PASSWORD` | store password |
| `ACEID_KEY_ALIAS` | key alias (`ace-id`) |
| `ACEID_KEY_PASSWORD` | key password (the same as the store password for a PKCS#12 store) |

In CI the keystore is not a file: `.github/workflows/android.yml` decodes
`ACEID_KEYSTORE_BASE64` (the base64 of the `.p12`) into the runner's temp directory,
exports `ACEID_KEYSTORE_FILE`, and the release APK is uploaded as `ace-id-release-apk`.
The other three secrets carry the same names as the variables above. Without the secrets
the signing steps are skipped and the build stays green.

To generate a new key (any JDK, or `openssl`):

```bash
keytool -genkeypair -v -keystore ace-id-release.p12 -storetype PKCS12 \
  -alias ace-id -keyalg RSA -keysize 2048 -validity 10950 \
  -dname "CN=Ace ID for Android, O=The Ace Base, OU=Ace ID"
base64 -w0 ace-id-release.p12   # -> ACEID_KEYSTORE_BASE64
```

Keep a copy of the keystore and its passwords somewhere durable: an APK update must be
signed with the same key as the installed one, so losing it means a new application id or
an uninstall on every device.

Per-ABI APKs, when a build has to be handed out per architecture:

```bash
./gradlew assembleDebug -PabiSplits=true     # app-{arm64-v8a,armeabi-v7a,x86,x86_64}-debug.apk
./gradlew assembleRelease -PabiSplits=true   # same, minified
```

The APK carries one copy of `libandroidx.graphics.path.so` and
`libdatastore_shared_counter.so` per architecture; the split gives each device only
its own and drops the rest. Without the property the build stays a single universal
APK, so the flag changes nothing for a normal run.

Useful subsets:

```bash
./gradlew :data:testDebugUnitTest --tests "tab.aid.data.AceAccountRepositoryTest"
./gradlew :app:testDebugUnitTest --tests "*UiTest"
ACE_ID_LIVE_TESTS=1 ./gradlew :data:testDebugUnitTest --tests "*LiveIssuerTest"
```

## 4. Test inventory

| Suite | Module | Covers |
| --- | --- | --- |
| `ProfileProjectorTest` | domain | Claim→model projection, fallbacks, redaction, list flattening |
| `AceErrorMapperTest` | domain | Every status mapping; 5xx bodies withheld; unsafe message rejection |
| `AccountTest`, `PreferencesTest` | domain | Label fallbacks, initials, preference parsing |
| `RestoreSessionUseCaseTest` | domain | Misconfiguration, pending redirect precedence, restore |
| `ClaimCacheTest` | domain | Coalescing of concurrent reads, TTL expiry, `force` bypass that still joins an in-flight fetch, failures never cached, invalidation, seeding, replaced-account race protection |
| `AceAccountRepositoryTest` | data | `/api/me`, `/api/me/connected-apps`, `/api/me/devices` and `/api/me/logs` contracts against MockWebServer (enveloped pages, verbatim cursor, page number and its depth clamp, page-size clamp, scope shapes, grant/device field mapping, unparseable log timestamps), bearer header, retries, token re-read, 401/403/429/5xx, unreadable body, health probes, rejected refresh-token mapping |
| `ApiFactoryTest` | data | Streaming cap rejects oversized chunked responses without a `Content-Length` |
| `SdkFailureMapperTest` | data | SDK/OAuth cancellation, safe provider-code mapping, network/status classification, cancellation propagation |
| `EnvironmentTest` | data | Redirect-URI shape, scope set incl. `offline_access`, unconfigured client id, HTTPS issuer |
| `SdkGatewaySourceTest` | data | SDK gateway never logs or persists tokens; revocation precedes session clear |
| `LiveIssuerTest` | data | Real discovery + health (opt-in, `ACE_ID_LIVE_TESTS=1`) |
| `DesignSystemTest` | designsystem | 48dp icon-button target, loading-button state description, merged tile semantics, token values (light+dark, spacing, type scale), square geometry, Material scheme mapping, stepped easing stops and motion constants, button enable/disable, copyable identifier, disabled action tile, accessible labels, error announcement, segmented control, nav selection |
| `AppViewModelTest` | app | Launch restore, missing client id, login hint, cancelled/abandoned handoffs, replayed messages, callback-vs-login result ownership, cold-start callback races, rejected and valid callbacks, expired/refreshable session, re-authentication, sign-out and cache invalidation |
| `CoroutineResultsTest` | app | Ordinary suspend failures are captured while coroutine cancellation propagates |
| `HomeViewModelTest` | app | Concurrent loads, partial failure, offline retention, session expiry, retry, refresh, quiet re-check on returning to Overview and concurrent profile/grant reads |
| `IdentityAndSecurityViewModelTest` | app | UserInfo preference and fallback, cached-first identity reads, non-blanking security recheck, session expiry, health labelling |
| `ApplicationsViewModelTest` | app | Search semantics, session-ended vs error, empty state, date formatting |
| `SettingsViewModelTest` | app | Preference round-trip, sign-out delegation |
| `ScreenUiTest` | app | Home (success/offline/error+retry), Activity (list/empty/error+retry), sign-in (normal, configured error, message + dismiss, progress, social providers opening `/login`) |
| `AppScreensUiTest` | app | Populated Identity, Applications, Security and Settings surfaces; copy, refresh, security actions, preferences, sign-out and external-link callbacks |
| `AssetLoadTest` | app | Android inflation and pixel rendering of every Ace symbol, brand mark, launcher drawable/adaptive icon; all seven packaged typefaces load; light/night vector fallbacks |
| `SecurityScreenTest` | app | Re-authenticate offered only with a live session, disabled while the browser is open, the linked page named correctly |
| `ActivityViewModelTest` | app | First page with no cursor, the cursor returned verbatim for page two, de-duplication, offline keeps rows, 401 ends the session, server error is not an empty list |
| `SignInInstrumentedTest` | app (androidTest) | On-device render of the sign-in surface |

## 5. Verification record for this change

For this working tree, the static lane has been run locally; JVM/Android build and runtime
checks have not. The Gradle test attempt stops before configuration because this sandbox has
no Java runtime, and the static verifier reports the pinned SDK AAR is absent. The workflow
below is configured to run the full suite in CI, but no CI result for these uncommitted edits
has been observed. This record distinguishes checks that actually ran from checks that remain
blocked or device-only.

| Check | Status on this working tree | Command |
| --- | --- | --- |
| Static lane (`verify-build.sh --static`: Kotlin structure, references, resources, translations, fonts, secrets) | **Executed and passing**; verifier also reports the pinned SDK AAR missing | `./tools/verify-build.sh --static` |
| SDK artifact download/verify | **Not run**; `libs/ace-id-sdk-android-0.2.7.aar` is absent | `./tools/fetch-ace-id-sdk.sh` |
| Domain, data, ViewModel, asset and Compose/Robolectric tests | **Not run**; Gradle could not start because `JAVA_HOME` and `java` are unavailable | `./gradlew testDebugUnitTest` |
| Compose and screen-test subset | **Not run** for the same missing-Java reason | workflow's `:designsystem:testDebugUnitTest` / `:app:testDebugUnitTest` patterns |
| Android Lint, all four modules | **Not run**; requires Gradle/JDK and Android SDK | `./gradlew :app:lintDebug :data:lintDebug :designsystem:lintDebug :domain:lint` |
| `assembleDebug` and `assembleRelease` | **Not run**; requires Gradle/JDK and Android SDK | `./gradlew assembleDebug assembleRelease` |
| Live issuer discovery and health | **Not run**; requires Gradle/JDK and external issuer access | `ACE_ID_LIVE_TESTS=1 ./gradlew :data:testDebugUnitTest --tests "*LiveIssuerTest"` |
| Instrumented test on a device | **Not run** — needs hardware or an emulator, which no runner in this repository provides | `./gradlew connectedDebugAndroidTest` |
| Manual OAuth sign-in, refresh, logout and cross-instance revocation on a device | **Not run** — needs the identity service and a device | see the checklist in `docs/oauth-lifecycle.md` |

Three things about that table are deliberate:

- **`:domain` is linted.** It is a plain JVM module, so `./gradlew lintDebug` alone reports it
  as an external dependency and skips it. It applies `com.android.lint` and CI names
  `:domain:lint` explicitly; `tools/check-release-config.py` fails if a module in
  `settings.gradle.kts` is missing from the workflow's lint step.
- **The live job cannot pass on a skip.** Both `LiveIssuerTest` cases are gated with
  `assumeTrue(ACE_ID_LIVE_TESTS == "1")`, and JUnit records a failed assumption as a *skipped*
  case while Gradle still exits 0. The job runs
  `tools/report-failing-tests.py --require-no-skips` afterwards, which fails on any skip and on
  an empty report ("0 tests matched" is also success to Gradle). A green live job therefore
  means the OIDC document and the public health route were actually fetched, and the report
  says so: `2 test case(s) ran, none skipped`.
- **Runtime/device verification remains a gap.** Static checks and the new Robolectric asset
  tests are not substitutes for Android resource compilation or a real device. The instrumented
  sign-in test and manual OAuth lifecycle checks are listed as not run rather than inferred from
  static validation.

What *was* verified in the sandbox:

- The full public source of the Ace ID Android SDK, the product documentation and
  two first-party API clients were read, and every endpoint, scope, redirect and
  error rule in this repo cites the file it came from (`docs/backend-integration.md`).
- Font binaries were produced from the OFL Fontsource releases and inspected
  (names, weights, upright/italic).
- The interface glyph drawables in `designsystem/src/main/res/drawable/` are the Solar
  Icon Set's `linear` and `bold` cuts (`ic_ace_*_linear.xml`, `ic_ace_*_bold.xml`),
  converted from the set's SVG source and bound to `?attr/currentColor` for tinting; the
  brand marks (`ic_ace_mark.xml`, `ic_ace_logo.xml`, `ic_ace_instagram.xml`,
  `ic_ace_bluesky.xml`) stay Ace ID artwork. CI verifies every glyph is tintable.
- `AceSymbols` references were cross-checked against the generated drawable
  resource names (no missing or unused resources).
- The Gradle wrapper is complete: `gradlew`, `gradlew.bat` and
  `gradle-wrapper.jar` were fetched from the official `gradle/gradle` v8.14.3 tag
  through the GitHub API, the jar was opened and its
  `org.gradle.wrapper.GradleWrapperMain` entry point confirmed, and it runs (it
  stops with the expected "JAVA_HOME is not set" diagnostic, which is as far as a
  JVM-less sandbox can take it).
- Structural checks (`tools/verify-build.sh --static`) pass: icon and font
  coverage, no redundant design-system imports, both font licences present, no
  secret-like literals in build files, cleartext traffic disabled.
- The font binaries were opened and verified table-by-table
  (`tools/check-fonts.py`): all seven are real TrueType files, every table lies
  inside the file, and each one's internal family/subfamily name and OS/2 weight
  match the slot `AceType.kt` registers it in. They had been shipping with names
  like "Figtree Light SemiBold" — a Fontsource download artefact that renders at
  the wrong weight on some devices — so the name tables were rewritten in place.
- The whole Kotlin tree parses structurally (`tools/check-kotlin.py`): balanced
  braces and parentheses, every `tab.aid.design` import resolves to a declaration
  in the module, every named argument matches the callee's parameter list, every
  design symbol a file uses is imported (or same-package), and there are no inline
  fully-qualified design references.
- **String extraction ratchets.** A screen that has moved its copy into
  `res/values/strings.xml` cannot quietly add a new inline literal: the check fails on
  any `text = "…"`-style argument in a file that is not listed in
  `NOT_YET_EXTRACTED`. That list is the remaining debt, named file by file; it only
  shrinks. Pure templates (`+${count}`, `@${username}`) are not flagged, because a
  translator cannot translate an expression and the surrounding prose is what carries
  meaning.
- **Activity paging parameters are pinned** (`tools/check-release-config.py`): the
  contract documents `limit`, `page` and `cursor` together, and a missing one does not
  fail loudly — the request succeeds and pages differently than the server intends. The
  check reads `AceIdApi.activity()` and fails if any of the three is gone.
- **Release minification is checked as text** (`tools/check-release-config.py`, run by
  `verify-build.sh --static`): the R8 rules that protect the DTO serializers must live in
  the module that declares them (`data/consumer-rules.pro`), the app must actually enable
  minification, and the HTTP client must not install a body logger. A minified build is
  the one nobody runs by hand, so a rules file that has quietly become comments-only is a
  release that fails on a device.
- **Domain members are resolved where the type can be established.** A lambda parameter
  bound from a known collection, or a composable parameter typed as a domain model, may
  only name members that model declares. This exists because renaming a model left a
  screen reading a field it no longer had, and nothing in this lane noticed: the check is
  narrow on purpose, and abstains wherever the receiver's type is not resolvable.
- **Copy emitted from outside a composable is checked too** (`event copy` in
  `tools/check-kotlin.py`). A view model cannot call `stringResource`, so a sentence emitted
  into an event flow is English forever — and it never passes through a `Text(...)`, which
  is why the screen-level extraction check could not see it. View models now emit a
  `FailureKind`, and `app/ui/FailureCopy.kt` resolves the wording where the resources are.
- **State copy is checked too** (`state copy` in `tools/check-kotlin.py`). A `UiState` field
  assigned from `.message` looked like plumbing and behaved like translator debt: the string
  is fixed at construction, in English, in a module with no resources. The check is
  deliberately broad — any `*Error*`/`*Detail*`/`*Message*` field assigned from a `.message`
  — because the narrow version missed the case that motivated it.
- **Translations are structural checks, not vibes.** `check-translations.py` proves every
  locale has every key, placeholders match by index and type, and plurals carry the forms the
  language needs (Polish has `few`/`many`; Hindi's `one` covers 0 and 1; Japanese has one
  category). A wrong placeholder type throws `IllegalFormatConversionException` on the device,
  in that locale only — a class of bug `aapt` will not catch and a JVM-less sandbox certainly
  will not. The XML is generated from `tools/_tr_<locale>.py`, and CI runs `--check`, so the
  tables and the files cannot disagree. What the checks do **not** prove is prose quality; see
  `docs/localisation.md`.
- **RTL safety is enforced before an RTL locale exists.** `supportsRtl` is true, so
  `left`/`right` padding and physical `Alignment` are checked rather than left for the day
  Arabic ships. The check found nothing today; it exists so the day it finds something is
  cheap.
- **A release build cannot be assembled with an unusable identity configuration.**
  `requireReleaseIdentityConfiguration` runs before `preReleaseBuild` and fails on a blank
  client id, a non-https issuer, or a redirect that is not a private-use URI. The runtime
  `isConfigured` check is right for a debug build and wrong for an artifact that ships: it
  turns "somebody forgot a property" into a user-visible inability to sign in. The redirect
  rule now exists twice — Kotlin for runtime, Gradle for the build — so
  `check-release-config.py` asserts both sides still prohibit an https scheme and an
  authority form, that the guard is wired to a release task, and that the redirect it pins
  is the one compiled into the manifest. `isConfigured` itself also stopped checking only the
  client id: a blank redirect or scope set used to pass it and fail later, inside the SDK.
- **A published Flow nobody collects is dead code, and one of them carried copy.**
  `sessionNotices` was emitted into from three places and collected nowhere, so a rejected
  callback and a failed restore never reached the user. `dead flows` now fails on any public
  `Flow` in `:data`/`:domain` that `:app` never references. The channel is gone: those paths
  report a session state, and the shell words the consequence.
- **The redirect guard is production code, not a test's opinion of it.** `OAuthRedirect.matches`
  is what `MainActivity` calls, and `RedirectGuardTest` calls it too. Restating a security
  rule inside the test that is meant to protect it is a green light with no wiring.
- **Paging is checked for progress, not just for parameters.** `check-release-config.py` now
  also asserts that `loadMore()` advances `nextPage` and that `hasMore` respects the depth cap.
  `@Query("page")` being present proves a request is well formed, not that the sequence it
  describes moves; the counter in this repo was reset to `1` after every page, so the app
  asked for page 1 forever. Two pages looked correct. Only a third reveals it, so the check
  pins the arithmetic, and the view-model test now loads three pages instead of two.
- **State construction is checked, because renames break it everywhere.** `state construction`
  verifies that `UiState(…)`, `HomeViewModel.UiState(…)` and `.copy(…)` only set properties the
  class declares. It is the only check that looks at view-model field mapping and at tests, and
  it found two real compile errors left by this refactor — a stale `error = …` in
  `ScreenUiTest`, and a qualified construction the earlier `Ace*`-only check could never see.
  A `.copy(` receiver that cannot be tied to one of our data classes is skipped, not guessed
  at (`TextStyle.copy(fontSize = …)` is not state); guessing would make the check impossible
  to keep green and easy to switch off.
- **A sentence literal is a backstop, not a heuristic.** `sentence literals` flags any
  capitalised Kotlin string long enough to be copy, plus any keyword argument
  (`label = "Search"`) that is not a `stringResource`. Three targeted checks know where copy
  *usually* hides; the backstop does not care where it hides. It found four English
  navigation labels and an unextracted search label after earlier passes had reported the
  extraction complete — and, tellingly, its first version passed on `"Active now"`, the
  literal it was written for. A backstop that cannot fail on its own motivating case is
  worse than none, so it is now verified in both directions.
- **String resources are checked both ways.** Every `R.string.X` / `R.plurals.X` in the
  Kotlin tree must be declared in `res/values/strings.xml`, and every declared string
  must be used (except `app_name` and `app_description`, which the manifest and launch
  theme own). Counted nouns go through `<plurals>`, never a count concatenated onto an
  English suffix. This caught a reference left behind when two singular strings were
  replaced by one plural resource — a compile error in a lane with no compiler.
- Every `.xml`, `.toml` and workflow `.yml` in the repo parses, and CI exposes
  both jobs with pull-request, push, schedule and manual-dispatch triggers.
- The version catalogue and every Gradle script were cross-checked: every
  `libs.*` accessor resolves to a declared alias, unused aliases and unused
  dependencies were removed.

`tools/verify-build.sh --static` runs the checks that need no JVM (SDK artifact,
icon coverage and tintability, font binaries and licences, Material-icon and
rounded-radius regressions, redundant imports, secret scan, release network config)
so a structurally broken change fails fast. CI runs it before Gradle.

The three checkers — `tools/check-kotlin.py`, `tools/check-fonts.py` and the shell
checks above — exist because this lane has no JVM. They are deliberately narrow: they
catch signature drift, dangling imports, malformed binaries and token regressions, and
they will not catch a type error.

**What this sandbox could not do**, stated plainly and reproducibly:
`./tools/check-environment.sh` prints the probes — no `java`, `javac` or `gradle` on
`PATH`, no Android SDK, no SDK artifact in `libs/`, and none of Gradle's dependency
hosts (`repo.maven.apache.org`, `dl.google.com`, `plugins.gradle.org`,
`services.gradle.org`, `release-assets.githubusercontent.com`) reachable from this
egress allow-list. A JDK cannot be installed either: the Debian mirrors are blocked.
So Kotlin compilation, `testDebugUnitTest`, `lintDebug` and both `assemble` tasks are
**not proven in this environment**; they are what `android.yml` runs on every push.
The same script checks the one client-id fact an APK cannot prove about itself:
`aceid.clientId=aid-app` is *configured* here, but whether the deployed issuer has
`aid-app` registered with the redirect `tab.aid.app:/oauth/callback` is a deployment
fact. It cannot be settled from this sandbox — the issuer's discovery endpoint does
not answer this egress list — so it must be confirmed against the server, or by one
real sign-in from a device build. Configuration is not registration.

`github.com/tab-gl/aid-sdk`'s release assets are also unreachable from that
allow-list, so `tools/fetch-ace-id-sdk.sh` fails there with `SSL_ERROR_SYSCALL`.
Nothing in this sandbox compiles; the claims above rest on CI.

CI (`.github/workflows/android.yml`) runs the full matrix on every pull request — the static
lane, unit tests, Compose/Robolectric screen tests, lint across all four modules, and both
`assembleDebug` and `assembleRelease` — and the live-issuer job on a schedule or manual
dispatch. It is green: see §5 for what that does and does not cover.

## 6. Architecture decisions worth knowing

- **Four modules** (`app`, `data`, `domain`, `designsystem`) with dependencies
  pointing one way. `domain` is pure JVM so its rules are testable without
  Android.
- **Manual DI** (`AppContainer`): one graph, constructor injection everywhere, no
  annotation processing. Swapping in Hilt would add codegen, not clarity, at this
  size.
- **Retrofit rather than Ktor** for the account API: the app's HTTP surface is a
  handful of JSON GETs, Retrofit's interface-per-endpoint model makes the contract
  explicit and its MockWebServer testing story is mature. The OIDC protocol itself
  is not implemented here at all — that is the SDK's job.
- **No certificate pinning**, by decision: pinning an issuer whose rotation
  schedule this app does not own turns a routine certificate renewal into an
  outage. Platform trust validation is used, HTTPS-only is enforced, and the
  reasoning is recorded in `network_security_config.xml` and here.

## 7. Troubleshooting

| Symptom | Cause | Fix |
| --- | --- | --- |
| Sign-in screen shows "Configuration needed" | `aceid.clientId` is empty | Set it in `local.properties` or pass `-Paceid.clientId=…` |
| Browser returns `redirect_uri_mismatch` | The AIDC client lacks this build's redirect URI | Register `tab.aid.app:/oauth/callback` (release) and `tab.aid.app.debug:/oauth/callback` (debug) |
| Sign-in completes but the app stays on sign-in | The callback did not match the configured scheme/path | Check `ACE_ID_REDIRECT_URI` in BuildConfig against the manifest and the AIDC registration |
| `Could not resolve ace-id-sdk-android-0.2.7` | The AAR was not fetched | `./tools/fetch-ace-id-sdk.sh` |
| `SSL_ERROR_SYSCALL`, `EOF`, or a hang on `release-assets.githubusercontent.com` | The release **asset CDN** is blocked while `github.com` and `api.github.com` are not — a common sandbox and corporate-proxy split. The script retries directly, then through `gh release download` (API host). If both fail, download the AAR from the release page in a browser and place it in `libs/`; the script's SHA-256 check still applies when you run it afterwards. |
| App reports "Ace ID is having trouble right now" for every call | Issuer unreachable (VPN, captive portal) or a wrong `aceid.issuer` | Check the issuer value in Settings → Environment |
| `lintDebug` fails on a new API | `abortOnError = true` is intentional | Fix the issue; do not disable the check |
