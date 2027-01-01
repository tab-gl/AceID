# Ace ID design system for Android

**Status:** verified against the live product and its own source of truth
**Verified:** 2026-12-07
**Primary source:** the Ace ID web frontend as served in production —
`https://identity.ace-base.cc` (sign-in page CSS, read in full) and the design-system
extraction committed on `main` (`docs/design-system.md`), which records
`public/css/tokens.css` and `public/js/ace-icons.js` values.

This document is a record of what the product actually is, followed by the decisions
this app makes to express it natively. Every value below is traceable to a source.

---

## 1. What Ace ID is, visually

Ace ID's visual language is **editorial paper-and-ink**:

| Trait | Product rule |
| --- | --- |
| Background | Warm off-white paper (`--ace-bg: #F5F5F2`), not grey, not tinted |
| Ink | Near-black (`--ace-fg: #111111`) used for text **and** borders **and** filled buttons |
| Corners | Fully rounded throughout: pills for chips, fields, buttons and the navigation indicator; 24dp tiles, 28dp cards, 32dp sheets |
| Borders | `1px solid var(--ace-line)`; `2px` for featured surfaces |
| Shadow | Hard offset (`4px 4px 0`), plus one soft ambient shadow on the sign-in card |
| Type | Geist Pixel for UI, CS Asena Pixel for display headings |
| Labels | Uppercase, 700–750, 9–12px, letter-spaced |
| Accent | **There is none.** Ink on paper is the whole palette; colour appears only as semantic error/success |

The web product's own CSS is still square; the Android app moved to the **Material 3
Expressive** shape scale (see §3) and to the official Material 3 components, so the
screens are built from the same component set as the platform. There is no gradient
hero, no drop-shadowed floating
action button, and no brand colour. A port that adds any of those is not Ace ID.

### The one thing that was wrong before this revision

An earlier pass of this app used a warm orange accent (`#e66f20`), stepped/notched
corners at 16–18dp, and the SDK's lime `#c9f36b` as an accent. Those are **not** the
product's system:

- the orange belonged to a shared Ace Base marketing token set, not to Ace ID;
- the 16–18dp staircase belongs to the SDK's *provider-selection sheet*, a different,
  denser surface;
- the lime accent also belongs to that sheet.

They have been removed. The palette, geometry and components below are the product's.

---

## 2. Colour tokens

Verbatim from `public/css/tokens.css`; the live sign-in page inlines the same custom
properties and consumes them for every control.

### Light (`:root`)

| Token | Value | Where it is used |
| --- | --- | --- |
| `--ace-bg` | `#F5F5F2` | Page background |
| `--ace-surface` | `#FFFFFF` | Cards, inputs, sheet dialogs |
| `--ace-soft` | `#EAEAE4` | Secondary surface, hover/pressed fill, notice background |
| `--ace-fg` | `#111111` | Text, 1px borders, filled buttons, hard shadows |
| `--ace-muted` | `#52524D` | Supporting copy, labels, footnote text |
| `--ace-line` | `#1F1F1C` | Strong border on inputs, cards, buttons |
| `--ace-line-soft` | `#C8C8C2` | Dividers and quiet borders |
| `--ace-danger` | `#B42318` | Error text |
| `--ace-danger-bg` | `#FFF2F0` | Error background |
| `--ace-success` | `#176B3A` | Success text |
| `--ace-success-bg` | `#EEF8F1` | Success background |

### Dark (`.dark`)

| Token | Value |
| --- | --- |
| `--ace-bg` | `#121210` |
| `--ace-surface` | `#1B1B18` |
| `--ace-soft` | `#252521` |
| `--ace-fg` | `#F3F3EE` |
| `--ace-muted` | `#B0B0A8` |
| `--ace-line` | `#E4E4DC` |
| `--ace-line-soft` | `#4A4A44` |
| `--ace-danger` | `#FF6B5E` |
| `--ace-danger-bg` | `#2C1715` |
| `--ace-success` | `#4FD180` |
| `--ace-success-bg` | `#14281C` |

### Contrast (computed, WCAG 2.1)

| Pair | Ratio | Use |
| --- | --- | --- |
| `#111111` on `#F5F5F2` | 18.0:1 | Body text |
| `#52524D` on `#F5F5F2` | 7.4:1 | Supporting text — passes AA and AAA |
| `#F5F5F2` on `#111111` | 18.0:1 | Primary button label |
| `#B42318` on `#FFF2F0` | 5.6:1 | Error text |
| `#176B3A` on `#EEF8F1` | 5.5:1 | Success text |
| `#F3F3EE` on `#121210` | 16.2:1 | Dark body text |
| `#B0B0A8` on `#121210` | 8.1:1 | Dark supporting text |

