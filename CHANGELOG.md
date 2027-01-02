# Changelog

All notable changes to Ace ID for Android. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[Semantic Versioning](https://semver.org/).

## Unreleased — pull to refresh, alerts open Activity

- Debug builds log main-thread I/O and leaked objects (StrictMode); release is unchanged.
- Pull to refresh on Overview, Identity, Security, Applications and Activity.
- Tapping a sign-in alert opens Activity instead of Overview.

## Unreleased — Material 3 Expressive shell, Developer mode

- Profile headers show the picture and username, with the ID below in small copyable type.
- Fixed: name, picture and ID were empty because `/api/me` sends `display_name`, `avatar_url` and `id`.
- Developer mode (off by default) hides IDs tables, diagnostics, environment details and Webhooks.
- New read-only pages: Sign-in methods, Trusted browsers, Webhooks.
- The scan button is a labelled FAB that collapses on scroll; the graph paper is gone.
- Headings set glyphs CS Asena lacks in Geist Mono.
- Editing a birth date or year rejects impossible or future values.

## Unreleased — scan a sign-in, and a shell without the bars

- **Scan a sign-in.** A floating scan button opens the camera; the QR code the Ace ID
  website shows for a sign-in is read, the six-digit number beside it is typed, and the
  sign-in is approved or denied (`POST /api/login/qr/approve` / `reject`, with the app's
  bearer token). Camera permission is asked for when the scanner opens, and the camera is
  only ever used to read the code. New: `ScanScreen`, `ScanViewModel`, `LoginApprovalOutcome`,
  `AccountRepository.approveLoginApproval` / `denyLoginApproval`, CameraX 1.7.0 and ZXing core.
- **The bars are gone.** The capsule behind the navigation items and the disc behind the
  settings gear are removed; the items and the gear float over the page, and only the
  selected destination keeps its pill indicator. The scan button is the one surface that
  keeps a liquid-glass body, now with the library's own recipe (vibrancy, blur 8dp,
  lens 24dp, highlight, shadow) so the page behind bends through its rim.
- **Gooey motion.** Buttons, the icon buttons, the back button and the scan button squash
  under the finger and spring back through their rest size (`aceSquash`); the four Home
  cards settle in one after another (`aceStagger`); page transitions are springs now —
  the incoming page rises 24dp and swells from 94%, the outgoing one lifts and grows.
- **Plain language.** The copy is rewritten for the people who use the app: no probes,
  tokens, scopes, claims or "sensitive metadata" on screen — "Working normally", "Where
  you're signed in", "Apps that use your Ace ID", "Your details". All five translations
  regenerated.

## Unreleased — the code sign-in reviewed against its spec

- **"Sign-in approved, tap to continue"**: a device sign-in that lands while the app is in
  the background posts a notification (`SignInApprovedNotifier`, channel `ace-signin`,
  opened on `MainActivity`); in front of the person it does not (`AceForeground`, tracked
  from `AceIdApplication`'s activity callbacks). Only a poll that actually signed in raises
  it.
- **Tests the spec asked for**: `DeviceCodeSheetTest` (code grouped `ABCD-1234`, countdown
  `2:05`, copy button, expired state) over the new `DeviceCodeSheetContent`, and
  `DesignSystemTest.aHeadingDigitRendersInGeistPixel` (the digit of a heading is set in
  Geist Pixel); `AppViewModelTest` covers a resumed device sign-in notifying once and a
  failed one not notifying.
- Two new strings in six locales (through the translation tables).

## Unreleased — hero at the top, a living ID card, no bar where glass cannot blur

- **The Home hero sits at the top left** like every other screen's heading: the two
  clearance spacers are gone and the heading pads its end by the Settings disc's width
  instead, so it wraps before the disc rather than being pushed down the page.
- **The ID card is reactive**: `AceIdCard` tilts towards the pointer on its X/Y axes
  (3D layer, no recomposition), springs flat on exit, and flips on tap to a back face
  (mark, handle, Ace ID number, email, "Issued by Ace ID"); the face swaps at 90° so the
  back is never mirrored. Reduced motion flips instantly and does not tilt.
- **No bar where the glass cannot blur**: on API < 31 Prismal degrades to a flat white
  frost, which was the opaque pill behind the navigation, the Settings disc and the Scan
  button. `AceGlassSurface` now draws nothing there — the controls float on the page.
- The old `AccountCard` is replaced by `AceIdCard`; two new strings in six locales.

## Unreleased — the sign-in sheet, and the welcome tour

- **The ways to sign in, as a sheet** (`ui/signin/SignInSheet.kt`), the Credential
  Manager shape: when the automatic browser sign-in does not land — no session there, no
  browser, or the gate held it back — a bottom sheet offers Continue with Ace ID, Sign in
  with a code and Create an Ace ID, with the full sign-in screen still underneath. The
  app state carries it as `UiState.offerSignInSheet`, so the sheet appears only after the
  silent attempt has finished and never while one is running.
- **The welcome tour** (`ui/onboarding/`): the web account's four steps (welcome,
  protect, review, ready), swipeable, with page dots, Back, Next and Skip, written for
  the app's own sections (Identity, Security, Apps, Activity). `OnboardingStore` keeps
  the one-time flag; `OnboardingGate` wraps the signed-in shell and never flashes the
  tour for someone who has seen it.
- 37 new strings, translated in all five locales.

## Unreleased — silent sign-in from the browser's session

- **Launch signs in without a tap when the browser already has an Ace ID session.**
  `AppViewModel.signInSilently()` sends an authorization request with `prompt=none`; the
  provider answers in one redirect (a code with a session, `login_required` without), so
  the person lands signed in. A failed silent attempt says nothing — the sign-in screen
  is the answer — and `SilentSignInGate` (DataStore) rate-limits it to once per 12 hours
  and switches it off after an explicit sign-out, so signing out is not undone by the
  next launch finding the web session still open.

