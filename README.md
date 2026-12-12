# Pump Alarm — Kotlin + Rust

Application Android prototype :
- Kotlin / Jetpack Compose : interface, permissions, alarm scheduling, CameraX and ML Kit pose landmarks.
- Rust (JNI) : repetition counter state machine.
- GitHub Actions : cross-compiles Rust for Android ABIs and builds the debug APK.

## Build with GitHub Actions
1. Create a GitHub repository and upload the project contents.
2. Push to `main` (or `master`) or open **Actions → Android APK → Run workflow**.
3. Download the `pump-alarm-debug-apk` artifact from the completed workflow.

## Important prototype notes
- Camera-based counting is an initial elbow-angle prototype. It needs real-device testing and threshold tuning; it can miscount if the whole upper body/arms are not visible or the phone angle is poor.
- Alarm scheduling is a one-shot alarm; Android exact-alarm permission and battery restrictions may affect delivery.
- The emergency stop is always available on the challenge screen.
- This is a debug APK build, not a Play Store release.
