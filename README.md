# GlassKeys 1.5

- Monet: tinted keycaps, app screens follow Dynamic Color, keyboard refreshes after wallpaper colour changes.
Author: 『ＳＨ４Ｄ』

## What's new in 1.4 — themes
One shared theme system (`ThemeStore` + `Themes`) drives the keyboard, the gallery, the editor
preview and every thumbnail, so they can never disagree.

- **Theme gallery** (Settings → Themes): live preview of the selected theme, **My Themes** with a
  **+** card, saved photo themes with edit / rename / delete (with confirmation), default themes
  (Dynamic Color, System Auto, Default, Default Dark) and 16 scrollable colour presets. Every card
  is a miniature of the real keyboard; the selected one has a pink ring and a tick.
- **Custom photo theme flow**: + → Android Photo Picker → *Position image* (drag with one finger,
  pinch with two, full photo visible, dimmed outside the keyboard-shaped crop frame, "Pinch to
  Scale, Drag to Move") → Next → *Adjust Brightness* (slider, live %, real keyboard preview) → Done.
  The theme is saved, selected and listed in My Themes.
- **Non-destructive**: the photo is copied once (EXIF-rotated, max 1600 px); only framing
  (centre + zoom, resolution independent) and brightness are stored. Re-opening a theme restores both.
- Brightness only dims the photo layer; key labels/icons are untouched. A luminance-based scrim keeps
  keys readable over very bright photos.
- **Key style**: Round / Soft / Square keys and an optional frosted-glass spacebar (grain + inner rim).
- **No flicker**: the keyboard only rebuilds when the theme/prefs actually changed, and window
  blur/background is re-applied only when it changes.
- Settings restyled to burgundy + soft-pink liquid glass. New app icon.
- Upgrading from 1.3 migrates your old theme choice (and "My image" becomes a saved photo theme).

## Storage
`filesDir/themes/<id>.jpg` (photo) + `SharedPreferences("glasskeys_themes")` (selection, framing,
brightness, key style). Survives app restarts and updates.

## Still from 1.3
Dark liquid-glass container (real blur on Android 12+), glass keycaps, press ripple, suggestion
strip, Gboard-style layout, Monet dynamic colour.
