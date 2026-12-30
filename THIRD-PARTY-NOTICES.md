# Third-party notices

Ace ID for Android bundles or derives from the following third-party works. Their
notices are reproduced or referenced here so the repository stays compliant.

## Geist Pixel

Upstream: <https://github.com/vercel/geist-font> · Copyright 2023 Vercel, in
collaboration with basement.studio · **SIL Open Font License 1.1**.

Bundled as one face in `designsystem/src/main/res/font/geist_pixel.ttf`, converted
from the product's own `public/fonts/GeistPixelVF.woff2` and instanced at the font's
default ELSH axis value. The full licence text ships with the binaries at
`designsystem/src/main/assets/font-licences/GEIST-PIXEL-OFL.txt`.

## CS Asena Pixel

Ace Yash's own pixel display face (demo cut, A–Z / a–z / space). Bundled as
`designsystem/src/main/res/font/cs_asena_pixel.otf`, converted from the product's
`public/fonts/CsAsenaPixel-Regular.woff2`. Notice at
`designsystem/src/main/assets/font-licences/CS-ASENA-PIXEL.txt`.

## HackerNoon Pixel Icon Library

Upstream: <https://github.com/hackernoon/pixel-icon-library> · **MIT**.

The pixel-grid cut of the Ace ID icon pack — chevrons, check, link, loading, refresh,
swap and instagram — comes from this library, as it does on the web
(`public/js/ace-icons.js`, `PIXEL`). Bundled in
`designsystem/src/main/res/drawable/ic_ace_*.xml`.

## Ace ID icon pack

The 42 glyphs in `designsystem/src/main/res/drawable/ic_ace_*.xml` are Ace ID's own
icon set, taken from the first-party Android source (`ic_ace_*.xml` on `main`), which
in turn traces them from the product's `public/js/ace-icons.js`. They are Ace ID
artwork, redistributed here as part of this app; no third-party icon licence applies
and no third-party icon set is bundled.

The only modification is that `android:fillColor` / `android:strokeColor` is bound to
`?attr/currentColor` so a `VectorDrawable` can be tinted. Geometry is untouched.

## Ace ID brand artwork

The fingerprint mark (`ic_ace_mark.xml`), the lockup (`ic_ace_lockup.xml`), the
adaptive launcher icon and its monochrome layer are Ace ID brand artwork, derived from
the official logo asset in the first-party Android source. Not modified beyond
cropping the mark out of the lockup and insetting it into the launcher safe zone.

## Ace ID Android SDK

`tab.aid.sdk`, published by tab-gl/aid-sdk under the MIT Licence. Consumed as a
verified release artifact; see `docs/build.md`.

## AndroidX, Kotlin, OkHttp, Retrofit, kotlinx.serialization

Consumed as Maven dependencies under their respective Apache 2.0 / MIT licences.
No source is vendored.
