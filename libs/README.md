# libs/

The Ace ID Android SDK AAR is resolved from this directory.

It is **not committed** (see `.gitignore`): binary blobs do not belong in review
history, and every developer and CI run must fetch the artifact through a
verified path instead of trusting a file someone once dropped here.

```bash
./tools/fetch-ace-id-sdk.sh
```

The script downloads `ace-id-sdk-android-<version>.aar` from the
`tab-gl/aid-sdk` release, checks it against the publisher's `SHA256SUMS`, and,
when `gradle/ace-id-sdk-<version>.sha256` exists, against that repository pin.

See `docs/build.md` for the full setup, the version, and how to switch to the
Maven Central coordinate once `cc.ace-base:ace-id-android` is published there.

## No artifact is committed yet

At the time this repository was assembled the sandbox could not reach the
release asset host, so **no AAR is present and no SHA-256 pin is committed**.
The build therefore fails at dependency resolution until you run the fetch
script — that is deliberate: it is better to fail loudly than to ship an
unverified binary.

Once you have one verified artifact (fetched through the script, or handed to
you out of band), record its digest so every later build must match:

```bash
./tools/fetch-ace-id-sdk.sh --pin      # writes gradle/ace-id-sdk-<version>.sha256
```

If the script cannot be used at all — for example on an air-gapped machine —
you can also install the artifact by hand as
`libs/ace-id-sdk-android-<version>.aar` and add the pin file yourself, but only
after checking the digest through a channel you trust.
