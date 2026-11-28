# Solve Block: "Royal Sky" Redesign Script

Feedback (26 Nov 2026): the brown colour scheme isn't liked, and the home screen, playground board and buttons look poor. This script replaces the whole default look. Brown survives only as an optional shop theme ("Golden Workshop").

## 1. New art direction: Royal Sky
Bright, glossy and toy-like, in the style of top-chart casual puzzle games, but our own:
- **Sky background:** bright sky blue at the top fading to deep royal indigo, with soft drifting clouds, white light rays and twinkling sparkles.
- **Glossy royal-blue panels** with a gold rim, white inner bevel and gem studs.
- **Candy-glossy buttons** with a thick navy outline, deep 3D lip, big shine band and a moving light sweep on the main Play button.
- **Gold titles** with navy outline. White body text. Magenta ribbons for dialog titles.

| Token | Old | New |
|---|---|---|
| Outline / ink | dark brown | deep navy `#121848` |
| Panels | walnut wood | royal-blue gradient `#5A6CFF → #3340C8` with gold rim |
| Secondary panels | maple | white → ice-blue gloss |
| Text | cream | white / ice blue `#CFE6FF` |
| Accent | brass | gold `#FFD23F → #F29A00` |
| Ribbon | maple wood | magenta `#FF6FB8 → #D62E86` |

## 2. Playground board (new default theme "Royal Sky")
- **Tray:** glossy navy lacquer frame with a gold inlay and gold corner brackets. A deep navy well with lighter sockets.
- **Movable tiles:** glossy white porcelain blocks (bright, high contrast against the navy tray), with a soft bevel and shine.
- **Grooves in movable tiles:** sky-blue half-pipe channels with gold lips.
- **Fixed tiles:** glossy amethyst-purple stone with gold rivets and a gold half-pipe groove, so fixed vs movable is obvious at a glance by both colour and material.
- **Marble:** the default becomes Ruby (red) so it pops on blue and white. Every existing skin still works.
- **Hole:** emerald glow kept, with a gold rim. The launcher is gold.
- **Ambient:** clouds and sparkles.

## 3. Home screen
- Gold logo at the top.
- **Live demo board:** a real mini board where the marble endlessly rolls through the groove into the hole, rendered by the game engine, on a glowing pedestal with a sunburst.
- Big glossy green **PLAY LEVEL N** button with a light sweep.
- Colourful feature tiles (Reward, Lucky Spin, Challenge) and glossy currency chips.

## 4. Every other screen
- The level grid becomes glossy blue tiles. The current level is gold and pulsing, locked levels are indigo with a lock, and stars are gold.
- The bottom bar is glossy navy with a gold trim and a raised gold Home button.
- Shop, Daily, Trophies, Settings, dialogs, win and pause screens, and onboarding all use the new panels, ribbons and buttons automatically.
- The Terms and Privacy HTML is restyled to match: sky gradient, white card, gold headings.

## 5. Verification
Install on the Realme, then screenshot the home screen, the board at full resolution (white, purple, grooves, launcher, hole, gems), the win dialog, all tabs and settings. Iterate until clean.
