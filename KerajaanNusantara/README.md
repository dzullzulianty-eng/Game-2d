# Kerajaan Nusantara — Android

This folder is reserved for the native Java Android project.

## Source archive required

Upload the prepared file **KerajaanNusantara-Android-Source.zip** into this folder. The ZIP contains the Android Studio project in a `KerajaanNusantara/` directory. The embedded debug keystore was removed so CI can generate its own debug signing key.

The repository workflow `.github/workflows/kerajaan-nusantara-apk.yml` starts automatically when the ZIP is pushed to this path, then builds a debug APK using JDK 17, Gradle 8.7 and Android SDK 34.

## Download the APK

After a successful run, open the repository's **Actions** tab, select **Kerajaan Nusantara Android APK**, open the latest successful run, and download the artifact named **Kerajaan-Nusantara-Android-APK**.

## App compatibility

- Package: `com.kerajaan.game`
- Minimum Android version: Android 8.0 (API 26)
- Build type: debug APK for testing; not a Play Store release signing build.
