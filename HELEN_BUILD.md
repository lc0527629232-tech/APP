# Helen Android build

This branch packages the supplied Helen web interface in an Android WebView wrapper. Minimum Android version: 4.1.2 (API 16), 32-bit ARM-compatible Java-only APK. Build workflow: `.github/workflows/android.yml`. The source HTML is restored from `app/src/main/assets/www/index.html.gz` during the build.

Note: Android 4.1.2 ships with an old WebView. Modern JavaScript APIs used by the original page may not run on that browser; the APK can compile but full feature compatibility on the original handset is not guaranteed without transpiling/polyfills or replacing the WebView engine.