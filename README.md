# NOVA TRANSFER 2.0

NOVA TRANSFER is an Android local file-sharing project with a category-first interface.

## Included
- Apps, Photos, Videos, Music and Files tabs.
- MediaStore-backed local media browsing.
- Search and multi-select.
- Android runtime permission explanation and requests.
- Wi-Fi Direct peer discovery and connection flow.
- Receive room and TCP file receiver.
- GitHub Actions debug APK build.

## Build
The project is built by GitHub Actions using Java 17 and Gradle 8.9.

1. Push this project to the `main` branch.
2. Open the repository's Actions tab.
3. Open the successful `Build NOVA TRANSFER APK` run.
4. Download `nova-transfer-2.0-debug-apk`.

## Important test limitation
This source is a first integrated implementation, not a verified production release.
Test discovery, connection, and file transfer on two physical Android devices.
Wi-Fi Direct behavior and permissions vary by Android vendor and OS version.
