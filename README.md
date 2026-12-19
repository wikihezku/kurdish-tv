# Kurdish TV

An Android TV app for watching Kurdish TV channels over the internet, without a satellite dish.
It also runs on Android phones and tablets.

Each channel plays from the channel's own official source, in this order of preference:

- **Stream:** a direct live stream (HLS), played with Media3.
- **YouTube:** the channel's YouTube live stream, in YouTube's own embedded player inside the app.
  The YouTube app is never opened.
- **Web page:** the channel's official live page, opened inside the app.

## Using the remote

- The **All channels**, **Kurmancî** and **Soranî** buttons above the channels filter the list. The app remembers your choice.
- **OK** on a channel plays its first source.
- **Hold OK** on a channel to choose another source, for example the official page instead of YouTube.
- In the player, **Channel up / Channel down** switch to the previous or next channel.
- If a channel doesn't play, a message shows. Press **OK** there to choose another source.
- On a web page, the page's video fills the screen by itself and starts playing with sound.
- On a web page or YouTube, the **arrow keys** show a pointer and move it. **OK** clicks where the pointer is, for example on YouTube's full-screen button. At the edge of the screen the pointer scrolls the page. The pointer hides after a few seconds.
- With no pointer showing, **OK** on a web page switches between the full-screen video and the whole page.
- **Hold OK** (or **Menu**) on a web page or YouTube to choose another source. **Back** hides the pointer first, then returns to the list.

## The channel list

The list is `app/src/main/assets/channels.json`. Kurmancî channels come first.
Each channel has an `id`, a `name`, a `dialect`, and one or more `sources`:

```json
{"type": "hls", "url": "https://example.org/live/stream.m3u8"}
{"type": "youtube", "channel": "UC..."}
{"type": "youtube", "video": "VIDEO_ID"}
{"type": "web", "url": "https://example.org/live", "label": "Official page"}
```

Optional fields:

- `"label_ku"` on a source and `"dialect_ku"` on a channel: the Kurmancî text shown when the app is in Kurmancî.
- `"select"` on a web source: the text of the page's own button for this channel. Use it when one page plays several channels, as Speda's live page does; the app presses that button after the page opens.

Each new build carries the newest list. Every time it starts, the app also downloads `app/src/main/assets/channels.json`
from `main` on GitHub, so a change to that file reaches the TV without a new build.
**List address** sets another address; **Default** goes back to GitHub, and an empty address uses only the built-in list.
If the download fails, the app says so and keeps the list it already has.

Only add sources that the channel itself publishes: its own website, its own YouTube channel or its own app.

## Getting the app

Every push to `main` builds the app on GitHub Actions. The newest file is on the **latest** release.
All builds are signed with the same key (`app/debug.keystore`), so a new build installs over the old one.

When the app starts, it checks the **latest** release. If a newer build is there, an **Update app** button shows on the main screen:
it downloads the new file and opens Android's installer. The first time, Android asks you to allow Kurdish TV to install apps
(**Allow from this source**). Updating keeps your settings.

## Building on a computer

Android Studio, or JDK 17 and the Android SDK:

```
./gradlew assembleRelease
```

The file is `app/build/outputs/apk/release/app-release.apk`.
