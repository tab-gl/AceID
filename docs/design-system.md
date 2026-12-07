# Ace ID design system extraction

**Status:** Source-inspected extraction for the Android application  
**Extracted:** 2026-12-07  
**Primary source:** `aceyash-dev/ace-id`, branch `master` (existing web frontend; private repository)  
**Secondary source:** `tab-gl/aid-sdk`, branch `main` (shared SDK and authentication sheet)

This document records what is present in source code. It separates the main Ace ID product design system from the SDK's embedded sign-in sheet because their palettes are related but not identical. The Android app should use the main product system as its visual foundation and reuse the SDK sheet's distinct styling only where that exact authentication-sheet experience is intended.

## 1. Design identity

The main web product describes its visual language as **Editorial Paper-and-Ink**. Its defining characteristics are:

- Warm off-white paper backgrounds and near-black ink.
- High-contrast, restrained monochrome surfaces.
- Figtree for interface text and Instrument Serif for editorial display headings.
- Square geometry: zero-radius corners, strong borders and stepped/pixel-notched silhouettes.
- Hard offset shadows rather than soft, elevated Material-style cards.
- Compact uppercase eyebrow labels and strong typographic hierarchy.
- A real light/dark theme, not a separate dark redesign.

Do not translate this into a generic rounded Material dashboard. Material 3 may provide Android accessibility and behavior primitives, but its default shapes, colors, elevation and typography must be overridden.

## 2. Main product color tokens

Values below are copied from `public/css/tokens.css`.

### Light

| Token | Value | Use |
| --- | --- | --- |
| `--ace-bg` | `#F5F5F2` | Main page/background |
| `--ace-fg` | `#111111` | Primary text and ink |
| `--ace-muted` | `#52524D` | Secondary text |
| `--ace-line` | `#1F1F1C` | Strong borders |
| `--ace-line-soft` | `#C8C8C2` | Subtle dividers/borders |
| `--ace-surface` | `#FFFFFF` | Cards and raised surfaces |
| `--ace-soft` | `#EAEAE4` | Secondary surface/highlight |
| `--ace-danger` | `#B42318` | Destructive/error text |
| `--ace-danger-bg` | `#FFF2F0` | Error background |
| `--ace-success` | `#176B3A` | Success text |
| `--ace-success-bg` | `#EEF8F1` | Success background |

### Dark

| Token | Value | Use |
| --- | --- | --- |
| `--ace-bg` | `#121210` | Main page/background |
| `--ace-fg` | `#F3F3EE` | Primary text and ink |
| `--ace-muted` | `#B0B0A8` | Secondary text |
| `--ace-line` | `#E4E4DC` | Strong borders |
| `--ace-line-soft` | `#4A4A44` | Subtle dividers/borders |
| `--ace-surface` | `#1B1B18` | Cards and raised surfaces |
| `--ace-soft` | `#252521` | Secondary surface/highlight |
| `--ace-danger` | `#FF6B5E` | Destructive/error text |
| `--ace-danger-bg` | `#2C1715` | Error background |
| `--ace-success` | `#4FD180` | Success text |
| `--ace-success-bg` | `#14281C` | Success background |

### Shared effects and geometry

| Token / rule | Source value | Android interpretation |
| --- | --- | --- |
| Radius | `0` | Square corners by default |
| Border | `2px solid var(--ace-line)` | 2dp strong outline |
| Subtle border | `2px solid var(--ace-line-soft)` | 1-2dp secondary outline depending on component |
| Pixel shadow | `4px 4px 0 var(--ace-fg)` | Hard 4dp offset shadow |
| Small pixel shadow | `2px 2px 0 var(--ace-fg)` | Hard 2dp offset shadow |
| Modal shadow | `6px 6px 0 var(--ace-fg)` | Hard 6dp offset shadow |
| Base spacing step | `8px` | 8dp rhythm |
| Small spacing step | `4px` | 4dp rhythm |
| Focus ring | 2px inner gap + 4px outer ink ring | High-contrast native focus treatment |

