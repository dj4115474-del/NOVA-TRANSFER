# NOVA TRANSFER 2.0.2

Android local file-sharing project.

## Fix included in 2.0.2
- Corrected the Kotlin click-listener adapter in `actionButton`.
- Java compile target: JVM 17.
- Kotlin compile target: JVM 17.
- Version code: 22; version name: 2.0.2.

## Main features in this source
- Apps, Photos, Videos, Music and Files categories.
- MediaStore-based media browsing and search.
- Multi-selection.
- Nearby Wi-Fi Direct discovery and connection flow.
- Receive room and TCP transfer code.
- Runtime permission rationale and permission requests.
- GitHub Actions debug APK build.

## Build
Push to the `main` branch, open GitHub Actions, and download the APK artifact from the latest successful build.

## Validation note
The specific Kotlin callback type mismatch reported in build logs has been corrected in source. This environment does not have the Android SDK or Gradle installed, so a full Android build has not been run here. Confirm compilation in GitHub Actions and test transfers on two physical Android devices.
