# Release checklist

Items that must be resolved, or consciously accepted, before a store release. Each entry names
the file that records the detail. A release is blocked by any item marked **open**.

## Localisation

- [ ] **Native review of shipped locales — open.** Spanish, German, French, Hindi and Japanese
  were written by the authoring session, not a localisation service. Every string needs a native
  reviewer before the store listing is published. Per-locale status: `docs/localisation.md`.
- [ ] **Five Indian locales not shipped — accepted deferral (AND-11).** Bengali, Marathi, Tamil,
  Telugu and Kannada are not in the build. Adding them is a separate item, tracked in
  `docs/localisation.md`.

## Contract and backend

- [ ] **Contract fixtures not captured from the service — open (AND-04).** The fixtures in
  `data/src/test/resources/contract/` were written from the audit, not captured. Run
  `tools/capture-contract.sh` with a staging token, commit the output, and confirm the nightly
  contract job reports a match. Until then, the fixture tests prove the parser agrees with the
  fixtures, not that the fixtures agree with the service.
- [ ] **Nightly contract job has no token — check before release.** The job logs "Contract capture
  not configured" and skips when `ACE_ID_CONTRACT_TOKEN` is absent. It is not a pass.

## Permissions and store listing

- [ ] **`USE_FINGERPRINT` appears in the store listing — accepted (AND-12).** It is contributed by
  `androidx.biometric` and is needed on API 26–27 (minSdk 26). It is a normal install-time
  permission and is not overridden. Decision and evidence: comment in
  `app/src/main/AndroidManifest.xml`, and the "AND-12" notice annotations in `android.yml`.
- [ ] **Backup disabled and `hasFragileUserData` set — accepted (AND-12).** Uninstall is treated
  as sign-out. Recorded in `docs/architecture.md`.

## Build and verification

- [ ] **`android.yml` is green on the release commit.** Include the build, unit tests, Robolectric
  screen tests, lint on all four modules, and `assembleRelease`.
- [ ] **Live issuer tests passed on the release commit** (`live-issuer` job, manual dispatch).