## Unreleased — the device sign-in survives a process death; the tab beat is the real one

- **A device sign-in no longer forgets the session.** The pending device authorization is
  persisted (`DeviceAuthorizationStore`, DataStore) when it is requested and cleared when
  the poll ends; the launch (`AppViewModel.resumeDeviceSignIn`) and the sheet
  (`DeviceCodeViewModel.start`) resume the poll instead of starting over, so an approval
  that lands while the app was killed still signs in. That was why a device sign-in
  looked like it "forgot the session": the provider had approved the code (consumed) and
  the app, restarted, showed the sign-in screen again.
- **The tab beat is hugeicons-animated's own**: the exact keyframes and timings of
  home-01 (0.85s hop), user (0.8s head bob), shield-02 (1s bounce) and grid-view (0.6s
  ripple) from enesgules/hugeicons-animated, and the **filled (bold) cut lands when the
  beat is over** — the icon animates as an outline and settles solid.

## Unreleased — sign-in no longer uses the SDK's pushed request (0.2.8 bug)

- **Browser sign-in works on SDK 0.2.8 again.** `AceIdSdkSessionRepository.signIn` starts
  the authorization with `pushedAuthorizationRequestEndpoint` cleared from the discovery
  configuration, so the request travels in the URL instead of a PAR push: the SDK's PAR
  URL omits `client_id`, which oidc-provider answers with `invalid_request` (the page
  says "missing something… such as PKCE"). The wait for the redirect is a deferred
  completed by `handleRedirect`, and `cancelSignIn` releases it. Revert to
  `sdk.login(activity, options)` once the pinned SDK carries the fix.

## Unreleased — Hugeicons, an animated tab, pills everywhere

- **Icons are Hugeicons now** (MIT) instead of the Solar Icon Set: all 40 `AceSymbols`
  glyphs regenerated from the set's SVG source into `ic_ace_*_linear.xml` (the set's own
  1.5 stroke) and `ic_ace_*_bold.xml` (same geometry at 2.2, the selected cut), still
  bound to `?attr/currentColor`. Brand marks (logo, Instagram, Bluesky) unchanged.
- **The current tab animates** — `NavBeat` keyframes on the selected bottom-bar icon,
  after hugeicons-animated's gestures: home squashes and hops, the person's head bobs,
  the shield bounces, the grid ripples. Reduced motion still rests.
- **Everything is round**: chips and fields are pills (50%), tiles 24dp, cards 28dp,
  sheets 32dp; buttons were already pills.

## Unreleased — PrismalAGSL replaces Kyant0 for the glass

- **Liquid glass is now styropyr0/PrismalAGSL** (`com.github.styropyr0:PrismalAGSL` 1.0.7,
  from JitPack — the last Android-only build; 1.0.8+ is Compose Multiplatform compiled for
  Java 25, which this JDK 17 toolchain cannot load) instead of `io.github.kyant0:backdrop`: `AceGlassSurface` uses
  `drawPrismalGlass` with the library's calibrated recipe (`prismalGlassEffects`: 8dp
  blur, vibrancy lift, 16dp/32dp AGSL lens) plus a specular rim and depth shadow; the
  backdrop half is `rememberPrismalGlassLayer` + `Modifier.prismalGlassLayer`. Same two
  surfaces (nav capsule, Settings disc, Scan FAB) and the same `AcePalette.glass` tint.
  JitPack is added to `settings.gradle.kts`, scoped to that group.

## Unreleased — the glass stops looking like a bar

- The liquid-glass tint dropped from 40% white to 8% (`AceColors.glass`, light) and from
  50% to 18% (dark): the navigation capsule and the Settings disc are carried by the
  refraction, rim highlight and shadow now, so they float over the page instead of
  reading as a white bar lying on it.

## Unreleased — the old redirect scheme stays registered

- The `aid-app` client keeps **both** redirect schemes: `app.tab.aid:/oauth/callback` +
  `app.tab.aid.debug:/oauth/callback` (the new package) and `tab.aid.app:/oauth/callback` +
  `tab.aid.app.debug:/oauth/callback` (a build installed before the rename). Without the
  old pair, a pre-rename build fails the authorize step with `invalid_request` — in the
  PAR flow oidc-provider reports an unregistered redirect URI as `invalid_request`, not
  `invalid_redirect_uri`.

## Unreleased — error boundary, data export, two faces

- **Geist Mono removed.** The app sets two faces only: CS Asena Pixel for headings and
  Geist Pixel for everything else (identifiers are Geist Pixel with tabular figures).
  `geist_mono.ttf` and its licence are gone; `AceTypeScale.Mono` is now
  `AceTypeScale.Identifier`.
- **Error boundary (39):** `CrashGuard` records a crash the previous run did not survive
  and the next launch says so once.
- **Export my data (85):** Settings → Export my data writes profile, devices and activity
  as JSON to the share sheet.
- **Diagnostics (95, 97):** Settings → Share diagnostics sends the last crash class and
  last cold-start time; nothing is uploaded and nothing identifies the account.

## Unreleased — checklist pass

- **Fonts subset** (performance checklist 18): Geist Pixel 843 KB → 644 KB, Geist Mono
  148 KB → 71 KB — Basic Latin, Latin-1/Extended-A, punctuation, currency and every
  glyph the six locale string files use.
- **Alert worker** requires a network (66/67) and its marker uses suspend reads (69/73).
- **Performance budget** written into `docs/checklist-audit.md` (86).

## Unreleased — the package is app.tab.aid

- **Application id `app.tab.aid`** (was `tab.aid.app`), debug `app.tab.aid.debug`: the
  Kotlin package of the app module, the namespace, the manifest's OAuth scheme
  (`app.tab.aid:` / `app.tab.aid.debug:`) and the redirect URIs
  (`app.tab.aid:/oauth/callback`) all moved with it. The library modules keep their
  `tab.aid.core` / `.data` / `.design` packages and the SDK stays `tab.aid.sdk`.
