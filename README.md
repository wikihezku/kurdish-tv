# Kurdish TV

An Android TV app for watching Kurdish TV channels over the internet, without a satellite dish.
It also runs on Android phones and tablets.

Each channel plays from the channel's own official source, in this order of preference:

- **Stream:** a direct live stream (HLS), played with Media3.
- **YouTube:** the channel's YouTube live stream, in YouTube's own embedded player inside the app.
  The YouTube app is never opened.
- **Web page:** the channel's official live page, opened inside the app.

## Using the remote

- **OK** on a channel plays its first source.
- **Hold OK** on a channel to choose another source, for example the official page instead of YouTube.
- In the player, **Channel up / Channel down** switch to the previous or next channel.
- If a channel doesn't play, a message shows. Press **OK** there to choose another source.
- On a web page, move with the arrow keys and press **OK** on the page's play button. **Back** returns to the list.

## The channel list

The list is `app/src/main/assets/channels.json`. Kurmancî channels come first.
Each channel has an `id`, a `name`, a `dialect`, and one or more `sources`:

```json
{"type": "hls", "url": "https://example.org/live/stream.m3u8"}
{"type": "youtube", "channel": "UC..."}
{"type": "youtube", "video": "VIDEO_ID"}
{"type": "web", "url": "https://example.org/live", "label": "Official page"}
```

Each new build carries the newest list. The app can also download the list from a public address:
put it under **List address**, and the app fetches it every time it starts.
If the download fails, the app says so and keeps the list it already has.

Only add sources that the channel itself publishes: its own website, its own YouTube channel or its own app.

## Getting the app

Every push to `main` builds the app on GitHub Actions. The newest file is on the **latest** release.
All builds are signed with the same key (`app/debug.keystore`), so a new build installs over the old one.

## Building on a computer

Android Studio, or JDK 17 and the Android SDK:

```
./gradlew assembleRelease
```

The file is `app/build/outputs/apk/release/app-release.apk`.
