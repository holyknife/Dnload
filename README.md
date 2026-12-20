# Dnload
video downloader for Android
A minimal, native Android video and audio downloader.

**Paste link → Fetch → Choose format → Rename (optional) → Download.**

Dnload is a clean, simplified fork of [Seal](https://github.com/JunkFood02/Seal). It keeps Seal's proven download engine and replaces the interface with a calm, focused design in light and pure AMOLED dark themes.

> Dnload is not affiliated with or endorsed by the Seal project or its authors.

---
[![Download](https://img.shields.io/github/v/release/holyknife/Dnload-?label=Download&style=for-the-badge)](https://github.com/holyknife/Dnload-/releases/latest)
## Screenshots
<p align="center">
  <img src="images/light.jpg" width="200" />
  <img src="images/dark.jpg" width="200" />
  <img src="images/fetch.jpg" width="200" />
  <img src="images/history.jpg" width="200" />
</p>

## Features

### Simple flow
- Paste a link, tap **Fetch**, pick your options, tap **Download**.
- No accounts, feeds, recommendations, built-in browser, ads or analytics.
- Share a link from any app straight into Dnload (it never fetches or downloads automatically).

### Link input
- Borderless link field with a tap-only **Paste** button and a clear **×** control.
- Accepts a pasted URL or shared text containing one clear link.
- Asks for a single link if multiple different URLs are detected.
- Preserves meaningful URL parameters.
- Duplicate fetches are prevented, and late responses never overwrite a newer link's result.

### Fetch result
- Thumbnail, title, duration and source domain.
- **Video / Audio only** toggle.
- Quality and format selectors built from the media's real available streams. Unavailable options are never shown.
- Optional custom file name field.
- "No audio track" notice when the source has no audio.
- Playlist links open an item-selection sheet instead of silently downloading everything.

### Video and audio
- **Video:** best available quality by default, with MP4 preferred when compatible. Other supported containers such as MKV and WebM are offered when the streams allow it.
- Separate video and audio streams are downloaded and merged automatically.
- **Audio only:** native audio stream when one exists, otherwise audio is extracted. Output formats such as MP3 and M4A (and others like Opus, FLAC or WAV where supported).
- Prefers remuxing over re-encoding to preserve quality.

### Smart file naming
- Full Unicode support, including Nepali and other Devanagari text.
- Unsafe characters and path separators are removed automatically.
- File extension is managed for you.
- Existing files are never overwritten. A suffix such as `name (1).mp4` is added instead.

### Background downloads
- Downloads keep running when you clear the link, fetch another video, switch apps or lock the screen.
- Queue several downloads, with conservative concurrency (up to 2 at a time).
- Active downloads panel with progress, state and a Cancel button.
- Honest stages: Queued, Downloading, Merging, Converting, Saving, Complete, Failed.
- Interrupted jobs are marked as such and can be retried.
- Temporary files from cancelled downloads are cleaned up.

### Notifications
- Native progress notifications with a Cancel action.
- Completion notification that opens the downloaded file.
- Failure notification with a short, readable error.
- Notification permission is optional. If denied, in-app progress still works.

### Reliable error handling
- Automatic retries for temporary failures (up to four attempts in total, with increasing delays).
- Expired media links are re-extracted when appropriate.
- Clear, distinct messages for: invalid link, unsupported link, unavailable or deleted media, private or sign-in-required content, network failure, temporary platform failure, and storage or permission problems.
- No sensitive tokens, cookies or signed URLs are shown in errors.

### Download folder
- Choose your own folder with Android's system folder picker (Storage Access Framework).
- Permission is persisted across launches.
- No broad "all files" access required.
- If the folder is later revoked or removed, Dnload asks you to choose a new one and never saves somewhere else silently.

### History
- Most recent first, with type, format, date, size and status.
- Tap to open completed files.
- Retry failed or interrupted downloads.
- Remove entries from history without deleting the downloaded file.
- Shows "File unavailable" if a file was moved or deleted.

### Themes and design
- **Dark** (pure AMOLED black), **System** (default) and **Light**.
- Circular theme button with a small floating menu.
- Subtle frosted-glass surfaces, rounded cards and smooth, restrained animations.
- Reduced-motion settings are respected.
- Designed for tall portrait phones (built around a 6.7-inch 1080×2340 display) using responsive dp sizing.

### Minimal menu
- Downloads
- History
- Download folder
- Open-source licences

---

## Built with

Dnload keeps Seal's existing native engine and stack:

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) for media extraction
- [youtubedl-android](https://github.com/yausername/youtubedl-android) for running yt-dlp on Android
- [FFmpeg](https://ffmpeg.org/) for merging and conversion
- [aria2](https://aria2.github.io/) for downloading
- Kotlin and Jetpack Compose (Material 3)

Supported sites depend on the bundled yt-dlp version. Not every link from every platform is guaranteed to work.

---
## Installation

1. Open the [Releases](https://github.com/holyknife/Dnload-/releases/latest) page.
2. Download `Dnload-vX.X.apk`.
3. Open the file on your Android phone and allow "Install unknown apps" if asked.
4. If Play Protect warns you, choose **Install anyway**.
## Building

1. Clone the repository.
2. Open it in Android Studio.
3. Let Gradle sync, then build and run on a device or emulator.

Or from the command line:

```bash
./gradlew assembleDebug
```

The debug APK will be in `app/build/outputs/apk/debug/`.

---

## Credits and acknowledgements

Dnload was created with the help of **[Seal](https://github.com/JunkFood02/Seal)** by JunkFood02 and contributors. Its download engine, architecture and open-source foundation made this project possible. Many thanks to the Seal developers.

Thanks also to the yt-dlp, youtubedl-android, FFmpeg and aria2 projects, and to the AndroidX, Jetpack Compose, Koin, Coil, OkHttp and MMKV libraries. Full attribution is available in the app under **Open-source licences**.

---

## Licence

Dnload is a modified version of Seal and is released under the **GNU General Public License v3.0 (GPL-3.0)**, the same licence as the original project. Original copyright and licence notices are preserved. See the [LICENSE](LICENSE) file for details.

If you distribute this app or a modified version, you must also provide the source code under the same licence.

---

## Disclaimer

Dnload is intended for downloading content you own, have permission to download, or that is available under terms permitting it. You are responsible for complying with the terms of service of the sites you use and with the copyright laws of your country. Dnload does not bypass DRM or access controls.
