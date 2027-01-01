# Changelog

## 2.0.0 (Stable) — 2026-12-25

- TV polish and crash fixes: Shorts settings now apply everywhere on TV including Home, sheet focus and live-chat panels track state correctly, music screens show the track that is actually playing, stale queue and playlist entries no longer crash the app, voice search fails gracefully on TVs without it, the TV buffered bar shows the real amount, and playback errors report the right cause
- Channel pages work end to end on phone and TV: posts render inside tab grids instead of leaving blank gaps, channel search is reachable from every tab, the About section's description, links and more-info are each remote stops that scroll into view, a featured channel's Subscribe asks a guest to sign in instead of doing nothing, and tapping a post notification opens that post's comments even before the channel has finished loading
- Post and comment actions are honest now: a like the account refuses rolls back on screen instead of staying lit, comment counts move with the comment everywhere it is shown, replies keep loading past the first page, a reply to a reply names its author so it nests in the thread, and poll choices say voting is not available yet instead of looking tappable and doing nothing
- The TV remote always lands somewhere visible: Down opens Up Next from anywhere in the player's bottom controls including the seek bar, focus never escapes onto an off-screen Shorts page or an invisible full-screen stop, channel tabs select on focus so Down enters the tab you are actually on, the player's more panel and title rows clamp at their edges, and a low-memory TV drops the full-screen blur that made browsing jank
- Home, Subscriptions and History stay truthful: a refresh can no longer be overwritten by a slower older one, paging keeps walking when a page repeats videos already shown, account history pages past its first pages, a subscription the account refuses rolls back with a sign-in prompt, and switching accounts no longer paints the previous account's memberships while the new guide loads
- Onboarding choices stick: picked interests seed the guest home feed, and each channel's notification bell choice is saved where the background check honours it; the background-optimisation row no longer shows on TV, where it was a dead end
- Playlist reordering queues rapid moves instead of racing them, puts the list back when the server refuses, and a failed rename now says so instead of failing silently
- Thumbnails only remember a picture that truly does not exist: a network hiccup no longer blanks a card for good, the old remembered list is cleared once so poisoned entries cannot keep hiding cards, and a stale network address refreshes without a late answer overwriting a fresher one
- Casting to a TV over DLNA sends the real playing formats with their audio instead of a silent video-only stream, so the cast plays with sound
- Music Next at the end of the queue extends the radio and plays on instead of doing nothing, on phone and TV
- Up Next on the phone now pages endlessly as you scroll, the same way the TV rail already did
- Search retries when the same query is submitted again after a failure, and a slower earlier search can never paint over a newer one

## 1.1.9 (Stable) — 2026-12-21

- Songs in the TV music section play with sound again: on TV a song now uses the audio format every TV can decode instead of one many TVs silently fail on, the TV music player no longer hands sound to hardware offload that some TVs accept and then play silently, and starting a song pauses any video still playing instead of the two fighting over sound
- Thumbnails keep loading fast in long sessions on phone and TV: the network address behind the cards now really refreshes instead of quietly ageing for hours and crawling to a stale server, and a video whose large thumbnail does not exist is remembered so its card stops paying for the miss on every load; a slow network name lookup no longer blanks cards, and TV warm-ahead no longer duplicates the cards already on screen

## 1.1.8 (Stable) — 2026-12-21

- Playback now matches the Lite method exactly: streams are asked one client at a time, segments fetch straight from the network with nothing else competing while a video plays, Auto climbs and steps down on its own buffer gates, a refused stream recovers at the same position without freezing the loader, and the next video is only resolved when it starts, with a 30/60 second buffer on phone and TV — a manually chosen quality still stays locked, including 2160p and 4320p

