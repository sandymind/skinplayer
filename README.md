# SkinPlayer

An offline MP3 player for Android in the spirit of 2000s phones: a device-style body,
an LCD screen, big transport keys, swappable skins and a live equalizer.
By Sandy Mind, Palu.

- Plays the music on your phone (MediaStore): songs, artists, albums, plus a
  **MediaTools** tab for `Music/MediaTools`, where the MediaTools app saves downloads.
- Keeps playing in the background, with notification, lock-screen and headset controls
  (Media3 `MediaSessionService`).
- Equalizer in four styles: **LED bar + falling peaks** (default), **LCD pixel**, **oscilloscope**
  and **energy**. Tap the screen or the EQ key to switch.
- **Home / Play / Library** at the bottom, like a music app. Home: the 5 newest songs and a dice
  that shuffles the whole library, most played, playlists (4-cover thumbnails), a row per genre
  and forgotten songs (rarely played or often skipped; a song counts as played after 30 s).
  Play: the player with shuffle, previous, play, next, repeat, and favorite, lyrics, full-screen
  and cast icons. Library: songs with covers; tabs for the library folder,
  playlists, favorites, podcasts, songs, artists, albums and other folders. Settings (top right):
  skin, library folder (Music/MediaTools by default), classic look, about.
- Swipe left / right between Home, Play and Library. On Play, swipe up for the playlist being
  played (or the songs coming next). Hold a playlist on Home to play it without opening it.
- **Album-art mode** (disc icon on Play): the cover takes the equalizer's place, with lyrics under
  it, no lyrics, or lyrics over a faded cover (lyrics icon switches).
- **Cast** (Play screen) to a Chromecast, Google TV / Android TV or Nest speaker on the same Wi-Fi.
  The phone serves the songs to the device from a small web server that runs only while casting,
  answers only on the local network with a random address, and only hands out music files and
  covers. The equalizer keeps moving on the phone: it reads the same song muted, only while the equalizer is
  visible, and its timing can be set in the cast dialog. Needs Google Play services; uses Google Cast (proprietary SDK by Google).
- **PC sync** (Settings): copies new songs both ways between a PC music folder (MP3, FLAC, WAV,
  M4A, AAC, OGG, OPUS, with subfolders) and Music/MediaTools over the local network, with MediaTools for Windows. Pair once by
  QR or code; press Sync on either side; approve on the phone or allow always. Songs deleted on the
  PC stay unless "Exact copy" is on, which only deletes songs that sync copied, and always asks.
  Songs from the phone are only added on the PC, never replacing or deleting anything there; one
  deleted on the PC is not sent again. "Send to PC" turns that direction off.
  The PC's Sync button is heard while SkinPlayer is open or playing, otherwise at the next opening.
  Requests and lists are signed with the pairing code (HMAC-SHA256); the songs travel unencrypted.
- **Classic look** (Settings): the original player with the 3×3 keypad.
- Six built-in skins (Graphite, Emerald Void, Clear Glass, Flow Glass, Lime LCD, Deep Blue) and
  import of your own skin as a `.zip`.
- **Back up & restore** (Settings): playlists, favorites, play counts, settings and imported skins in one
  `.zip` you keep. Restoring adds to what is on the phone and deletes nothing; songs are recognized by title,
  artist and length, so it also works on another phone. Songs and the PC pairing are not included.
- Remembers the play queue, position, shuffle and repeat, even after the app is closed or
  the phone restarts (headset play button resumes it).
- Back key, tabs and list actions sit at the bottom, within reach of the thumb.
- Tapping a song in the library or a playlist plays it without leaving the list; small moving bars mark the
  song that is playing (tap it again to pause).
- Shows each song's size; long-press a song to star it, add it to a playlist or delete it from
  the phone (Android asks for confirmation).
- **Favorites**: the ☆ next to the playing song stars it; starred songs have their own library
  tab next to MediaTools.
