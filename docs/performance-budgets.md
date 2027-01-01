# Performance budgets

These are **targets**, written down so a measurement has something to be judged
against. None of them has been measured yet: that needs a release build on a real
low-end device (checklist 85, 89). When a budget is missed, record the journey, device,
network and result in the before-and-after report (checklist 100) before changing code.

| Area | Budget | Notes |
| --- | --- | --- |
| Cold start to first frame | ≤ 2.0 s on a mid-range device, release build | Splash stays until session restore; no network on the critical path |
| Warm start to first frame | ≤ 0.8 s | Process already alive |
| Frame time on the main screens | ≤ 16 ms median; jank (> 16 ms frames) under 1 % of frames while scrolling | Activity list is a `LazyColumn` with stable keys |
| Tap to visible feedback | ≤ 100 ms | Optimistic local changes (theme, haptics, lock) apply at once |
| API call, p95 | ≤ 1.5 s on a good connection; the client times out at 10 s | `ApiFactory` connect and read timeouts; retries are bounded and jittered |
| Release APK size | ≤ 16 MB universal | Enforced in CI (`android.yml`, "APK size budget") |
| Debug APK size | ≤ 32 MB | Enforced in CI |
| Fonts | ≤ 700 KB for Geist Pixel; CS Asena Pixel unchanged | Geist Pixel is the subset (see `checklist-audit.md`, row 18) |
| Background work | One WorkManager job per 6 h, network-connected only, one 25-entry page | `ActivityCheckWorker` |
| Memory | No growth across a 10-minute scroll-and-navigate soak | LeakCanary in debug; StrictMode logs in debug |

How to check a budget: run the release build on the device, repeat the same journey three
times, and take the median. Keep the device, Android version, network and data set in the
record.
