# Tab 4 Themes • Samsung SM-T230NU

This offline comparison app uses Android 4.4.2 framework widgets. No permissions, network requests, native libraries, AndroidX, third-party runtime libraries or custom widget artwork. Only the theme preference persists across fresh launches. Use sample text, since Android can save field contents in activity state.

## Try the supplied APK first

1. Install Google's [Platform Tools](https://developer.android.com/tools/releases/platform-tools) on a trusted computer. Add the extracted platform-tools folder to PATH. Alternatively run commands from that folder using ./adb on macOS/Linux or .\adb.exe in Windows PowerShell in place of adb.
2. On the tablet open Settings → General → About device (the General tab may be absent). Tap **Build number** seven times. Go back to Developer options, turn them on and enable **USB debugging**.
3. Unlock the screen and use a microUSB **data** cable. Choose Media device (MTP) if needed. Accept the RSA fingerprint prompt only for your computer. ADB installation normally needs no Unknown sources setting.
4. Run the following from the folder containing the downloaded APK. The device should show as **device**, the model should be SM-T230NU and SDK should be 19.

~~~sh
adb devices -l
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell wm size
adb shell wm density
adb install -r Tab4Themes-debug.apk
adb shell am start -n local.tab4.themes/.MainActivity
~~~

The launcher entry is **Tab 4 Themes** with the framework fallback icon. Disable debugging when finished. This is a debuggable test build. Keep it for local testing only.

## How to compare themes

Start with **Device Default Light**. Use **Change theme** in the page or action bar to switch to **Holo Light** and back. Android recreates the activity to reinflate all views. The visible heading identifies the active theme. Dismiss a dialog before changing themes. The choice is saved locally. The launch window can briefly use the manifest's Device Default Light even when returning to Holo.

| Inspect on the tablet | What to compare in both themes |
|---|---|
| Action bar and options menu | Title, background, overflow, selection feedback. Try the overflow dots or the firmware's menu access if provided. |
| Buttons and input | Hold down an enabled button, compare the disabled one, focus the field, type and dismiss the keyboard with Back. |
| Choices | Toggle the check box and switch, select the second radio button, open the spinner, drag the slider. |
| Dialog | Tap Show dialog or use the options menu. Compare title, dividers, dimming and buttons. Try Cancel, OK and Back. |
| Scrolling and rotation | Select a row, fling down and back, rotate each way with auto-rotate enabled. Check text, controls, selected row, clipping, keyboard resizing and scrolling. |
| Samsung reference | Compare similar controls in the tablet's Settings app under the same font and display settings. |

Capture each view in the same state. Run these commands once, switch themes, then repeat with a different filename. Pulling a file avoids binary redirection issues in older Windows shells.

~~~sh
adb shell screencap -p /sdcard/tab4-device.png
adb pull /sdcard/tab4-device.png .
~~~