- **AIDC client `aid-app`** now has `redirect_uris = ["app.tab.aid:/oauth/callback",
  "app.tab.aid.debug:/oauth/callback"]` (the Ace ID Supabase project, `aceid_clients`).
  An installed 0.2.8-era build redirecting to the old scheme will be refused until it is
  updated.

## Unreleased — sign in with a code

- **Sign in with a code** (device authorization grant, RFC 8628) on SDK 0.2.8: a "Sign in
  with a code" action opens a sheet with the grouped code, a copy button, a countdown and
  an "Open in browser" action for `verification_uri_complete`; the sheet polls
  `pollDeviceToken` and lands on Home signed in. Dismissing the sheet leaves the poll
  running; only Cancel calls `cancelDeviceAuthorization()`.
- **SDK 0.2.8** pinned (`gradle/ace-id-sdk-0.2.8.sha256`); the `aid-app` client now allows
  the `device_code` grant (`docs/backend-integration.md`).
- **Typography**: glyphs CS Asena does not carry (digits, punctuation, non-Latin names) in
  a heading now fall back to Geist Pixel instead of Geist Mono; Geist Mono is kept for
  identifiers only.

## Unreleased — bug fixes

- Biometric app lock was bypassed on every launch: the gate unlocked before the preference loaded.
- GitHub / Microsoft / Discord buttons now start app sign-in instead of only opening the web login.
- Activity no longer retries a failed older page in a loop, and failures keep loaded rows.
- Applications no longer shows "no match" when offline, and a failed refresh keeps the list.
- Home's background refresh no longer hides an offline state or ignores an ended session.
- A failing sign-out reports an error instead of crashing.

## [Unreleased]

### Added

- **Profile data you can edit.** The Identity screen shows the identity service's own
  profile fields (display name, username, email, birth date, birth year, gender, timezone)
  and an **Edit profile** button opens a bottom sheet that saves them with `POST /api/me`.
  Only changed fields are sent; an empty edit closes without a request; a refusal (the
  username cooldown) keeps the sheet open with the failure named under the fields. The
  response is the same account document `GET /api/me` returns, so the saved values show
  at once, and the claim cache and the session projection are refreshed behind it.
  `Account.details: ProfileDetails`, `ProfileChange.between(before, after)`,
  `AccountRepository.updateProfile`, `MeResponse`'s profile fields,
  `AceIdApi.updateMe` and `AceAccountRepository.updateProfile` (single attempt, never
  retried — a POST is not idempotent).
- **`AceSheet`** — Material 3's `ModalBottomSheet` in the design system (rounded top,
  paper surface, hairline drag handle, skipped partial state).
- **Configs** — the Settings surface is titled Configs, matching the product's own tab.

### Changed

- The Identity details card and the Edit profile sheet resize with the theme's expressive
  spatial spring (`animateContentSize(AceMotion.spatial())`) when a value changes or an
  error notice arrives.
- **The graph-paper backdrop.** Every screen now sits on the landing hero's graph
  paper: 64dp cells in `lineSoft`, faded from the top, with the ink grid lighting up in a
  240dp circle around the pointer and the sheet drifting ±5dp as it moves
  (`Modifier.aceGraphPaper()`, `AceGraphPaper.kt`). It is drawn once behind the content
  in `AceBackdrop`, reads the pointer on the Initial pass so no gesture is consumed, and
  stays still when the system animations are off.
- **Checklist audit.** `docs/checklist-audit.md` reviews the app against the 100-point
  performance checklist and the 103 pre-shipping checks, with the status and the evidence
  for every row. Two gaps it named are fixed here: retry delays now carry up to 50%
  jitter, and Dependabot watches Gradle and GitHub Actions.
- **The interface icons are the Solar Icon Set.** The 39 interface glyphs in `AceSymbols`
  now ship Solar's `linear` and `bold` cuts (`ic_ace_*_linear.xml`, `ic_ace_*_bold.xml`,
  CC BY 4.0) in place of the product's traced `ic_ace_*.xml` glyphs; the logo, the
  fingerprint mark and the Instagram and Bluesky marks stay Ace ID artwork. `AceIcon`
  draws the linear cut by default and the bold cut with `filled = true`, and the bottom
  bar passes `filled = selected` so the current destination is bold. Solar is credited in
  `THIRD-PARTY-NOTICES.md` and `docs/design-system.md`.

### Fixed

- **The bottom bar showed only Home.** `ShortNavigationBar` divides `constraints.maxWidth`
  between its items and then constrains each item to the incoming `minWidth`; with
  `fillMaxWidth` on the bar itself, `minWidth == maxWidth`, so every item was forced to the
  full width and only the first was on screen. The width now sits on the container and the
  bar is measured with `minWidth = 0` — four equal items, asserted by a Robolectric test
  that renders the glass path.
- **The splash icon filled half the screen.** `windowSplashScreenAnimatedIcon` pointed at
  the adaptive launcher icon, whose mark is 56 of 108 units — drawn in the 288dp splash
  canvas and masked to the inner 192dp, that is ~150dp. A dedicated `ic_splash_icon` draws
  the mark at 0.155 (~98dp in the mask).
- **The liquid glass read as a flat white pill.** The surface tint was 72% white, which
  hid the blur and refraction behind it. The tint is 40% (dark: 50%), the lens is wider
  (18dp deep, 32dp bend) and the specular rim is 1.5dp.

### Changed

