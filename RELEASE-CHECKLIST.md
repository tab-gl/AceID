# Release checklist

A store release is blocked by every item marked **open**. Items marked **accepted** are
decisions already taken; each names the file that records the reasoning. Items marked
**tracked** are dated debts the release owner has decided to carry: they are not blockers, and
they say what closes them.

## Store-submission risks (decision gates)

- [x] **DECIDED — the store listing is English only for the first release.** Recorded by the
  release owner on 2026-12-23. No store listing text or screenshots are submitted in es, de, fr,
  hi or ja until a native reviewer has signed off that locale and this item is revised. This gate
  covers the listing only. It does not cover the in-app strings.

- [ ] **TRACKED — review debt for the five in-app locales (does not block the release).**
  Spanish, German, French, Hindi and Japanese ship in the app and their strings have not been
  reviewed by a native speaker; the release owner accepted that risk, so this is a dated debt and
  not a gate. Due **2027-01-31** (proposed; the release owner should confirm). Closing it means a
  native speaker reads every string in `values-<locale>/strings.xml`, and the reviewer, date and
  scope are recorded in the status table in `docs/localisation.md`. If the release owner later
  decides unreviewed strings must not ship, the locale moves to the `present-not-shipped` state
  described in `docs/localisation.md`. It is not removed from the tables.

- [ ] **OPEN — the app's contract with the service is not verified.** The fixtures in
  `data/src/test/resources/contract/` were transcribed from the audit, not captured from the
  service (AND-04). A green test run proves that the parser agrees with those fixtures. It does not
  prove the fixtures agree with the service. The only check against the live service is
  `tools/capture-contract.sh`, which needs a staging token: run it, commit the output, and confirm
  the nightly contract job reports a match. Until then, treat the contract as unverified.

- [ ] **Nightly contract job is skipped without a token — confirm before release.** Without
  `ACE_ID_CONTRACT_TOKEN` the job logs "Contract capture not configured" and skips. A skip is not a
  pass.

- [ ] **AND-11: five Indian locales are not shipped — accepted deferral.** Bengali (`bn`), Marathi
  (`mr`), Tamil (`ta`), Telugu (`te`) and Kannada (`kn`) are not in the build. Adding them is a
  separate item, tracked in `docs/localisation.md`.

## Permissions and store listing

- [ ] **`USE_FINGERPRINT` appears in the store listing — accepted (AND-12).** It is contributed by
  `androidx.biometric` and is needed on API 26–27 (minSdk 26). It is a normal install-time
  permission and is not overridden. Decision and evidence: the comment in
  `app/src/main/AndroidManifest.xml`, and the "AND-12" notice annotations in `android.yml`.

- [ ] **Backup disabled and `hasFragileUserData` set — accepted (AND-12).** Uninstall is treated as
  sign-out. Recorded in `docs/architecture.md`.

## Build and verification

- [ ] **`android.yml` is green on the release commit.** This covers the build, unit tests,
  Robolectric screen tests, lint on all four modules, `assembleRelease`, and the
  "Robolectric runtime" notice.

- [ ] **Live issuer tests passed on the release commit** (`live-issuer` job, manual dispatch).

- [ ] **Watch: Maven Central HTTP 429 on the Robolectric runtime.** The pinned
  `android-all-instrumented` artifact was rate-limited once, on the first `main` run after the
  dependency change. Watch `main` and PR runs until 2026-12-30. If the 429 recurs, the fix is
  Robolectric's documented offline mode: fetch the artifact once into `robolectric.dependency.dir`
  and set `robolectric.offline=true`. Do **not** add a retry loop around the download; that hides
  a flaky dependency until it fails on release day.
