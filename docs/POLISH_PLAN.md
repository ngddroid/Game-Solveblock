# Solve Block: Visual Polish Pass

Applied immediately after the first on-device review (26 Nov 2026). Goal: the playground and every screen should look like a premium mobile game, not a prototype.

## 1. Playground (board) problems found on the Realme
| Problem | Fix |
|---|---|
| Grooves read as flat brown stripes, nearly half the tile wide | Narrower **half-pipe channels** (34% of a tile) shaded with a cross-section gradient (shadowed near wall, lit far wall), wood grain kept inside, thin polished brass lips |
| Fixed tiles look like dirty concrete (blotchy veins, odd inset plate) | **Gunmetal plates**: clean brushed steel, crisp bevel, glossy top light, brass rivets; chrome half-pipe grooves; blocks get a crisp raised centre plate |
| Wood tiles are flat and the grain is too contrasty | Softer maple grain, strong **raised-block bevel** (lit top-left chamfer, shaded bottom-right), glossy top sheen, crisp outline |
| Board is plain: thin frame, empty dark well | Thicker lacquered walnut frame with a brass inlay line, and **recessed cell sockets** in the well so the grid reads even where tiles are missing |
| Path glow looks like a laser | Softer three-layer glow with a gentle travelling sparkle |
| Gems get lost under the glow | Gems drawn above the glow, larger, outlined, with a halo |
| Stone in other themes is blotchy | Finer, lower-contrast stone noise; crack veins much rarer and fainter |

## 2. Scene and effects
- Backgrounds get warm **light rays** from above, richer bokeh and a deeper vignette (each theme uses its own colours).
- Win dialog: a rotating golden sunburst behind the stars.
- Home: a rotating light burst and sparkles behind the showcase marble.

## 3. UI chrome
- A new low-contrast "soft walnut" and "soft maple" texture just for UI panels (replacing the harsh zebra grain).
- Panels: brass trim with a bevel, inner highlight, corner rivets and a deeper shadow.
- Dialog ribbon, bottom bar and buttons follow the same lighting.

## 4. Debug-only unlocks (fake rewarded ad)
In debug builds, anything locked can be unlocked by watching the fake ad:
- Locked levels (already done)
- **Every shop item** (ball, board, trail): an "AD" button next to the price unlocks and equips it
- **Hints** when out of coins: a fake ad gives the hint for free
- Lucky wheel extra spins and free coins (already done)

Release builds keep the normal rules (no ad buttons until a real ad SDK is added).

## 5. Verification
Rebuild the art, install on the Realme, screenshot the board at full resolution (wood, metal, curves, cross, launcher, hole, gems), and every main screen, then compare against these points.
