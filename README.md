# Sidelane for Android

A fork of [Telegram for Android](https://github.com/TelegramMessenger/Telegram-Android) (13.4.6) for a messaging network of
your own, where people sign in with the [Firo Spark Name](https://firo.org) they own. There are no phone numbers and no
passwords. It talks only to the server you build it for (`sparkd`), never to Telegram's.

Not made or endorsed by Telegram or by the Firo project. To build it under another name, see "Making it yours".

## Signing in

1. You type your Spark Name, and the server answers with a code.
2. The app shows a message with that code. You sign it in Firo Core with the Spark address of the name
   (**File > Sign message**), either on the server's web page on your computer, or by pasting the signature into the app.
3. The server looks up which address the name belongs to on the Firo chain and checks the signature.

Signing needs a recent Firo Core: the desktop wallet can do it since 0.14.17.2, and 0.14.18.0 is a mandatory update anyway.

## Building it

Sidelane's Android release APK uses `im.sidelane.messenger` as its application ID (package name). Gradle reads this value
from `APP_PACKAGE` in [gradle.properties](gradle.properties). If you change it for your own fork, update the files listed
under [Making it yours](#making-it-yours).

The app has to know your server's address and key. On the server, `sparkd key` prints both.

**On GitHub, without installing anything.** In your fork, add the output of `sparkd key` as the repository *variable*
`SPARK_NETWORK_JSON` (Settings > Secrets and variables > Actions > Variables). Then run *Build APK* on the Actions tab. Use a
public repository: its build machines have the memory this needs. Before giving the app to other people, add your own signing key, as
described at the top of [.github/workflows/apk.yml](.github/workflows/apk.yml).

**On your own Ubuntu machine**, with an Intel or AMD processor, 16 GB of memory and 60 GB of free disk space: put `network.json`, and
if you have them `sidelane.keystore` and `maps.txt`, into `~/SidelaneKey` and run `Tools/spark/build_apk.sh`. It installs what is missing
and puts the APK into `~/SidelaneAPK`. Do not use the machine that runs your chat server.

**By hand.** You need JDK 17, Android SDK 36, build tools 36.0.0, NDK 27.2.12479018 and CMake 3.22.1.

```bash
git submodule update --init --recursive --depth=1
sparkd key > network.json                              # on the server; copy the file here
python3 Tools/spark/configure_network.py network.json
./gradlew :TMessagesProj_App:assembleAfatRelease       # TMessagesProj_App/build/outputs/apk/afat/release/
```

`TMessagesProj/config/release.keystore` is a public test key. Replace it, and the passwords in `gradle.properties`, before you
publish anything. After a new server key the app has to be built again.

## Making it yours

| What | Where |
|---|---|
| Name | `app_name` in the server's configuration, then `configure_network.py` |
| Icon and logo | `Tools/spark/make_brand.py` |
| Colors | `ThemeColors.java`, `Theme.java` and `TMessagesProj/src/main/assets/*.attheme` |
| Application ID (`im.sidelane.messenger`) | `APP_PACKAGE` in `gradle.properties`, the three `google-services.json` files, `res/values/spark.xml`, `res/xml/auth_menu.xml`, `BuildVars.isBetaApp` |

## What is different from Telegram

- One server, whose address and key are in `jni/tgnet/SparkNetwork.h`. Telegram's servers, keys and address lookups are out.
- `ui/SparkLoginActivity.java` replaces the phone-number login.
- Names follow Firo's rule: 1 to 20 letters, digits, hyphens and dots. They are changed on the chain, not in the app.
- Notifications come over the app's own connection, which Android shows as a background connection. If the server has a
  `firebase_key`, Google also wakes the app when a message arrives. The wake-up is empty: the app fetches the message from your
  server itself. If you use your own Firebase project, register the Android app with the same package name as the release APK
  (`im.sidelane.messenger` by default). Download `google-services.json` and replace all three copies in this repository.
  If you build without Firebase and messages arrive late, exempt the app from battery optimization.
- Links to people are `https://<your domain>/<name>`. `t.me` links open in the browser, as they belong to another network.
- The Huawei and HockeyApp builds are switched off in `settings.gradle`; they belong to Telegram's own accounts.

The server supports signing in, profiles, contacts, search, one-to-one chats, groups and channels with media, and voice and video
calls between two people (if it has a relay) and in groups (see the server's README). Whoever runs the server can read messages and
hear group calls; calls between two people are encrypted from phone to phone. Menus for things it does not have
(public groups, topics, links to folders, comments, polls, secret chats, stories, bots, stickers) are still in the app and answer with an error.

The map of a location needs a Google Maps key of your own, limited to *Maps SDK for Android*. On GitHub, add it as the repository
*secret* `MAPS_API_KEY`. On your own computer, run `MAPS_API_KEY=... python3 Tools/spark/set_maps_key.py` before you build.

## Licence

GNU GPL v2 or later, as Telegram for Android; see [LICENSE](LICENSE). If you give the app to other people, you must offer them your source code too.
