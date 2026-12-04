# Geba stage-1 core: build with no Android Studio
1. Unzip this folder on your computer.
2. Create a free account at github.com, then New repository (name: geba, Private).
3. "uploading an existing file": drag everything INSIDE the unzipped folder (app, .github, build.gradle.kts, settings.gradle.kts, gradle.properties) and Commit.
   If .github doesn't upload: Add file > Create new file, type  .github/workflows/build.yml  and paste the file's text.
4. Open the Actions tab. Wait for "Build APK" to turn green (5-10 min first time).
5. Click the run > Artifacts > geba-apk. Unzip it, send the .apk to your Android phone, install it (allow "unknown apps").
6. Open Geba, allow SMS, tap "test". Phone settings: Geba > Battery > Unrestricted.
If the build goes red, copy the error text and send it to Claude.
