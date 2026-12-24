# OpenTeleVIP

[![Release](https://img.shields.io/github/v/release/wiredroid/OpenTeleVIP?style=flat-square&label=release&color=0EA5E9&labelColor=0F172A)](https://github.com/wiredroid/OpenTeleVIP/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-4F46E5?style=flat-square&labelColor=0F172A)](https://github.com/wiredroid/OpenTeleVIP/blob/main/LICENSE)
[![Android](https://img.shields.io/badge/Android-8.1%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=0F172A)](#install)
[![CI](https://img.shields.io/github/actions/workflow/status/wiredroid/OpenTeleVIP/ci.yml?style=flat-square&label=build&labelColor=0F172A)](https://github.com/wiredroid/OpenTeleVIP/actions)

**Open-source (GPL-3.0) Xposed / Vector / LSPatch module for Telegram and its forks.**

OpenTeleVIP (`io.github.wiredroid.opentelevip`, v2.2.9) builds on the last publicly available GPL-3.0 open-source release (**Re: TeleVIP v1.4**, derived from `mustafa1dev/TeleVip-LSPosed`) and cleanly re-implements the features introduced through v2.2.0 — completely free, local-first, with zero telemetry and zero paywalls.

**[Download Latest Signed Release APK](https://github.com/wiredroid/OpenTeleVIP/releases/latest)**

## Features

- **Privacy & Ghost Mode**: Hide seen (split Private / Channels & Groups), persistent local read positions (`LocalReadPositions` prevents chats from jumping back), mark read after send, hide typing, hide story views, hide online with *Show my last seen*, phone number protection (*Privacy check*, *Ask before sharing number*, *Warn before installing APKs from chats*).
- **Multi-Language Ad & Scam Blocker**: Blocks sponsored posts, search ads and proxy sponsor channels; ships a built-in 11-language rule list (`builtin_rules.txt`) with zero-width/bidi stripping, homoglyph folding, exact `@handle` / `t.me/handle` boundary matching, album grouping, custom rules editor, and optional user-configured remote list URL (with SOCKS5 proxy support and 30-minute backoff).
- **Deleted Messages & Edit History**: Persistent deleted-messages archive (`opentelevip_deleted.db`) with configurable storage limit (512 KB – 1 GB / Unlimited), dedicated edit history DB (`opentelevip_edits.db` avoiding downgrade clashes), cleaned deleted-message context menu, clear saved data.
- **Backups & Export**: Plain JSON and **AES-256-GCM passphrase-encrypted backups (`.otvbak`)** via Android Storage Access Framework (SAF), Merge/Overwrite import with exact new-record counts, settings export/import, and **Export All Chats (ZIP)** (`index.html` + per-chat HTML + JSON).
- **Media, Stories & Chats**: Save protected stories, keep view-once media, unlock restricted content saving (`FLAG_SECURE` clearing), fixed *Save to Music* for voice messages (keeps waveforms & playback intact), album file sizes, download speed boost (Beta, with 60s rate-limit backoff), show read time (`TL_messages_getOutboxReadDate`), show seconds (`HH:mm:ss` without duplication), message details, open Play-blocked groups, disable pull-up to next channel, hide language suggestion.
- **Local Telegram Premium**: Device-local Premium UI, extra local pinned chats beyond 5, Translate bar / message menu overrides (leaving Telegram's own settings untouched when OFF), auto-translate chats, story caption/period safety clamping.
- **Interface & Liquid Glass**: 4-tab collapsible settings UI (*Privacy, Chats, Appearance, Tools*) with live cross-tab search (localized + English), **Liquid Glass** & **Material You** looks, 5 theme modes (including AMOLED Black), 15 accent swatches, 9 colour styles, hide emojis in menus (default ON), hide bottom bar tabs, always show Downloads & Proxy buttons, EntinyGram + 16 supported clients (`compat.json`), and **22 languages** (including RTL for `ar`, `fa`, `ur`).
- **Resilience & Diagnostics**: Process-wide LSPatch + Vector double-load guard, CRC32-verified mapping cache, return-type hook safety in `ModernBackend`, `ChildHelper#unhide` crash guard, ring-buffer `LogStore` with *Send Logs*, and LSPatch companion activity with 16 KB page-size guidance.

## Supported Clients

Telegram, Telegram Beta, Telegram Direct, Nekogram, Cherrygram, EntinyGram, Forkgram, Forkgram Classic, Graph Messenger (Telegraph), iMe, Mercurygram, Momogram, Nagram, NagramX, NagramX Fork, Nicegram, Plus Messenger, Telega, and Turrit (**19 verified clients**, tested across 20 real APKs). XPlus (`com.xplus.messenger`) stays in dynamic resolution (`scope.list` / `ClientChecker`) without claiming verified support until a build can be tested.

## Intentionally Omitted

- **No paywall, subscriptions, payment processors, or telemetry/active-user pings.**
- **Cloud backups** are replaced by passphrase-encrypted local/SAF `.otvbak` files (compatible with any cloud provider you choose via Android SAF).
- **SMS-fee billing bypass** (*"Log in without a paid code"* / client version spoofing during `auth.sendCode`) is intentionally **not** implemented.

## Install

1. Download the signed `OpenTeleVIP-2.2.9.apk` from [Releases](https://github.com/wiredroid/OpenTeleVIP/releases/latest) (or from the LSPosed Module Repository once indexed).
2. Install the APK on your Android 8.1+ device.
3. Enable **OpenTeleVIP** in **Vector 2.2+** / **LSPosed 1.10+** (or **LSPatch 1.2+** in Local mode) and tick your Telegram client(s).
4. Force-stop Telegram and reopen it. Open **Telegram Settings → OpenTeleVIP**.

## Build from Source

Requires JDK 17 and Android SDK 37:

```powershell
$env:ANDROID_HOME = "C:\Users\Administrator\AppData\Local\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

For a signed release build, place `keystore.properties` (pointing to your `.jks`/`.pkcs12` keystore) in the repo root and run `.\gradlew.bat assembleRelease`.

## Changelog

- **v2.2.9**: Fixed **Restricted Forwarding** (Issue #2): changed `TL_message.noforwards` bit check/clear from bit `14` (`post`) to bit `26` (`noforwards`) so unrestricted channel posts and albums forward natively without dropping uncached videos or breaking grouping; improved `RestrictedForwarder` to hook all `sendMessage(ArrayList, long, ...)` overloads (widest on obfuscated builds) and preserve album grouping & native photo/video types via `SendMessagesHelper#prepareSendingMedia` (`SendingMediaInfo`, with fallback to `prepareSendingDocument` / text copy). Hardened static-scanner findings (Issue #1): explicitly declared `android.permission.INTERNET`, tightened `AdListUpdater` to HTTPS-only, replaced `SQLiteDatabase.delete`/`deleteDatabase` on OpenTeleVIP's own archive DBs with parameterized `DELETE FROM` SQL and scoped sidecar cleanup, and spaced compact decimal SVG coordinates in `SettingsIcons` so scanners no longer report fake IP IOCs (`18.39.74.39`, `43.51.66.83`).
- **v2.2.8**: Fixed **Show Message IDs** (and Read Time / Deleted badge overlays) on **Nekogram / Nagram / Nagram X** (`nu.gpu.nagram` / `nu.gpu.nagramx` & `fork.risin42.nagramx`) where `TimeStringHelper`'s `ColoredImageSpan` at `(0, 1)` with `flags = 0` expanded over `time.insert(0, sb)` and swallowed the prefix text; prepending into a fresh `SpannableStringBuilder` shifts spans cleanly. Also deoptimized `ChatMessageCell#measureTime` callers for Android 17 ART, added an idempotent `ChatMessageCell#onLayout` hook before `timeLayout` creation, removed the `NagramX` exclusion in `ConfigManager`, added duplicate guarding for Nagram X's built-in `"| <id>"` format, and wired instant live refresh (`AdBlock::refreshOpenChats` view-tree re-measurement) to Message ID, Seconds, Read Time, Deleted, and Album File Sizes toggles. Resolved `TLRPC$Message.date` (`getDate()`) and `NotificationCenter#getInstance`, and fixed hardcoded reflection across `AdBlock`, `AlbumFileSizes`, `AlwaysShowToolbarButtons`, `HideBottomBarTabs`, `TelegramLiquidGlass`, `LocalPinnedChats`, `MessageDetails`, `RestrictedForwarder`, `SecretMediaButtons`, `ShowReadTime`, and `ShowDeletedMessages`. Expanded verified compatibility to **20/20 real APKs (19 verified clients)** — adding `iMe 13.4.7`, `Plus Messenger 13.4.6.1`, `Graph Messenger 13.4.6.1`, `Telega 2.5.2`, and `Telegram Beta 13.4.7` (`TelegramFingerprints.VERSION = 35`: `rootSuperclassOf`, `DispatchQueue` vs `DispatchQueue2` support, `MessagesController#<init>`/`deleteMessagesAAOJZIZJOIZIRR`, `MessagesStorage#markMessagesAsDeletedJAZZIIA`, `ActionBarMenu#addItemID` `.anyOrder()`, 5-arg `fillMessageMenu`, `UserConfig.clientUserId`, Plus Messenger `SettingsActivity`). Removed untested `com.xplus.messenger` from the verified Supported Clients registry while retaining dynamic resolution.
- **v2.2.7**: Verified and fixed cross-client compatibility across **15 real Telegram & fork APKs (14 clients)** with `ClientApkTest` — Play Store Telegram 13.4.6 (`74211`), Direct Telegram 13.4.6 (`74219`), Forkgram 13.4.7.0, Forkgram Classic 13.3.15.0, NagramX Fork 13.4.6 (`1259`), NagramX 12.9.2, Nekogram 13.4.6, Cherrygram 11.7.0 (TG 13.4.6), Nagram 13.2.2 (`1261`) & 13.4.6 (`1267`), Momogram 13.4.6, Mercurygram 13.2.2.1, EntinyGram 13.4.6, Nicegram 1.68.0, and Turrit. Updated `TelegramFingerprints` (`VERSION = 34`), added `Body.callsExternal` & `MethodSymbol.orElse`, added `TLRPC$ChatFull` / `TLRPC$TL_chatFull` (`0x2633421b`), fixed Nekogram (`ActionBar` vs `SimpleActionBar`, obfuscated `TL_privacyValue*` constructor fallback in `PhoneProtection`), Cherrygram (`Browser#openUrl`, `markDialogMessageAsDeleted`, `SendMessageParams`, `MediaController#playMessage`), Nagram (`SettingsActivity`, `isChatNoForwards`/`isPeerNoForwards`, `ActionBarMenuItem#addSubItem`), Momogram & Nicegram (`MessagesController`, `NotificationCenter#postNotificationName` arg swap, 7-arg `fillMessageMenu`, `PhotoViewer.galleryButton`), EntinyGram & Turrit (`sendRequestInternalNative` wrapper, `clearLocalDatabaseBody`), and Mercurygram (`getRestrictionReason` optional).
- **v2.2.6**: Fixed live Play Store Telegram 13.4.6 (`org.telegram.messenger` build 74211) bugs found on-device (`PYB110`): prevented shared method names like `createView` from colliding across owners in `Mapping.parameters` (`Resolver.sharedMethodNames` + qualified `Symbol.MethodSymbol#store` keys, fixing `ChatHook` and `CopyNameHook` `NoSuchMethodError`s), bumped `TelegramFingerprints.VERSION` to `33` to invalidate cached mappings, marked Play-Store-stripped `SharedConfig#isAppUpdateAvailable` optional (`LaunchActivity`/`ApplicationLoader` update hooks stay active), and added `.atLeast(2)` write-count filtering to `ChatMessageCell.timeWidth`/`timeTextWidth` so NagramX 13.4's single `backgroundWidth` write is skipped. Verified 5/5 real APKs with `ClientApkTest` (`play-telegram-74211`, `nagramx-13.4.6-1259`, `telegram-official` `74219`, `forkgram-13.4.7.0`, and `nagramx-12.9.2`) — 0 broken features and 0 contradicting fingerprints.
- **v2.2.5**: Added method-, field-, and class-level R8 fingerprints (`TelegramFingerprints` `VERSION = 32`) and `AutomationResolver` wiring across all remaining v2.2.0+ features (`PlayBlockedGroups`, `LocalReadPositions`, `LocalPinnedChats`, `ShowReadTime`, `PhoneProtection`, `ChatTranslate`, `DisablePullUpNextChannel`, `AlwaysShowToolbarButtons`, `TelegramLiquidGlass`, `DeletedMessageMenu`, `SecretMediaButtons`, `RestrictedForwarder`, `SaveEditsHistory`, `AlbumFileSizes`, and `MessageDetails`). Fixed `LocalPinnedChats#sortDialogs` for `LongSparseArray` (Telegram 13.4+), `PhoneProtection#setPrivacyRules` R8 argument reordering, `FileLoadOperation#updateParams` on Forkgram 13.4.7, `SharedConfig#getDevicePerformanceClass` vs `measureDevicePerformanceClass`, and `MessagesController#isPeerNoForwards` disambiguation. Verified with `ClientApkTest` across Official Telegram 13.4.6 (`org.telegram.messenger.web`), Forkgram 13.4.7.0 (`org.forkclient.messenger.beta`), and NagramX 12.9.2 (`nu.gpu.nagram`) — zero broken features and zero contradicting fingerprints on all three.
- **v2.2.4**: Fixed missing OpenTeleVIP Settings row and R8-obfuscated hooks on official Google Play Store Telegram 13.4.6 (`org.telegram.messenger` build 74211 / `org.telegram.messenger.web` build 74219). Updated `TelegramFingerprints` (`VERSION = 31`) for removed debug strings, `DispatchQueue2`, `deferredIndexDatabase`, `AppGlobalConfig.storiesEntities`, `TextSettingsCell`, `ProfileActivity` single-view fields, `PhotoViewer`, `Browser`, and `SettingCell$Factory`, and wired v2.2.0+ features (`ContactsController`, `SendMessagesHelper`, `TranslateController`, `LiteMode`, `DialogsActivity`, `MainTabsActivity`) through `AutomationResolver`. Verified with `ClientApkTest` against official Telegram 13.4.6 ("Every feature reaches its code.").

## License

Licensed under **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
