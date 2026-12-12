# Third-party notices

Ace ID for Android bundles or derives from the following third-party works. Their
notices are reproduced or referenced here so the repository stays compliant.

## Figtree

Upstream: <https://github.com/erikdkennedy/figtree> · Copyright 2022 The Figtree
Project Authors · **SIL Open Font License 1.1**.

Bundled at weights 400/500/600/700/800 in `designsystem/src/main/res/font/`, as
TTF converted from the Fontsource WOFF2 distribution. The full licence text ships
with the binaries at
`designsystem/src/main/assets/font-licences/FIGTREE-OFL.txt`.

## Instrument Serif

Upstream: <https://github.com/Instrument/instrument-serif> · Copyright 2022 The
Instrument Serif Project Authors · **SIL Open Font License 1.1**.

Bundled regular and italic in `designsystem/src/main/res/font/`. Full licence at
`designsystem/src/main/assets/font-licences/INSTRUMENT-SERIF-OFL.txt`.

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
