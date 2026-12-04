# BORUN RECORDER

Android voice recorder app.

## Features
- Record audio from the microphone
- Pause and resume recording (Android 7.0+)
- Save recordings as M4A files
- Play and delete saved recordings

## Build APK
GitHub Actions builds a debug APK whenever code is pushed to `main`.

1. Open the **Actions** tab in this repository.
2. Open the latest **Build BORUN RECORDER APK** run.
3. Wait until it finishes successfully.
4. Open the run and download the **BORUN-RECORDER-debug** artifact.
5. Extract the ZIP file to get `app-debug.apk`.

The app stores recordings in its app-specific Music folder.
