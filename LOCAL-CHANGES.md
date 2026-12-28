# HushGram for Instagram 460.0.0.45.74

Source based on SysAdminDoc/HushGram commit 1d52158a6d472336e4f4d07dae8367b88a68ca0d. Follow the upstream README for the exact Instagram variant and CONTRIBUTING.md for development. Build the custom patches before using Morphe. Installing the stock patch bundle alone will omit these changes.

## Local features

- Include notification grouping and message locking patches. In Notifications open DM preview history, then Enable. The account must be known. Only Instagram's own posted DM notification text with a matching account and thread tag can be saved. No notification listener, chat open or read action is requested. Enable before delivery. Test with a consenting second account, send text, wait for a preview, unsend it and inspect the history without opening the conversation. Check the sender's receipt state separately.
- Stores up to 100 previews per account, up to 512 UTF-16 units each in app-private no-backup storage. Plain text. Consecutive identical previews per thread collapse. This may include notification summaries or placeholders. The history does not flag deleted items. No photo, voice, video, sticker or missing notification recovery. Muted, hidden, locked, paused or unidentifiable deliveries may be skipped. Existing stored previews remain until evicted or disabled. Use Disable and erase before signing out. Test account changes and relocking.
- Stories → View stories anonymously and Gray out stories you've watched. The gray option now defaults on. Existing explicit choices persist. Refresh the tray and check that new stories still get a colored ring.
- Private highlights is experimental and requires story viewing and download patches. Only recognized highlight IDs in the shared reporting path are covered. The in-memory list holds 512 IDs. Reports through other paths may still occur. Likes and replies remain visible. Use a second test account to verify.
- Copy username and bio is already available in the profile menu with the corresponding Downloads patch.
- Select Resizable windows when patching for Android multi-window. Use the phone's Recents menu. No overlay permission is added. Availability depends on the phone. Chat bubbles are a separate built-in feature.

## Verification

DM history compiled with Java 21 against Android 9 classes and stubbed internal dependencies. Full Gradle tests blocked by DNS resolving services.gradle.org. No device, Morphe install or end-to-end receipt checks. No compiled HushGram bundle included.

## History revision

- Enable DM preview history in Notifications. Include chat export and chat locking support. With Export chat enabled, open the chat history tools and choose Saved previews when the current account and thread are known. Opening a chat can trigger normal read behavior. For unread review use Notifications instead. Timestamps show notification capture time. Existing entries may lack dates. No deletion signal is inferred from missing rows, dismissed notifications or missing media.
- Use the existing Downloads options for regular chat photos, videos and voice messages. These are manual saves. There is no automatic media archive, sticker or GIF extraction, unsend label or inline message restoration.
- Downloads → Saved Instants → Add file links an existing local photo or video. Supply the username and date viewed. Tap a row and View to open via Android's media viewer. Remove link leaves the original intact. Filters use rolling 7, 30 and 365 day windows. Links are grouped by active account and remain stored after falling out of the date range. They rely on the original file staying accessible. No connection to standalone Instants viewing events or expired content.
- Updated settings category grid, icon palette and section headings. Existing settings layouts remain available.
- Both history classes compiled against an Android 9 jar with project stubs. Nine boundary checks passed for the date filters. No full project build or Android device test.

## SHAIGRAM revision

Message storage replaces the previous DM preview history label under Notifications and Saved previews in chat tools. Enable it before delivery. Search by name, chat title or notification text. Tap a row to see captured text and time. A chat title is not proof of identity. Older entries lack names. This archive cannot detect unsends or retrieve missing messages. Storage is local and opt-in, with the same per-account limits above.

Settings use SHAIGRAM as the default header and shortcut name. A custom name still takes precedence. Updated category icons, cards, typography and light/dark colors. Original project attribution, backup keys, package names and upstream links remain intact. Four search and nine date checks passed in isolation. Full Android integration remains untested.
