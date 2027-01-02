# EDAYAZ-TV — AI Project Memory & Handoff

> Purpose: this file is the durable, AI-readable project handoff. At the start of every new work session, read this file first, then inspect the latest Git history, source tree, workflow runs, artifacts and release. Never assume this document is newer than the repository: verify it.

## Current source of truth

- Repository: https://github.com/neptunyum-gif/EDAYAZ-TV
- Active development branch: `feature/radio-youtube-media-center`
- Default branch: `main`
- Latest branch head at this handoff update: `1991966a27ab307a906f547ed29399c50a86b1b7`
- Last fully completed Android workflow: #250, run ID `53256782923`, conclusion `success`; later builds are running for the logo-audit changes.
- Workflow: `.github/workflows/android.yml`
- Last verified APK release asset: `app-debug.apk`, 24,527,027 bytes
- Release tag: `debug-latest`
- Direct APK: https://github.com/neptunyum-gif/EDAYAZ-TV/releases/download/debug-latest/app-debug.apk
- Last verified artifact digest (release asset): `sha256:bdad4d6a7e7164f5b13e4ece450cf74651372609d05035b5f07d5574ff1ef976`
- Actions artifact: `EDAYAZ-TV-debug-apk`, artifact ID `18425041089`, 22,807,121 bytes; not expired at last check.

## Product intent and non-negotiable requirements

- Build EDAYAZ-TV as a polished, reliable media center with Android APK delivery.
- Keep the interface professional and TV-friendly, responsive across phone, tablet, desktop and Android TV.
- Preserve the existing working features when making changes; do not regress television, radio or YouTube.
- Prefer free/open-source solutions; avoid introducing paid services or future recurring costs without explicit approval.
- Use only legal, publicly accessible/authorized streams. Do not bypass DRM, paywalls, access controls or subscription restrictions. Clearly label unavailable or unverified streams.
- All visible controls must work; do not ship decorative/inert buttons.
- Test builds and relevant behavior; report what was actually tested and what remains unverified.

## Conversation decisions captured so far

### Media center structure
- Main navigation includes a Television section with two grouped areas: Türkiye Channels and World Channels.
- YouTube remains a separate top-level section.
- Radio is a separate top-level section.
- Radio channel listing should follow the television listing's familiar organization and usability.
- Radio lists should support Türkiye/World grouping and a clear order/layout using rank, logo and channel name.

### Radio player and visualizers
- The radio player needs a more visually convincing audio visualizer/equalizer.
- Users must be able to change the visualizer appearance and choose from multiple ready-made visualizer designs.
- The selected visualizer design must persist rather than resetting unexpectedly.
- Previously discussed visualizer names include Ayna and Orbit; verify actual implementation in source before claiming availability.

### Channels and logos
- Preserve the integrated channel catalogue and its regional/sports coverage.
- Logo accuracy and missing/broken logos need explicit verification; do not assume a successful build means every logo is correct.
- Automated logo/stream capture tests have been added to the project; inspect their latest results and limitations.

### Delivery and device expectations
- User expects a directly downloadable APK from the project's GitHub build/release process, preferably shared in ChatGPT where technically possible.
- Target device used for final compatibility checks: Vivo V2440, Android 16.
- Chromecast behavior/fixes need device-level verification; a successful CI build alone is not proof of casting compatibility.
- Give short progress updates during ongoing work, not only a final completion message.

## Last known verified build state (2027-01-02 session check)

- GitHub Actions run #249 completed successfully on 2027-01-01 20:51:49 UTC.
- Commit message: "Add sports and regional Turkish channels to logo capture tests".
- CI job steps reported success for lint, unit tests, assembleDebug, APK artifact upload and GitHub Release publishing.
- Release asset size: 24,527,027 bytes.
- Important: CI success proves those workflow steps passed; it does not prove installation, playback, logo correctness, Chromecast or Android 16 device behavior.

## Logo audit work (2027-01-02)