The CSS also defines stepped clipping paths at 3dp, 5dp and 8dp scales. Recreate these with reusable Compose shapes or paths rather than approximating them with rounded rectangles. Use them selectively for branded frames, marks and featured actions; not every container needs a notch.

## 3. Typography

The web source defines two local font families:

| Role | Family | Source file | Weights |
| --- | --- | --- | --- |
| Interface/body/UI | Figtree | `public/fonts/Figtree-Variable.woff2` | Variable 300-900 |
| Editorial display | Instrument Serif | `public/fonts/InstrumentSerif-Regular.woff2` | 400 |
| Technical/monospace | System monospace stack | Platform fallback | Regular / platform-supported |

### Usage

- Figtree is the default for all application UI, navigation, buttons, form fields, metadata and body copy.
- Instrument Serif is reserved for large editorial headings and selected display numerals. Do not use it for dense labels, controls or body paragraphs.
- Use tabular numerals for IDs, verification codes, counters and other aligned numeric values.
- Typical source sizes include 10-12px uppercase eyebrow/metadata, 12-14px compact supporting copy, 14-16px body/control text, and 18px section headings. Large display headings use Instrument Serif and scale with available width.
- Figtree weights observed in the source include 300-900; common UI weights are 600, 650, 700, 750 and 800.

**Licensing:** The SDK repository includes `FONT-LICENSE.txt` for Figtree (SIL Open Font License 1.1). Preserve that license when redistributing Figtree. The frontend also bundles Instrument Serif; verify and include its applicable font license when copying the font into this Android repository. Do not silently substitute either family with a system font.

## 4. Iconography and brand assets

The frontend uses a **local Ace ID icon pack**, not a general-purpose third-party icon font. The source comment says the glyphs are filled outlines traced from the Ace ID icon sheet, drawn in a 24×24 coordinate box, with even-odd fill behavior.

Source: `public/js/ace-icons.js`

Verified icon names:

`user`, `shield`, `login`, `logout`, `grid`, `home`, `key`, `link`, `unlink`, `devices`, `gear`, `bell`, `mail`, `pencil`, `edit`, `trash`, `clock`, `eye`, `copy`, `clipboard`, `check`, `x`, `fingerprint`, `qr`, `external`, `refresh`, `download`, `upload`, `sun`, `moon`, `swap`, `lock`, `alert`, `location`, `calendar`, `globe`, `image`, `save`, `instagram`, `bluesky`, `cake`, `loading`.

Implementation rules:

- Port the actual path data from `ace-icons.js` into a typed Android vector/icon registry.
- Preserve the 24×24 viewBox, filled silhouette, proportions and optical weight.
- Use the source glyphs for matching actions; do not replace them with arbitrary Material Symbols, emoji or Lucide icons.
- Keep provider logos (Google, Apple, Microsoft, GitHub, email, key) separate from the Ace icon family.
- Inspect the source repository's `public/icon.png` and favicon assets for the app launcher/brand mark. Reuse the canonical logo asset rather than redrawing it from memory.

The icon pack contains 42 glyphs in the inspected source version.

## 5. Components and interaction language

### Buttons

The shared system button in `public/css/system.css` uses a square silhouette, ink foreground/background contrast, 1px border, 42px minimum height, 16px horizontal padding, 12px type and 750 weight. The landing-page button variant uses a stronger 2px border, 48px minimum height, 22px horizontal padding, 14px type and 700 weight.

Android should expose a small set of named variants, such as primary, secondary, outline and destructive. Keep square geometry and strong contrast. Preserve a minimum 48dp interactive touch target even when the visual glyph or button is smaller.

### Cards and panels

- White/light or dark raised surface.
- 1-2dp strong outline depending on component.
- Square corners.
- Hard offset shadow for featured cards and important panels.
- Avoid default rounded Material cards and soft floating elevation.

### Labels and hierarchy

- Eyebrows are uppercase, bold (roughly 750-800), small (10-11px) and letter-spaced (roughly 0.12-0.16em).
- Primary section titles use strong Figtree or Instrument Serif when editorial display treatment is appropriate.
- Secondary copy uses the muted token.
- Badges use compact text, a border and a soft surface; they are not pills by default.

