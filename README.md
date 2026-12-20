# Nook

An offline Java and XML reader for the Samsung Galaxy Tab 4 7.0 SM-T230NU running Android 4.4.2 (API 19, ARMv7). Nook 1.4 updates the existing app in place using the original application ID `local.tab4.reader`. Install with the same signing key to preserve the library.

**Prototype for trusted local files.** KitKat and the bundled PDF engine are old. Never open untrusted downloads with this build. Host tests cover archive handling, storage discovery, gestures, text offsets and the reading cache. Sequential PDF turns and EPUB navigation were reported working on the SM-T230NU in 1.2. Test native PDF title extraction, row appearance and memory use on the actual tablet after upgrading.

## Reading

1. Choose **Import book → Internal storage → Find books** to search all readable folders on the selected volume, or open **Downloads** or a folder on the microSD card directly. Tap a result to import it. Back leaves search results or moves up one folder. The native browser recognizes PDF, EPUB, CBZ and CBR extensions regardless of case, without relying on the Android media index or MIME type. A search returns up to 2,000 results. If needed, open a narrower folder and search there.
2. A private copy stays readable with the card ejected. Imports are limited to 512 MiB per book and reserve 48 MiB of free internal space at the start of the copy. Title extraction reads local metadata after import. Rendering is checked when opening a book. Importing again creates another copy.
3. Use recent order, title order or favorites. Long press a book to edit its title, change its favorite status or remove its private copy and bookmarks. Uninstalling erases the entire private library. Keep original files.
4. Tap a book to resume. Tap anywhere on the reading surface to show or hide the control strip. Scroll vertically within the current section or tall page. Swipe horizontally across at least one-third of the display, left for Next or right for Previous. Short or predominantly vertical gestures do not turn pages. The buttons and swipes both open the start of the adjacent EPUB section or PDF/comic page. Back returns to the library.
5. **Go to** jumps to a numbered EPUB section or image/PDF page. **Bookmarks** saves a position or opens and deletes saved positions. EPUB anchors use text offsets. Image anchors use a fraction of the vertical scroll range.
6. **Display** sets paper color, 14–36 sp EPUB type, reading-window brightness, grayscale, fit-to-width and reversed horizontal swipes. The leftmost brightness position follows the system. Night mode inverts PDFs and changes text and surroundings. Comic artwork retains its polarity.

### Screen and controls

