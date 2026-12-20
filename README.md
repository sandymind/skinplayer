# SkinPlayer (working name)

An offline MP3 player for Android in the spirit of 2000s phones: a device-style body,
an LCD screen, big transport keys, swappable skins and a live equalizer.
By Sandy Mind, Palu.

- Plays the music on your phone (MediaStore): songs, artists, albums, plus a
  **MediaTools** tab for `Music/MediaTools`, where the MediaTools app saves downloads.
- Keeps playing in the background, with notification, lock-screen and headset controls
  (Media3 `MediaSessionService`).
- Equalizer in three styles: **LED bar + falling peaks** (default), **LCD pixel** and
  **oscilloscope**. Tap the screen or the EQ key to switch.
- Five built-in skins (Graphite, Clear Glass, Flow Glass, Lime LCD, Deep Blue) and
  import of your own skin as a `.zip`.
- English / Bahasa Indonesia. No ads, no account, no network use.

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
| `body.style` | `metal` (brushed), `glass` (frosted, use translucent colours) or `flat` |
| `lcd.glass` | rounded, see-through screen for glass skins |
| `lcd.font` | optional `.ttf`/`.otf` for the LCD text (default: monospace) |
| `keys.shape` | `pill`, `round` or `square` |
| `keys.lit` | label colour of a key that is on (default: `accent`) |
| `equalizer.style` | `led`, `lcd` or `scope` (the default; users can override it) |
| `equalizer.bars` / `segments` | 4–32 columns, 4–40 segments (LCD: pixel rows) |
| `equalizer.smooth` | LED style only: one rounded gradient bar instead of segments |
| `equalizer.peakFall` | how fast peak caps fall, in bar heights per second (0.1–5) |

Missing fields fall back to sensible defaults. Limits: 10 MB per zip, 32 files, only
`.json .png .jpg .jpeg .webp .ttf .otf` are kept, and an imported skin may not reuse a built-in id.
The built-in skins in `app/src/main/assets/skins/` are working examples.

Skins must be original artwork: don't use other companies' names, logos or images.

## Build

Requires the Android SDK and JDK 17+ (built with JDK 21, Gradle 8.14.3, AGP 8.13.1, Kotlin 2.2.21).

```
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew assembleRelease` gives a ~4 MB R8-shrunk APK; it is unsigned until a signing key is set up.

## Permissions

- `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (Android 10–12): read your music.
- `POST_NOTIFICATIONS`: the playback notification.
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`: keep playing in the background.

No internet permission, no microphone.

## Support

- Saweria: https://saweria.co/sandymind
- Website: https://sandymind.my.id