### Forms and focus

- Form controls inherit Figtree.
- Use clear, high-contrast borders and square shapes.
- Focus must be visible and not rely on color alone.
- Error and success messages use the semantic tokens and include text/icon cues.
- Keep validation feedback adjacent to the affected field.

### Motion

The main token file defines stepped transitions: fast `.12s steps(3, end)` and standard `.16s steps(4, end)`. Some landing/account interactions use short easing transitions. Keep motion brief and purposeful, use stepped motion for pixel/brand interactions, and respect Android animator duration scale and reduced-motion preferences.

### Loading and status

The shared status treatment uses 12px text with 1.45 line height and semantic error/success colors. The global loading mark is a square, clipped outline rotating in eight stepped increments. Recreate it as a small branded progress indicator, but use native progress semantics and announce meaningful state changes to accessibility services.

## 6. Theme behavior

The frontend theme controller is in `public/js/theme.js`.

Verified behavior:
- Theme values are `light` and `dark`.
- Stored preference key: `aceid-theme`.
- If there is no valid saved preference, the web app follows `prefers-color-scheme`.
- Applying a theme updates the root theme attribute and browser color scheme.
- Theme changes are broadcast to other tabs.

Android adaptation:
- Use DataStore for the app's explicit theme preference.
- Support System / Light / Dark as native settings; System should follow Android's system theme.
- Map Light and Dark to the exact token sets above.
- Keep the app, dialogs, sheets, status/navigation bars and launcher surfaces coherent.
- Do not persist a hard-coded light/dark default that overrides the user's system preference.

## 7. Existing SDK authentication-sheet visual language (separate palette)

The shared SDK also contains a framework-agnostic sign-in sheet in `tab-gl/aid-sdk/src/ui/styles.ts`. This is a related but **distinct component palette**, not the main product's `--ace-*` palette.

### SDK sheet colors

| Token | Light | Dark |
| --- | --- | --- |
| Surface | `#FBFAF6` | `#151B23` |
| Raised surface | `#FFFFFF` | `#1D2631` |
| Text | `#18212B` | `#F3F4EE` |
| Muted | `#5D6874` | `#AAB4C0` |
| Border | `#202833` | `#D8E0D2` |
| Subtle border | `#D7D9D2` | `#3A4653` |
| Accent | `#C9F36B` | `#C9F36B` |
| Accent text | `#19220E` | `#19220E` |
| Danger | `#AA3434` | `#FF9292` |
| Success | `#26704B` | `#93E0B4` |
| Focus | `#4C6FFF` | `#A9C0FF` |

### SDK sheet geometry and behavior

- Figtree variable font, weights 300-900.
- Sharp stepped frame/surface clipping, not rounded corners.
- Frame max width 492px.
- Provider buttons have 54px minimum height, 1px border and 3px hard offset shadow.
- Brand mark is a 40px square stepped mark; wordmark and uppercase eyebrow sit beside it.
- Kicker/eyebrow labels are uppercase, bold and letter-spaced.
- Mobile layout becomes a bottom-aligned sheet with safe-area padding; provider buttons remain at least 52px tall.
- Backdrop uses a dark translucent overlay, blur and subtle lime/blue radial glows.
- The sheet exposes idle, loading, error, cancelled and success states.

Use this visual language only if the Android sign-in screen is intentionally matching the SDK's provider-selection sheet. Do not spread its lime accent across the main Ace ID app unless the canonical frontend itself uses that accent in the relevant surface.

## 8. Android implementation mapping

| Web source concept | Android implementation |
| --- | --- |
| CSS custom properties | Central `AceColors` light/dark palettes |
| Figtree / Instrument Serif | Bundled `FontFamily` resources with verified licenses |
| `ace-icons.js` path registry | Typed `ImageVector` / custom Path registry |
| `--ace-step` spacing | 4dp and 8dp spacing scale |
| `--ace-radius: 0` | Square Compose shapes |
| Pixel shadow tokens | Reusable custom draw modifier / shadow shape |
| Stepped clip-paths | Reusable Compose `Shape` implementations |
| `aceid-theme` | DataStore theme preference with System option |
| CSS focus ring | Compose focus indication and accessible semantics |
| Status/error/success classes | Semantic state components with text and icons |

