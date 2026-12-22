# Google Play Console checklist

Upload `app/build/outputs/bundle/playRelease/app-play-release.aab` (`./gradlew bundlePlayRelease`).
Rules checked 22 December 2026; the console has the last word.

## App setup
| Item | Answer |
| --- | --- |
| Default language / type / price | English (US) / App / Free (a free app cannot become paid later) |
| Category | Music & Audio |
| Privacy policy | https://github.com/sandymind/skinplayer/blob/master/PRIVACY.md |
| Website | https://sandymind.my.id |
| Contact email | to be chosen by Sandy (shown publicly) |
| Ads | No |
| App access | All functionality is available without special access. PC sync needs MediaTools for Windows, lyrics need RomaLyrics |
| Target audience | 13 and over (not designed for children) |
| News, health, finance, government | No |
| Content rating | Music player for the user's own files: no violence, sexual content, language, drugs, gambling, user communication, location sharing or purchases |

## App signing
Accept Play App Signing. The local key (`skinplayer.jks`) then serves as the upload key. With a key made by
Google, the Play version and the GitHub APK have different signatures: going from one to the other means
uninstalling first. To avoid that, upload the local key as the app signing key instead. This is chosen
**once**, before the first release.

## Foreground services (App content)
Each type needs a description and a link to a short screen recording.

- **mediaPlayback**: plays the user's music with the screen off or in another app, with a media notification.
  If interrupted, the music stops. *Video:* tap a song, leave the app, use the notification controls.
- **dataSync**: copies songs between the phone and the user's own PC over the local network after the user
  presses Sync and approves. A notification shows progress and Cancel. If interrupted, the remaining songs are
  not copied until the next sync. *Video:* press Sync now, tap Allow, leave the app, show the progress notification.
  Google recommends user-initiated data transfer jobs for this kind of transfer. If the reviewer refuses dataSync,
  moving to such a job is the fix.

## Data safety (proposal, to be confirmed by Sandy)
- Sandy Mind collects no data, and no data reaches a Sandy Mind server.
- Searching the internet in the tag editor sends the typed title and artist to Apple. This happens only when the user asks.
- Casting and PC sync go to the user's own devices on the local network, without encryption.
- Google Cast and the code scanner are SDKs by Google. Check their published data disclosures and declare what they
  list (for example diagnostics and device identifiers) before answering "no data collected".

## Testing before production
A personal developer account created after 13 November 2023 must first run a closed test with at least
12 testers who stay opted in for 14 days in a row.

## Graphics
- `icon-512.png`, `feature-graphic-1024x500.png`: ready.
- `screenshots/en`, `screenshots/id`: six phone screenshots per language, 1080 × 1920, with demo songs and covers made
  for this purpose (no real artists or albums).
- `videos/media-playback.mp4`, `videos/data-sync.mp4` (kept out of git): recordings of the Google Play version for the
  foreground service questions. No sound. Upload them to YouTube as *unlisted* and paste the links in the console.