The palette is exposed as `AcePalette` (`AceColors.kt`) and also mapped onto Material
3's `ColorScheme`, with **ink as `primary`** — Material's "primary action" slot is the
product's ink fill, so stock Material components inherit the right colour instead of a
second brand colour that the product does not have.

---

## 3. Geometry

### The Material 3 Expressive shape scale

The app runs on **Material 3 Expressive** (`MaterialExpressiveTheme` from
`androidx.compose.material3`, the official Kotlin package). Corners round with the size
of the container instead of being square everywhere:

| Token | Radius | Used by |
| --- | --- | --- |
| `AceShapeExtraSmall` | pill (50%) | `AceShapes.extraSmall` — chips and badges |
| `AceShapeSmall` | pill (50%) | `AceShapes.small` — text fields, skeletons |
| `AceShapeMedium` | 24dp | `AceShapes.medium` — action tiles, notices, error states, provider buttons |
| `AceShapeLarge` | 28dp | `AceShapes.large` — cards |
| `AceShapeExtraLarge` | 32dp | `AceShapes.extraLarge` — sheets |
| `AcePillShape` | 50% | buttons, text buttons, the navigation indicator, status chips |
| `AceCircleShape` | 50% | avatars, icon tiles, icon buttons |
| `AcePixelShape` | — | `MaterialShapes.PixelCircle` — the empty-state glyph tile |

The shape slots (`AceShapes`) are handed to `MaterialExpressiveTheme`, so every stock
component — `Button`, `OutlinedTextField`, `Switch`, `SegmentedButton`, `ListItem`,
`ShortNavigationBar` — rounds the same way.

### Where a radius may be written

Only in `designsystem/src/main/kotlin/tab/aid/design/AceShape.kt`. A screen that writes
its own `RoundedCornerShape(...)` is a design-system regression, and
`tools/verify-build.sh` fails on one.

### Borders and shadows

| Rule | Value | Applied to |
| --- | --- | --- |
| Hairline | `1dp` `--ace-line` | Inputs, buttons, cards, icon boxes |
| Quiet hairline | `1dp` `--ace-line-soft` | Dividers, secondary cards |
| Featured border | `2dp` | Focused input |
| Small shadow | `2dp 2dp 0` ink | Small pressable cards |
| Shadow | `4dp 4dp 0` ink | Provider/action buttons |
| Large shadow | `6dp 6dp 0` ink | Modals and sheets |
| Ambient | `0 18px 55px rgba(17,17,17,.055)` | The single strong card per screen |

`AceHardShadow` draws the offset shadow as a second copy of the surface behind the
content, because Compose has no offset drop shadow — and that is exactly what the CSS
paints, so the result matches.

---

## 4. Spacing

`--ace-space: 8px` with a 4px half step. Measured paddings:

| Source | Value | Android token |
| --- | --- | --- |
| `.page { padding: 14px 12px }` on phones | 16dp | `screenGutter` |
| `.card { padding: 24px 16px }` on phones | 24dp / 16dp | `cardPadding` |
| `button { min-height: 50px }` | 50dp | `buttonHeight` |
| `.social-button`, `.passkey-button` | 52dp | `buttonHeightLarge` |
| `input { height: 50px }` | 50dp | `inputHeight` |
| `label { margin-bottom: 8px }` | 8dp | `step` |
| `.brand img { width/height: 30px }` | 30dp | `markSize` |
| Touch target (Android requirement) | 48dp | `minTouchTarget` |

---

## 5. Type

Two families, both bundled:

| Role | Family | Source | Weights |
| --- | --- | --- | --- |
| UI, body, buttons, labels | **Geist Pixel** | `@font-face` → `/fonts/GeistPixelVF.woff2`, one face at 400 (the variable axis is ELSH, a corner shape, not a weight) | 400, heavier weights synthesised as the web does |
| Editorial headings | **CS Asena Pixel** | `/fonts/CsAsenaPixel-Regular.woff2` (demo cut, A–Z / a–z / space) | 400 only |

Binary sources: the Fontsource OFL releases of both families, converted from WOFF2 to
TTF. Licences ship in `designsystem/src/main/assets/font-licences/FIGTREE-OFL.txt` and
`INSTRUMENT-SERIF-OFL.txt`, and are recorded in `THIRD-PARTY-NOTICES.md`.