Nook uses the framework [FLAG_KEEP_SCREEN_ON](https://developer.android.com/develop/background-work/background-tasks/awake/screen-on) for the foreground reading window. The tablet's inactivity timer resumes when you return to the library or leave the app. The power button still works. If you set the tablet aside, use Back or the power button to save battery.

Text buttons remain the default. To try icons, tap a book page, open **Display → Use icons for reading controls** and choose **OK**. The checkbox is remembered across books. Tap the fourth button (settings) to return to Display and clear the checkbox. Switching only the controls preserves the current page and prepared neighbors.

From left to right the five buttons are Previous, Go to, Bookmarks, Display and Next. Long press any icon for its label. The controls use Android 4.4 public drawables inside native ImageButtons. Bookmarks uses the framework star because API 19 has no public ribbon bookmark drawable. The actual artwork depends on the firmware.

## Library names

The library shows a saved custom title first, then an embedded title, then the original filename. A different filename appears underneath in smaller text. The same name appears in the reading controls and is used for title sorting.

- **Long press → Edit title → Save** stores a private display name. The dialog shows the original filename. Choose **Automatic** or save an empty field to remove the override.
- Existing imports are indexed without reimporting. The app looks for a title in the EPUB package metadata, PDF document information or ComicInfo.xml in a CBZ or supported RAR4 comic. Empty titles and common placeholders fall back to the filename. Publisher titles can still be inaccurate.
- The app schedules one metadata lookup at a time off the UI thread while the library is visible. It remembers missing titles too. Removing a book removes its title cache. New imports get their own identities. Editing a title never alters the source file, private book bytes, reading position or bookmarks.

## EPUB sections and turn speed

Most EPUBs reflow when type size, margins or orientation change. Section numbers follow the reading order in the EPUB package (the spine). A section can contain a chapter, part of a chapter, a cover or several chapters. The reader keeps character offsets within sections, so earlier bookmarks still work.

The reader prepares adjacent items on a serial worker. A ready entry can display without waiting for storage. Up to two neighbors share the smaller of 16 MiB or one sixth of the Java heap limit. The displayed item, native PDF state and temporary allocations are separate. Under memory pressure the app drops cached entries. The PDF engine reuses the open document for up to six distinct native pages before reopening. EPUB uses recycled framework text rows so a long section does not have to be laid out in full before reading.

First opens, large jumps and fast turns that outrun the worker still need decoding. A static page does not trigger continuing prefetch beyond its neighbors.

## Performance choices for the Tab 4

| Area | Current approach |
|---|---|
| Cache and work order | Keep the adjacent pages in reading order, favoring the direction of travel. A general LRU would also retain recently visited jumps at the expense of an upcoming page. Stale queued prefetch is skipped. An in-flight native render may finish, and a memory trim prevents it from refilling the cache. |
| Memory pressure | Both onTrimMemory and onLowMemory drop cached pages and release native PDF and archive handles on the worker. The displayed page stays visible. The next request reopens the document as needed. No largeHeap request. |
| Bitmap size | Read image bounds before decoding. Sample comics for the current viewport or fit-width setting, capped at 3 MP and 4096 pixels per side. Prefer RGB_565 for comics when supported, and retain ARGB_8888 for PDF text and color. |
| Drawing | Use default platform hardware acceleration. The opaque paper surface replaces the redundant window background. Only visible EPUB rows need layout. |
| Deferred work | Bitmap pooling needs clear ownership while a bitmap may still be displayed. Tiling and progressive redraw add complexity for a fixed, non-zooming viewport. Consider them if device profiling shows pressure or higher zoom becomes a requirement. |

## Format coverage

| Format | First version | Limits |
|---|---|---|
| EPUB | OPF spine order, decoded relative paths, reflowed UTF-8 chapter text | Text only. No DRM, CSS layout, illustrations, embedded fonts, scripts or fixed-layout support. Maximum 2 MiB per metadata file or chapter. |
| PDF | One rasterized page at a time, fit page or width | No password handling, text selection, annotations or search. Render resolution capped at 2.4 MP. |
| CBZ | Natural filename ordering, JPEG, PNG, static GIF and KitKat-compatible WebP | Decodes one sampled image at a time. Maximum 24 MiB per extracted image. |
| CBR | Same image handling through Junrar | Single-volume, non-solid, unencrypted RAR4 only. Convert RAR5 or solid archives to CBZ first. |

The reader is a normal scrolling Android View hierarchy. There is no frame loop, polling, wake lock, background service, notification or network permission. Android may still redraw for system events. The LCD continues refreshing and its backlight remains on. Grayscale changes appearance. Reducing brightness can reduce backlight power. No root access or refresh-rate changes are attempted.

## Theme and storage

In the library, **⋮ → Dark theme** switches to Device Default Dark. In dark mode the same menu offers **Light theme**. The current preference survives an upgrade. The native action bar uses the original deep green background (#30594F in light mode and #203D36 in dark mode). Device Default supplies widget styling, menus and dialogs. The choice applies to the library, browser and reader controls. Paper color stays independent. Night paper always uses dark reader controls. **⋮ → About** shows the installed version and credits.

KitKat grants READ_EXTERNAL_STORAGE at installation. This lets the browser list shared internal storage and mounted cards, including folders without a media index. Other apps’ private directories remain inaccessible. No write, network or root permission is requested. Only the selected file is copied, and its original is never modified. **Import book** always opens the built-in browser. If a file is private to another app, export a copy to a shared folder first.

## Build

Use JDK 17, Gradle 8.7 (wrapper), AGP 8.5.2 and Android SDK Build Tools 34.0.0. Set JAVA_HOME and ANDROID_HOME and put the SDK's cmdline-tools/latest/bin and platform-tools directories on PATH. Review SDK licenses when prompted. Initial dependency downloads require internet on the build computer.

~~~sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "platform-tools"
chmod +x gradlew
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
~~~

Optional host UI tests run with `./gradlew :app:testDebugUnitTest -PkitkatUiTest -Pandroid.useAndroidX=true`. The test harness downloads Robolectric and its Android simulation dependencies on first use. They are excluded from the normal build and the tablet APK. The simulation checks EPUB and CBZ gestures, a cached turn while the file worker is blocked, low-memory recovery and editing and resetting existing library names. It cannot verify the Samsung firmware, ARM PDF library or tablet timing.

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

- Leave a book open past the configured screen timeout. Return to the library and confirm normal dimming resumes. Test manual lock and resume.
- From dark mode check that the menu offers Light theme, then switch back. Check the image buttons in both modes, their long-press labels and the text fallback.
- Check original filenames, embedded and missing titles, and a custom rename followed by Automatic. Verify the library and reading controls agree after relaunch.
- Test a trusted file of each format in airplane mode. Verify both portrait and landscape. Eject the microSD safely after importing.
- Check that tapping either edge only toggles the controls. Try short, vertical and long horizontal gestures. Use Next and Previous while halfway through a section and check that each opens the next or previous section at the top.
- Compare a PDF turn after a few seconds reading with a rapid run of turns. Check both forward and backward across page 7, then jump well beyond the prepared pages.
- Read midway through a long section, add two bookmarks, change text size and rotate. Go back, reopen, then test after process restart.
- Check page order for 2.jpg and 10.jpg. Try manga swipes, fit width, grayscale and night. Check brightness returns to normal outside the reader.
- Check light and dark themes after relaunch, verify the About version and compare native controls with Samsung Settings. A stock emulator cannot reproduce Samsung's theme resources.
- If a file fails, record its format and firmware build. Use adb logcat -v time AndroidRuntime:E "*:S" for crashes. Do not post private book files or personal logs publicly.

[Android storage access](https://developer.android.com/guide/topics/providers/document-provider) · [Java API desugaring](https://developer.android.com/studio/write/java8-support) · [Multidex](https://developer.android.com/build/multidex) · [Platform Tools](https://developer.android.com/tools/releases/platform-tools) · [Device Default and Holo](https://android-developers.googleblog.com/2012/01/holo-everywhere.html)
