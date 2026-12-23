# Release checklist

A store release is blocked by every item marked **open**. Items marked **accepted** are
decisions already taken; each names the file that records the reasoning.

## Store-submission risks (decision gates)

- [ ] **OPEN — five shipped locales have no native review.** Spanish (`es`), German (`de`),
  French (`fr`), Hindi (`hi`) and Japanese (`ja`) were written by the authoring session, not a
  localisation service. Submitting a store listing in these languages is a release decision, and
  it needs one of the following, recorded before submission:
  - **(a)** a native reviewer's sign-off for each locale, named and dated in the status table in
    `docs/localisation.md`; or
  - **(b)** the five locale directories removed from the build, so the store listing is English
    only until review is done.

  Owner of this decision: the release owner. Neither option has been chosen.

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
