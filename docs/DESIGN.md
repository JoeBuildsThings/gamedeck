# GameDeck design

## Direction

* **Product:** a game space for any Android phone: a lobby for your games and a sidebar that appears in game.
* **Character:** charged, sharp, in control.
* **World:** a gaming phone's own game mode. Deep navy panels, angular panel lines, an electric blue accent with cyan lit edges, and a central emblem with HUD rings.
* **Moments:** the emblem, the Start game control, and the sidebar card sliding in from the handle's edge with the game left visible beside it.
* **Signature:** lit edges. A soft glow under a crisp blue to cyan stroke marks whatever is selected or primary, and nothing else.

## Color

| Token | Hex | Use |
|---|---|---|
| Carbon900 | `#060A12` | App background |
| Carbon800 | `#0C1320` | Panels |
| Carbon700 | `#131C2D` | Tracks, inactive controls |
| Carbon600 | `#1E2A40` | Hairlines |
| TextHigh | `#E8EEF8` | Primary text |
| TextMid | `#9FB0C8` | Secondary text |
| TextLow | `#7487A2` | Tertiary text |
| Signature | `#1F7BFF` | Lit edges, bars, icon |
| Cyan | `#35D0FF` | Highlight inside lit edges and rings |
| BlueText | `#4D9BFF` | Accent text on dark |
| BlueFill | `#1766E0` | Filled buttons with white text, 5.2:1 |
| Ok, Warn, Danger | `#41D49A` `#F5B83D` `#FF5A67` | Status only |

## Type

* **Barlow Semi Condensed** 400, 500 and 600 for words. Compact like instrument labels.
* **JetBrains Mono** 500 for every number, so live values keep a fixed width.
* Sentence case everywhere except the GAMEDECK wordmark. No italics, nothing above weight 600.

## Shape

`CutCornerShape` cuts the top left and bottom right corners: 18dp on the featured card, 10 to 12dp on rows and buttons, 4 to 8dp on chips and tiles. Bottom tabs use slanted ends.

## Motion

One curve, `CubicBezier(0.2, 0, 0, 1)`, at 160ms or 240ms:

* The sidebar card slides in from the handle's edge with a fade. Nothing dims the game, and a tap on the game closes the card.
* The emblem rings turn a short way when you pick another game.
* Values roll up when they change; ring gauges and the headroom bar fill smoothly.
* Nothing loops. The lobby draws nothing while it is idle.

## Copy

Short labels only. No dashes, no exclamation marks, no buzzwords. Unknown values read "Unavailable" or "N/A".
