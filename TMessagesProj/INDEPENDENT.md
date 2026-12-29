# Independent Chat for Android

This branch of Telegram for Android contains a private-service client in TMessagesProj. It opens an independent connection, never initializes Telegram accounts or MTProto, and uses no Telegram API credentials. The package name is org.independent.chat. Its Android version is 0.5.1, code 8. Use this build for evaluation only.

## Build this target

Use the checked-out fork, including its original TMessagesProj/src/main source and resources. Open **TMessagesProj** as the project directory in Android Studio. Its settings.gradle selects independent.gradle and the independent startup manifest. Opening the repository root selects the upstream Telegram build, which can contact Telegram services.

Install JDK 17, Gradle 8.9, Android SDK platform 35 and Android build tools 34.0.0. This target uses Android Gradle Plugin 8.7.3 and runs on Android 10 or later. Configure the SDK path through Android Studio or ANDROID_HOME. The root wrapper belongs to the original Telegram toolchain.

With Gradle 8.9 on PATH, run this from the repository root to build and lint the fork.

```sh
gradle -p TMessagesProj :assembleDebug :lintDebug
```

The output is TMessagesProj/build/outputs/apk/debug/IndependentMessenger-debug.apk. A clean checkout can build the interface without a deployment. A fresh install **requires a configured build to register or sign in**. A locally signed debug APK uses the developer's signing identity. In-place updates require the signing identity already installed. Never uninstall or clear a working app as a workaround for a signature mismatch. Doing so can erase local keys and message history.

## Connect to your service

Obtain the endpoint and public TLS certificate from your service administrator using an authenticated channel. Place the UTF-8 configuration at the ignored path TMessagesProj/local/deployment.json, or pass an external file using the absolute path option.

```sh
gradle -p TMessagesProj -PindependentDeployment=/absolute/path/to/deployment.json :assembleDebug
```

Supply one JSON object with exactly these three fields.

| Field | Required value |
| --- | --- |
| host | Service DNS name or IPv4 address without scheme or port |
| port | Integer from 1 through 65535 |
| certificate | Full public PEM leaf certificate using JSON-escaped LF newlines and no leading whitespace |

The TCP destination is the configured host. The service presents the certificate identity localhost. The TLS 1.3 client checks that service identity, requires the exact configured leaf certificate and rejects changed request endpoints. Rebuild with a newly authenticated pin on rotation. The app scopes accounts to the original host, port, username and device-held keys.

Every configured APK contains the public endpoint and certificate. Keep configured APKs and this private deployment metadata off public repositories. Never include any credentials, invitation codes, private keys, database URLs, or user data in the deployment input.

## What runs

- The fork extracts process context and main-loop initialization from ApplicationLoader into ClientApplication. IndependentApplication uses that shared Android bootstrap and skips Telegram's native loader, account controllers and push services. LaunchWindow shares keyboard resizing with LaunchActivity.
- MainTabsLayout shares Telegram's adaptive text measurement, three-pass spacing and weighted tab widths through ConversationTabs. The independent bar supplies local icons, selection and routing for Chats, Contacts and Settings. Contacts shows the paired account supplied by the service. It does not access the device address book.
- The two-line DialogCell adapter uses Telegram's avatar and text layout and shares its badge measurements and drawing through DialogRowLayout. DialogsActivity and ChatActivity use the same list setup helpers as the new target. The independent adapter receives locally decrypted previews and dates and handles absent previews.
- Both message renderers call the same MessageBubblePath implementation extracted from MessageDrawable. The independent renderer uses solid colors. ComposerButton shares the multiline editor and IME rules from ChatActivityEnterView. The send button uses the original send_plane_24 vector. BackDrawable, CubicBezierInterpolator, RadialProgressBase and the selected density-specific Telegram artwork are compiled from the upstream source tree.
- The independent target renders the original default_pattern.svg at build time with Android Gradle Plugin vector tools. ChatWallpaper adapts the static first frame of jni/image.cpp's gradient and uses Theme.createDefaultWallpaper's four colors and 34% soft-light intensity. The header and dialog rows share ChatAvatar. Message timestamps share the last text line when space allows. A single msg_check_s on outgoing history means server acknowledgement only. The service provides no recipient read receipt here.
- The independent activity owns sign-in, registration, polling, history paging, room administration, photos and local alerts. Its sealed application data stays under the existing Android package and keystore alias. It does not load the full Telegram activity stack, Telegram themes, address book sync, advertising, cloud services or JNI.
- The hidden protocol runtime loads a bundled document with an empty body. Its WebView has no network, file or content access. Only local scripts run there. The Java bridge performs the pinned requests and protected storage. The app uses direct text messages, group and channel posts, authenticated recipient approval, JPEG photos up to 512 KiB for groups and channels, saved posts and local search. Notifications require permission and active foreground polling.

## Sources and tests

This work was prepared against TelegramMessenger/Telegram-Android commit 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7. The upstream license is in the repository's LICENSE. Preserve it and all corresponding source materials when redistributing. The native adapters under src/independent use that Telegram code under the same GPL terms. The two ISC notices for the sodium runtime are under src/independent/web. See src/independent/tests/README.md for the shared protocol regression and dependency verification procedures.
