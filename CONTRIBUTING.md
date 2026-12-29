# Contributing to GlassKeys

Thanks for wanting to help. Bug reports, new themes, words and fixes are all welcome.

## Report a bug
Open an [issue](https://github.com/djm94485-star/Glass-keyboard-/issues) with:
- GlassKeys version, Android version and phone model
- Steps to reproduce
- What you expected and what happened
- A screenshot, screen recording or crash log if you have one

Remove passwords, tokens and private text (including clipboard items) before uploading.

## Suggest a feature or theme
Open an issue and describe what you want. For themes, say how the keys should look and what happens when a key is pressed.

## Send a pull request
1. Fork the repo and create a branch: `git checkout -b feature/my-change`
2. Make one focused change.
3. Build and test it on a real device.
4. Open a pull request that says what changed and why. Add a video for UI or animation changes.

## Code guidelines
- Kotlin, matching the style of the surrounding code
- Keep the existing keyboard layout and behaviour unless the change is about them
- Keep typing smooth: avoid creating objects inside `onDraw`
- Do not send typed text or clipboard data off the device
- Do not bump `versionCode`, `versionName` or `version.json`; the maintainer does that at release

## Adding a theme
- `Themes.kt`: theme id, name and palette
- `ThemeFx.kt`: keycaps and press animation
- `ThemeActivity.kt`: add it to the gallery

Only use artwork you made or are allowed to share. No copied logos or characters.

## Contact
Questions? Open an issue.