Suggested design package structure:

```
app/src/main/java/.../design/
  AceTheme.kt
  AceColors.kt
  AceTypography.kt
  AceShapes.kt
  AceSpacing.kt
  AceElevation.kt
  AceIcons.kt
  components/
    AceButton.kt
    AceCard.kt
    AceTextField.kt
    AceBadge.kt
    AceStatus.kt
    AceLoading.kt
```

This is a proposed Android mapping, not a claim that these files already exist.

## 9. SDK and backend integration boundary

The shared SDK repository already contains an Android library module:

- Repository: [tab-gl/aid-sdk](https://github.com/tab-gl/aid-sdk)
- Module: `android/library`
- Namespace: `tab.aid.sdk`
- Maven coordinates declared by its build: `cc.ace-base:ace-id-android:0.2.5`
- SDK module compile SDK: 36; minimum SDK: 23; Java compatibility: 17.

Use the existing SDK for supported authentication/session functionality where its published artifact and API fit the app. It is an authentication SDK, not a Compose design-system library. The app still needs its own Compose UI layer. Check the SDK's release checklist and Maven publication status before assuming the artifact is resolvable from Maven Central.

The existing Ace ID web repository contains both its frontend and server-side implementation. Treat that repository and its API documentation as the source of truth for backend contracts. Do not create a new auth server, database, token format or parallel identity model for the Android client.

## 10. Source references

### Main frontend

- [Design tokens](https://github.com/aceyash-dev/ace-id/blob/master/public/css/tokens.css)
- [Shared system styles](https://github.com/aceyash-dev/ace-id/blob/master/public/css/system.css)
- [Account styles](https://github.com/aceyash-dev/ace-id/blob/master/public/css/account.css)
- [Landing styles](https://github.com/aceyash-dev/ace-id/blob/master/public/css/landing.css)
- [Authentication styles](https://github.com/aceyash-dev/ace-id/blob/master/public/css/auth.css)
- [Account navigation/dock](https://github.com/aceyash-dev/ace-id/blob/master/public/css/account-dock.css)
- [Icon pack](https://github.com/aceyash-dev/ace-id/blob/master/public/js/ace-icons.js)
- [Theme controller](https://github.com/aceyash-dev/ace-id/blob/master/public/js/theme.js)
- [Figtree font asset](https://github.com/aceyash-dev/ace-id/tree/master/public/fonts)

### Shared SDK

- [SDK repository](https://github.com/tab-gl/aid-sdk)
- [Authentication sheet styles](https://github.com/tab-gl/aid-sdk/blob/main/src/ui/styles.ts)
- [Authentication sheet types](https://github.com/tab-gl/aid-sdk/blob/main/src/ui/types.ts)
- [Bundled Figtree font source](https://github.com/tab-gl/aid-sdk/blob/main/src/ui/figtree-font.ts)
- [Figtree font license](https://github.com/tab-gl/aid-sdk/blob/main/FONT-LICENSE.txt)
- [Android SDK module](https://github.com/tab-gl/aid-sdk/tree/main/android/library)

## 11. Implementation acceptance checklist

- [ ] Main light/dark tokens match the values in this document.
- [ ] Figtree is used for UI text; Instrument Serif is used only for display roles.
- [ ] The real Ace ID icon paths are ported; no arbitrary icon substitutions.
- [ ] Square corners, strong borders and hard offset shadows are preserved.
- [ ] Stepped geometry is implemented as reusable Compose shapes.
- [ ] System / Light / Dark theme behavior works and persists correctly.
- [ ] Touch targets and accessibility semantics are Android-appropriate.
- [ ] Font and icon assets retain required license/attribution files.
- [ ] SDK authentication uses the existing Ace ID backend and registered OIDC client configuration.
- [ ] No second backend, database, identity provider or mock production authentication is introduced.
