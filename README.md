# mplayer

![mplayer banner](app/src/main/res/drawable-xhdpi/banner.png)

mplayer is a small Android TV app for watching local movies and TV shows from a USB drive.

I built it because I wanted a lightweight local player with Kodi-style `.nfo` metadata, proper resume behavior, and subtitle support without running a media server.

## Features

- Browse local movies and shows with poster artwork.
- Play local video with Media3 ExoPlayer.
- Read Kodi-style `.nfo` files for movie, show, and episode metadata.
- Track resume positions and mark items complete near the end.
- Show Recently Watched and Up Next rows.
- Search and download English subtitles from OpenSubtitles.

## Library layout

The scanner works best with a curated Kodi-style library:

```text
Library/
  Films/
    Blade Runner (1982)/
      Blade Runner (1982).mkv
      Blade Runner (1982).nfo
      poster.jpg
      fanart.jpg

  Shows/
    Example Show/
      tvshow.nfo
      poster.jpg
      fanart.jpg
      Season 01/
        Example Show - S01E01.mkv
        Example Show - S01E01.nfo
```

`Movies` and `TV` folders work too. Movie files without matching `.nfo` files are currently skipped. TV episodes can also be detected from filenames like `S01E01` or `1x01`.

Supported video extensions:

```text
mkv, mp4, m2ts, ts, avi, mov
```

## Storage permissions

mplayer uses a custom USB folder browser because Android TV file pickers vary a lot between devices. On Android 11 and newer, that requires **full file access** for the app.

First-run flow:

1. Open mplayer.
2. Select **Grant File Access**.
3. Android TV opens the file access settings screen.
4. Enable full file access for mplayer.
5. Return to mplayer.
6. Select **I've Granted Access**.
7. Select **Choose Library Folder** and pick the USB drive or the folder that contains your `Films`, `Movies`, `Shows`, or `TV` folders.
8. The app scans the folder and builds the local library.

If the app shows no media after selecting a drive, check that full file access is enabled and then use **Refresh Library**.

## OpenSubtitles

OpenSubtitles support uses a developer API key from `local.properties`:

```properties
opensubtitles.apiKey=YOUR_API_KEY_HERE
```

Get a key from:

```text
https://www.opensubtitles.com/consumers
```

There is no in-app account login. Downloads use the configured API key and are intended for personal use.

`local.properties` is ignored by Git so API keys and local SDK paths stay out of the repository.

## Build

```bash
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew test
```

Install to a connected Android TV device:

```bash
./gradlew installDebug
```

Or install a release APK with ADB:

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Notes

This is a side project, not a Plex/Jellyfin replacement. It does not fetch metadata, transcode media, sync across devices, or manage a shared library. It expects files and metadata to already exist on local storage.

Playback support depends on the Android TV device and what ExoPlayer can decode directly.

## License

Apache-2.0. See [LICENSE](LICENSE).
