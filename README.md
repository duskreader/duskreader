<img src="docs/icon.png" alt="Duskreader icon" width="128">

# Duskreader

An Android comic reader for tablets that shows the characters, scenes and tags of a series next to its chapters. It is a fork of [Mihon](https://github.com/mihonapp/mihon) that uses the public API of [Pornhwa Database](https://pornhwadb.com).

**For adults only (18+).** The app contains no comics or images. It isn't affiliated with Mihon or Pornhwa Database.

<a href="https://gitlab.com/duskreader/duskreader/-/releases"><img src="docs/download.png" alt="Download Duskreader APK: already compiled, no need to build" width="480"></a>

**Not sure which file to pick?** Choose `arm64-v8a`. It fits most Android phones and tablets. See [which APK fits your device](#which-apk-fits-your-device).

## What it adds to Mihon

- **Characters and scenes** beside the chapter list, with images, descriptions and tags. Tap a scene to open its chapter.
- **Gallery** tab for series that have one, with a refresh button and ad blocking.
- **Bookmarks** with your own types for chapters and scenes, collected in one tab.
- **Images and notes** on chapters. Hold their buttons for a quick look.
- **Library upload** to your Pornhwa Database account, by category, in the background.
- **Reading sync** that sends the latest chapter you read.

Everything else works as in Mihon.

## Install

1. Open [Releases](https://gitlab.com/duskreader/duskreader/-/releases) and download the APK that fits your device.
2. Open the file on your device. Android asks you to allow installs from your browser or file manager.
3. Follow the setup in the app and choose a folder for its data.

### Which APK fits your device

| File | Choose it for |
| --- | --- |
| `arm64-v8a` | **Most Android phones and tablets**, including nearly all sold since about 2017 |
| `armeabi-v7a` | Older or very cheap devices with a 32-bit system |
| `x86_64` | Emulators, and some Chromebooks |
| `x86` | Old emulators and a few old Intel tablets |
| `universal` | Any device. It's about three times bigger, so use it only if you can't tell |

To check your device, use any of these:

- **Try it:** install `arm64-v8a`. If Android says the app isn't compatible or can't be installed, use `armeabi-v7a` or `universal`. A wrong file doesn't harm your device.
- **Use an app:** a device info app such as CPU-Z or DevCheck shows the supported ABIs. Choose the file that matches the first one listed.
- **Use a computer:** with USB debugging on, run `adb shell getprop ro.product.cpu.abilist` and choose the file that matches the first name.

Duskreader needs Android 8.0 or newer. It installs next to Mihon and doesn't touch its data. To bring your library over, create a backup in Mihon (**Settings → Data and storage**) and restore it in Duskreader.

There is no automatic update check. New versions appear on the Releases page.

## Set up Pornhwa Database

Everyone needs their own free API key. Never share yours or post it in an issue.

### 1. Create a key

1. Create an account on [pornhwadb.com](https://pornhwadb.com) and sign in.
2. Open your [profile settings](https://pornhwadb.com/profile?tab=settings&section=developer) and find **API keys**. Click **Create API key**.
3. Type a name (1) and tick the permissions (2):

   | Permission | Needed for |
   | --- | --- |
   | `catalogue:read` | Characters, scenes, tags and galleries |
   | `library:read` | Reading sync and library upload |
   | `library:write` | Reading sync and library upload |

4. Click **Create API key** (3) and copy the key straight away. The site shows it only once.

<img src="docs/guide/create-key.png" alt="The key form on pornhwadb.com with the name, the three permissions and the Create API key button numbered 1 to 3" width="480">

### 2. Add it to the app

1. Open **More → Settings → Tracking** (1).
2. Scroll down to **Pornhwa Database** and tap **API key** (2).

   <img src="docs/guide/open-api-key.png" alt="Settings with Tracking marked 1 and API key marked 2" width="560">

3. Paste your key (1) and tap **Save** (2).

   <img src="docs/guide/paste-key.png" alt="The API key window with the key field marked 1 and Save marked 2" width="420">

**API key** now says **Added**, and more options appear below it.

### 3. Turn on the two-pane layout

Characters, scenes and the gallery need the tablet layout. If you don't see them, open **Settings → Appearance → Tablet UI** and choose **Always**.

### 4. Open a series

The app looks the series up by its title. If it finds no match, tap **Find series** in the **Scenes** tab and pick it yourself.

## Optional

**Sync reading progress** sends the latest chapter you read. New entries stay hidden from your public profile unless you turn off **Keep new entries private**.

**Block ads in the gallery** uses the [EasyList](https://easylist.to) filter list. Turn it off if you want to support the site.

## Upload your library

This adds series you have already read to your Pornhwa Database account. Your key needs `library:read` and `library:write`. Try one small category first.

1. Open **More → Settings → Tracking** and tap **Upload library** (1), below your API key.

   <img src="docs/guide/upload-open.png" alt="The Pornhwa Database settings with Upload library marked 1" width="340">

2. Tick the categories to upload (1) and tap **Find matches** (2). The app sends the titles to the site to find them. Nothing is added to your account yet.

   <img src="docs/guide/upload-categories.png" alt="The category list marked 1 and the Find matches button marked 2" width="340">

3. Choose what to upload. Use the top row for all entries (1), or the buttons under a cover for one entry (2):

   | Choice | What it does |
   | --- | --- |
   | **Completed** | Marks the series as completed |
   | **Read so far** | Saves the latest chapter you read |
   | **None** | Leaves the series out |

4. Tap **Upload** (3).

   <img src="docs/guide/upload-choose.png" alt="Sample covers with the choices for all entries marked 1, for one entry marked 2, and the Upload button marked 3" width="560">

You can leave the screen while it works. The site limits how fast an account can upload, so the app may pause and continue by itself. A large library takes a while.

## If something doesn't work

| Problem | What to do |
| --- | --- |
| The app says your API key was rejected | Copy the whole key again, without spaces. It starts with `pwdb_`. |
| Characters load, but sync or upload fails | The key lacks `library:read` or `library:write`. Change the permissions on the site and use the new key. |
| Only Chapters and Saved are shown | Add an API key first. |
| No Gallery tab | The series has no gallery on the site. |
| The gallery is out of date | Tap the refresh button at the top of the tab. |

## Privacy

- Your API key stays on your device and is sent only to pornhwadb.com. Backups leave it out unless you choose to include sensitive settings.
- With a key added, the title of every series you open is sent to pornhwadb.com to find its match.
- Bookmarks, notes and your own images stay on your device.
- The released APKs contain no analytics or crash reporting.
- The website counts visits and download clicks with a self-hosted copy of Umami. It sets no cookies, and records the page, the site you came from, and your browser, device type and country. Your IP address is used to tell visits apart.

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
