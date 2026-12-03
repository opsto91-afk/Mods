# Android release signing

Android upgrades require the same application ID and signing certificate as the installed APK. The original private key is required to update an existing installation; a newly created key cannot replace it. Do not uninstall without first backing up important app data (Android backup is disabled for this app).

For reproducible signing of future builds, configure GitHub Actions secrets `TSRK_KEYSTORE_BASE64` (base64 of the keystore), `TSRK_KEYSTORE_PASSWORD`, `TSRK_KEY_ALIAS`, and `TSRK_KEY_PASSWORD` in the repository settings. Never commit a keystore or passwords. Use the original key if upgrading existing installations. Keep a secure backup of the keystore. Partial configuration fails the build. If all four secrets are absent the build emits a warning and uses the ephemeral debug key; those APKs will generally not update each other. Verify the signing certificate fingerprint before distributing an APK.