- **Playlists**: make your own and pick its songs right away (a folder at a time, Music/MediaTools
  and newest first by default, a + per song), add the playing song with the + next to its title,
  paste a list of `Artist - Title` lines, or import a public
  Spotify / YouTube Music playlist link through the MediaTools app. Songs not on the phone yet
  show as text and match by themselves once they appear in `Music/MediaTools`.
- **Full-screen equalizer**, portrait or landscape: controls hide, a tap shows them and they
  fade out after a few seconds. The other screens stay portrait.
- **Album art** next to the title (and in full screen), read from the song itself.
- **Tag editor**: long-press a song (or tap the cover) to edit title, artist, album, album
  artist, year, track, genre and the cover (MP3, M4A, FLAC, Ogg…). "Search the internet" looks
  the song up in the iTunes catalog and fills the tags and a 600×600 cover. Android asks
  before a song file is changed.
- **Lyrics from RomaLyrics** (optional, free): with Sandy Mind's RomaLyrics app installed, its
  synced, romanized lyrics show on the player screen and in full screen, above, over or below
  the equalizer, or half and half (lyrics in the top or the bottom half), gliding line to line like RomaLyrics' "Smooth" motion. The text follows the
  screen width, so it is bigger in landscape. Without RomaLyrics the lyrics key only explains where to get it.
- English / Bahasa Indonesia. No ads, no account. See [PRIVACY.md](PRIVACY.md) for when the app uses the network.

## How the equalizer works

The spectrum comes from the player's own audio, not from the microphone, so the app
does **not** need `RECORD_AUDIO` (which `android.media.audiofx.Visualizer` needs).
`SpectrumAudioSink` wraps ExoPlayer's audio sink, mixes the decoded PCM to mono and runs a
2048-point FFT (`Fft.kt`) into 32 log-spaced bands from 40 Hz to 16 kHz. Every result
is kept with its buffer's presentation time and only published when the sink's playback
position reaches it, so the bars move with what you hear rather than with what was
decoded ~0.3 s earlier. The UI (`Visualizer.kt`) draws once per display frame with fast
attack, slower release and peak caps that hold for 0.35 s and then fall.

## Skin format

A skin is a `.zip` holding `skin.json` and, optionally, a background image and an LCD font.
The files may sit at the root of the zip or inside one folder. All colours are `#RRGGBB` or `#AARRGGBB`.

```json
{
  "format": 1,
  "id": "my-skin",
  "name": "My Skin",
  "author": "Your name",
  "background": { "colors": ["#121315", "#24262b"], "animate": false, "image": "bg.png" },
  "body":  { "style": "metal", "colors": ["#3b3e44", "#232428"], "edge": "#5a5e66" },
  "text": "#c9ccd1",
  "accent": "#ff8a1f",
  "lcd":   { "bg": "#1a1208", "text": "#ffb347", "glass": false, "font": "lcd.ttf" },
  "keys":  { "bg": "#44474e", "text": "#ececec", "shape": "pill" },
  "equalizer": {
    "style": "led", "bars": 16, "segments": 14, "smooth": false,
    "low": "#ff8a1f", "mid": "#ffc35a", "high": "#fff1d0", "peak": "#ffffff", "peakFall": 1.0
  }
}
```

| Field | Meaning |
| --- | --- |
| `background.colors` | 1–2 colours = vertical gradient; 3+ = first is the base, the rest are soft colour blobs |
| `background.animate` | `true` lets the blobs drift slowly |
| `background.image` | optional PNG/JPG/WebP (max 4 MB), cropped to fill the screen |
| `background.pattern` | `energy` draws streams of comic-book energy in the equalizer's `low` and `mid` colours (use a see-through `body`) |
| `body.style` | `metal` (brushed), `glass` (frosted, use translucent colours) or `flat` |
| `lcd.glass` | rounded, see-through screen for glass skins |
| `lcd.font` | optional `.ttf`/`.otf` for the LCD text (default: monospace) |
| `keys.shape` | `pill`, `round` or `square` |
| `keys.lit` | label colour of a key that is on (default: `accent`) |
| `equalizer.style` | `led`, `lcd`, `scope` or `energy` (the default; users can override it) |
| `equalizer.bars` / `segments` | 4–32 columns, 4–40 segments (LCD: pixel rows) |
| `equalizer.smooth` | LED style only: one rounded gradient bar instead of segments |
| `equalizer.hollow` | energy style only: colour of the dark dots (default: `lcd.bg`) |
| `equalizer.peakFall` | how fast peak caps fall, in bar heights per second (0.1–5) |

