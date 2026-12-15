# GlassKeys 1.10

Author: 『ＳＨ４Ｄ』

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
- **Offline and lightweight**: no network access, cloud service or external language-model dependency is required.

The autocorrection engine is deliberately conservative. It is a lightweight first release, not a claim of feature parity with Gboard. Contextual sentence-level grammar correction and full Bangla/Banglish support are not included in 1.9.

## Existing features

All existing keyboard UI, themes, Monet/Dynamic Color integration, clipboard, emoji panel, keyboard resizing, haptics, sound and GitHub Actions APK workflow are retained from the 1.8 source.

## Build

Push this project to GitHub and run the existing **Build APK** workflow, or build with `gradle assembleDebug` using Android Gradle Plugin 8.5.2 and Java 17.