- **The app uses the product's own typefaces.** Geist Pixel (body) and the CS Asena Pixel
  demo cut (display headings), converted from the web's `public/fonts/*.woff2`, replacing
  Figtree and Instrument Serif. Geist Pixel is instanced at its default ELSH axis value
  (843 KB, down from 3.6 MB with the variation tables); heavier weights are synthesised,
  as the web's `font-weight: 750/800` does. Licences: `GEIST-PIXEL-OFL.txt` (SIL OFL 1.1)
  and `CS-ASENA-PIXEL.txt`.
- **The pixel-cut icons are the web's.** `check`, `chevron`, `instagram`, `link`, `refresh`
  and `swap` were redrawn from `public/js/ace-icons.js` `PIXEL` (HackerNoon Pixel Icon
  Library, MIT, viewBox 1 1 22 22); the traced set already matched the web path for path.
- **Screen transitions are the web's page transition:** 220 ms on
  `cubic-bezier(.22, 1, .36, 1)`, the new screen rising 8dp and fading in, the old one
  lifting 6dp and fading out (`@view-transition` in tokens.css).

### Added

- **Per-ABI APKs.** `-PabiSplits=true` builds one APK per architecture
  (`app-arm64-v8a-debug.apk`, `app-armeabi-v7a-debug.apk`, `app-x86-debug.apk`,
  `app-x86_64-debug.apk`) instead of the universal one, so a device is not handed the
  other three copies of the two native libraries the APK carries. A plain
  `assembleDebug` / `assembleRelease` still builds the universal APK.

### Changed

- **The design system now runs on Material 3 Expressive, in the monochrome palette.** The
  theme is Google's `MaterialExpressiveTheme` with `MotionScheme.expressive()` and the
  expressive shape scale (`AceShape.kt`: 8/12/16/24/28dp and a pill), and the hand-drawn
  controls are now the official components: `Button`, `OutlinedButton`, `OutlinedTextField`,
  `Switch`, `SingleChoiceSegmentedButtonRow`, `ListItem`, `TextButton` and the morphing
  `LoadingIndicator`. The Ace* signatures did not change, so the screens keep their shape
  while gaining the ripple, the state layers and the spring motion. The Material 3
  version moves to 1.5.0 (Compose BOM 2026.12.00), with Kotlin 2.4.21 and AGP 8.13.2.
- **The navigation bar and the Settings affordance are liquid glass.** They float over the
  content as `AceGlassSurface`s on Kyant0/AndroidLiquidGlass (`io.github.kyant0:backdrop`
  2.0.2): backdrop blur, edge refraction, a vibrancy lift and a specular rim, with the
  `ShortNavigationBar` inside the capsule. The shell records the content behind them with
  `rememberAceGlassBackdrop()`, and each effect is skipped on devices whose API level
  cannot run it.
- **Screen transitions use the expressive motion scheme**, and cards, chips, avatars and
  icon tiles take the rounded shapes (a card is 24dp, a chip is a pill, an avatar is a
  circle, the empty-state tile is `MaterialShapes.PixelCircle`). `AceSquareShape` is gone;
  the static lane now fails on a radius written outside `:designsystem`.

### Added

- **A real splash screen.** `androidx.core:core-splashscreen` 1.2.0 plus
  `Theme.AceId.Starting` (the Ace ID mark on the paper colour, `postSplashScreenTheme`
  → `Theme.AceId`), installed in `MainActivity` before `super.onCreate` and held while
  `AppViewModel.state.launching` is true, so the first frame is the sign-in screen or
  the app — never the blank window that used to sit between them.
