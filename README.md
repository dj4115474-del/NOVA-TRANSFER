# NOVA TRANSFER

A native Android Wi-Fi Direct file-sharing project. The initial implementation includes a dark interface, Android document picker, nearby Wi-Fi Direct discovery, peer connection, TCP file transfer, receive-to-Downloads support, transfer progress, and in-session transfer history.

## Build

- Android Studio: open this folder and let Gradle sync, then run the `app` configuration.
- GitHub Actions: push to `main` or `android-app`, or run **Build NOVA TRANSFER APK** manually from the Actions tab. Download the `nova-transfer-debug-apk` artifact.
- Required JDK: 17. Gradle: 8.9. Android Gradle Plugin: 8.7.3.

## Device use

1. Install the APK on both Android devices.
2. Enable Wi-Fi on both devices and open NOVA TRANSFER.
3. On the receiving phone, leave the app open.
4. On the sending phone, tap **Find nearby devices**, then connect to the receiving phone.
5. Choose a file. The sending phone transfers it to `Downloads/NOVA TRANSFER` on the receiving phone.

The connecting device requests client preference so the selected receiving device is normally the Wi-Fi Direct group owner. Android OEM Wi-Fi Direct behavior can vary. Keep both devices awake and NOVA TRANSFER open during the transfer.

## Current implementation boundaries

- This is an initial functional transfer build, not yet a feature-complete Xender replacement.
- The first transfer path is one-way per Wi-Fi Direct group: the group owner receives and the client sends. Bidirectional role switching, group/multi-recipient transfers, pause/resume, QR pairing, notifications, media-category browsing, app-package export, and persistent database history are planned follow-up work.
- Wi-Fi Direct support and discovery behavior depend on the Android device and OEM firmware.
- The project uses Android's Storage Access Framework for selecting files and MediaStore for received downloads; it does not request broad storage access.
- No cloud service, account, or paid API is required for local transfers.

## Security notes

The current local TCP transfer protocol does not yet implement end-to-end encryption or authenticated pairing. Use it only on trusted nearby devices and networks. Do not treat this first build as hardened for sensitive files. The next security milestone is authenticated pairing plus an encrypted transport and integrity verification.
