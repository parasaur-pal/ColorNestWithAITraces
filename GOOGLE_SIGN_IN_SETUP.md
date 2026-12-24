# Google Drive sign-in setup

ColorNest uses Firebase Authentication and Google Credential Manager for Google Drive sign-in.

1. Register an Android app in the Firebase project with package name `com.parasaurpal.colornest`.
2. Add the SHA-1 and SHA-256 fingerprints for the debug and release signing certificates.
3. Enable Google as an Authentication sign-in provider.
4. Download the new `google-services.json` and place it at `app/google-services.json` (this file is intentionally not committed).
5. For CI builds, provide the matching file as the `GOOGLE_SERVICES_JSON_BASE64` environment secret.

The web OAuth client in the Firebase configuration must belong to the same Google Cloud project. The former Android package identifier is no longer used.
