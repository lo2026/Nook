# Personal Reader

An offline Java and XML reader for the Samsung Galaxy Tab 4 7.0 SM-T230NU running Android 4.4.2 (API 19, ARMv7). The repository name can change independently of the installed application ID `local.tab4.reader`. Version 1.1 keeps the same package as 1.0. Install with the same signing key to preserve the library.

**Prototype for trusted local files.** KitKat and the bundled PDF engine are old. Never open untrusted downloads with this build. Host tests cover archive handling and local file discovery. PDF rendering, Android image decoding, Samsung controls and real battery use still need verification on the tablet.

## Reading

1. Choose **Import book → Internal storage → Find books** to search all readable folders on the selected volume, or open **Downloads** or a folder on the microSD card directly. Tap a result to import it. Back leaves search results or moves up one folder. The native browser recognizes PDF, EPUB, CBZ and CBR extensions regardless of case, without relying on the Android media index or MIME type. A search returns up to 2,000 results. If needed, open a narrower folder and search there.
2. A private copy stays readable with the card ejected. Imports are limited to 512 MiB per book and reserve 48 MiB of free internal space at the start of the copy. A file is checked for readability when first opened. Importing again creates another copy.
3. Use recent order, title order or favorites. Long press a title to change its favorite status or remove its private copy and bookmarks. Uninstalling erases the entire private library. Keep original files.
4. Tap a book to resume. Tap the sides to move a screen at a time, then change section or page. Drag vertically to scroll. Tap the center to hide or reveal the control strip. Back returns to the library.
5. **Go to** jumps to a numbered EPUB section or image/PDF page. **Bookmarks** saves a position or opens and deletes saved positions. EPUB anchors use text offsets. Image anchors use a fraction of the vertical scroll range.
6. **Display** sets paper color, 14–36 sp EPUB type, reading-window brightness, grayscale, fit-to-width and reversed edge taps. The leftmost brightness position follows the system. Night mode inverts PDFs and changes text and surroundings. Comic artwork retains its polarity.

## Format coverage

| Format | First version | Limits |
|---|---|---|
| EPUB | OPF spine order, decoded relative paths, reflowed UTF-8 chapter text | Text only. No DRM, CSS layout, illustrations, embedded fonts, scripts or fixed-layout support. Maximum 2 MiB per metadata file or chapter. |
| PDF | One rasterized page at a time, fit page or width | No password handling, text selection, annotations or search. Render resolution capped at 2.4 MP. |
| CBZ | Natural filename ordering, JPEG, PNG, static GIF and KitKat-compatible WebP | Decodes one sampled image at a time. Maximum 24 MiB per extracted image. |
| CBR | Same image handling through Junrar | Single-volume, non-solid, unencrypted RAR4 only. Convert RAR5 or solid archives to CBZ first. |

The reader is a normal scrolling Android View hierarchy. There is no frame loop, polling, wake lock, background service, notification or network permission. Android may still redraw for system events. The LCD continues refreshing and its backlight remains on. Grayscale changes appearance. Reducing brightness can reduce backlight power. No root access or refresh-rate changes are attempted.

## Theme and storage

**⋮ → App theme** switches between Device Default Light (the default, with the framework dark action bar variant) and Device Default Dark. The native action bar has a green background. The choice applies to the library, browser and reader controls. Paper color stays independent. Night paper always uses dark reader controls. **⋮ → About** shows the installed version and credits.

KitKat grants READ_EXTERNAL_STORAGE at installation. This lets the browser list shared internal storage and mounted cards, including folders without a media index. Other apps’ private directories remain inaccessible. No write, network or root permission is requested. Only the selected file is copied, and its original is never modified. If a provider exposes a document outside the browser, try **⋮ → System file picker** or **Other file picker**.

## Build

Use JDK 17, Gradle 8.7 (wrapper), AGP 8.5.2 and Android SDK Build Tools 34.0.0. Set JAVA_HOME and ANDROID_HOME and put the SDK's cmdline-tools/latest/bin and platform-tools directories on PATH. Review SDK licenses when prompted. Initial dependency downloads require internet on the build computer.

~~~sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "platform-tools"
chmod +x gradlew
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
~~~

On Windows skip chmod and use .\gradlew.bat instead of ./gradlew. The APK is at app/build/outputs/apk/debug/app-debug.apk. The only disabled lint check is ExpiredTargetSdkVersion for Play publishing. NewApi stays enabled. This is a private sideload project.

The reader compiles with SDK 34 so D8 can backport Java library calls for Junrar. Minimum and target remain API 19. The original dependency-free theme sampler compiled with SDK 19. On KitKat the reader uses support multidex and v1 signing. All UI controls are platform Views.

| Dependency | Why it is present |
|---|---|
| [PdfiumAndroid 1.9.0](https://github.com/barteksc/PdfiumAndroid) | Android PdfRenderer starts at API 21. This older binding declares minSdk 14 and supplies ARMv7 native binaries. Only use trusted PDFs. |
| Support collections 28.0.0 | ArrayMap required by Pdfium. Its broad support-v4 dependency is excluded. |
| [Junrar 7.6.1](https://github.com/junrar/junrar) | RAR decompression for compatible CBR archives. |
| desugar_jdk_libs_nio 2.1.5 and legacy support multidex | Java library backports and loading additional DEX files on Dalvik. |
| JUnit 4.13.2 | Host tests only. |

## Install and verify

On the tablet, tap Build number seven times under Settings → About device. Enable USB debugging under Developer options. Connect a microUSB data cable and accept your trusted computer's RSA prompt. Use Samsung's USB driver on Windows if needed.

~~~sh
adb devices -l
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abi
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n local.tab4.reader/local.tab4.themes.LibraryActivity
~~~

Expect 19 and armeabi-v7a. Disable USB debugging after testing. No private signing key is in Git. Using a different debug key for an update causes a signature conflict. Keep using one key to preserve data. Uninstalling will delete copies and bookmarks.

### Tablet checklist

- Test a trusted file of each format in airplane mode. Verify both portrait and landscape. Eject the microSD safely after importing.
- Read midway through a long section, add two bookmarks, change text size and rotate. Go back, reopen, then test after process restart.
- Check page order for 2.jpg and 10.jpg. Try manga taps, fit width, grayscale and night. Check brightness returns to normal outside the reader.
- Check light and dark themes after relaunch, verify the About version and compare native controls with Samsung Settings. A stock emulator cannot reproduce Samsung's theme resources.
- If a file fails, record its format and firmware build. Use adb logcat -v time AndroidRuntime:E "*:S" for crashes. Do not post private book files or personal logs publicly.

[Android storage access](https://developer.android.com/guide/topics/providers/document-provider) · [Java API desugaring](https://developer.android.com/studio/write/java8-support) · [Multidex](https://developer.android.com/build/multidex) · [Platform Tools](https://developer.android.com/tools/releases/platform-tools) · [Device Default and Holo](https://android-developers.googleblog.com/2012/01/holo-everywhere.html)
