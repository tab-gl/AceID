# Ace ID for Android

Native Android application for Ace ID, built around the existing Ace ID identity platform.

## Design system

The verified design-system extraction is documented in [docs/design-system.md](docs/design-system.md). It is based on the existing Ace ID web frontend and the shared Ace ID SDK authentication sheet.

## Source of truth

- Existing web frontend: [aceyash-dev/ace-id](https://github.com/aceyash-dev/ace-id) (private)
- Shared SDK, including Android authentication SDK: [tab-gl/aid-sdk](https://github.com/tab-gl/aid-sdk)
- This Android application: [tab-gl/AceID](https://github.com/tab-gl/AceID)

The Android app must preserve the existing Ace ID identity, integrate with the existing backend, and adapt the web design system to native Android patterns. Do not create a second identity backend or invent API contracts.
