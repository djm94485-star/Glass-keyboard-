<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="140" alt="GlassKeys app icon">
</p>

<h1 align="center">GlassKeys</h1>

<p align="center"><b>A liquid glass keyboard for Android:<br>themes, video backgrounds, emoji, GIFs and smart suggestions.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 1.9.24">
  <img src="https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fraw.githubusercontent.com%2Fdjm94485-star%2FGlass-keyboard-%2Fmain%2Fversion.json&query=%24.versionName&label=version&color=0A7EBB" alt="Latest version">
</p>

<p align="center">
  <a href="https://github.com/djm94485-star/Glass-keyboard-/releases/latest/download/GlassKeys.apk">
    <img src="https://img.shields.io/badge/Download-GlassKeys%20APK-6C75FF?style=for-the-badge&logo=android&logoColor=white" height="56" alt="Download GlassKeys APK">
  </a>
</p>

---

## ⌨️ What is GlassKeys?

**GlassKeys** is a native Android keyboard with a glass look. Pick a colour palette, a key shape, or your own photo or video as the background.

## ✨ Features

| | |
|---|---|
| 🎨 **Themes** | Palettes, wallpaper (Monet) colours, photo and video backgrounds, three key shapes |
| 😀 **Emoji** | Categories, search, recently and frequently used, emoji suggestions as you type |
| 🧠 **Typing** | Offline auto-correct, word and next-word suggestions, saved e-mail addresses |
| 🔢 **Number pad** | Large keys for OTP, number and phone fields |
| 📋 **Tools** | Clipboard with pinning, GIF search, voice typing, keyboard resizing |
| 🔄 **Updates** | In-app notice when a new release is out |

## 📲 Install

1. Download the APK and install it.
2. Open **GlassKeys** and enable the keyboard in Android settings.
3. Switch to GlassKeys from the keyboard picker.

## 🔒 Privacy

Typing suggestions, learned words and saved e-mail addresses stay on your phone. The app uses the internet for the update check, and for GIPHY while the GIF panel is open.

## 🛠️ Build

Push to `main` to build and publish a release with GitHub Actions. Before that, bump `versionCode` and `versionName` in `app/build.gradle.kts` and describe the changes in `release-notes.md`.

<p align="center">Made by <a href="https://github.com/djm94485-star">『ＳＨ４Ｄ』</a></p>

---

## 📝 Changelog

<details>
<summary>Show all versions</summary>

# GlassKeys 4.9

## What's new in 4.9

- Two new themes in Custom themes: Bumble Bee (plates split open) and Retrofired (comic glitch press).

# GlassKeys 4.8

## What's new in 4.8

- New Custom themes section: Assassin, Gilded, Iron Suit (each with its own key press animation) and Pikaboo.

# GlassKeys 4.7

## What's new in 4.7

- New animated theme, Pikaboo: a cat peeks from behind the keys and taps the key you press.

# GlassKeys 4.6

## What's new in 4.6

- More words: verb forms in every tense, everyday words, and names of actors, adult stars, creators and anime characters.
- Many more words: verbs in every tense, phone brands, PC parts and tech words.

# GlassKeys 4.5-fix

## What's new in 4.5-fix

- Fix icon shape: the keyboard-switch picture fills the whole key in every key shape.

# GlassKeys 4.5

## What's new in 4.5

- Emoji suggestion: type a word such as lol, cry or sigma and the emoji appears on the right.
- Big number pad for OTP, number and phone fields, with a copied code offered to paste.
- An e-mail address typed once is saved on the phone and suggested next time.
- New picture on the keyboard-switch key, following your key shape.

# GlassKeys 4.4

## What's new in 4.4

- Full emoji set (about 1,900), grouped into categories with a name and icon on each.
- Scroll through all categories in one list; the top tabs follow along.

# GlassKeys 4.3

## What's new in 4.3

- Fixed a crash when adding a video or photo theme.
- Update pop-up in the app when a new version is released.

# GlassKeys 4.1

## What's new in 4.1

- New app icon.
- Theme, key shape and palette changes apply to the open keyboard right away.

# GlassKeys 4.0

## What's new in 4.0 - video themes

- Themes > Add image / video: pick a video, crop it and set brightness like a photo.
- Plays muted in a loop only while the keyboard is open. Limit 60 MB.
- Editor and gallery show the first frame.

# GlassKeys 3.9

## What's new in 3.9

- Resize screen: drag the middle |<->| handle to change key width.
- Number page: Space after typing returns to ABC.
- More verb forms (present, past, past participle, continuous).
- About: clickable GitHub profile and release links.

# GlassKeys 3.8

## What's new in 3.8 - diagnostics for suggestions

- If the suggestion bar stays empty, a short message now says why (switch off, field blocks suggestions, or an error). Turn it off with Settings > Diagnostics.
- Settings > About runs a small suggestion self-test and shows the result.
- A crash inside the suggestion code can no longer take the keyboard down; it shows the error instead.

