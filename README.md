<img src="docs/icon.png" alt="Duskreader icon" width="128">

# Duskreader

**Find the scenes on the go**

[Mihon](https://github.com/mihonapp/mihon) reader fork connected to [PornhwaDB](https://pornhwadb.com), the community-built database. It shows the characters, scenes and tags of a series next to its chapters.

**For adults only (18+).** The app contains no comics or images. It isn't affiliated with Mihon or Pornhwa Database.

<a href="https://gitlab.com/duskreader/duskreader/-/releases"><img src="docs/download.png" alt="Download Duskreader APK: already compiled, no need to build" width="480"></a>

**[Open the Duskreader website](https://duskreader.vercel.app)** for downloads and help choosing your file.

## What it adds to Mihon

- **Characters and scenes** beside the chapter list, with images, descriptions and tags. Tap a scene to open its chapter.
- **Gallery** tab for series that have one, with a refresh button and ad blocking.
- **Bookmarks** with your own types for chapters and scenes, collected in one tab.
- **Images and notes** on chapters. Hold their buttons for a quick look.
- **Library upload** to your Pornhwa Database account, by category, in the background.
- **Reading sync** that sends the latest chapter you read.

Everything else works as in Mihon.

## Guides

- [Install the app](https://duskreader.vercel.app/guide.html#install)
- [Add your PornhwaDB API key](https://duskreader.vercel.app/guide.html#key)
- [Upload your library](https://duskreader.vercel.app/guide.html#upload)
- [Fix a problem](https://duskreader.vercel.app/guide.html#help)

## Privacy

- Your API key stays on your device and is sent only to pornhwadb.com. Backups leave it out unless you choose to include sensitive settings.
- With a key added, the title of every series you open is sent to pornhwadb.com to find its match.
- Bookmarks, notes and your own images stay on your device.
- The released APKs contain no analytics or crash reporting.
- The website counts visits and download clicks with a self-hosted copy of Umami, and visits with Vercel Web Analytics. Neither sets cookies. They record the page, the site you came from, and your browser, device type and country. Your IP address is used to tell visits apart.

## Build it yourself

You need JDK 21 and the Android SDK.

```sh
./gradlew assembleRelease
```

The APKs are written to `app/build/outputs/apk/release`. To sign them with your own key, add a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

## Credits

- [Mihon](https://github.com/mihonapp/mihon) and its contributors, who made the app this is built on. You can support them from **More → Support Mihon**.
- [Pornhwa Database](https://pornhwadb.com) and its contributors, for the data and the API.
- [EasyList](https://easylist.to), for the ad filter list.

The changes in this fork were written with the help of Claude, an AI model by Anthropic.

Please report problems with Duskreader here, not to Mihon.

## License

Licensed under the [Apache License 2.0](LICENSE), like Mihon.

Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project
