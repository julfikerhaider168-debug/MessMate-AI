# Firebase project setup for MessMate AI

Use a new Firebase project and register one Android app.

## 1. Authentication

Enable both sign-in providers:
- Google
- Email/Password

The Android app uses Google Credential Manager and exchanges the Google ID token with Firebase Authentication. It also supports linking the second provider to the already signed-in UID from Settings.

## 2. Firestore

Create Cloud Firestore. The app uses Firestore only; Firebase Realtime Database is not used. The app's data root is `messes/messmate-main`.

The app's collections and document IDs are listed in `FIRESTORE_SCHEMA.md`. The starter rules are in the project-root `firestore.rules` file.

## 3. Android app registration

- Package name: `com.messmate.ai`
- App nickname: `MessMate AI`

The downloaded file must be placed at `app/google-services.json`.

## 4. Debug signing fingerprints

The project includes `app/messmate-debug.keystore`, which is used by the Debug workflow so the Debug signing identity remains the same between builds. Register these exact fingerprints in Firebase Project Settings → Your Android App → SHA certificate fingerprints:

- SHA-1: `4C:81:7D:75:7C:01:57:72:6E:6D:EB:70:F3:B9:87:26:C6:39:07:DF`
- SHA-256: `A4:99:86:96:E4:48:27:8F:AD:4A:DF:6F:5A:68:2A:57:BF:E3:1D:E4:75:CB:97:D0:D6:51:98:50:7E:A9:A9:A7`

Register both before downloading the final `google-services.json`. After Google sign-in is enabled and the fingerprints are registered, download the refreshed JSON and replace the file under `app/`.

The Release APK will have a different signing identity; it needs its own fingerprints once a private Release keystore has been configured.

## 5. Realtime Database and Storage

- Realtime Database: not required; Firestore snapshot listeners supply live updates.
- Cloud Storage: not used in this Spark-plan source. Profile photos can be taken from a Google account's existing photo URL; manual photo upload is not included.

## 6. GitHub Actions

Upload the project root files to the GitHub repository, then add `app/google-services.json` as a file in that path. Run **Actions → Build Debug APK**. The workflow runs unit tests, builds the APK, and publishes the Debug APK and signing report as artifacts.

The downloaded Debug APK is signed with the bundled Debug keystore. Its SHA-1/SHA-256 will match the values above.