- Added `scripts/audit_channel_logos.py` and `.github/workflows/logo-audit.yml` to validate all 426 mapped logo URLs, decode PNG/JPEG/WebP and rasterize SVG previews, and upload CSV/contact-sheet artifacts.
- The previous stream-capture workflow was not a logo audit: it probes 41 sample stream URLs and attempts one video-frame capture. Run #6 of that workflow still had 29/41 captures and 12 failures; this is separate from logo image validity.
- Latest completed full logo audit before the newest URL corrections: run #6, ID `53265626003`, on commit `7f947a5f156d1d9f68837f795269fd985716b758`: 426 checked, 380 image responses valid, 39 temporary access/network warnings, 7 broken/invalid URLs. Warnings include Wikimedia HTTP 429 throttling and some 403/503/network timeouts; do not treat these as confirmed missing logos.
- Confirmed fixes committed and passing run #9: GEM Pixel now points to the official GEM Group asset `https://gemgroup.tv/assets/images/channels/icon_27.png`; Dost TV uses an accessible PNG mirror; V TV uses a community-referenced logo URL; Kanal 1 uses a Wikimedia Commons image with CC BY-SA 4.0 attribution metadata (author: KanalFortza).
- Run #9, ID `53265838704`, on commit `0ae0edec3d6f99cf3c7e64b1f0c18f94246d1e25`: 426 checked, 388 valid image responses, 33 temporary access/network warnings, 5 hard failures. The hard failures remaining are MedyaEvim TV (404), Pati TV (HTTP 200 but non-image response), Saban TV (404), Trakya Turk (HTTP 200 but non-image response), and TYT Turk (404). Kanal 1, GEM Pixel, Dost TV and V TV now pass the latest completed URL/image audit. Do not invent URLs or use unrelated placeholder logos.
- The audit's HTTP/image decoding check does not prove semantic correctness. Review all seven generated contact sheets for wrong-channel logos, transparent/blank artwork, duplicates and poor resolution before calling the catalogue complete.
- Latest known branch head after URL updates: `1991966a27ab307a906f547ed29399c50a86b1b7`; check Actions again for the matching audit and APK run.

## External TV schedule link (2027-01-02)

- User supplied and asked us to inspect `https://canlitv.com/yayin-akisi/`. Page describes Turkish channel schedules, daily programme timelines, per-channel detailed schedule links, and states times are Türkiye time (UTC+3).
- Added `TV_SCHEDULE_URL` and `openTvSchedule()` in `MainActivity.kt`; opens the page via Android `ACTION_VIEW` in the user's browser.
- Added entry point in the TV drawer: `Yayın Akışı • TV rehberi`; also added a `Yayın akışı` shortcut beside the existing local `EPG yükle` action in the player information row.
- Important distinction: this is an external schedule webpage shortcut, not a parsed/synced XMLTV EPG feed. The existing `EPG yükle` feature remains for user-provided XMLTV files. Channel-specific deep-link mapping and automatic in-app EPG integration are not implemented.
- User screenshots reinforce the desired player top controls (channel identity, lock, Chromecast, voice, channel list, close), central play/pause overlay, and list layout (search, categories, number, logo, name, selected state). Compare and improve the current UI in a separate focused task; do not assume the screenshots' every pixel-level behavior is already implemented.
- Source change commit: `801f62ab733518a564536d5c12036a94c16173e0`. Await the corresponding Android CI build before claiming compilation success.

## Additional logo research source: CanliTV (2027-01-02)

- User explicitly authorized using `https://canlitv.com/genel-tv-kanallari` and following its channel links as visual/reference sources for missing channel logos.
- The general channel index lists channel entries and links to individual channel pages. It includes TYT Türk and Şaban TV; the TV directory also links Pati TV. Useful inspected pages:
  - General index: `https://canlitv.com/genel-tv-kanallari`
  - TYT Türk: `https://canlitv.com/tyt-turk`
  - Şaban TV: `https://canlitv.com/saban-tv`
  - Pati TV: `https://canlitv.com/pati-tv`
  - Trakya Türk TV: `https://canlitv.com/trakya-turk-tv`
- The TYT Türk page confirms the channel and official domain `tytturk.com`; the user's screenshot is the strongest current visual reference for the red TYT wordmark with small TÜRK text. A web image result from Medyatava shows an older TYT TÜRK red/blue logo, so do not substitute it without comparing to the current user screenshot.
- The Pati TV page confirms its official website `patitv.com.tr`; the user's supplied screenshot clearly shows the Pati TV paw logo in the live picture. Existing logo URL returned HTTP 200 but non-image content in audit; retrieve the real logo from the page's actual image element or official assets, not from a guessed path.
- Şaban TV page confirms the channel listing. Search results also surface a Şaban TV graphic, but it is embedded in a promotional/banner image and is not yet a clean, verified standalone logo.
- Trakya Türk TV page confirms the channel; the official site search result shows a branded Digiturk announcement graphic, not a clean standalone logo. Existing `trakyaturktv.com/uploads/library/2024/04/unnamed1.jpg` returned non-image content; inspect the official site's actual logo asset rather than substituting the announcement graphic.
- CanliTV pages are useful visual cross-reference sources, but the extracted text view does not expose the direct logo image URLs. Do not claim exact logo files were retrieved unless the actual image URL is inspected and tested.
- TYT Türk was present in the user's first supplied screenshot; second screenshot's orange logo is Diyanet TV; third screenshot visibly includes Pati TV logo. Use these as direct visual references.
- Logo audit baseline remains 426 entries, last completed audit run #9: 388 valid images, 33 temporary warnings, 5 hard failures (MedyaEvim TV, Pati TV, Şaban TV, Trakya Türk, TYT Türk) at that point. Re-run after any URL changes.

