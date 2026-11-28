# GameDeck design

## Direction

* **Product:** a performance overlay and game launcher that shows live device stats over any game.
* **Character:** calm, precise, quick.
* **World:** a dark carbon instrument panel. Blue tinted neutrals, one electric blue accent, red only for warnings.
* **Moments:** the live numbers in the HUD and the start control on Home. Nothing else gets the accent.
* **Signature:** one chamfered top left corner on every panel and control. No colored borders.

## Color

| Token | Hex | Use |
|---|---|---|
| Carbon900 | `#0B0E13` | App background |
| Carbon800 | `#12161D` | Panels |
| Carbon700 | `#1A1F28` | Tracks, inactive controls |
| Carbon600 | `#262D39` | Hairlines |
| TextHigh | `#E8EDF4` | Primary text |
| TextMid | `#A3AEBD` | Secondary text |
| TextLow | `#7A8597` | Tertiary text, at least 4.5:1 on panels |
| Signature | `#1F7BFF` | Marks, bars, icon |
| BlueText | `#3D8BFF` | Accent text on dark, 5.8:1 |
| BlueFill | `#1766E0` | Filled buttons with white text, 5.2:1 |
| Ok, Warn, Danger | `#41D49A` `#F5B83D` `#FF5A67` | Status only |

## Type

* **Barlow Semi Condensed** 400, 500 and 600 for words. Compact like instrument labels.
* **JetBrains Mono** 500 for every number, so live values keep a fixed width.
* Sentence case. No uppercase tracked labels, no italics, nothing above weight 600.

## Shape

`ChamferShape` cuts the top left corner: 12dp on panels, 10dp on rows and buttons, 8dp on small controls.

## Motion

One curve, `CubicBezier(0.2, 0, 0, 1)`, at 160ms or 240ms. Motion only confirms a change:

* Values roll up a few pixels when they change.
* The segmented control and tab marker slide in the draw phase.
* Buttons crossfade color when their state changes.
* The HUD fades and scales from 96% when it opens. The window size snaps once and is never animated.

Nothing loops, pulses or bounces.

## Copy

Short labels only. No dashes, no exclamation marks, no buzzwords. Unknown values read "Unavailable" or "N/A".
