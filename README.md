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
- Releasing a new version: bump `versionCode`/`versionName` in `app/build.gradle.kts`, bump the same numbers in `version.json`, push to `main`.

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