## CanliTV and logo source follow-up (2027-01-02)

- User clarified that supplied screenshots and CanliTV links are for logo identification/replacement only, not UI redesign.
- Opened CanliTV general directory `https://canlitv.com/genel-tv-kanallari`; it lists Şaban TV and other Turkish channels. Its TYT Türk page lists TYT Türk at item 131 and Pati TV at item 149. Direct pages inspected: `/tyt-turk`, `/pati-tv`, `/saban-tv`, `/trakya-turk-tv`. These pages are valid channel identity references, but the web text extraction does not expose their embedded logo asset URLs.
- User screenshots are direct visual references: TYT Türk current on-screen mark is red TYT with small TÜRK wordmark; Diyanet TV's orange mark appears in screenshot 2; Pati TV's paw-and-wordmark appears in screenshot 3.
- Pati TV official website `https://patitv.com.tr/` was found; iptv-org's Pati TV record independently lists the same existing URL `https://patitv.com.tr/wp-content/themes/pati-tv/assets/img/logo-240.png`. However our audit reported HTTP 200 with non-image content for this URL; do not mark fixed until fetched/decoded as an actual image.
- RTÜK's 2026 decision confirms Ege TV's registered logo changed to PATİ TV. This supports channel identity but does not itself supply a logo image.
- Trakya Türk official site has an image `https://trakyaturktv.com/uploads/2024/08/haberler/66cdcf3b5b917-1724763963-202408-2509.jpeg` showing a 3D Digiturk announcement plaque with the channel mark. It is not a clean standalone logo, so do not use as the app logo. The official site's künye page contains a Logo/Çağrı İşareti field that may expose the correct image if retrieved directly.
- A search result surfaced a TYT Türk logo from Medyatava (red TYT above blue TÜRK block), but this is visually different from the current user screenshot (red TYT with small TÜRK text); treat as historic/alternate until confirmed. The user screenshot takes priority.
- MedyaEvim TV appears in iptv-org index search results with the existing URL `https://watch.viloud.tv/resources/TedSDCudxQwhVHsaS1QtOcJzlmUlQN4K/website/wwzzHL8m/logo.png`, but previous audit reported 404. A 2025 community post identifies MedyaEvim TV as a fictional/community channel and lists a user-submitted logo URL; do not use without checking provenance and actual image.
- Şaban TV search surfaced a logo embedded in an M3U playlist image that is also reused for Kemal Sunal and Yeşilçam channels; likely generic artwork, not a trustworthy standalone logo. Do not use.
- No logo-map URLs were changed during this research pass because no newly found direct image asset passed both identity and image validation.
- Current task: extract image URLs from CanliTV page HTML/metadata or official page's DOM, compare against all 426 catalogue entries, and only update entries with a verified correct logo file. Re-run the 426 URL audit after confirmed changes.

## CanliTV vs 426-entry logo catalogue comparison (2027-01-02)

