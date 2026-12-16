AL QURAN – ANDROID APP (APK) BUILDER
====================================

You do NOT need Android Studio. GitHub builds the APK for you, free, in about 5-10 minutes.

1. Make a free account at github.com (if you do not have one).
2. Click "+" (top right) > "New repository". Name it  al-quran-app  . Choose "Public" or "Private". Click "Create repository".
3. On the new repository page click "uploading an existing file".
4. Unzip this folder on your PC. Open it, select EVERYTHING inside
   (www, icons, .github, package.json, capacitor.config.json, README.txt)
   and drag it all into the GitHub upload page. Wait until the upload bar finishes.
   Click "Commit changes".
   (If the hidden folder .github is not uploaded: click "Add file" > "Create new file",
    type   .github/workflows/build-apk.yml   as the name, paste the text of build-apk.yml, and commit.)
5. Click the "Actions" tab. A run called "Build Android APK" starts by itself.
   (If it does not: click "Build Android APK" on the left > "Run workflow".)
6. Wait for the green tick. Click the run, scroll down to "Artifacts",
   and download  Al-Quran-APK  (it is a zip containing app-debug.apk).
7. Send app-debug.apk to your phone (Google Drive, WhatsApp, USB). Tap it to install.
   Android may ask you to allow "Install unknown apps" for your browser or Files app. Allow it once.

Notes
- This is a debug APK. It installs and works normally for personal use. It is not for the Google Play Store.
- The app needs internet for the Quran text, translations, word meanings and tafsir.
- Your bookmarks are saved inside the app on that phone. Use Export / Import in Bookmarks to move them.
- If the build turns red, open the failed step, copy the last 30 lines of the log and send them to Claude.
