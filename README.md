# Ace ID for Android

Native Android application for Ace ID, built around the existing Ace ID identity platform.

## Guides

- **[Design system](docs/design-system.md):** verified visual tokens, typography, iconography, and Android design mapping.
- **[Backend integration](docs/backend-integration.md):** OIDC sign-in, native Bearer-token authentication, supported API endpoints, error handling, and security boundaries.

## Source of truth

- Existing web frontend and backend: [aceyash-dev/ace-id](https://github.com/aceyash-dev/ace-id) (private)
- Shared SDK, including Android authentication SDK: [tab-gl/aid-sdk](https://github.com/tab-gl/aid-sdk)
- This Android application: [tab-gl/AceID](https://github.com/tab-gl/AceID)

The Android app must preserve the existing Ace ID identity, integrate with the existing backend, and adapt the web design system to native Android patterns. Do not create a second identity backend or invent API contracts.