# GlassKeys 3.7

## What's new in 3.7 - Gboard-style predictions

- **Finish the word:** type a few letters and the strip offers whole words ("beau" -> beautiful, "tomo" -> tomorrow, "prob" -> probably). Words you type a lot, and the word before the cursor, decide the order.
- **Next-word suggestions:** after a space it predicts what comes next. The built-in list is about three times bigger, it falls back to a sensible guess for words it has never seen, and after a full stop it suggests sentence starters (I, The, Thanks).
- **It learns you:** the next-word list puts your own habits first, so it adapts to how you write (Banglish included).
- Fixed: words you type often were ranked slightly *lower* instead of higher when choosing a correction.
- Next-word suggestions can be turned off in Settings (Next-word suggestions).

# GlassKeys 3.6

## What's new in 3.6 - suggestions in more apps

- The suggestion strip now appears in chat boxes of apps such as Instagram and Messenger. These apps tell keyboards "no suggestions", and GlassKeys used to obey by hiding the strip completely.
- In those fields the strip only offers words. Auto-correct, the red underline and learning stay off there, so the keyboard never edits your text behind your back.
- Password, email and web-address fields still show no suggestions.

# GlassKeys 3.5

## What's new in 3.5 - Monet (wallpaper) colours

- The settings screen, Themes gallery, theme editor, resize screen, dialogs and the keyboard's update pop-up now take their colours from your wallpaper on Android 12 and newer (Material You / Monet). Change the wallpaper and the app follows.
- This no longer depends on the "Dynamic Color" keyboard theme. The keyboard itself keeps whichever theme you picked.
- Android 11 and older keep the burgundy and pink look.
- The screens stay dark glass in both system light and dark mode.

# GlassKeys 3.4

## What's new in 3.4 - update alerts show up on their own

- The keyboard now checks for a new version every time it opens, at most once every 30 minutes (it was 12 hours), so people see "Update available" on the keyboard soon after you publish. They no longer have to open the app and tap Check.
- The check now bypasses GitHub's 5-minute file cache, and a failed check retries after 5 minutes instead of 15.
- Only people who already have 3.4 get this faster check. Anyone on an older version still uses the old 12-hour timing until they update once.
- Nothing you type is sent. It is a single plain request for `version.json`.

# GlassKeys 3.3

## What's new in 3.3 - colour palettes with intensity

- **10 new palettes** in Themes > Palettes: Midnight Emerald, Sunset Coral, Arctic Ice, Royal Sapphire, Champagne Gold, Dusty Rose, Cyber Lime, Teal Ocean, Amethyst and Burnt Copper. Each uses its six-colour ramp for the background, keys, edges and accents.
- **Intensity slider**: pick a palette and an Intensity slider appears under the preview. Drag from Soft (calm, almost neutral) to Vivid (full colour with tinted keys). Each palette remembers its own setting.

# GlassKeys 3.2

## What's new in 3.2

- **5,000 more built-in words** added to the dictionary, so fewer real words are underlined or "corrected". Every word from earlier versions is still there and keeps its place.
- The new list includes many rare words and surnames, so the autocorrect ranks them below everyday words. They are recognised, but they will not beat a common word when fixing a typo.

# GlassKeys 3.1

## What's new in 3.1 - GIFs from GIPHY