### Scale, measured from the sign-in page

| Slot | Source rule | Android |
| --- | --- | --- |
| `Display` | `h1 { font-family:"CS Asena Pixel Demo"; font-size:clamp(48px,8vw,60px); line-height:.9; letter-spacing:-.045em }` | 44sp / 46sp / −0.045em (the phone override is `clamp(44px,15vw,52px)`) |
| `Title` | `.qr-dialog h2 { font-size:42px; letter-spacing:-.04em }` | 32sp / 34sp / −0.04em |
| `Section` | `.account-suggestions-heading h2 { font-size:30px }` | 24sp / 28sp |
| `Subtitle` | `.subtitle { font-size:14px; line-height:1.5 }` | 14sp / 21sp |
| `Body` | `input { font-size:15px }` | 15sp / 22sp |
| `Label` | `label { font-size:13px; font-weight:650 }` | 13sp / 18sp, semibold |
| `Small` | `11–13px` helper copy | 13sp / 18sp |
| `Eyebrow` | `.eyebrow { font-size:12px; font-weight:700; letter-spacing:.12em; uppercase }` | 12sp / 16sp / +0.12em |
| `Chip` | `.passkey-button small { font-size:9px; font-weight:750; letter-spacing:.06em }` | 9sp / 12sp / +0.06em |
| `Button` | `button { font-size:14px; font-weight:700 }` | 14sp / 18sp |
| `Code` | `.qr-match strong { font-size:22px; letter-spacing:.12em }` | 22sp / 26sp, tabular figures |

Eyebrows are uppercased by the component (`AceEyebrow`), not by the caller, so the
transform can never be forgotten.

---

## 6. Icons and brand

### The icon pack