Missing fields fall back to sensible defaults. Limits: 10 MB per zip, 32 files, only
`.json .png .jpg .jpeg .webp .ttf .otf` are kept, and an imported skin may not reuse a built-in id.
The built-in skins in `app/src/main/assets/skins/` are working examples.

Skins must be original artwork: don't use other companies' names, logos or images.

## Working with the other Sandy Mind apps

Reading playlist links, downloading songs and fetching lyrics is left to the partner apps.

| App | How SkinPlayer talks to it | What for |
|---|---|---|
| MediaTools (`id.my.sandymind.mediatools`) | `startActivityForResult` with action `id.my.sandymind.mediatools.action.READ_PLAYLIST` (link in `EXTRA_TEXT`, result: `name`, `titles[]`, `artists[]`) | Reading a Spotify / YouTube Music playlist |
| | `startActivity` with `id.my.sandymind.mediatools.action.DOWNLOAD_SONGS` (`titles[]`, `artists[]`) | Downloading missing songs (full build only) |
| RomaLyrics (`com.sandymind.romalyrics`) | `content://com.sandymind.romalyrics.lyrics/current` (rows `time_ms`, `original`, `romanized`; extras `state`, `title`, `offset_ms`, `synced`) and `call("host_lyrics_visible")` | Lyrics for the song playing; keeps RomaLyrics' own floating notch closed meanwhile |

RomaLyrics only answers apps on its allowlist (`LyricsProvider.ALLOWED`), which holds
`id.my.sandymind.skinplayer`; change it there if this app's package name changes.

## Build flavors

- `full`: everything, for sharing the APK directly.
- `play`: for Google Play. Same app (tag search included), but nothing that goes through MediaTools: no link
  import and no download buttons. Playlists are made by hand or from pasted text, and
  missing songs only show as text (`BuildConfig.DOWNLOADS`). No donation links either (`BuildConfig.DONATIONS`).

## Build

Requires the Android SDK and JDK 17+ (built with JDK 21, Gradle 8.14.3, AGP 8.13.1, Kotlin 2.2.21).

```
./gradlew assembleFullDebug      # app/build/outputs/apk/full/debug/app-full-debug.apk
adb install -r app/build/outputs/apk/full/debug/app-full-debug.apk
./gradlew testFullDebugUnitTest  # FFT and playlist matching tests
```

`./gradlew assembleFullRelease` gives the R8-shrunk APK to share (~7 MB), `./gradlew bundlePlayRelease` the
bundle for Google Play. They are signed when `keystore.properties` (not in git) points to a key.

## Permissions

- `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (Android 10–12): read your music.
- `POST_NOTIFICATIONS`: the playback notification.
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`: keep playing in the background.

- `FOREGROUND_SERVICE_DATA_SYNC`: finish a PC sync you approved with the app closed.
- `INTERNET`: "Search the internet" in the tag editor (sends the title and artist typed there to
  Apple's iTunes Search API), casting, and PC sync on the local network.

No microphone.

Libraries: AndroidX Media3, Jetpack Compose, kotlinx.coroutines, and
[jaudiotagger](https://bitbucket.org/ijabz/jaudiotagger) (LGPL-2.1) for reading and writing tags.

## Support

- Saweria: https://saweria.co/sandymind
- Website: https://sandymind.my.id
