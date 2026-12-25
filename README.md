# **SK NEXORA** for Android

# SK NEXORA

**Your Personal AI. Your Privacy. Your World.**

SK NEXORA is a personal AI assistant designed to bring intelligent assistance, creativity and productivity together in a premium dark-themed Android application.

## Vision

To create a powerful, accessible and privacy-focused personal AI experience with offline capabilities.

## Planned Features

- Offline AI conversations
- English and Kannada quote generation
- Intelligent brainstorming
- Educational assistance
- Image and PDF attachments
- Mathematical calculations
- Automatic spelling correction
- Current affairs and news assistance with internet access
- Multiple AI performance modes
- Chat sharing and management
- Chat backup and restore
- In-app security
- Home screen widget
- Premium AMOLED dark interface

## Platform

Android

## Developer

**SRIKANTH DESIGNS**

Part of the SK App Ecosystem.

## Project Status

Under active development and continuous improvement.

---

**SK NEXORA — Intelligence Beyond Boundaries.**

This is the v1.1 build project for the single Android application `com.sk.nexora`, version code 2. Lite is embedded in the APK. No development tools are needed to install the finished APK. The accompanying quick-start guide covers installation, models and backup.

## Rebuilding on Linux

Use a JDK with the compiler module (tested on OpenJDK 21), Python 3.10+, bash, Info-ZIP, Android platform 35 and Android SDK Build Tools 35.0.0. The project uses aapt2, javac, D8, zipalign and apksigner directly. There is no Gradle dependency resolution. Use a private working directory with about 3 GB free.

1. Unzip this archive. Enter the project folder.
2. Put the released APK somewhere outside this folder. Run the following commands with your own paths.

```bash
export ANDROID_HOME=/opt/android-sdk
python3 prepare.py /absolute/path/SK-NEXORA-v1.1.apk
export KEYDIR=/absolute/path/to/private/signing-folder
./build.sh
python3 tests/package.py out/SK-NEXORA-v1.1.apk
```

The extraction command copies only the expected 396,705,472-byte Lite model and checks its SHA-256. The model is omitted from this source ZIP to avoid a second large download. If needed, obtain the exact Lite GGUF in `assets/models.json`, place it here as `lite.gguf` and run the build. A different hash fails the build. The optional environment variables `BT`, `ANDROID_JAR`, `MODEL` and `OUT` override the corresponding SDK, model and output locations.

For ordinary development work, keep the supplied key offline. To sign a test copy with a new local key, use a separate test device or emulator. The script expects a PKCS12 file named `nexora.p12`, alias `nexora`, with its password in `pass.txt`.

```bash
umask 077
export KEYDIR="$(mktemp -d)"
openssl rand -hex 24 > "$KEYDIR/pass.txt"
keytool -genkeypair -storetype PKCS12 -keyalg RSA -keysize 3072 -keystore "$KEYDIR/nexora.p12" -alias nexora -validity 3650 -storepass:file "$KEYDIR/pass.txt" -dname "CN=Local Test"
./build.sh
```

For an update to an installed v1.1, use the original v1.1 signing kit in a separate private folder. Increment the Android version code and label, update the version text in `assets/panel.js` and the HTTP user agent in `Engine.java`, then test installation and restore before distribution.

```bash
VERSION_CODE=3 VERSION=1.2 ./build.sh
```

The v1.0 signing key was lost in a workspace reset. Android cannot update that build in place with this key. Create and verify a password-protected backup outside the app before removing any earlier installation. Never put private keys or password files into a source archive.

## Project map

- `src/com/sk/nexora` contains the Android activity, local chat fallback, native generation interface, storage, Android document integration, downloads, news retrieval, notifications and widget.
- `assets` contains the editable interface, chat routing, document analysis, presentation and spreadsheet exporters, exact logo and model catalog. Android serves these bundled files inside WebView. Directly opening index.html outside the Android app has no native bridge.
- `res` and `AndroidManifest.xml` configure the Android application, splash, widget and Android share targets.
- `lib` contains the tested ARM64 and x86-64 inference binaries used by the release. These are the same native libraries retained from v1.0.
- `native` includes a rebuilt JNI adapter and the matching upstream llama.cpp b7150 source archive for future engine work. This adapter was reconstructed and compiled for both targets. It is a maintainable alternative build of the same interface. It is not the exact source file that produced the preserved binaries.
- `tests` contains the release content verifier, the backup record test and the browser interaction suite.
- Third-party notices are under `assets/licenses` and in the upstream native archive.

The original interface and artwork were recovered from the first signed build. The Android Java and resources were reconstructed from that build, corrected, then recompiled for this version. The normal script uses the supplied native binaries, which avoids changes to the tested engine.

## Optional native rebuild

Use the Android NDK r27c Linux package, CMake 3.22 to 3.31 and Ninja. Run in a copy of the source as this command replaces both native libraries. The included runtime source has SHA-256 `91ee478a935d4ec5fbac3f236bd49c3dbd86fa0967aff36ca4b74d11e289f261`.

```bash
mkdir -p native/build
tar -xzf native/llama.cpp-b7150.tar.gz -C native/build
export LLAMA="$PWD/native/build/llama.cpp-b7150"
export ANDROID_NDK_HOME=/opt/android-ndk-r27c
JOBS=4 ./native/build.sh
./build.sh
```

The JNI bridge uses 4,096 context tokens and CPU inference. A long document contributes selected excerpts. Each request uses one model and at most one image. Model files, Android private keys and app PINs are excluded from portable backups.

## Verification

```bash
./tests/backup.sh
python3 tests/package.py out/SK-NEXORA-v1.1.apk
python3 -m pip install playwright
python3 -m playwright install chromium
python3 tests/interface.py /tmp/nexora-ui
```

The browser suite uses the real packaged interface and a simulated Android bridge. To use a local test Chromium, set `CHROME` to its absolute path. It checks model routing, editing, privacy, file preparation, menus, calculator, export and shift calculations without calling a remote model. The Java test checks backup framing, Unicode, attachments and rejection of corrupt data. Neither test replaces a phone trial.

On a clean test Android device, try a short offline prompt, reopen that chat, test PIN and biometric unlock, create a disposable encrypted backup and restore it. Test voice with an offline language pack, add and resize the widget, and verify reminders on the intended phone. Verify optional model downloads, a scanned page and live sources before relying on them. Android may delay scheduled jobs. Local models can make mistakes, including in mathematical, professional and Kannada answers.