- Back from a video on TV now returns to Home with the mini player instead of reopening first-time setup after onboarding is complete
- Full TV audit pass: Home shelves keep focus while scrolling endlessly and signed-in Home browses in rows, channel pages fit small TV screens, Search Shorts pages endlessly and focus lands on results, Watch error Retry and every utility button are reachable with the remote at every TV size, Shorts controls stay visible and on screen, playlists reorder with the remote, and Settings search lands on the row it found
- Playback now follows the same method everywhere: the lightest stream at each quality, a real buffer cushion on phone and TV, Auto that can step down and climb back, refused streams recover at the same position, and a manually chosen quality stays locked — including 2160p and 4320p above the screen size
- TV stays lighter in long sessions: playlist, channel and subscription lists keep a bounded window, previews stay small, and wired Ethernet TVs get full quality instead of being treated as mobile data
- Home no longer stalls for minutes on a bad network moment: feed requests carry a short time budget with a single retry, name lookups are cached and time-bounded, duplicate requests share one call, guide and library preloads wait for Home, and returning to the app restarts a load that went stale in the background
- Watch Later, Liked videos and Liked music load their videos again: the account session identity is captured and kept with the account, and an empty answer retries through the same views the site itself uses
- Changing quality no longer throws the buffer away: the lightest stream at each quality stays in one loaded ladder, switches move inside it, and a manually chosen quality still stays locked — including 2160p and 4320p above the screen size
- Playback fetches segments the fast way, with the byte range in the request itself over keep-alive connections, and a refused segment retries the same range instead of breaking playback
- Shorts no longer play sound over a frozen picture when the same Short loops (including inside a channel's Shorts) or auto-advances: the surface is rebound cleanly on every advance, a first-frame watchdog rebinds and then reloads a reel that plays without rendering, and the poster only lifts once a frame is actually on screen
- Notifications come through the same inbox the site's bell uses, read and dismissed entries stay visible with the badge cleared, and the badge no longer re-posts on every change
- Channel pages scroll fully on TV now: Down from the tab row reaches the sort bar, Down again reaches the first video, and the Videos, Shorts, Live, Playlists, Posts and About tabs all scroll down and back up with the remote — the previous route never reached the cards below Latest and Oldest

## 1.1.7 — 2026-12-18

- TV Up Next no longer refreshes while you browse it: the controls stay up while the rail is open, new videos keep adding in the same row without moving focus or scroll, Back closes only Up Next and returns to the playing video, and reopening lands back on the card you left
- 4K on TV plays smoothly now: Auto can really climb to 1440p and 2160p on a 2 GB TV when the link proves it can sustain them, the TV uses the codec its hardware decoder plays best instead of being held at 1080p, the 4K buffer banks a deeper cushion, and the next video no longer competes with the current one while it buffers — a manually chosen 4K still stays locked at 4K
- Shorts no longer freeze for good: when a Short's stream is refused mid-playback, the app swaps to a fresh source and keeps playing — and if that fails it re-resolves and resumes near where it stopped, on phone and TV
- Swiping away and back or tapping a frozen Short recovers it too, instead of leaving the last frame stuck on screen
- On TV the remote's cursor is now clearly visible in every selection list — region, quality in videos and Shorts, playback method, speed, audio tracks, subtitles and settings choices all highlight the focused option, and each list opens on the option already chosen instead of leaving you to guess
- TV home cards have breathing room again: wider gaps between cards, and the focus border around a card no longer cuts through the views-and-age line
- The Recommended row on TV no longer stops after a few videos: keep scrolling right and more videos keep loading, endlessly
- On TV the Description panel no longer traps the remote: scroll down through the whole description and back up to the top, with the focused card always visible — chapters, transcript and queue rows highlight their focus too
- TV playback is pure black edge to edge: no blue or theme-coloured border above or below the video in any resize mode or aspect ratio, Shorts included
- Zoom to fill is smart on TV and phone: it scales from the real screen size and the video's own dimensions, fills the screen with the smallest centred crop, never stretches the picture, and recomputes when the quality changes — for 16:9, 4:3, vertical, ultrawide and square videos alike
- TV video no longer stops mid-playback and sits there: a stall steps quality down once instead of cascading reloads, Auto only climbs to 1080p on proven sustained speed, and a long stop reloads itself at the same position and keeps playing
- Notifications and Settings are always visible at the bottom of the TV side navigation now: the tabs scroll between the logo and the pinned foot, so nothing falls below the screen on shorter TVs
- The TV app no longer gets stuck until a restart: playback recovery now resets for every new video, escalates from reload to fresh stream to rebuilding the player in place, and a wedged or black-screen video heals itself at the same position
- Long TV sessions stay light: Home, Search, Channel, Explore, Shorts, Up Next and comments keep a sliding window instead of growing forever, so browsing for hours no longer slows the app down or stops videos from playing
- On TV you can now save the diagnostics report straight to Downloads from Settings — no clipboard or text editor needed, and the saved file name is shown on screen
- Full mobile and TV parity audit: Shorts now work properly on TV from Home, Search, Explore, Subscriptions, History and channel pages, with play/pause, seek keys, reachable channel, subscribe, sound and description controls, and comment editing on the TV keyboard
- TV Home keeps Continue Watching and guest shelves near the top instead of burying them after the endless Recommended row, and the TV search keyboard now fits shorter screens with filters, layout and Deep Glide available
- TV player gains working Cast, equalizer, queue, SponsorBlock submit, share and copy link, background play and a mini player, plus clearer focus, live-edge and frame-step controls and a focused Retry with session reset when offered
- Every Settings option was checked: dead TV rows were wired to real TV behaviour or removed from TV, Local Media, Navigation Bar and Widgets settings open on TV, diagnostics reports can be saved on phone too, and search and dialogs land focus on the chosen option
- TV notifications now catch up when the app opens, per-channel notification bells really mute channels, and settings backups no longer contain passwords, tokens or account secrets
- Subscriptions, Library, playlists, downloads, history and notifications were repaired on both platforms: endless subscriptions, real playlist ordering and reorder, working sort and filters, mark-all-read, and no fake buttons
- Playback healing is stronger on phone, TV and live streams, Shorts recover from stalls, teardown cannot restart a closed video, and long sessions keep memory bounded
- Useless and unreachable code, fake controls and placeholder paths found by the audit were removed instead of being left half-wired

## 1.1.6 — 2026-12-01

- Comment activity notifications: when someone replies to or likes your comment — on a video, or on a channel's community post — you now get a notification, and the comment is in the inbox; tapping it opens the video's comments or the post's comments, on the comment itself. Off by default — turn it on in Settings → Notifications → Comment Activity
- Comment notifications work on TV too: the Comment Activity switch is in TV Settings, and the inbox is in the TV rail, with the same replies and likes as on the phone
- Writing a comment on TV is one tap now: "Write a comment" above the comments opens a composer typed on the TV's own letter keyboard, instead of scrolling past every comment to reach the box
- Bot wall beaten back: when a video is blocked, the app now mints a genuine token from a real YouTube page in the background and plays it through a local stream session, trying kids videos, then the local session, then TV, and only refreshing the visitor identity as a last resort
- Attestation hardened: tokens are now required, never skipped, on the clients that demand them, and attached everywhere they are checked; plus a fresh visitor per request, live client versions, consent cookie, and IPv4 preference with an automatic address-family switch when blocked
- Shorts comments on TV now take remote focus: liking or replying to a comment in Shorts no longer scrolls the video away
- TV video resize is here: Fit, Zoom to fill and 2x zoom are now available on TV, same as on the phone
- TV glass theme: the TV background now has the same frosted glass look as mobile
- Playback heals itself after an update: the app now refreshes its YouTube session and clears stale playback data on its own after an update, and after repeated blocks, so videos stay fast without reinstalling the app
- AI-made videos now say so: when a creator discloses AI use, a "Made with AI" label appears under the title and a "How this was made" section appears in the description, on watch and in Shorts, on phone and TV
- Music credits are tappable now: the "Music in this video" section opens the song and the artist, and tapping the sound name on a Short opens the track's own video — original audio still opens search, since it has no video of its own
- Shorts on TV finally works with the remote: like a Short, open comments, write a comment, reply to a comment, and like a reply — all from the remote, no touch needed
- HDR badge: HDR videos now show a small "HDR" badge in the top-left corner of the video — "HDR • 60fps" when the video is also 60fps — on phone and TV, only when the screen supports HDR
- TV resize fixed for real: the resize button is fully visible in the controls row, stays focused when you navigate to it, and each press actually changes the picture — Fit, Zoom to fill and 2x zoom
- 4K on TV stays smooth now: if the TV's decoder can't keep up at 2160p, the player steps down to a smooth quality instead of stuttering at 4K
- HDR badge shows briefly now: it appears for a few seconds when an HDR video starts, then disappears — and you can turn it off in Settings → Appearance → Player appearance → Show HDR badge
- Channel pages on TV scroll fully now: the Videos and Playlists tabs can be scrolled all the way down with the remote, so every video and playlist below Latest/Popular is reachable
- AI Filter: a new switch in Settings → Content hides every AI-made video and Short across the whole app — Home, search, Shorts, Explore, Subscriptions and Up Next. Off by default
- Auto-dubbed has its own label now: videos with automatically generated audio tracks show "Auto-dubbed" instead of being called AI — and when a video is both AI-made and auto-dubbed, both labels show. The AI Filter still hides only AI-made content
- TV is lightweight now: on 2GB TVs the app uses far less memory — smaller image and feed budgets, no background checks or heavy startup work on TV — so it stops hanging and flows smoothly
- 4K on TV plays without buffering now: the player checks what the TV's hardware decoder can really play before a video starts and picks a codec and quality it can sustain, with a deeper buffer, so 1080p and 4K play smoothly like the official app
- TV home looks like YouTube TV now: videos sit in horizontal shelves with large flat cards in rows, with a bolder focus highlight, instead of the old grid
- TV watch page redesigned: the title sits at the top-left, the controls are grouped below the video — channel, description and subscribe on the left, transport in the middle, like, comment and settings on the right — with like counts shown
- Up Next on TV is full now: suggestions below a video keep loading more as you scroll, instead of ending after a few videos, and they show next to the queue instead of hiding behind it
- Channel Videos and Playlists tabs scroll on TV now: pressing Down from the sort bar reaches the first video and walks all the way down, and Up returns to the sort bar — the previous fix sent focus to the wrong tab
- TV video resize works now: Fit, Zoom to fill, 2x zoom and Stretch each change the picture for real on TV — the 2x mode never magnified anything before — and the video fills the fullscreen properly in every ratio, like on mobile
- TV home cards are bigger now: the gap between shelf cards is the TV-standard 8 dp, so each card is wider and reads like a proper TV tile
- Focused card titles stay whole now: every TV row — home shelves, Up Next, Shorts, Continue Watching and guest shelves — keeps the full title, channel and views visible when a card is focused, first and last cards included
- The player title is never covered by the controls now: while Up Next is open the title steps aside, and the Up Next rail scrolls inside the screen instead of pushing the controls over the title
- Feed previews play on TV now: rest the remote on a card for a moment and its video preview plays, muted — move focus and it stops at once, so browsing stays smooth
- TV runs lighter and smoother now: a bigger image cache on low-memory TVs, no crossfade on TV images, thumbnails warmed up ahead of scrolling, and the next video's stream prewarmed while you watch — on phone too
- TV left navigation redesigned like YouTube TV: Search sits first at the top of the rail, and Notifications and Settings pin together at the bottom with Settings last — your other tabs keep your order
- Fixed a crash when opening a short menu: item menus now open fully at their content's height instead of stopping half way, so a short menu can no longer bring the app down
- Explore is in the TV left navigation now, like on desktop: news, live, gaming, sports and the other Explore sections open right from the rail
- TV playback is smoother and lighter: low-memory TVs now bank a real buffer cushion instead of a few seconds, Auto quality can actually climb on TV, and the next video's preload no longer fights the playing video for network and disk

## 1.1.5 — 2026-11-28

- Thumbnails load reliably now: images fetch fresh from the network instead of through the shared response cache, so a failed thumbnail response can no longer leave every card blank
- Thumbnails are fast and high-quality again: feed cards ask for hq720 first, with hqdefault behind it
- Android Auto: music plays in the car, with car search now shown, empty folders removed, and album titles displayed
- The car now runs the full app: home feed, search and video, exactly like on the phone, with the normal player and the normal look
- The safety warning is gone: no notice on launch and no banner in the car
- One app, one icon: the separate "Car Video" icon is removed
- Feeds stay fresh and endless: Home, Discover and the More topics keep bringing new videos as you scroll, and every refresh lists new videos instead of the same ones again, signed in or as a guest
- TV remote navigation fixed: on TV you can now move down past a video to the content below it, on channel pages, the watch page, search and everywhere else in the app
- Opening a profile from comments now loads the channel: a failed load shows an error with retry instead of an endless spinner with no videos
- Walled videos play again: when every direct client is blocked, the app now keeps the web session itself — even when it carries no direct stream URLs — instead of dropping it, and re-rolls to a genuinely fresh visitor, so a video that would not play at all has a way to play
- Hashtags work now: tapping a #tag in a description, a comment or anywhere else searches for it, instead of doing nothing
- Searching from Music on TV now stays in Music — the same as on the phone — instead of opening the main search
- TV is smoother now: the animated background is frozen on TV, feed previews no longer start on every remote move, and focus no longer re-lays out the whole feed, so browsing keeps up with the remote
- Playback method on TV: the same VISIONOS / AUTO / SABR choice from the phone is now one tap away in Settings on TV, and TV playback uses the same fastest-first path as the phone

## 1.1.4 — 2026-11-28

- Quality switches are instant now: the player picks the lightest stream at each height — AV1 first, then VP9, then H.264 — so 1080p plays on a slow connection instead of spinning and dropping to 720p
- The quality ladder spans every codec family now: one rung per height across AV1, VP9 and H.264, so switching families no longer needs a reload
- Videos play from YouTube's own DASH manifest when it is available: the app now picks it up for every video, not just live streams, and falls back to its own multi-family ladder when it isn't
- Tapping a quality warms it up first: its opening bytes are fetched into the cache before the switch, so the new quality starts without a spinner
- Quality picks now trust sustained speed, not burst speed: the bandwidth estimate is capped at what the link actually sustains, so Auto stops climbing onto qualities the connection can't hold
- Quality steps down faster when the connection drops: the wait before stepping down is now 25 seconds instead of 3 minutes
- Diagnostics now tell a tap from Auto: quality-switch lines record whether you picked it or Auto climbed, and each load records which manifest played and which codec families it carried
- Diagnostics report header fixed: it now says YouGlideTube Player Diagnostic
- The blocking screen is gone: when one video source refuses to play, the app now silently tries the next one until the video plays

## 1.1.3 — 2026-11-27

- Update prompt: when a newer version is out, the app now shows a dialog with what's new on every open — Update now, Skip this version, or Later
- What's new after an update: the first time the app opens after an update, it shows what's new in that version, with All releases and Close
- Videos buffer far ahead now: tapping a video fills the buffer well ahead within seconds, and quality only climbs after 30 seconds is banked, so playback doesn't stall on a slow connection
- Home feed without sign-in, rebuilt: a personal feed built on your device from what you watch — with a greeting, Continue watching, Your interests and shelves for you
- Discover and More: a Discover chip with fresh videos outside what you already like, and a More menu with Music, News, Sports, Learning, Gaming and Fashion & beauty, each with its own real feed

## 1.1.2 — 2026-11-24

- Faster playback: the next video's stream is prepared while you browse, the two fastest players race and the winner plays, and reopening a video reuses its last stream instead of fetching it again
- Fixed videos failing to load when the current session is blocked: the app now gets a fresh session before retrying, instead of retrying with the blocked one
- Playback no longer gets stuck at a quality your connection can't sustain: after repeated buffering it steps down one quality level and keeps playing
- Update prompt fixed: the update page now comes back on every app open until you download or skip that version — backing out no longer silences it
- Update check now runs every time you open the app, not just the first time after install
- Fixed a video getting stuck in the middle when the session is blocked: the app now fetches the same video from another source instead of replaying the blocked one
- Home feed without sign-in: the home feed now loads videos even when you are signed out, just like in a browser — no more sign-in screen on Home
- Fixed everything going blank after signing out: when YouTube blocks this device's anonymous session, the app now gets a fresh one by itself — the home feed, search and playback recover instead of staying empty
- Anonymous sessions stay anonymous: the app no longer opens YouTube's homepage at startup to prepare its session, and signing out gives the guest session a fresh identity instead of the old mixed one
- Home feed never ends now: keep scrolling and more videos keep coming, even without signing in — the feed is seeded from your searches and trending music when YouTube sends no home feed
- Every Home tap shows fresh videos: the feed rotates its seeds and leaves out the videos you just saw, so the same list doesn't repeat
- Shorts keep coming too: the reel feed now finds more shorts from your searches and trending music channels instead of stopping
- Signed-out home has search and sign-in in the middle: search any video and it lands on your feed and plays, no login needed
- Videos no longer stop suddenly when the session is blocked: the app switches to a fresh session right away instead of waiting, and stops wasting time on the unavailable signature service
- Some videos start faster: when YouTube refuses a video on the fast sources, the app now tries the web and TV sources at the same time instead of one after the other
- Fixed web playback for videos whose player script is missing: their formats are now solved against the decoder's latest player instead of being dropped

## 1.1.1 — 2026-11-19

- Feed preview quality: pick the preview quality for videos and Shorts, separately on Wi-Fi and mobile data — Auto up to 8K for videos and up to 4K for Shorts — so previews use less data and don't stall
- Read ahead on disk: the video is written up to 10 minutes ahead into the cache while you watch, so playback keeps going even when the connection drops — turn it off in Settings → Playback → Buffer settings
- Shorts warm-ahead increased: more of the next Shorts is preloaded, so swiping to the next Short starts instantly

## 1.1.0 — 2026-11-18

- Music crossfade: songs fade into each other for up to 12 seconds, with fade curves to choose from; album tracks stay gapless
- Customizable mini player: pick up to three buttons, a cover shape and motion, a progress style, and a background
- Lyrics upgrade: new Cadence animation, YouTube timed lyrics first, more lyric sources, faster lookups, and shareable lyric cards
- TV improvements: seeking shows only the progress bar, Up Next sits on its own panel, Now Playing appears in the rail, and remote keys work better
- Lock screen lyrics: the sung line shows on the lock screen and the system media card while music plays, with a full lock-screen player when the screen turns off

## 1.0.9 — 2026-11-17

- Content country now works: changing the country refreshes the Home feed for that country, just like changing the language
- View counts follow the country: India shows lakh/crore (10L, 1Cr), the US shows million/billion (1M, 1B) — and the format switches as soon as you change the country
- Music tags removed from the Music tab: the feed always shows everything now, just like "All"
- Mixes play now: tapping a mix plays its songs instead of failing to load
- Shorts like count now updates: liking a short adds 1 to the count, unliking takes it back


## 1.0.8 — 2026-11-17

- TV tabs refresh properly now: tapping Home, Library, Subscriptions or Music again refreshes the feed on TV, just like on mobile
- Music tags work now: tapping a tag in the Music tab filters the feed instead of doing nothing
- Smoother playback: faster, steadier streaming with improved buffering, including Shorts
- Single universal GitHub build now: no separate FOSS build, and no Discord or Reddit integration in the app


## 1.0.7 — 2026-11-16

- Smoother playback on slow connections: videos start at a lower quality and climb only when the connection proves fast, and a stall steps the quality down instead of looping
- Your manual quality choice is now always respected: a quality you pick never changes on its own, even if the video keeps buffering
- 8K (4320p) quality option added where the video offers it
- Sign-in stability improvements
- Updated the playback engine to Media3 1.11.1

## 1.0.5 — 2026-11-11

- Liked music is back: the Liked music page was showing 0 songs even though your liked songs were right there — it now shows them, only the songs you hearted in the music player.
- Comments sort properly now: Oldest shows comments oldest-to-newest across the whole app — player, Shorts, and channel posts — instead of showing the newest first.
- Animated backgrounds are off by default now: the app opens with a clean background instead of Diwali diyas — pick any festival look in Settings → Appearance → Layout.

## 1.0.4 — 2026-11-10

- Animated backgrounds: choose from 30 festival looks — Diwali diyas, and 29 more — in Settings → Appearance → Layout.
- Live videos play again: live streams were blocked on every player; they now load through your signed-in session.
- History, finally fixed: Clear All wipes your whole YouTube watch history in one go, and it stays gone after refresh.
- Delete and Delete Shorts now remove videos from your server history too, not just the local list.
- Video quality is Auto by default: videos climb to the best quality your network can handle instead of staying pinned to 480p on mobile data.
- Playlists that actually load: your playlist list was coming back empty — it now shows all of them.
- Watch Later works: adding a video to Watch Later now saves it on the server.
- Library stays live: counts and thumbnails update the moment you add, remove, or delete a playlist.
- Deleting a playlist sticks: it no longer comes back after you leave the screen.
- Player Save button flips to Saved the instant you save a video.
- Save and unsave fixed: saving someone else's playlist, then removing it, works now instead of failing with a permission error.
- Download a clip: pick a start and end time and download just that part — no need to download the whole video.
- Clip downloads are much faster now: only the clip's own segments are fetched, for MP4 and WebM (VP9/AV1) alike.
- Multi-audio downloads: tick Hindi and English and the download carries both audio tracks.
- Smoother on slow networks: videos keep a bigger buffer and step up quality more slowly, so mid-video stalls are rarer.
- TV catches up with mobile: matching banner, circles and backgrounds on TV, visit a channel from any feed card or the player, previews follow the remote, and a clear focus ring.
- Battery saver in Settings: switches off animations, glass blur, feed previews and Shorts pre-loading for a lighter, faster app.
- Autoplay no longer crashes at the end of the queue when there is nothing next.
- Fixed a thin outline that appeared around cards on phones.

## 1.0.2 — 2026-11-05

- Notifications, in the app: a bell with an unread badge on every screen, New / Last 7 days / Earlier groups, pull to refresh, clear all, and dismiss — and the check interval you pick in Settings now actually reschedules the check.
- Settings that were listed but did nothing now work: Pause watch history freezes what the server shows, Downloads and General notification switches, search history survives restarts, bedtime reminders repeat every night and survive a reboot, and watch time is counted from a real ledger.
- Preview audio no longer keeps playing over the video you open from it.
- Cards never touch each other now: proper gaps on Search, Categories, and Channel search, like Home.
- The Shorts filter in search now shows Shorts — they were arriving in shelves the tab used to drop.
- Check for update now tells you when the check itself fails, instead of claiming you are up to date.

## 1.0.1 — 2026-11-04

- Fresh Morphe-style look: blue-to-teal brand, dark-first theme, glass navigation pill, and a floating circles background on every screen.
- Video cards redesigned: colours picked from each thumbnail, glass look, and proper gaps between cards everywhere.
- Faster on slow networks: videos start buffered before you press play, Shorts pre-buffer ahead while you scroll, and quality steps up smoothly.
- Feed previews: videos preview as you scroll, tapping one continues from the preview, with an unmute button on the preview.
- Shorts scroll without loading pauses, and the Shorts tab indicator now sits centred on its icon.
- Fixes: logo background, Settings cards, and spacing between up-next suggestions.

## 1.0.0 — 2026-11-01 (Initial release)

- Watch history syncs with your YouTube account: videos watched in YouGlideTube appear in YouTube history on every device, and the other way round.
- Buttery-smooth playback: fast direct streams with automatic quality upgrades, background play, and downloads.
- Comments that work: post, reply, edit, delete, and like — including replies inside threads.
- Live chat: send messages and remove your own.
- Library and History keep your latest watches and likes on top, across restarts.
- Sign in with your Google account, with multiple accounts.
- The AI Filter now hides community posts sharing an AI-made video too — text, image and poll posts keep showing, since they carry no AI signal
- TV card titles stay whole on focus now: a highlighted card no longer cuts the title off at the shelf's edge — the shelf holds room for the focus lift on all four sides
- A manually picked quality stays locked now: pick 1080p or 4K and the player keeps playing at it through a speed dip instead of dropping on its own — only Auto still steps the resolution down or up
- TV home cards are big now, like YouTube TV: fewer, larger cards per row with bigger titles, so a shelf reads like a TV shelf instead of a small grid
- TV home rows scroll both ways now: Right moves through the cards inside a row and Down moves to the next row, exactly like YouTube TV shelves
- Battery saving is gone from TV: the TV app is already light, so it always runs the full experience — no battery-saver switch in TV settings; mobile keeps battery saving as before
- TV player controls redesigned like YouTube TV: big round play/pause on the left, actions on the right, seek bar with the time on the same row, channel and Subscribe up top