- The **GIF** button now opens a GIF panel: trending GIFs, a search box with its own mini keyboard, and "Powered by GIPHY".
- Tap a GIF to send it. Apps that accept images (WhatsApp, Telegram, Messages and others) get the real GIF; other apps get the GIPHY link instead.
- **Setup (for you, once)**: get a free key at developers.giphy.com, then either add a GitHub secret named `GIPHY_API_KEY` (Settings > Secrets and variables > Actions) or put `GIPHY_API_KEY=yourkey` in `gradle.properties`. The key is built into the app, so users never type one. If a build has no key, GlassKeys Settings > GIF > GIPHY API key works as a fallback. (Tenor's API was shut down by Google on 30 June 2026.)
- **Privacy**: GIF searches are sent to GIPHY, but only while the GIF panel is open. Normal typing is never sent anywhere.

# GlassKeys 3.0

## What's new in 3.0 - Gboard-style autocorrect

- **Touch model**: the keyboard now remembers *where* your finger landed, not just which key. A tap between two keys counts for both, so "wprd" becomes "word".
- **Smarter search**: a word trie with weighted edits finds fixes for neighbour-key slips, missing or doubled letters, swapped letters ("teh", "hwo") and vowel mix-ups ("definately").
- **Context**: the previous word helps pick the right fix, and words you type often get a boost.
- **Safer decisions**: it only auto-corrects when the fix is clearly better and not a coin-flip. Names, brands, slang and ALL-CAPS words are left alone, and a capitalised word in the middle of a sentence is only suggested.
- **Next-word suggestions** after you press Space.
- **Learns from you** (on this device only): undo a correction with Backspace, or tap your own spelling in the strip, and that word is never auto-corrected again.
- **Contractions and "I"**: dont -> don't, im -> I'm, i -> I.
- **New settings**: Auto-correction strength (Modest / Default / Aggressive), Next-word suggestions, Learn from my typing, Clear learned data.
- The suggestion strip's middle slot is always what Space will type; the typed word sits beside it when a correction is pending.

Limits: English only, no sentence-level grammar fixing, and the word-frequency order comes from the built-in lists, so a few close calls (for example "wating" -> waiting / wanting) are left for you to choose.

# GlassKeys 2.9

## What's new in 2.9

- Many more everyday words for daily life (food, home, health, work, school, travel, money), including word forms like walked, running and children.

# GlassKeys 2.8

## What's new in 2.8

- More built-in words: Gen Z slang, feelings and empathy words, so suggestions and autocorrect understand how you talk.

# GlassKeys 2.7

## What's new in 2.7

- Clipboard has two sections: Recent on top, Pinned below. Use the arrows to see more of each.

# GlassKeys 2.6

## What's new in 2.6

- Slide your finger on the space bar to move the cursor left and right, like Gboard. A normal tap still types a space.

# GlassKeys 2.5

## What's new in 2.5

- Bigger built-in English dictionary for better autocorrect.
- New words you type are remembered on this device and shown with a red underline.
- Type the start of a saved word and it appears in the suggestions.
- A wrong spelling of a saved word is corrected to your saved spelling when you press space.

# GlassKeys 2.4

## What's new in 2.4

- Landscape mode: the keyboard can now be made much taller.

# GlassKeys 2.3

## What's new in 2.3

- Resize the keyboard in landscape too. Portrait and landscape sizes are saved separately.

# GlassKeys 2.2

## What's new in 2.2

- **Landscape sizing**: in landscape the keyboard is now capped to about 40% of the screen height, so it no longer covers the text field. Portrait is unchanged and still follows your key-height setting.

# GlassKeys 2.1

Author: 『ＳＨ４Ｄ』

## What's new in 2.1 — Update notifications

- **Update bar**: when a newer version is published, a small glass bar appears under the keyboard ("Update available · v2.x") with an **Update** button and a close (✕) button.
- **Settings → Updates**: *Check for updates* checks right away; *Notify me about updates* turns the bar off.
- **Privacy**: the app now has the INTERNET permission, used only for one GET request to `version.json` in this GitHub repo (at most every 12 hours). Nothing you type is ever sent anywhere.
- **Signed releases**: the GitHub Actions workflow now builds a signed release APK and publishes it as a GitHub Release (`GlassKeys.apk`).
- Releasing a new version: bump `versionCode`/`versionName` in `app/build.gradle.kts`, write the changes in `release-notes.md`, push to `main`. After the release is published, the workflow updates `version.json` and this README.

# GlassKeys 1.10 (previous)

## What's new in 1.10 — Number & symbols layout

- Primary number page: `1234567890` / `@#$_&-+()/` / `=\< * " ' : ; ! ? ⌫`, bottom row `ABC , 1234 English . ↵`.
- New secondary symbols page (tap `=\<`): `~ \` | • √ π ÷ × § Δ` / `£ ¢ € ¥ ^ ° = { } \` / `?123 % © ® ™ ✓ [ ] ⌫`, bottom row `ABC < 1234 English > ↵`.
- `?123` returns to the primary page, the `1234` key toggles between the two pages, `ABC` returns to letters. All switching happens inside the existing keyboard view.
- Language/keyboard switching (🌐) stays on the ABC page.


## What's new in 1.9 — Smart English autocorrection

- **Balanced offline autocorrection**: fixes a focused set of common English typing mistakes when Space is pressed.
- **Safer word handling**: known words and personal words are left unchanged; correction is disabled in password, email, URI and no-suggestions fields.
- **Improved suggestion strip**: typo correction is offered alongside the original typed word and prefix suggestions.
- **Undo last correction**: pressing Backspace immediately after an automatic correction restores the original spelling.
- **Personal vocabulary**: choosing the original spelling from the suggestion strip saves it locally to help prevent repeat corrections.
- **Settings toggle**: Auto-correction can be disabled independently of word suggestions.
- **Offline and lightweight**: autocorrection runs fully on the device, with no cloud service or external language-model dependency.

The autocorrection engine is deliberately conservative. It is a lightweight first release, not a claim of feature parity with Gboard. Contextual sentence-level grammar correction and full Bangla/Banglish support are not included in 1.9.

## Existing features

All existing keyboard UI, themes, Monet/Dynamic Color integration, clipboard, emoji panel, keyboard resizing, haptics, sound and GitHub Actions APK workflow are retained from the 1.8 source.

## Build

Push this project to GitHub and run the existing **Build APK** workflow, or build with `gradle assembleDebug` using Android Gradle Plugin 8.5.2 and Java 17.

</details>