- Compared the current 426-entry `tv-logo-map-tr.json` against CanliTV's public general channel index and full TV directory.
- CanliTV general directory exposes 94 named channels (including TYT Türk at #50 and Şaban TV at #26). Its full `/televizyonlar/` directory exposes 276 named channel entries, including Şaban TV (#72), TYT Türk (#131), and Pati TV (#149). CanliTV does not cover all 426 app entries; its list includes regional/international and themed TV but not the full global radio/TV catalogue.
- Relevant channel name cross-check:
  - TYT Türk: present in CanliTV (#50 general index; #131 full TV directory) and in app as `TYTTurk.tr`. Current app URL is `https://tytturk.com/upload/tyt-logo.png`, previously a hard failure. CanliTV's page confirms the official domain `tytturk.com`; user's screenshot confirms the current on-screen logo appearance. Need fetch the direct official image and verify it; do not assume URL is fixed just because the page lists it.
  - Şaban TV: present in CanliTV (#26 general index; #72 full directory) and in app. Existing logo failed in the last URL audit. Search surfaced a graphic embedded in a playlist that appears reused for other channels; do not use that as a confirmed logo.
  - Pati TV: present in CanliTV full TV directory (#149), not in the general-only 94-entry category. App entry exists; existing official-site logo path returned HTTP 200 but non-image content. User screenshot clearly shows the live Pati TV bug logo. A separate public logo directory (LyngSat) lists Pati TV, potentially a stronger direct image source to inspect.
  - Trakya Türk: not present in the CanliTV general list's first 94 entries or the 276-entry full directory text extracted; however its dedicated CanliTV channel page exists and describes it as a Tekirdağ-based channel. LyngSat's Turkey logo index lists Trakya Türk. Existing app URL returns non-image content; inspect LyngSat direct logo and official channel metadata before replacement.
  - MedyaEvim TV: not found in CanliTV directories; public community post identifies it as a fictional/user-created channel and supplies a user-posted image URL `https://i.hizliresim.com/5mcwfe0.png`. Treat as community-supplied artwork, not an official broadcaster logo; verify the image and only use if catalogue intends to retain this fictional channel.
- Other logo reference: LyngSat's Turkey logo index lists Pati TV, TYT Türk and Trakya Türk. This is a useful logo-image comparison source for those entries.
- No logo-map URLs were changed during this comparison because CanliTV page text exposes channel names and dedicated pages but not the actual image-file URLs in the retrieved content. The directory-level name match is not proof of logo correctness.
- Next: retrieve actual image URLs from CanliTV page HTML/metadata or compare its visible logos against app entries; inspect LyngSat Pati/Trakya/TYT image assets; then validate each candidate's HTTP response and visual identity before updating. For all 426 entries, use additional sources for channels absent from CanliTV.

## Open verification / next actions

1. Inspect the complete source tree and recent commits on `feature/radio-youtube-media-center`; compare against this handoff.\n2. Finish the logo audit: check the latest run after GEM Pixel, Dost TV and V TV URL corrections; resolve the remaining hard failures using verified assets, and visually inspect all contact sheets.
2. Inspect run #249 logs/jobs and the latest logo/stream capture workflow results. Identify what the tests truly validate and any failures/false positives.
3. Audit the actual app implementation for the requested navigation: Television > Türkiye/World, separate YouTube, separate Radio.
4. Audit radio catalogue grouping, ordering, playback, and visualizer choices/persistence (including Ayna and Orbit if present).
5. Audit the channel catalogue and logo mappings, especially Turkish regional and sports channels; record verified counts and unresolved logos.
6. Review Chromecast implementation and Android 16 compatibility risks. Clearly separate static code review from physical-device testing.
7. Make focused changes on the feature branch, run relevant tests, and allow GitHub Actions to build. Do not overwrite or reset unrelated user work.
8. Update this file in the same branch whenever a meaningful decision, change, test result, blocker or release occurs.

## Session protocol for the AI assistant

At the beginning of each session:
1. Read this file and the latest commits.
2. Fetch the latest branch head and workflow runs; this file may be stale.
3. Inspect source and tests before asserting feature status.
4. Resume the highest-priority unfinished item; do not ask the user to repeat requirements already recorded here.
5. Send concise progress updates at meaningful milestones.

Before ending a session:
1. Record exact files changed and commit SHA.
2. Record tests run and their actual results.
3. Record latest workflow run ID, status, APK asset and digest if available.
4. List remaining blockers and the next concrete action.
5. Commit the updated handoff file.

## Conversation archive policy

This file is a structured record of decisions and project state, not a verbatim transcript of every ChatGPT conversation. Only conversation details actually available to the assistant may be recorded. Never fabricate missing dialogue or claim that a full transcript has been embedded. When a new conversation contains a durable project decision, add its date, decision, rationale (if known), and implementation status here. If exact transcripts are later supplied/exported, store them separately under `docs/conversation-archive/` and link them from this file. Keep secrets, tokens, private keys and personal data out of the repository.

## Change log

- 2027-01-02: Created this AI-readable project memory/handoff from available project context and a live GitHub check. Recorded branch, last verified CI run #249, APK release details, product requirements, conversation decisions, open checks and session protocol. This is a summarized handoff, not a verbatim chat archive.


## Work resumed — 2027-01-02 (15:25 UTC)

- Re-read the latest branch source and handoff. The radio visualizer requirement is already implemented in `MainActivity.kt`: six selectable render styles (Neon, Dalga, Halka, Parçacık, Ayna, Orbit), selected state initialized from `radio_visualizer_style`, and each selection persisted to SharedPreferences. Do not rewrite this feature without a concrete defect.
- Confirmed the main drawer already separates TELEVİZYON (Türkiye Kanalları, Dünya Kanalları/ülke seçimi, Tüm Dünya Kanalları, TV rehberi) from DİĞER MEDYA (YouTube and Radyo).
- Downloaded and visually reviewed all seven contact sheets from the 07:22 UTC logo audit artifact. The sheets contain 380 successfully decoded images. A first visual pass found no clear wrong-channel substitution; URL validity and contact-sheet appearance are not proof of on-air correctness.
- The 07:22 UTC audit artifact is an older snapshot, before the later Kanal 1, Dost TV and V TV URL commits. Its totals were 426 checked, 380 valid image responses, 39 temporary warnings and 7 broken URLs. Do not report these as the current branch's final totals.
- Updated `scripts/audit_channel_logos.py` to pace requests per image host and retry HTTP 429 responses with bounded backoff. 403 responses and genuine missing/invalid assets remain visible rather than being retried as if they were rate limits.
- Source commit: `5f4abb2ec953112b9d2a83f70c2403d33ae8c934` (`ci: pace logo audit requests and retry throttled image hosts`).
- Validation started for this commit: Android APK workflow run #268 (ID `53317218696`), logo audit run #10 (ID `53317218672`), stream capture run #24 (ID `53317218667`). At the time of this note all three were still in progress; no success or APK artifact should be claimed until their final states and artifacts are checked.
- Remaining known logo candidates needing source/image verification: MedyaEvim TV, Pati TV, Şaban TV and Trakya Türk. Do not substitute a promotional banner, stream thumbnail, or unverified community artwork for a clean broadcaster logo. Pati TV's current official logo URL is indexed by iptv-org but the website now redirects direct access to a hosting-suspended page; seek a working, visually verified asset before changing it.


## Logo remediation and APK delivery — 2027-01-02 (16:06 UTC)

- Reconfirmed before changes: TV menu already separates Türkiye/Dünya channels, YouTube remains a separate section, Radio remains separate, and the radio visualizer already has six selectable styles persisted in SharedPreferences. Preserve these working features unless a concrete defect is found.
- Logo audit script now uses per-host pacing, bounded HTTP 429 retries, one wildcard-Accept fallback for HTTP 415, and classifies HTTP 200 HTML/block pages as access warnings rather than confirmed broken image files.
- Latest audit run #17 (ID `53321622321`) passed: 426 checked, 421 valid image responses, 5 temporary access/network warnings, 0 broken/invalid URLs. Remaining warnings: ASF TV (503), Ekoturk (403), Moj TV (DNS), TAY TV (403), World Turk TV (403). URL validity does not guarantee semantic correctness; review contact sheets for changed entries.
- Pati TV: captured the real on-air paw mark from live stream test #27, removed the green background, visually reviewed it, and stored the transparent image at `app/src/main/assets/tv-logos/pati-tv.png`. The map points to the repository-hosted asset.
- TYT Türk: live stream test #27 captured its current on-air wordmark. The dead official-site URL was replaced by a clean logo image from an A24 article, visually checked against the live mark.
- MedyaEvim TV: replaced its dead URL with the channel creator's published logo; the URL passed the audit and the contact sheet was reviewed.
- Şaban TV: both tested stream URLs and the alternate feed failed to provide a frame. The map now uses the official app icon linked from `sabantv.net` / Google Play as a clearly identified brand-icon fallback; it is not represented as an on-air screen bug.
- Trakya Türk: five stream variants failed to provide a frame and the official website is currently suspended. The dead website image URL was replaced with the clean Trakya Türk logo shown in the Digiturk partner channel listing; this is a channel-mark fallback, not a captured on-air bug.
- Stream capture run #31 (ID `53319483375`) completed successfully as a test workflow: Pati TV and TYT Türk were captured; Saban TV and all tested Trakya Türk feed variants failed. Artifact ID `18474332347`.
- Latest app-code APK: build #278, commit `3a1fb75eacc8e38960a5e730aae6840585ecd544`; Android lint, unit tests and debug APK build passed. App version remains `1.1.0` (versionCode 2). Release asset SHA-256: `658d842b19219f6f5c516dfc571d11b624cef0083e318893df0112dda9606123`. Artifact ID `18475600955`.
- Build #279 (commit `c7ae6367255c1c94d1623d12273275fd0065a859`) contains only the audit-script classification change; its APK build was still running at the time of this note. App source and logo map are the same as build #278.
