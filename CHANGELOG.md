# Changelog

## 2.2.1 (OpenTeleVIP — Full Feature Parity & CI Fix)

- **CI Fixed**: Upgraded GitHub Actions workflow to `ubuntu-24.04` + `android-actions/setup-android@v4` with `platforms;android-37.0 build-tools;36.0.0`, and committed `gradlew` with executable bit `100755`.
- **Restricted Forwarding (`RestrictedForwarder`)**: Rewrites forwards from restricted & Disable Sharing chats into clean local copies (with optional *"Forwarded from"* attribution, album grouping, forum topic target, and local media document forwarding).
- **Update Compatibility Check (`ClientUpdateCompatCheck`)**: Wired onto Telegram's update prompt with Tested OK / Broken / Unknown dialogs and *Update anyway* / *Cancel*.
- **Edits & Deleted Messages**: Added `processUpdateArray` + `SendMessagesHelper#editMessage` hooks for group, offline & own-message edit history; immediate unpinning of deleted pinned messages; reaction bar hidden on kept deleted messages.
- **Secret Voice & Round Video (`SecretMediaButtons`)**: Renames *"Delete and Close"* to *"Close"* while Prevent Media is on and attaches Save / Mark-as-seen for view-once voice & round-video playback.
- **Liquid Glass & Appearance**: Wired translucent glass message bubbles, sharp wallpaper blur scaling, idle Profile tab preloading, Material You wallpaper dynamic accent color (API 31+), live HSB + Hex custom color sliders, and search cursor retention across refreshes.
- **Phone Protection, Ads & Details**: Extended share guards to contact cards, `acceptContact`, and bot peer requests; copies cancelled message text to clipboard on *"Don't send"*; expanded built-in ad/scam list to **270 rules across 11 languages** with live chat refresh & pinned-ad bar hiding; enriched *Message Details* with Sender, Dialog, Reply-to, Media size, Reactions, Forward source, and **Copy** button.
- **Premium, Updates & Polish**: Clear voice-to-text Premium error notice, local folder-tags persistence, running-version mismatch restart prompt, jsDelivr `CHANGELOG.md` update fallback mirror, non-overlapping album file-size pills, `TranslateController` error guard, and Nekogram Downloads tab fix.

## 2.2.0 (OpenTeleVIP — GPL-3.0)

Initial OpenTeleVIP release built on the GPL-3.0 **Re: TeleVIP v1.4** open-source baseline, re-implementing features from v1.5 through v2.2.0 with zero telemetry and zero paywalls:

- **Core & Resilience**: Rebranded to `OpenTeleVIP` (`io.github.wiredroid.opentelevip`, original cyan-indigo shield/plane icon), added EntinyGram & 16-client `compat.json` registry, double-load guard (LSPatch + Vector), CRC32-verified mapping cache, return-type hook safety, `ChildHelper.unhide` crash guard, ring-buffer `LogStore` with *Send Logs*, and LSPatch companion activity.
- **Privacy & Ad Blocking**: Phone number protection (*Privacy check*, *Ask before sharing number*, *Warn before installing APKs*), persistent `LocalReadPositions` for Hide Seen, *Show my last seen*, clean read-receipt dropping, multi-language `AdFilterEngine` (11 languages, zero-width & homoglyph folding, exact handle matching, album grouping, custom & remote rules via Telegram SOCKS5 proxy).
- **Deleted Messages, Backups & Export**: Persistent `DeletedMessageDatabase` with configurable limits, dedicated `opentelevip_edits.db`, cleaned deleted-message context menu, AES-256-GCM `.otvbak` encrypted backup & plain JSON backup via SAF, settings export/import, and *Export All Chats (ZIP)*.
- **Media, Chats & Local Premium**: Fixed *Save to Music* for voice messages, `FLAG_SECURE` clearing & `isPeerNoForwards`/`isUserNoForwards`, album file sizes, download speed boost (Beta, 60s backoff), show read time, show seconds without duplication, message details, *Open Play-blocked groups*, disable pull-up next channel, hide language suggestion, extra local pinned chats, Translate bar/menu/auto-translate, and story posting safety clamping.
- **UI & Localization**: 4-tab collapsible settings UI (*Privacy, Chats, Appearance, Tools*) with live cross-tab search, `ThemeEngine` (Liquid Glass, Material You, 5 theme modes incl. AMOLED Black, 15 accent swatches, 9 colour styles), hide emojis in menus (default ON), hide bottom bar tabs, always show Downloads/Proxy, and **22 languages** (with RTL for `ar`, `fa`, `ur`).
- **Intentionally omitted**: Paywall/billing/analytics and the SMS-fee login bypass.
