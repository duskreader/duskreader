---
name: update-from-mihon
description: Merge the newest version of the official Mihon app into this Duskreader repository or a fork of it, fix what breaks, and build an installable APK. Use when asked to update from Mihon, merge upstream, or get the latest Mihon changes.
---

# Update from Mihon

Bring Mihon's changes in with a real merge, keep everything Duskreader adds, and hand over an APK that was built and checked. Do the whole job without asking, except where this says to ask. Follow `AGENTS.md`.

## 1. Get ready

- You need Git, JDK 21 and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`). If one is missing, say which, and ask before you install it.
- On Windows, run the scripts in Git Bash.

## 2. Merge

Run `sh .claude/skills/update-from-mihon/merge.sh`. It takes Mihon's newest release. If that says `NOTHING NEW`, tell the user, and offer `merge.sh main`, which takes changes Mihon hasn't released yet. Use `main` right away only if they asked for the newest code.

It makes a branch, starts the merge without committing, and lists each `CONFLICT` and `CHECK`.

## 3. Resolve

For each conflict, look at what each side changed since the common version (`git diff --merge-base HEAD MERGE_HEAD -- <file>` and `git log --oneline HEAD..MERGE_HEAD -- <file>`) and keep both intentions. When Mihon moved or rewrote code that Duskreader extends, redo the Duskreader part in the new place. Never settle a source file by taking one whole side.

Keep Duskreader's side for:

- the app's name, id, icon, colours, `versionCode` and `versionName`
- `README.md`, `site/`, `docs/` and store texts
- the updater, which looks at this project's own releases instead of Mihon's
- `.github/`, which holds only Duskreader's issue forms, none of Mihon's files
- files it deleted on purpose: `CODE_OF_CONDUCT.md`, `app/google-services.json`, the Mihon logo and `fastlane/`
- telemetry, which stays off

Take Mihon's side for `gradle/` and the translated strings. In `CHANGELOG.md`, keep both lists.

### What merges cleanly and still breaks

- **Database migrations** (`migrations/<number>.sqm`): both sides can use the same number. People already ran Duskreader's, so never rename or change those. Give Mihon's new file the next free number after Duskreader's last. If Mihon changed a table that Duskreader's migrations or `.sq` files also touch, adjust its statements to the tables as they are here.
- **App migrations** (`override val version`): Mihon counts by its own version code, which is far higher than Duskreader's, so its new migrations would never run. Set a new one to the `versionCode` this update will have, and raise `versionCode` by one if you did.
- **Backups**: Duskreader's own fields use numbers from 7100. Keep them, and keep Mihon's numbers as they are.
- **Renamed or removed functions** that only Duskreader's files use, mostly under `mihon/feature`, `mihon/domain`, `mihon/data` and `eu/kanade/presentation/manga`. The compiler finds these.

## 4. Check

1. `git diff --check` and a search for `<<<<<<<` find nothing.
2. `./gradlew spotlessApply check` passes and adds no warnings. Fix causes. Never skip a check, delete a test or suppress a warning to get there.
3. Commit the merge with the title `Merge Mihon <version>`, and in the body the conflicts that needed a decision. `AGENTS.md` says how to name the author.

Don't push, and don't open a merge request, unless the user asks.

## 5. Build the APK

An app can only be updated by one signed with the same key. Duskreader's key isn't in the repository, so a fork needs its own, and the `foss` build gives its app a separate id, so it installs beside the official one.

1. If there is no `keystore.properties`, make a key once, outside the repository, and don't show its password in the chat:

   ```sh
   keytool -genkeypair -keystore <folder outside the repo>/my-duskreader.jks -alias duskreader -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Duskreader fork" -storepass:file <password file> -keypass:file <password file>
   ```

   Write `keystore.properties` in the repository's root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores it. Tell the user where the key is and to back it up: without it, later builds can't update this one.
2. Run `./gradlew :app:assembleFoss`. This is the release app under the id `app.duskreader.foss`, so it doesn't clash with the official one. It doesn't look for updates, which would offer the official app. To get newer versions, run this skill again.
3. The files are in `app/build/outputs/apk/foss`. Check the signature with `apksigner verify --print-certs`.

In the official repository, whose maintainer has the key, stop after step 4 and offer the maintainer's own release steps instead.

## 6. Try it

If a device or emulator is connected, install the APK, then open the library, a series with characters and scenes, the reader, Bookmarks and Images. If the user already had an older build of theirs, install over it, so that the migrations run. If you can't, say so.

## 7. Hand over

Give the user:

- the full path of `app-arm64-v8a-foss.apk`, which fits nearly every phone and tablet, and copy it somewhere easy to find if they'd like
- what's new from Mihon in a few plain lines, from its changelog
- which conflicts needed a decision, and what you chose
- what you tested and what you couldn't
- how to move from the official Duskreader: create a backup there under Settings, Data and storage, choose the same storage location in the new app, and restore it
