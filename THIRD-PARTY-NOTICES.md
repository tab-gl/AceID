# Third-party notices

Ace ID for Android bundles or derives from the following third-party works. Their
notices are reproduced or referenced here so the repository stays compliant.

## Geist Pixel

Upstream: <https://github.com/vercel/geist-font> · Copyright 2023 Vercel, in
collaboration with basement.studio · **SIL Open Font License 1.1**.

Bundled as one face in `designsystem/src/main/res/font/geist_pixel.ttf`, converted
from the product's own `public/fonts/GeistPixelVF.woff2` and instanced at the font's
default ELSH axis value.
The bundled file is a subset (Latin, Latin-1 and Latin Extended-A, and the codepoints the
app's copy uses), a Modified Version under OFL 1.1; the face's name table is unchanged. The full licence text ships with the binaries at
`designsystem/src/main/assets/font-licences/GEIST-PIXEL-OFL.txt`.

## Geist Mono

Upstream: <https://github.com/vercel/geist-font> · Copyright Vercel, SIL Open Font License 1.1.
Bundled as `designsystem/src/main/res/font/geist_mono.ttf` (from npm `geist@1.10.0`). Licence at
`designsystem/src/main/assets/font-licences/GEIST-MONO-OFL.txt`.

## CS Asena Pixel

Ace Yash's own pixel display face (demo cut, A–Z / a–z / space). Bundled as
`designsystem/src/main/res/font/cs_asena_pixel.otf`, converted from the product's
`public/fonts/CsAsenaPixel-Regular.woff2`. Notice at
`designsystem/src/main/assets/font-licences/CS-ASENA-PIXEL.txt`.

## Solar Icon Set

Upstream: <https://icon-sets.iconify.design/solar> · © 480 Design · **CC BY 4.0**
(<https://creativecommons.org/licenses/by/4.0/>).

The interface glyphs in `designsystem/src/main/res/drawable/ic_ace_*_linear.xml` and
`ic_ace_*_bold.xml` are Solar's `linear` and `bold` cuts of its 24×24 icons, converted
from the set's SVG source. The only modification is that `fill` / `stroke` is bound to
`?attr/currentColor` so a `VectorDrawable` can be tinted; geometry is untouched.
Attribution: "Solar Icon Set by 480 Design, licensed under CC BY 4.0."

## Ace ID brand artwork

The fingerprint mark (`ic_ace_mark.xml`), the logo (`ic_ace_logo.xml`), the lockup
(`ic_ace_lockup.xml`), the adaptive launcher icon and its monochrome layer are Ace ID
brand artwork, derived from the official logo asset in the first-party Android source.
Not modified beyond cropping the mark out of the lockup and insetting it into the
launcher safe zone.

The Instagram and Bluesky marks (`ic_ace_instagram.xml`, `ic_ace_bluesky.xml`) are the
social glyphs the product draws (`public/js/ace-icons.js`); the Instagram mark's
pixel-grid cut comes from the HackerNoon Pixel Icon Library (MIT,
<https://github.com/hackernoon/pixel-icon-library>), as it does on the web.

## Ace ID Android SDK

`tab.aid.sdk`, published by tab-gl/aid-sdk under the MIT Licence. Consumed as a
verified release artifact; see `docs/build.md`.

## AndroidX, Kotlin, OkHttp, Retrofit, kotlinx.serialization

Consumed as Maven dependencies under their respective Apache 2.0 / MIT licences.
No source is vendored.
