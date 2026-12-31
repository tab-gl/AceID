# Localisation

The app ships in **English, Spanish, Hindi, German, French and Japanese**. No user-facing
string is a Kotlin literal: `tools/check-kotlin.py` fails on a sentence-shaped string, on
copy in a keyword argument, on a failure message stored in a `UiState`, and on an event raised
with English wording. `app/src/main/res/values/strings.xml` is the only place wording lives.

## How the files are produced

`values-<locale>/strings.xml` is **generated** from `tools/_tr_<locale>.py`:

```bash
python3 tools/write-translations.py          # regenerate
python3 tools/write-translations.py --check   # fail if the XML drifted from the tables
python3 tools/check-translations.py           # integrity of what is on disk
```

Keeping the table in a reviewable Python file, rather than only the XML, means:

- a string added to the default file is **named in every locale** by the checker until it is
  translated — silence is how translations rot;
- the XML can be regenerated, so nobody hand-edits one locale and leaves the others behind;
- the CI job runs `--check`, so the XML and the tables cannot disagree.

## What the checks guarantee, and what they do not

`check-translations.py` proves structure:

| Check | Why it matters |
| --- | --- |
| Every translatable default key exists in every locale | Android falls back to English silently; a half-translated screen looks like a bug, not a missing translation. |
| Nothing extra exists | A key with no default is dead weight, and a `translatable="false"` brand name in a translation file would be shipped twice. |
| Placeholders match by index **and type** | `%1$d` where the app passes a `String` throws `IllegalFormatConversionException` on the device, in that locale only. |
| Plural quantities cover the language | Russian, Polish, Arabic and Welsh need forms English does not have. A Polish plural with only `one`/`other` renders the wrong noun for 2–4. |
| No unescaped apostrophe | Android needs `\'`; an unescaped one fails the resource compile — which, without a JDK here, is caught by text rather than by `aapt`. |
| `translatable="false"` is not applied to a sentence | It is for brand names (GitHub, Microsoft, Discord), not for copy someone forgot to translate. |

It proves **nothing about prose quality**. These translations were written in the authoring
session, are grammatically careful, and use the product's register (second person, calm, no
exclamation marks) — but they have not been read by a native reviewer. Treat the structure as
verified and the wording as a good first draft. The five locales ship in the app as they are: the
review debt is tracked in `RELEASE-CHECKLIST.md` and due 2027-01-31, and the store listing stays
English only until a native speaker has read a locale and the sign-off is recorded in the status
table above. The plural forms deserve particular attention: they are the strings a translator
most often gets subtly wrong.

## Choices worth knowing about

- **Brand names stay Latin.** `GitHub`, `Microsoft` and `Discord` are `translatable="false"`.
  Translating a trademark is wrong, and transliterating it makes it harder to recognise.
- **Protocol names stay Latin.** `OpenID Connect`, `PKCE`, `Keystore`, `/api/health` are not
  translated. They are identifiers: a user matching them against documentation needs the exact
  spelling. Hindi and Japanese keep them in Latin script for this reason, not by omission.
- **Hindi plurals.** CLDR treats Hindi `one` as "0 or 1", so `one` cannot be a bare singular
  noun with a numeral in front — "0 ऐप" reads wrong. The Hindi `one` forms are written so both
  0 and 1 read naturally, and the comment in `_tr_hi.py` says so.
- **Japanese has one plural category.** Both `one` and `other` are supplied with identical
  text; omitting `one` would make the platform fall back to the default file for that form,
  which is a silent English leak. Supplying both keeps the checker strict without lying about
  the language.
- **French quotes and spacing.** « » is used for the no-match string (correct French), and the
  narrow no-break space French typography wants before `:`/`?` is a normal space here because
  some resource tooling strips the narrow one. This is a deliberate, small compromise.
- **German address.** Sie-form throughout. Some consumer apps use du; this product is an
  identity/security surface, where the formal register is the safer default.

## RTL

`android:supportsRtl="true"` is set and the layouts use `start`/`end` rather than
`left`/`right` (checked in `tools/check-kotlin.py`). No RTL locale ships yet — Arabic and
Hebrew are the obvious next ones, and `PLURAL_QUANTITIES` in `check-translations.py` already
knows the Arabic plural forms so adding it is a table, not a rewrite.

## What to test on a device

1. Install with the device language set to each locale; every screen must be fully translated
   (a single English word on a screen means a missed key).
2. Change the device language while the app is open; Android recreates the Activity and the
   strings must follow, including an open snackbar.
3. Set font size to the largest setting; German and Hindi are the longest strings — check the
   security card and the sign-in note, which are the two densest paragraphs.
4. Check the plural strings: 0, 1, 2, 5 and 21 apps; a device last seen 1 minute, 1 hour and
   1 day ago. Polish or Russian will only be worth testing once those locales exist.
5. Run `--pseudo-locales en-XA` (Android Studio's pseudolocale) for a layout pass that shows
   truncation before any real translation does.

## Locale status and review

| Locale | Tables | Status | Native review |
| --- | --- | --- | --- |
| English (`values/`) | source | shipped | n/a |
| Spanish (`es`), German (`de`), French (`fr`), Hindi (`hi`), Japanese (`ja`) | `tools/_tr_<locale>.py` | **shipped in-app; not in the store listing** (store listing is English only, see `RELEASE-CHECKLIST.md`) | **pending — review debt due 2027-01-31.** A native reviewer must read every string before the review is recorded here. |
| Bengali (`bn`), Marathi (`mr`), Tamil (`ta`), Telugu (`te`), Kannada (`kn`) | none | **deferred (AND-11)** | not started |

### AND-11: five Indian locales — deferred

The five Indian locales are **not shipped**. Deferral was agreed by the reviewer on this
branch. The reason is volume and quality, not tooling: `write-translations.py` refuses a
partial table, so each locale needs all of the default file's strings (about 227) plus
plurals, and that wording needs a native reviewer before it reaches users. Machine text is
not shipped silently in their place.

To pick it up: add `tools/_tr_<locale>.py` for each locale, register it in
`tools/_translation_tables.py` and `LOCALE_NAMES`, run `write-translations.py`, and get a
native reviewer's sign-off per locale before adding a row above as "reviewed".

### Activity count label

The activity screen shows "N of M events" from the service's total (`activity_count_of`).
That string is translated in the five shipped locales like every other.

### Store listing versus in-app strings

These are separate decisions. The store listing (title, short description, screenshots) is
English only for the first release, and that is a hard gate. The five in-app locales are a
quality risk, not a compliance one: they ship, and the review debt is recorded above against a
date.

### `present-not-shipped` (not yet implemented)

If the release owner decides unreviewed strings must not ship, a locale is kept in the tables but
marked as present and not shipped. Dropping its `_tr_<locale>.py` table would hide the debt, and
`check-translations.py` would then stop naming the locale. The intended mechanism is a per-locale
`shipped` flag, read by the build, which excludes that locale's `values-<locale>` directory.
`check-translations.py` would still check the table. This is not implemented yet.
