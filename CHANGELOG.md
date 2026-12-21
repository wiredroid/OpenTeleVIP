# Changelog

## 2.2.0 (OpenTeleVIP — GPL-3.0)

Initial OpenTeleVIP release built on the GPL-3.0 **Re: TeleVIP v1.4** open-source baseline, re-implementing features from v1.5 through v2.2.0 with zero telemetry and zero paywalls:

- **Core & Resilience**: Rebranded to `OpenTeleVIP` (`io.github.wiredroid.opentelevip`, original cyan-indigo shield/plane icon), added EntinyGram & 16-client `compat.json` registry, double-load guard (LSPatch + Vector), CRC32-verified mapping cache, return-type hook safety, `ChildHelper.unhide` crash guard, ring-buffer `LogStore` with *Send Logs*, and LSPatch companion activity.
- **Privacy & Ad Blocking**: Phone number protection (*Privacy check*, *Ask before sharing number*, *Warn before installing APKs*), persistent `LocalReadPositions` for Hide Seen, *Show my last seen*, clean read-receipt dropping, multi-language `AdFilterEngine` (11 languages, zero-width & homoglyph folding, exact handle matching, album grouping, custom & remote rules via Telegram SOCKS5 proxy).
- **Deleted Messages, Backups & Export**: Persistent `DeletedMessageDatabase` with configurable limits, dedicated `opentelevip_edits.db`, cleaned deleted-message context menu, AES-256-GCM `.otvbak` encrypted backup & plain JSON backup via SAF, settings export/import, and *Export All Chats (ZIP)*.
- **Media, Chats & Local Premium**: Fixed *Save to Music* for voice messages, `FLAG_SECURE` clearing & `isPeerNoForwards`/`isUserNoForwards`, album file sizes, download speed boost (Beta, 60s backoff), show read time, show seconds without duplication, message details, *Open Play-blocked groups*, disable pull-up next channel, hide language suggestion, extra local pinned chats, Translate bar/menu/auto-translate, and story posting safety clamping.
- **UI & Localization**: 4-tab collapsible settings UI (*Privacy, Chats, Appearance, Tools*) with live cross-tab search, `ThemeEngine` (Liquid Glass, Material You, 5 theme modes incl. AMOLED Black, 15 accent swatches, 9 colour styles), hide emojis in menus (default ON), hide bottom bar tabs, always show Downloads/Proxy, and **22 languages** (with RTL for `ar`, `fa`, `ur`).
- **Intentionally omitted**: Paywall/billing/analytics and the SMS-fee login bypass.