The interface glyphs are the **Hugeicons** set (MIT,
<https://icon-sets.iconify.design/hugeicons>), 24×24 rounded-stroke geometry. Each of
the 40 `AceSymbols` glyphs ships two cuts: the set's own 1.5 stroke in
`designsystem/src/main/res/drawable/ic_ace_*_linear.xml` and the same geometry at 2.2 in
`ic_ace_*_bold.xml`. They are the set's own path data, converted from its SVG source to
a `VectorDrawable`; the only change is that fill/stroke is bound to `?attr/currentColor`
so it can be tinted. Nothing is redrawn.

`AceSymbols` keeps the product's vocabulary (`User`, `Shield`, `Key`, `Qr`, `Devices`,
`Gear`, …) so call sites never name a Hugeicons icon: each entry carries the linear cut
as `icon` and the bold cut as `boldIcon`. `AceIcon` draws the linear cut by default;
`filled = true` draws the bold one, and the bottom bar passes `filled = selected` so the
destination you are on is bold and the rest are linear — and animates the newly
selected one (a scale-and-hop beat on `AceNavIcon`, after hugeicons-animated's gestures).

| Rule | Implementation |
| --- | --- |
| Never substitute Material Icons | No `material-icons-*` dependency exists; the strings `Icons.Default` / `Icons.Filled` appear nowhere |
| Preserve the 24×24 box and silhouette | Path data comes from Hugeicons' SVG source unmodified |
| Brand marks are not icon-set glyphs | The logo, the fingerprint mark and the Instagram and Bluesky marks stay Ace ID's own artwork, one cut for both |
| Provider logos stay separate | Provider marks are not in the pack; the app does not fake them |

Hugeicons' linear cut is a 1.5 stroke; the bold cut is the same path at 2.2, so a bold
glyph is optically heavier than a linear one at the same `size` — which is what marks
the selected tab.

### Brand

- **Mark**: the fingerprint glyph cropped from the product's official logo path data
  (`ic_ace_mark.xml`) — not a redrawn spiral.
- **Lockup**: mark + "Ace ID" wordmark at 15sp/700/−0.035em with a 10dp gap, matching
  `.brand`.
- **Launcher icon**: the same official glyph inset into the adaptive-icon safe zone on
  the paper background, with a monochrome layer for themed icons.

---

## 7. Components

| Component | Built on | Key measurements |
| --- | --- | --- |
| `AcePrimaryButton` | Material 3 `Button` | 50dp tall, pill, ink fill, surface label, 14sp/700; loading shows the Expressive `LoadingIndicator` |
| `AceSecondaryButton` | Material 3 `OutlinedButton` | 50dp, pill, surface fill, 1dp ink outline, optional trailing chip |
| `AceProviderButton` | Material 3 `OutlinedButton` | 52dp, pill, left-aligned icon + label |
| `AceTextField` | Material 3 `OutlinedTextField` | floating label, pill, 1dp→2dp ink outline on focus, error colour + supporting text |
| `AceSegmented` | Material 3 `SingleChoiceSegmentedButtonRow` | joined segments, selected segment inverts to ink, no check glyph |
| `AceSwitchRow` | Material 3 `ListItem` + `Switch` | full-row target, ink track when on |
| `AceListRow` | Material 3 `ListItem` | 56dp, leading glyph, chevron only when it navigates, one TalkBack node |
| `AceActionTile` | Material 3 `Surface` + `ListItem` | 24dp corners, hairline, icon + title + supporting; `destructive` and `enabled` states |
| `AceTextButton` | Material 3 `TextButton` | pill, 12sp/700, ≥48dp target, optional hairline outline |
| `AceCopyableValue` | `AceIconButton` | mono value + copy button, confirms as `Copied` for 2s |
| `AceCard` | Material 3 `Surface` | 24dp corners, 1dp border, `strong` adds the ink border |
| `AceNotice` | — | 16dp corners, bordered block, 13dp padding, icon + text, live region |
| `AceEmptyState` | — | `MaterialShapes.PixelCircle` glyph tile, ink title, muted body |
| `AceErrorState` | Material 3 `Surface` | 16dp corners, danger border, retry only when retryable |
| `AceListSkeleton` | — | soft 12dp blocks, no shimmer |
| `AceOfflineBanner` | — | 16dp soft strip above retained content |
| `AceBottomBar` | Material 3 `ShortNavigationBar` in a liquid-glass capsule | pill indicator, ink icon when selected, floats above the page |
| `AceIconButton` | Material 3 `IconButton` | round, 48dp target, ripple |
| `AceSpinner` | Material 3 Expressive `LoadingIndicator` | morphing indicator; a static ring when animations are off |
| `AceStatusChip` | — | pill, 9sp uppercase, 1dp border |
| `AceAvatar` | — | **circle**, 1dp ink border, initials |

### The graph-paper backdrop

`AceBackdrop` (AceTheme.kt) paints the page in three layers: the paper colour, the
sign-in page's soft white wash, and the landing hero's **graph paper**
(`Modifier.aceGraphPaper()`, AceGraphPaper.kt). Every screen sits on this backdrop, so
the grid is drawn once behind the content rather than per screen.

| Web (`landing.css` `.hero::before` / `.hero::after`, `landing.js` `lightGrid`) | Here |
| --- | --- |
| 64px cells, 1px lines (`--s-8`) | 64dp cells, 1dp lines |
| `--ace-line-soft` at 50%, 62% while lit | the same, from `palette.lineSoft` |
| `--ace-fg` at 30% inside a 240px circle | `palette.ink` at 30%, 240dp radius |
| mask `120% 90% at 50% 0%, #000 30%, transparent 85%` | top-centre radial fade, 30% → 85% |
| drift `(x/w - 0.5) * 10px` | ±5dp, `tween(250, ease-out)` |
| light `opacity .35s ease` | `tween(350, ease-out)` |
| `prefers-reduced-motion` skips the lighting | `ANIMATOR_DURATION_SCALE == 0` draws it still |

The pointer is read on the **Initial** pass of the pointer events, so a scroll, a button
or a list row under the finger still receives its own events and nothing is consumed.
The pointer only writes state the draw phase reads (an `Animatable` and the pointer
offset), so moving a finger redraws the grid and recomposes nothing. The lines are
clipped to their radial mask with `DstIn` in one layer per pass — the base grid, then
the ink lines inside the pointer's circle.

### Liquid glass

`AceGlassSurface` (designsystem/AceGlass.kt) is the one effect that is not a stock
component: it wraps [PrismalAGSL](https://github.com/styropyr0/PrismalAGSL)
(`com.github.styropyr0:PrismalAGSL`, JitPack) — backdrop sampling, AGSL lens refraction
at the edge, a specular rim and a depth shadow. It needs a *source*: the shell records
the content with `rememberAceGlassBackdrop()` + `Modifier.aceGlassSource(...)`
(`prismalGlassLayer`), and the surfaces that float above it (`AceBottomBar`, the
Settings affordance) sample it back through `drawPrismalGlass` and the library's
calibrated recipe (`prismalGlassEffects`: 8dp blur, vibrancy lift, 16dp/32dp lens).
Only floating surfaces are glass; a card on the page background has nothing behind it
to refract.

The library picks the pipeline per device: full AGSL refraction on API 33+, RenderEffect
blur on API 31–32, a frosted surface below that — nothing in the app branches on it.

--- | --- | --- |
| `AcePrimaryButton` | `button` | 50dp tall, square, ink fill, surface label, 14sp/700 |
| `AceSecondaryButton` | `.qr-login-button`, `.qr-cancel` | 50dp, surface fill, 1dp line border |
| `AceProviderButton` | `.social-button` | 52dp, left-aligned icon + label, 4dp hard shadow |
| `AceTextField` | `label` + `input` | label 13sp/650 above 8dp; field 50dp, square, 1dp→2dp ink on focus |
| `AceSegmented` | choice squares | bordered, selected cell inverts to ink |
| `AceSwitchRow` | settings rows | 56dp row, square-track switch |
| `AceListRow` | account rows | 56dp, leading glyph, chevron, one TalkBack node |
| `AceActionTile` | sheet actions | square, hairline, icon + title + supporting; `destructive` and `enabled` states |
| `AceTextButton` | `.textlink` | 12sp/700 inline action, ≥44dp target, optional hairline box |
| `AceCopyableValue` | identifier rows | mono value + 40dp copy button, confirms as `Copied` for 2s |
| `AceCard` | `.card` | 1dp border, square, `strong` adds the ink border + ambient shadow |
| `AceNotice` | `.form-error` | bordered block, 13dp padding, icon + text, live region |
| `AceEmptyState` | empty list | square glyph tile, ink title, muted body |
| `AceErrorState` | failure | danger border, retry only when retryable |
| `AceListSkeleton` | loading | soft blocks, no shimmer |
| `AceOfflineBanner` | offline | soft strip above retained content |
| `AceBottomBar` | navigation | ink strip, selected cell inverts, 1dp top border |
| `AceIconButton` | `.qr-close` | 40dp square hairline box, 48dp target |
| `AceSpinner` | `.ace-loading` | square outline, 8 stepped rotations |
| `AceStatusChip` | badges | 3dp/6dp padding, 9sp uppercase, square, never a pill |
| `AceAvatar` | `.account-suggestion-avatar` | **square**, 1dp ink border, initials |

---

## 8. Motion

The app animates on **Material 3 Expressive's motion scheme**:
`MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())`. Spatial movement
(a screen arriving, an indicator sliding) uses the bouncy spatial spring; effects
(fades, colour) use the gentler effects curve. Components read it themselves;
`AceMotion.spatial()` and `AceMotion.effects()` expose the same specs to hand-written
motion.

The product's own timing tokens — `--ace-fast: .12s steps(3,end)` and
`--ace-standard: .16s steps(4,end)` — are kept for the stepped paths:

- `AceMotion.FAST_MS` / `STANDARD_MS` carry those durations.
- `SteppedEasing(count)` implements `steps(n, end)`.
- Motion is suppressed when `Settings.Global.ANIMATOR_DURATION_SCALE` is 0, so the
  system's "remove animations" setting is honoured.

---

## 9. Theme behaviour

| Web behaviour | Android |
| --- | --- |
| `light` / `dark` values, stored under `aceid-theme` | `ThemeChoice.System / Light / Dark` in DataStore |
| No stored value → follow `prefers-color-scheme` | `System` follows `isSystemInDarkTheme()` |
| Root attribute + `color-scheme` updated | `AceIdTheme` sets the palette, Material scheme and system-bar icon appearance |
| Broadcast to other tabs | Not applicable; one process reads one flow |

The launch theme's window background is the same paper colour, so the launcher
hand-off is not a white flash.

---

## 10. Accessibility

- **Touch targets**: every interactive element is ≥48dp, including 40dp visual buttons.
- **Contrast**: every text pair clears 4.5:1 (see §2); the palette has no low-contrast
  brand colour to defend.
- **Not colour alone**: focus adds a 2dp border *and* changes the label colour; errors
  add a glyph, a border and text; status chips carry words.
- **Screen readers**: icon-only buttons have `contentDescription`s; list rows merge into
  one node with a `Button` role; nav items announce selection; errors are an assertive
  live region and other notices are polite.
- **Motion**: stepped animation respects the platform's duration scale.
- **Text scaling**: the scale is in sp throughout; nothing is fixed-height where text
  can grow (`defaultMinSize`, not `height`, on controls).

---

## 11. Why the sign-in surface has no password field

The product's sign-in page is a **browser session** login: HTTP-only cookies, WebAuthn
passkeys with conditional UI, TOTP, QR/device approval, and social OAuth callbacks. Its
form posts to its own origin and sets its own cookie.

A native app cannot participate in that without either

1. collecting the password and posting it from the app — creating a credential-handling
   path the product does not have and which no public API contract describes, or
2. driving the web form inside a hidden WebView and scraping the session — the WebView
   wrapper this project explicitly rules out, and unsafe besides (it would require
   injecting credentials into a page script).

So the app opens the identity service in a Custom Tab and receives the result through
its registered redirect. The sign-in *surface* still matches the product — brand row,
eyebrow, CS Asena Pixel heading, card, method divider, security footnote — but
its action is honest about where authentication happens.

The social providers are the exception, and they are honest in a different way: the
product's page accepts `GitHub`, `Microsoft` and `Discord` as a starting point, so those
three render as the page's own `.social-button` controls and open `/login`. Passkey,
code, magic link and QR are properties of that page's flow rather than entry points it
can be handed, so they are presented as descriptions of the next screen — not as
controls that would silently do nothing.

---

## 12. Mapping to code

```
designsystem/src/main/kotlin/tab/aid/design/
  AceColors.kt      AcePalette, AceLightPalette, AceDarkPalette, LocalAcePalette
  AceTheme.kt       AceIdTheme, toColorScheme(), AceTheme, AceBackdrop, AceShapes
  AceGraphPaper.kt  Modifier.aceGraphPaper (the landing hero's pointer-lit grid)
  AceType.kt        GeistPixelFamily, CsAsenaPixelFamily, AceTypeScale, AceTypography
  AceShape.kt       AceSquareShape (the only shape in the system)
  AceDimens.kt      AceSpacing (measured values), LocalAceSpacing
  AceSymbol.kt      AceSymbols (Hugeicons linear + bold cuts), AceIcon
  AceBrand.kt       AceMark, AceBrandLockup
  AceSurfaces.kt    AceCard, AceHardShadow, AcePageHeading, AceEyebrow, AceDivider,
                    AceStatusChip, AceSectionLabel, AceAvatar, AceKeyValue
  AceControls.kt    AcePrimaryButton, AceSecondaryButton, AceProviderButton, AceListRow,
                    AceTextField, AceSwitchRow, AceSegmented, AceActionTile, AceSpinner,
                    AceTextButton, AceCopyableValue
  AceStates.kt      AceNotice, AceEmptyState, AceErrorState, AceSkeleton, AceListSkeleton,
                    AceOfflineBanner
  AceNavigation.kt  AceNavItem, AceBottomBar, AceIconButton, AceBackButton
                    (icon buttons are a 40dp product box inside a 48dp target)
  AceMotion.kt      AceMotion, SteppedEasing

designsystem/src/main/res/
  drawable/ic_ace_*_linear.xml, ic_ace_*_bold.xml   the Hugeicons glyphs
  drawable/ic_ace_mark.xml, ic_ace_logo.xml, ic_ace_instagram.xml, ic_ace_bluesky.xml   brand marks
  font/*.ttf, *.otf            Geist Pixel (SIL OFL 1.1) and the CS Asena Pixel demo cut
  assets/font-licences/*.txt   their OFL 1.1 texts
  values/attrs.xml             currentColor, so the vector pack can be tinted
```

Every component in this module is used by a screen or by `DesignSystemTest`, and the
two checks that looked like dead code were resolved in opposite directions on
evidence: the notch/circle shapes had no consumer in either the product or the app,
so they were **deleted**; `AceSpinner` and `AceProviderButton` were kept because the
product's sign-in page really does show both (a stepped loader and the GitHub /
Microsoft / Discord buttons), so the fix is to use them where they belong rather than
to remove the capability.

---

## 13. How this is enforced

The design system is not documentation that code drifts away from. `tools/verify-build.sh
--static` (run before Gradle in CI) fails the build when:

| Check | Catches |
| --- | --- |
| `DesignSystemTest` (Robolectric) | a palette, shape, spacing or type token drifting from the values in this document; a component losing its semantics |
| `check-kotlin.py` | a component whose signature changed while a call site did not; a design symbol used without an import; a Material icon sneaking in |
| `check-fonts.py` | a font binary that is truncated, or whose internal name/weight does not match the slot it is registered in |
| `AceSymbols` ↔ `res/drawable` cross-check | an icon name with no glyph, or an untintable glyph that renders black in dark mode |