**Why start with Device Default Light?** The unsuffixed Theme.DeviceDefault is the dark variant. Comparing the two Light variants avoids mixing a brightness change into the test. The [Android 4.4.2 framework source](https://android.googlesource.com/platform/frameworks/base/+/android-4.4.2_r1/core/res/res/values/themes_device_defaults.xml) defines Theme.DeviceDefault.Light with Theme.Holo.Light as its parent and manufacturer-customizable references for widgets, action bars and dialogs. Samsung can supply different drawables, dimensions, colors and state feedback via those references. Holo Light is the more standardized Android 4.x reference. Both are genuine system themes. Some controls may look identical. The stock SDK and an emulator cannot predict the Samsung result.

A Samsung app may use private widgets, branded graphics, special headers or its own layout. No public theme guarantees those. If the comparison reveals a specific gap worth closing, implement only that element with public API 19 XML resources and state selectors. Avoid private Samsung resource IDs. See [Android's Holo and DeviceDefault explanation](https://android-developers.googleblog.com/2012/01/holo-everywhere.html) and [framework styles](https://developer.android.com/reference/android/R.style).

## Rebuild on a computer

Use a supported desktop OS and a patched **JDK 17**. Set JAVA_HOME to its root, put its bin directory on PATH and check java -version and javac -version. The Gradle wrapper downloads Gradle 8.7 and verifies its distribution checksum. No system Gradle or Android Studio required. The first build needs internet on the computer.

1. Install Google's [Android SDK command-line tools](https://developer.android.com/studio#command-tools). Arrange the extracted bin and lib under ANDROID_HOME/cmdline-tools/latest. Set ANDROID_HOME to the SDK root. Add its cmdline-tools/latest/bin and platform-tools directories to PATH. On Windows use sdkmanager.bat. If the latest SDK manager requires a higher Java version, use that JDK for SDK management only, then switch back to 17 for Gradle.
2. Review the SDK licenses and install the packages below. In Android Studio's SDK Manager use Show Package Details and unhide obsolete packages if needed.

~~~sh
sdkmanager --list --include_obsolete
sdkmanager "platforms;android-19" "build-tools;34.0.0" "platform-tools"
~~~

3. Extract the source ZIP. From the Tab4 directory on Linux/macOS run the following. On Windows replace ./gradlew with .\gradlew.bat and skip chmod.

~~~sh
chmod +x gradlew
./gradlew --version
./gradlew clean :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
~~~

**Signing matters.** The supplied APK uses a workspace debug key. Your first local build creates its own key. If switching keys, first uninstall the prototype with the command below. This erases its local settings and saved state. Then repeat the installation. Keep using the same local key for subsequent updates. No signing key is bundled. Before storing real data, choose a durable private signing key and back it up securely.

~~~sh
adb uninstall local.tab4.themes
~~~

4. Optional checks using executables from ANDROID_HOME/build-tools/34.0.0 (apksigner.bat on Windows).

~~~sh
aapt dump badging app/build/outputs/apk/debug/app-debug.apk
apksigner verify --verbose --min-sdk-version 19 --max-sdk-version 19 app/build/outputs/apk/debug/app-debug.apk
~~~

Look for SDK and target 19 and v1 true. A warning about the META-INF Gradle metadata entry concerns build metadata outside v1 coverage. KitKat needs v1 JAR signing. A v2-only APK will fail. A newer signature in addition to v1 is fine.

## Compatibility decisions

| Setting | Why this value |
|---|---|
| minSdk 19 | The install floor. It must be at most 19 for this tablet. It does not restrict installation to Samsung or prevent installation on newer OS versions. |
| targetSdk 19 | Selects KitKat-era compatibility behavior. A higher target alone does not set the installation floor. Google Play target policy is irrelevant to this private build. |
| compileSdk 19, Platform 19 revision 4 | Compile against Android 4.4.2 stubs. This limits accidental new API use. A newer compile SDK can also run on 19 if every API, resource and dependency is compatible. |
| AGP 8.5.2, Gradle 8.7, Build Tools 34.0.0 | Tested together here. These are host tools. Build Tools 34 can emit code for API 19. Keep these versions pinned and decline automatic upgrade prompts. |
| JDK 17, Java source and target 8 | JDK runs Gradle and javac. D8 converts the compiled classes to DEX. The tablet uses Android's runtime and KitKat libraries. Java 8 language support does not add java.time or streams to KitKat. |

The CLI build is the reference if a newer IDE rejects this plugin. No 2014 IDE, obsolete Java 6 install or legacy Eclipse plugin is needed. This reproduces the build configuration, not identical signed bytes across keys. The build opts out of lint's ExpiredTargetSdkVersion Play policy rule only. Run ./gradlew :app:lintDebug to check for API usage errors. Warnings about newer SDKs, the generic launcher icon and ordinary buttons left with their native backgrounds are expected for this sampler.

### Where to edit

- settings.gradle, build.gradle, gradle/wrapper and gradlew scripts pin the build system and repositories.
- app/build.gradle sets SDK levels, application ID, signing and Java compatibility.
- app/src/main/AndroidManifest.xml defines the normal system-managed window and launcher activity.
- app/src/main/java/local/tab4/themes/MainActivity.java chooses a theme before inflation and handles actions and saved state.
- app/src/main/res/layout/main.xml contains the native single-choice ListView. controls.xml is its scrollable header. res/menu/actions.xml and res/values/strings.xml define menu items and labels.

A single ListView recycles rows and scrolls the controls with the list, avoiding a nested vertical ScrollView. The layout uses 16dp padding, 48dp minimum control heights, 22sp and 18sp headings and theme-default body text. Available dp equals pixels × 160 / effective density in dpi before window decorations. Never infer density from the diagonal alone. The same flexible layout works across window sizes by design. No fixed 800px width, immersive mode, translucent bars, manual system offsets, orientation lock, bitmaps, background services or custom animations. The framework handles the status area, any navigation area and keyboard resizing.

For later work, prefer framework ActionBar over Toolbar (API 21), ListView and ArrayAdapter over RecyclerView, findViewById with casts over requireViewById (API 28), SharedPreferences over DataStore for small settings, and SQLiteOpenHelper for structured local data. Keep disk and network work off the UI thread using an ExecutorService and a main-thread Handler. Check actual requirements before adding storage or background work.

### Checks before adding features

- **Internet and authentication** would need INTERNET and working Wi-Fi. API 19 has TLS 1.2 support but it is not generally enabled by default on old client sockets. Check the actual provider, clock, trust roots, certificate chain, ciphers and endpoint. Old WebView and browser versions may fail current sign-in requirements. Never bypass verification or weaken server security. Avoid sensitive logins on an unpatched device. Reassess if the service requires newer clients.
- **Bluetooth** classic and BLE central APIs exist on 19. Verify the exact profile, BLE feature and peripheral. Use BluetoothAdapter.startLeScan for KitKat BLE, not BluetoothLeScanner (21). Check BLUETOOTH and BLUETOOTH_ADMIN for discovery. Do not assume BLE advertising support.
- **GPS** can use LocationManager.GPS_PROVIDER with ACCESS_FINE_LOCATION, subject to provider availability, settings and acquisition time. Offline maps are a separate requirement.
- **Infrared** has ConsumerIrManager on API 19. Check FEATURE_CONSUMER_IR, the service, hasIrEmitter() and supported frequencies before requesting TRANSMIT_IR for use. The port alone does not establish standard API support or reception.
- **Other hardware** needs feature checks and a real test. Use android.hardware.Camera on 19 instead of camera2 (21). Test removable storage writes under KitKat restrictions. Prefer app-specific storage or ACTION_OPEN_DOCUMENT for user-selected files. Do not plan around NFC or cellular service.

## Troubleshooting

| Symptom | Check |
|---|---|
| SDK location or target missing | Check ANDROID_HOME and that platforms/android-19/android.jar exists. Alternatively put sdk.dir=/absolute/path/to/sdk in local.properties, using forward slashes on Windows. Verify package names with sdkmanager --list --include_obsolete. |
| Gradle fails to start or resolve artifacts | Run ./gradlew --version with JDK 17. Check the computer's proxy, time, Google Maven, Maven Central and Gradle distribution access. Do not disable TLS checks. Use --offline only after downloading the required artifacts. |
| No USB device | Try a different data cable, direct USB port and MTP. On Windows use the [Samsung USB driver](https://developer.samsung.com/android-usb-driver). On Linux check udev rules and user permissions. |
| unauthorized or offline | Unlock and approve the computer. Reconnect, try adb kill-server then adb start-server. If necessary revoke USB debugging authorizations on the tablet if available and reconnect. Use adb -s SERIAL before a command if several devices are listed. |
| INSTALL_FAILED_OLDER_SDK | Inspect the exact APK's minimum SDK and confirm the tablet SDK. |
| UPDATE_INCOMPATIBLE or inconsistent certificates | Use the same signing key or uninstall this prototype first, losing its data. |
| NO_CERTIFICATES or parse error | Verify v1 signing, re-copy the complete APK and check its SHA-256. |
| INSUFFICIENT_STORAGE | Free internal space. A microSD card does not guarantee internal install capacity. |
| Crash or unexpected behavior | Run adb logcat -v time AndroidRuntime:E "*:S" and reproduce. Record the exception, model, firmware build number and theme. Redact private data before sharing. |

## Official references

[SDK levels](https://developer.android.com/guide/topics/manifest/uses-sdk-element) · [AGP 8.5 compatibility](https://developer.android.com/build/releases/past-releases/agp-8-5-0-release-notes) · [Java build versions](https://developer.android.com/build/jdks) · [sdkmanager](https://developer.android.com/tools/sdkmanager) · [Hardware device setup](https://developer.android.com/studio/run/device) · [ADB](https://developer.android.com/tools/adb) · [apksigner](https://developer.android.com/tools/apksigner) · [TLS protocols](https://developer.android.com/reference/javax/net/ssl/SSLSocket) · [Consumer IR](https://developer.android.com/reference/android/hardware/ConsumerIrManager)