- **Provider logos on the sign-in screen.** GitHub, Microsoft and Discord carry their own
  brand marks (`ic_provider_github`, `ic_provider_microsoft`, `ic_provider_discord`,
  paths from the product's `public/login.html`) instead of one shared globe glyph:
  `AceProvider` / `AceProviderLogo` in `:designsystem`, and `AceProviderButton` takes a
  provider. The marks are drawn with `Image`, not `Icon`, so Microsoft's four squares
  and Discord's blurple are not flattened by a tint; GitHub's mark follows the theme ink.

### Fixed

- **Sign-in failed with "Something went wrong. Try again." on a device.** The SDK opens the
  authorization endpoint with `CustomTabsIntent`, and the app never had `androidx.browser`
  on its runtime classpath: the SDK AAR is resolved from a `flatDir` repository, which
  carries no POM, so the SDK's own `implementation("androidx.browser:browser:1.10.0")` never
  arrives. The first sign-in threw `NoClassDefFoundError`, `SdkFailureMapper` had no case
  for it and returned the generic `Unknown` failure. The dependency is declared in `:data`
  now, and a `LinkageError` maps to `Configuration` ("not configured correctly for this
  build") rather than the generic banner, so the next missing class is diagnosable.
- **The launcher icon was clipped by round masks.** The adaptive-icon foreground was
  scaled to fill the 66dp safe zone (66.9dp tall) and sat 1.4dp off centre, so the
  launcher and the splash icon cut its corners. It is 0.235 instead of 0.2816 and centred
  at (54, 54): 49 x 56dp inside the safe zone.
- **The build could not resolve the Ace ID SDK.** `libs.versions.toml` still named
  `cc.ace-base:ace-id-sdk-android:0.2.5` while `tools/fetch-ace-id-sdk.sh` downloads and pins
  0.2.7, so `:data` failed at dependency resolution and CI had been red since the 0.2.7
  merge. The catalog now names 0.2.7, matching the fetch script and
  `gradle/ace-id-sdk-0.2.7.sha256`.
- **A failed account fetch could cancel the scope that started it.** `ClaimCache` ran its
  shared fetch as a `Deferred<Account>` that rethrew, so a network blip cancelled the parent
  job of whichever scope the cache was built on (a screen's scope, in the app). The deferred
  now carries a `Result<Account>`: the failure is rethrown only to the caller that awaited
  it, and cancellation still ends the job as cancelled.
- **Two initials tests asserted an older algorithm.** `AccountTest` expected "YA" for
  `yash@example.test` and "A" for a subject-only account; the implementation splits on
  `@` and `.` and takes the first letter of each of the first two parts ("YE"), and a
  one-word label takes its first two letters ("S"). The expectations now match the code.
- **Resource checks could not prove that packaged UI assets actually render.** The Android
  launch themes now provide light/dark `currentColor` values for the vector icon pack, and
  pixel-render tests use Robolectric's native graphics because its legacy vector shadow does
  not draw paths. The tests inflate and draw every Ace symbol and launcher icon plus load all
  bundled typefaces. Populated-state screen tests now exercise Identity, Applications, Security
  and Settings; Overview's independent background reads also run concurrently instead of
  serializing a profile check and a grants check.
- **Security fetched device records without displaying them.** The `/api/me/devices` card is now
  part of the screen, including its current, trusted/revoked, and last-seen details. It keeps the
  distinction between an unavailable list and a confirmed empty list.
- **A normal provider cancellation could show "Something went wrong" after returning to the app.**
  The SDK reports a callback failure through both `handleRedirect()` and its waiting `login()`
  call. The app now gives the callback one owner, maps safe OAuth/network codes to actionable
  localized messages, treats `access_denied` as an unfinished sign-in, maps rejected refresh
  tokens before an account request is sent, and propagates coroutine cancellation instead of
  converting it into an error. A malformed callback also leaves a pending authorization
  alone, and a cold-start callback can no longer be overwritten by the
  launch-time restore. The foreground timeout now waits for its full two-minute grace period;
  it no longer cancels a login just because discovery has not persisted the transaction yet.
- **The response-size limit did not apply to chunked bodies.** Unknown-length account responses
  now pass through a streaming byte cap as well as the early `Content-Length` check. This closes
  the path where a fast chunked response could exhaust the phone's heap despite the 512 KiB limit.
- **A generic SDK failure bypassed the device language.** The default placeholder is now carried
  as a failure kind and resolved from localized resources, while provider text and protocol
  details remain untrusted and are never shown verbatim.
- **An account switch could erase the cache entry it just installed.** A cancelled old fetch
  could reach its failure cleanup after `replace()` had stored the new person's claims. Cache
  mutations now share one lock and generation; invalidation detaches old work, and replacement
  cancels it without allowing stale cleanup to clear the new entry.
- **Sign-out could be followed by the account it was meant to drop.** `ClaimCache.invalidate()`
  dispatched its clear onto a background scope, so a read immediately afterwards — the next
  screen, or the next sign-in — could still be served the account that had just been dropped.
  It now clears synchronously. A fetch already in flight when the cache is invalidated no
  longer republishes its answer: it is returned to whoever asked and discarded, because it
  belongs to a session that has ended. Sign-in and the OAuth callback use a new `replace()`,
  which cancels any fetch for the previous account and stores the new one under the same
  lock, so an account switch cannot interleave with a fetch for the old account.
- **The overview read a field its model no longer has.** Moving the section from
  `AceApplication` to `ConnectedApp` left `app.description` in the row, which would not
  compile; the row now shows the client URI, or the granted scopes, or says that none were
  granted. `tools/check-kotlin.py` gained a check for this class of breakage: a receiver
  bound to a domain model may only name members that model declares.
- **The account API was calling routes the native contract does not define.** The app
  asked for `/me`, `/me/logs` and `/apps`, which belong to the legacy `/api/account`
  namespace the server rewrites for old clients only. `docs/backend-integration.md` — the
  guide written against the backend for native Bearer clients — defines `/api/me`,
  `/api/me/logs`, `/api/me/devices` and `/api/me/connected-apps`, and says new Android
  code must not depend on the legacy paths. Every call moved to the documented namespace.
- **"Applications" showed registrations, not grants.** `/apps` listed applications, with
  no relation to the signed-in account. `/api/me/connected-apps` returns
  `{ "connectedApps": [...] }`: the grants this account has allowed, each with `grantId`,
  `clientId`, `clientName`, `clientUri`, `scopes` and `expiresAt`. The screen now shows
  scopes and expiry — what was actually granted — and copies the client id and grant id
  separately, because they identify different things.
- **Activity never sent a page number.** The contract documents keyset paging with
  defaults of page `0` and limit `25`, a page depth capped at `500`, and *both* a `page`
  and a `cursor` in the request. The client sent only `limit` and `cursor`, and my own
  documentation described cursor-only paging — so the depth cap could never be honoured,
  because the server was never told which page it was serving. `page` now travels with the
  cursor, resets on refresh, and is clamped to the documented depth (page 499 is the last page
  under a cap of 500) before the request is made.
- **Activity paged by offset on a cursor endpoint.** `nextCursor` is opaque and is now
  sent back byte for byte alongside the page number; a missing cursor ends the log. Previously the app reconstructed
  an offset from page length, which skipped or repeated rows whenever the server served a
  different number of rows than requested. The requested page size is clamped to the
  guide's maximum of 100, so a clamped page cannot be mistaken for the end of the log.
- **Every request now states `Accept: application/json` and `Cache-Control: no-store`**
  in one interceptor, matching the guide's header contract and keeping account data out
  of any intermediary's cache.
- **Account deletion is linked, not offered.** `DELETE /api/me` requires a first-party
  browser session cookie that a native Bearer client never holds, so the settings row
  opens the browser flow and says why. Previously the row implied the app could do it.

### Fixed

- **The release build kept its serialization rules in the wrong module.**
  `data/consumer-rules.pro` was an empty placeholder while every kotlinx.serialization and
  Retrofit rule protecting `tab.aid.data.api.*` lived in `app/proguard-rules.pro`. That
  works only as long as the app module is the one being minified; R8 in any other
  consumer of `:data` would strip the generated serializers. The rules moved to the module
  that owns the classes, and `tools/check-release-config.py` now fails if that file becomes
  comments-only again, if the app stops enabling minification, or if the HTTP client
  begins logging bodies.

- **Every screen's error card showed an English sentence.** After the event flow was fixed,
  five `UiState` classes still stored `error = failure.message` and screens rendered that
  string. They now store a `FailureKind` plus the producer's detail where the kind carries
  one, and the screens call `failureMessage(kind, detail)`. This is the same bug as the
  snackbar one one layer down: a string decided where there are no resources. It also
  removes a duplicated sentence — the identity screen had its own copy of "Your session
  ended" that the shared copy already said.
- **The extraction was not finished, and the checks said it was.** Three English
  navigation labels, "Settings" as a content description, three provider brand names, "Search"
  as a field label, and the device "last seen" line — which built "Last seen 30 minutes ago"
  by concatenating a number onto an English unit, with no plural form for 1 minute or 1 day.
  Ages are now computed as minutes and worded by `pluralStringResource`; everything else came
  from `strings.xml`. A new `sentence literals` check is the backstop that found them.
- **Two calls the refactor broke, and no gate noticed.** The test suite still constructed
  `UiState(error = …)` and a preview still named the old field. The design-module named-argument
  check only ever saw `Ace*` composables, so a `UiState` rename was invisible to every static
  gate; it is a plain Kotlin compile error and would have failed the first real build. There is
  now a `state construction` check covering constructions, qualified constructions and `.copy()`
  in main and test sources.
- **The page counter never advanced.** The first attempt at the paging fix sent `page`, but
  `loadMore()` stored `nextPage = 1` after every successful page instead of one past the page
  it had just requested — so the second request asked for page 1 again, and every request
  after it. The two-page test in the suite could not tell the difference, which is why the
  bug survived a passing gate; the test now loads three pages, and the static check pins the
  arithmetic. `hasMore` also ignored the depth cap, so the list footer offered pages the app
  had decided not to request.
- **One language.** The app now ships English, Spanish, Hindi, German, French and Japanese:
  221 strings and 6 plurals each, generated from reviewable tables so the checks and the
  files cannot drift. `check-translations.py` enforces completeness, placeholder type and
  position, the plural forms each language actually needs, and apostrophe escaping. The
  translations themselves are a careful first draft, not a native review — the document says
  so rather than implying otherwise.
- **Configuration was checked at the wrong time, and not thoroughly.** `isConfigured` looked
  only at the client id and issuer, so a blank redirect or scope set passed and failed later
  inside the SDK, after a tap. It now checks every field the request needs and the shape of
  the redirect (private-use, no authority, not https). More importantly a *release* build now
  refuses to assemble without a working identity configuration — at runtime the graceful
  degradation is right, but shipping an app that cannot sign anyone in is not.
- **A rejected sign-in told nobody, and said the wrong thing when it did.** The session
  gateway published a `Flow<String>` of notices that no one collected, so a callback the SDK
  refused produced no visible outcome; the strings it carried were English sentences raised
  in a module with no resources, which is the same defect the copy pass removed elsewhere. It
  is deleted, the paths report session state instead, and a rejected callback now emits its
  own event and has its own wording — "something went wrong" is the wrong sentence
  immediately after someone finishes a sign-in. A `dead flows` check prevents a recurrence.
- **The redirect guard was tested against a copy of itself.** `RedirectGuardTest` restated
  the URI rule rather than calling it, so `MainActivity` could have drifted while the test
  stayed green. The rule is now `OAuthRedirect.matches`, called by both, and it newly refuses
  an authority form (`app.tab.aid://host/…`) and any path suffix — matches the old prefix
  logic would have made.
- **The error mapper invented four English sentences of its own.** The 400/409/422
  fallbacks and the 425 message were app copy living in `:domain`; the app never displays
  them (the profile-update paths that produce them are not implemented), so they would only
  have surfaced as an untranslatable string if those paths were ever added. They now fall
  back to the recognisable placeholder the UI replaces with its own wording, and 425 maps to
  `Timeout` because the client already retries that status — reaching the mapper means the
  wait is over.
- **Errors were English no matter the device language.** `AceFailure` carried a
  user-facing sentence, and `AppViewModel` emitted those sentences (plus seven of its own)
  straight into a snackbar. Nothing in the screen-level extraction pass could see them:
  they never pass through a `Text(...)`. `AceFailure` now exposes a `FailureKind`, the view
  model emits typed events (`Done`, `Failed(kind)`, `SignInAbandoned`, `Message`), and
  `app/ui/FailureCopy.kt` turns those into `stringResource` values at the one place that has
  resources. A configuration failure and a sanitised server message keep their own text,
  because those are instructions rather than generic errors. `tools/check-kotlin.py` gained
  an `event copy` check so a view model cannot start emitting sentences again.

### Added

- **`tools/check-environment.sh`** prints what this checkout can and cannot prove: the
  toolchain it finds, the SDK artifact, and whether each of Gradle's dependency hosts is
  reachable. The static lane's limits were previously a sentence in a document; now they
  are a command anyone can run.

### Changed

- **User-facing copy is moving into `res/values/strings.xml`.** The biometric app lock
  every screen is now extracted (`biometric_*`, `sign_in_*`, `home_*`, `activity_*`,
  `settings_*`, `apps_*`, `security_*`, `identity_*`, `failure_*`, `event_*`), and
  `tools/check-kotlin.py` now fails when a screen
  that has been extracted adds a new inline literal — otherwise the next English string
  added to a translated screen is the only line on it that does not follow the device
  language. Screens not yet extracted are listed by name in `NOT_YET_EXTRACTED`, so the
  every screen's copy lives in resources. Resource references are checked both
  ways as well, so a renamed string cannot leave a dangling reference for CI to find.
- **Overview said "Applications registered to your Ace ID will appear here."** That was
  true of the old `/apps` list and is false now that the section shows grants, so the
  empty state says what will actually appear: applications you allow to sign in, with
  the access you granted.

### Added

- **Security now shows the account's devices** — `GET /api/me/devices`, rendered as a
  Devices card: label, platform, a relative "last seen", and the server's own
  current/trusted/revoked flags. The guide names the envelope but not the entry fields,
  so each line is drawn only when the server sent it, and the card never infers a fact
  about a device. A failed read says the list is unavailable rather than "no devices",
  because those are different claims. Revocation is not offered: it is a step-up
  operation the app cannot complete, so the card says where it lives instead.

### Configured

- **OAuth client id `aid-app`** (redirect `app.tab.aid:/oauth/callback`), so a fresh
  checkout no longer starts in the configuration-error state. This is the client id the
  build **uses**; whether the deployed issuer has it registered with that redirect is a
  server fact the APK cannot check, and `tools/check-environment.sh` reports it as
  unproven rather than folding it into the same claim.

## [1.0.0] — 2026-12-07

### Fixed before release

- **Activity could always look empty.** The log endpoint had no published schema, and the
  client only understood a bare JSON array. A paginated envelope
  (`{"logs": …, "next_offset": …}`) would have deserialised into an empty screen with no
  error. Both shapes are now accepted, and page termination reads `next_offset`, then
  `has_more`, then a page-size heuristic instead of assuming a fixed page length.
- **The haptics preference did nothing.** Nothing in the UI read it. It now gates a real
  `LocalHaptics`, which ticks on copy and confirms on sign-in.
- **Abandoning the browser left the sign-in button waiting forever.** Pressing Back out of
  the Custom Tab without finishing left `signingIn` true and the primary button on
  "Waiting for Ace ID…", ignoring taps for the life of the process. Returning to the
  foreground now retires a handoff that has been outstanding longer than two minutes, says
  the sign-in wasn't completed and re-enables the button. The SDK cannot report
  abandonment: it keeps the transaction for ten minutes, clears it only on a completed
  callback, and `cancelLogin()` does not resume the suspended `login()` — so a deadline on
  the app's side is the only state it can honestly reach.
- **A message emitted mid-recreation was lost.** Sign-in failures and "finish signing in from
  your browser" are emitted right as the Activity is torn down and rebuilt for the OAuth
  return. The message flow had no replay, so the user's callback failed silently. The flow
  now replays the newest message once, the collector clears it after the user has seen it.
- **Identity duplicated its own error message.** The sign-in screen and the snackbar host
  both collected the same message flow, so a rejected sign-in appeared twice. One
  collector now routes each message to the surface the user is looking at.
- **Response bodies were unbounded.** The SDK refuses a body over 512 KiB
  (`DEFAULT_MAX_RESPONSE_BYTES`); the app's own client had no limit, so a broken or hostile
  proxy could make it buffer an arbitrarily large response. It now applies the same bound,
  and gets the SDK's retry status set for free — 408, 425, 429, 5xx except 501/505.
- **Sequential requests where they were independent.** The security recheck ran `/me`
  before three health probes; home refresh reloaded account, applications and health one
  after another. All of these run concurrently now.
- **An offline device retried a dead connection twice.** A dropped connection is not
  transient in the sense the retry budget assumes: the next two attempts fail the same
  way, so the honest "You're offline" screen arrived seconds late. 5xx and 429 are still
  retried; 4xx and connection failures are not.
- **"No applications yet" could be shown for a list that was never read.** Offline with
  nothing cached produced the empty state, which is a claim about the account rather than
  about the network. Both Applications and Activity now only report empty when the
  service answered.
- **A cache could outlive the identity it described.** Sign-in happens in the browser,
  which has its own session, so it can return as a different account; the cached claims
  and `/me` belonged to the previous one for up to two minutes. A sign-in whose subject
  differs now invalidates the cache, and session restore seeds with "only if absent"
  because the stored projection can lag a refresh that already landed.
- **Every tab switch re-fetched the account.** Home, Identity, Security and Applications
  each called UserInfo and `/me` on entry. A coalescing `ClaimCache` (120 s TTL, forced
  by explicit refresh, dropped on sign-out) makes revisits free and launch no longer
  spends a redundant UserInfo round trip.

- Font binaries carried Fontsource's "Figtree Light …" name artefacts, so a device could
  resolve the wrong face for a weight. Name tables rewritten in place and now checked by
  `tools/check-fonts.py` in CI.
- Two design-system imports and three app imports had been dropped by an automated
  sweep; restored, and now covered by a whole-tree unresolved-reference check.
- Security linked `/id/security`, which the product does not serve; it links `/me`.

First functional Android counterpart to Ace ID. Not a UI demo and not a WebView
wrapper: it authenticates against the existing Ace ID identity service and reads
the account surfaces that service actually exposes.

### Added

- **Names resolve the way they do on every other platform.** The JS SDK composes a display
  name from `given_name` / `middle_name` / `family_name` when the provider sends no `name`
  (`src/core/claims.ts`), and accepts `nickname` as a username. The projector now does the
  same, so an account that shows "Yash Sharma" on the web no longer shows its email address
  in the app.

- **Overview re-reads itself when you return to it.** An edit made in the browser, or a
  sign-in on another device, went unnoticed until a pull-to-refresh. Returning to the tab
  now starts a quiet check: no spinner, no content replaced until the answer arrives, and
  a failure changes nothing.

**Reconnaissance and contracts**
- Read the public Ace ID sources in full: the Android/JS SDK (`tab-gl/aid-sdk`),
  the product documentation (`tab-gl/ace-docs`), the developer console
  (`tab-gl/AIDC`) and the first-party CLI (`tab-gl/aid-cli`).
- Documented the verified authentication model, every endpoint the app calls, and
  the endpoints deliberately left out because no public contract exists
  (`docs/architecture.md`, `docs/backend-integration.md`).
- The private web frontend source (`aceyash-dev/ace-id`) returns 403 to the
  configured GitHub identity, so the **rendered product** at
  `identity.ace-base.cc` was read instead and its inline CSS taken as the design
  contract. `/.well-known/openid-configuration` was fetched; interactive flows need
  a real browser and are covered by instrumented tests.

**Application**
- Kotlin + Jetpack Compose app with Material 3 retinted to the Ace ID palette.
- OIDC Authorization Code + PKCE sign-in through the official Ace ID Android SDK
  (`tab.aid.sdk` 0.2.5): Custom Tab handoff, redirect handling in a single
  `FragmentActivity`, four distinct session states, silent refresh, best-effort
  RFC 7009 revocation on sign-out.
- Re-authenticate from Security: asks the SDK for a `login` prompt and replaces the
  session when the browser returns, so a fresh factor assertion is possible without
  leaving the shell. A failed attempt leaves the existing session usable.
- Applications now show and copy each app's `client_id` (falling back to the record id)
  plus its origin, type and status — the fields AIDC surfaces and the account API
  already returns, which the app was reading and then throwing away.
- Copyable identifiers on the profile claim rows, and an `enabled`/`destructive`
  action tile so "waiting for Ace ID" cannot be tapped twice.
- The sign-in surface renders the product's three social providers as its own
  `.social-button` controls (AceProviderButton) opening `/login`; passkey, code, magic
  link and QR stay described rather than faked.
- Activity screen reading `GET /api/me/logs`, the product's activity log. The route's
  response schema is unpublished, so the mapper is permissive (optional fields,
  alternative field names, RFC 3339 or epoch timestamps, synthesised ids) and the
  screen says the service strips sensitive metadata rather than implying it is the
  complete audit record.
- Overview, Profile, Security, Applications and Settings surfaces, driven by
  `GET /me`, `GET /apps` and the public health routes.
- Local search over applications matching the CLI's searchable fields.
- Optional biometric app lock (via the SDK's `AidBiometricUnlock`), per-device
  theme override, haptics preference.
- Edge-to-edge layout, floating navigation capsule with selected-pill growth,
  back handling, IME padding, screen-reader descriptions, 48dp targets.
- Loading skeletons, offline banner over retained content, retryable error states,
  empty states, and snackbar notices.

**Design system (`:designsystem`)**
- `AcePalette` transcribed from the Ace Base tokens (`tokens.css`) with the
  documented light/dark values, including the text-safe orange pair.
- `SteppedCornerShape` — the product's staircase pixel corner — as the default
  shape for every surface, with square buttons as in the authentication sheet.
- Figtree (400–800) and Instrument Serif (400, upright + italic) bundled under
  their OFL 1.1 licences, converted from the Fontsource WOFF2 releases.
- The Ace ID icon pack (42 glyphs) imported as tintable vector drawables, the same
  set Ace ID uses; no Material Icons anywhere.
- Reusable components: framed surfaces, cards with the offset hard shadow,
  primary/secondary buttons, text field, switch row, segmented control, status
  chip, kicker, notice, empty/error states, floating nav bar, avatar, skeleton.
- Geometry-drawn Ace ID fingerprint brand mark and adaptive launcher icon.

**Architecture**
- `:domain` (pure Kotlin), `:data` (Retrofit + SDK gateway + DataStore),
  `:designsystem`, `:app`, with dependencies pointing one way.
- Central error mapping (`AceErrorMapper`) so transport, HTTP and SDK failures
  converge on a closed set of user-facing failures; 5xx bodies are never surfaced.
- Read retry budget with backoff and `Retry-After`; token exchange and refresh are
  never retried.
- Manual composition root (`AppContainer`) with constructor injection.

**Security**
- Tokens live only in the SDK's Keystore-encrypted store; the app holds none.
- `FLAG_SECURE` on the identity and security surfaces.
- HTTPS-only network security config, no cleartext, no secrets in the APK.
- Backup and device-transfer excluded for all app data.
- Authorization codes consumed once (intent data nulled) so a recreated Activity
  cannot replay a callback; deep links are checked against the exact scheme/path.

**Testing and CI**
- Domain, data (MockWebServer contract), ViewModel, design-system and
  Robolectric Compose UI tests; one on-device instrumentation test.
- Opt-in live-issuer integration test for discovery and health.
- GitHub Actions: tests, lint, debug and release builds on every PR, plus a
  scheduled live-issuer job.

### Decisions worth recording
- **The SDK is the authentication implementation, not a dependency of
  convenience.** Re-implementing PKCE, JWT verification and refresh coordination
  would duplicate the product's own security code and drift from it.
- **No fake identity features.** Passkeys, authenticator setup, device management
  and connected-app grants have no public API; the app links to the identity
  service and says so, rather than shipping switches that do nothing.
- **SDK distribution is pinned and verified** (`tools/fetch-ace-id-sdk.sh`)
  because Maven Central publication is staged but user-managed.
- **No certificate pinning**, documented with the rotation trade-off.
- **Profile editing is absent** — the app reads identity; it does not duplicate
  the service's write flows.
**Quality gates**
- `tools/verify-build.sh` — JVM-free pre-flight checks (SDK artifact, icon/font
  coverage, redundant imports, bundled font licences, secret scan, release
  network config); CI runs it before Gradle.
- Design-system cleanup: unused drafts removed, one flat package, no redundant
  self-imports, every exported component exercised by a screen or a test.
- Version catalogue reconciled with every Gradle script; unused libraries and
  unused dependencies removed; the SDK is exposed as an `api` dependency of
  `:data` because `MainActivity` consumes its biometric helper.
- A session the server rejects mid-session now returns to sign-in locally instead
  of leaving the user on an error they cannot act on.

