<img src="docs/icon.png" alt="Duskreader icon" width="128">

# Duskreader

**Find the scenes on the go**

[Mihon](https://github.com/mihonapp/mihon) reader fork connected to [PornhwaDB](https://pornhwadb.com), the community-built database. It shows the characters, scenes and tags of a series next to its chapters.

**For adults only (18+).** The app contains no comics or images. It isn't affiliated with Mihon or Pornhwa Database.

<a href="https://github.com/duskreader/duskreader/releases"><img src="docs/download.png" alt="Download Duskreader APK: already compiled, no need to build" width="480"></a>

**[Open the Duskreader website](https://duskreader.vercel.app)** for downloads and help choosing your file.

## What it adds to Mihon

- **Characters and scenes** with the chapter list, with images, descriptions and tags. Tap a character to see only their chapters, or a scene to open its chapter.
- **Gallery** tab for series that have one, with a refresh button and ad blocking.
- **Bookmarks** with your own types for chapters and scenes. The tab lists your series beside their bookmarks, with a full search.
- **Saved panels** while reading: crop one, even across pages, or keep a whole page or screen.
- **Saved images** in one gallery, with a way back to the page. Pinch to resize them, sort them into albums by series, crop them, and add your own in bulk. Each title has its own Images tab.
- **Collections** of chapters and scenes from different series, in your own order.
- **Private categories**, hidden until you unlock them. This hides them, it doesn't encrypt them.
- **Character lines**, coloured, in the chapter list, showing who has scenes where.
- **Similar series** and what they have in common.
- **Ratings and reviews** on each series.
- **Reading statistics** for the tags, characters and artists you read most.
- **Images and notes** on chapters. Hold their buttons for a quick look.
- **Library upload** to your Pornhwa Database account, by category, in the background.
- **Phone and PC sync** with [Duskreader PC](https://github.com/duskreader/duskreader-pc), directly over your own network.
- **Reading sync** that sends the latest chapter you read.
- **Updates** downloaded from inside the app.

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

## Make your own version with Mihon's latest update

An AI coding agent such as Claude Code can merge Mihon's newest release into your own copy, fix what breaks and build the APK for you.

1. [Fork this project](https://github.com/duskreader/duskreader/fork).
2. Install Git, JDK 21 and the Android SDK on your computer.
3. Open an agent that can run commands on your computer, in an empty folder.
4. Send it this prompt with your fork's address filled in:

```text
Clone <address of my Duskreader fork> and open it. Read AGENTS.md, then follow
.claude/skills/update-from-mihon/SKILL.md from start to finish: merge the newest
Mihon release, resolve the conflicts without losing any Duskreader feature, run
all checks, and build the APK signed with my own key. Make the key if I don't
have one, and tell me where it is. Don't push anything. When you're done, give me
the path of the finished APK, what changed, and anything you couldn't test.
```

Your APK is a separate app with its own ID, so it installs beside the official Duskreader. To bring your library over, create a backup in the official app and restore it in yours. Keep your key safe: later builds need it to update the app.

## Community

Ask questions and hear about new versions on [Discord](https://discord.gg/HVxGyDYxRs).

## Support Duskreader

You can help with development and testing by [leaving a tip on Ko-fi](https://ko-fi.com/duskreaderdev). Tips don't unlock any features.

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
