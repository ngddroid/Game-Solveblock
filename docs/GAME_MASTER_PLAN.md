# Solve Block: Master Build Plan (single phase)

> Status: **waiting for your approval.** Once you approve, I build everything below in one continuous pass, then test and fix on your Realme.

**Pitch:** *Solve Block* is a sliding-tile puzzle. You slide wooden tiles to open a groove from the brass launcher to the glowing hole. When the path connects, a glass marble rolls along it, collecting gems on the way. It has 10,000 machine-verified levels, five new tile mechanics introduced over time, a shop of balls, boards and trails, daily challenges, and a hand-built procedural HD renderer.

Store title (29 of 30 characters allowed): **Solve Block: Ball Path Puzzle**

---

## 1. Research summary

### 1.1 Reference playtest on your Realme (RMX5313, Android 16, 720×1600, 320 dpi)
The package installed on the phone is `roll.unblock.ball.block.puzzle`: *Unblock Ball – Block Puzzle* by AIM TOP, 100M+ installs, rating 4.2. The Play link you sent (`com.whatme.unblock.ball`, What Me, 50K+ installs) is not on the device. Your screenshots show What Me's game. Both play the same way.

I played levels 5 to 8 on the device and captured screenshots and frames:

| Observed | Notes |
|---|---|
| 4×4 board. Wooden tiles move one cell per swipe into empty cells; steel tiles are fixed | The core rule. We keep it |
| The ball rolls automatically once the path connects | We keep it, and add a live **Path Glow** that shows how far the path currently reaches |
| Stars sit on tiles and are collected along the path (AIM TOP). What Me rates by moves against a target | We use **par-based stars** and put **gems** on tiles for coins |
| **A full-screen ad after nearly every level, plus a permanent banner.** The hint button is a rewarded ad | This is the #1 complaint in the genre. We use no forced ads and only opt-in rewarded ads |
| Win screen is a plain "GOOD" plaque with one button | We build a full celebration: stars stamp in, coins fly to the counter, confetti, path light-wave |
| Level select is 16 per page with steel plates for locked levels. No undo, shop, themes or daily content | We add all of these |
| Levels 5 to 8 take 2 or 3 moves | It stays easy for too long, a complaint we confirmed on the device |

### 1.2 Google Play market (live listings, 26 Nov 2026)

| App | Installs | Rating | Levels | Notes |
|---|---|---|---|---|
| Roll the Ball® (BitMango) | 100M+ | 4.1 (1.53M) | 3,000+ | Hints, coins, multiplayer, heavy ads. **Trademarked name: avoid** |
| Unblock Ball – Block Puzzle (AIM TOP) | 100M+ | 4.2 (798K) | 300+ | Ads only, collects location data |
| Unroll Me™ / Unroll Me 2 (Turbo Chilli) | 10M+ / 1M+ | 3.9 / 4.0 | ~800 | The only big title with mechanics such as teleport, ice and rotate. **Trademarked name: avoid** |
| Unblock The Ball (Fruit Puzzle) | 5M+ | 4.0 | – | Star and Classic modes |
| Slide & Roll (Gimica) | 1M+ | 3.6 | Hundreds | Minimalist |
| Unblock Ball (iGold Tech) | 1M+ | 4.2 | Thousands | Colored balls, achievements |

**Player complaints:**
1. Ads after every level.
2. Too easy for too long.
3. Bland visuals.
4. Hints that reveal the whole solution.
5. Freezes after ads.

**Gaps we fill:** daily challenge and streaks, cosmetics earned through play, fair ads, a real difficulty curve with move par, step-by-step hints plus undo, new tile mechanics, accessibility, and "no data collected" with full offline play.

### 1.3 Generator R&D (prototype solver, already run)
- Random scrambles produced levels needing 1 to 24 optimal moves on 4×4 and 5×5, and up to 25 on 6×6. The 6×6 search used up to about 400K states. The Kotlin version will be roughly 30× faster, so 10,000 verified levels plus 3× spare candidates takes about 5 to 10 minutes on your M5.
- 7×7 was too slow even to generate in the Python prototype, and its tiles would be under 95 px on the Realme. **The board maximum is 6×6.**
- Tutorial levels 1 to 5 are designed and solver-verified (§4.1). The solver also caught 3 broken drafts, which is why every level is machine-checked.

---

## 2. Design pillars: what makes it ours
1. **Premium, tactile feel.** You drag a tile with your finger and it lifts with a deeper shadow, then snaps with a spring, wood dust and a knock sound. Tapping a tile next to a single gap also slides it.
2. **A glass marble with real rolling.** Its swirl pattern rotates with the distance travelled, it leaves a contact shadow, and it spirals into the hole.
3. **Path Glow.** The connected part of the groove from the launcher lights up as you build it. You can switch this off in Settings, and Daily Challenge has it off.
4. **Fair difficulty.** Levels 1 to 5 are pure wins. From level 6 on, the difficulty score never drops from one level to the next (§4.3). New mechanics arrive over time.
5. **Respectful monetization.** No forced ads. Rewarded ads are opt-in only. The game plays fully offline and collects no data.
6. **Progression you can see.** Coins, gems, stars, 26 shop items, 30 achievements, a daily streak and a lucky wheel.

---

## 3. Game rules

| Element | Rule |
|---|---|
| Board | 4×4, 5×5 or 6×6 grid with 1 to 3 empty cells |
| Wooden tile (maple) | Movable. Slides one cell into an adjacent empty cell. One slide is one move |
| Stone tile (slate with brass rivets and a lock emboss) | Fixed. It can still carry a groove. It is told apart from wood by **shape and texture**, not only color |
| Groove pieces | Straight (horizontal and vertical), 4 curves, block (no groove) |
| Launcher | Fixed brass spring cannon with an animated direction chevron |
| Hole | Fixed. Accepts the ball from one side only, marked by an arrow |
| Win | The groove connects launcher to hole, then the marble rolls automatically. Input locks during the roll |
| Stars | ★★★ if moves ≤ par. ★★ if moves ≤ par + max(2, ⌈par/2⌉). ★ otherwise. **No fail state.** Undo removes the move from the count |
| Gems | Sit on tiles and move with them. Each gem the ball passes is +5 coins, on the first clear only |

**New mechanics, introduced with a one-time animated tutorial overlay:**

| From level | Tile | Behaviour |
|---|---|---|
| L6 | Gem | Coin collectible on a tile |
| L31 | Cross (+) | The ball passes straight through, so the path can cross itself |
| L121 | Portal pair | The ball enters one portal and leaves the twin going the same direction. Portals are fixed |
| L301 | Rotator | Tap to rotate 90°, which counts as a move. Marked with a circular arrow glyph |
| L701 | One-way gate | Fixed straight piece with an arrow. The ball can only travel one way through it |
| L2001 | Glide (ice) tile | Slides until it hits something instead of moving one cell |

---

## 4. Levels: 10,000 verified

### 4.1 Tutorial levels 1 to 5 (hand-made and verified)
`S`/`G` = launcher/hole · `H V` = straights · `a b c d` = curves (N‑E, E‑S, S‑W, W‑N) · `#` = stone block · `.` = gap · `f` = fixed · `m` = movable

| Lvl | Teaches | Par | Layout (rows) |
|---|---|---|---|
| 1 | Drag wood into the gap. A hand-pointer guides you | 1 | `S Hf . G` / `# # Hm #` / `# # # #` / `# # # #` |
| 2 | Two slides make a turn | 2 | `S # # #` / `Vf # # #` / `. . Hf G` / `am Hm # #` |
| 3 | Stone can't move. One wooden decoy | 2 | `# S # #` / `Vm Vf . #` / `am . . cf` / `# # Hm G` |
| 4 | Order matters (a wrong slide blocks you) | 3 | `S Hf . cm` / `# # Vf #` / `am Hm . Vm` / `G . df #` |
| 5 | Beat the par for ★★★ | 3 | `G Hm . #` / `Vm am Hm cf` / `. # . Vf` / `# # # S` |

### 4.2 Generator pipeline (`:levelgen`, a JVM tool sharing the game's own `:engine` rules)
1. **Path.** Pick a random self-avoiding path from launcher to hole, with a target length and number of turns.
2. **Fill.** Place the groove tiles along the path. Mark a fraction of them as fixed stone. Fill the remaining cells with gaps, stone blocks and **decoy** wooden pieces. Place special tiles for the tier.
3. **Scramble.** Make random reverse moves. Slides are reversible, so **every level is solvable by construction.** For the harder tiers, keep the scrambled states that are furthest from any solution.
4. **Solve.** Run BFS/A* over states to get the **exact optimal par** and the optimal move list. Reject the level if it is already solved, if par is below the tier minimum, or if the search exceeds the cap.
5. **Score.** Compute the difficulty score D:
   `D = 10·par + 6·log2(statesSearched) + 4·detourMoves + 3·distinctTilesMoved + 2·decoys + mechanicWeight + 8·(size−4)`
   A **detour** is a move that does not put a tile in its final place. It is the best predictor of "hard for humans".
6. **Order.** Sort each tier by D, then enforce that **D(n+1) ≥ D(n) for every n ≥ 6**, and that board size never shrinks.
7. **Deduplicate.** Use a canonical hash over the 8 rotations and mirrors of each board, so no level repeats.
8. **Export.** Write `assets/levels/levels.sblv` (about 450 KB, random access by offset table), plus `daily.sblv` (2,000 daily levels) and a CSV report.

### 4.3 Difficulty curve

| Levels | Board | Par (optimal moves) | Gaps | Wooden decoys | New |
|---|---|---|---|---|---|
| 1–5 | 4×4 | 1–3 (hand-made) | 2–3 | 0–2 | Tutorial |
| 6–10 | 4×4 | 3–5 | 2–3 | 1–2 | Gems |
| 11–30 | 4×4 | 5–8 | 2 | 2–3 | – |
| 31–60 | 4×4 | 7–11 | 2 | 2–4 | Cross |
| 61–120 | 5×5 | 8–13 | 2–3 | 3–6 | Bigger board |
| 121–300 | 5×5 | 11–16 | 2 | 4–7 | Portals |
| 301–700 | 6×6 | 13–19 | 2–3 | 6–10 | Rotator |
| 701–2000 | 6×6 | 16–23 | 2 | 8–12 | One-way |
| 2001–5000 | 6×6 | 19–27 | 2 | 10–14 | Glide |
| 5001–10000 | 6×6 | 22–32 | 1–2 | 12–16 | All mechanics combined ("Master") |

Par ranges are targets. The generator calibrates them, and D keeps rising even where par levels off. As built, tiers are allocated hardest-first (master picks first, each earlier tier fills in below it), and optimal solutions are capped at 36 / 40 / 45 moves for the one-way / glide / master tiers so late levels stay fun rather than grindy.

**Chapters** hold 10 levels each, with a chest every 10th level. **Worlds** hold 500 levels each and have names such as Workshop, Meadow, Frost and Neon, used for headers and background tint.

### 4.4 Perfect-level guarantees (automated test `LevelPackTest`, runs over all 10,000)
- Every level decodes, is not already solved, and is **re-solved at test time to exactly the stored par.**
- No duplicates (including rotations and mirrors).
- D is non-decreasing from level 6. Board size is non-decreasing. Each mechanic first appears at its scheduled level.
- The tutorial levels have the stated pars. All 2,000 daily levels are verified the same way.

---

## 5. Screens and flow
`System splash → Animated splash → Onboarding (first run only) → Home (bottom bar)`

| Screen | Contents |
|---|---|
| **App icon** | An adaptive icon: a glossy blue-swirl glass marble rolling out of a curved brass-lined groove on a rounded honey-maple tile, on a deep walnut radial background. Includes a monochrome layer for Android 13 themed icons and a 512×512 Play icon |
| **Splash** | The Android 12 SplashScreen API (icon on walnut) hands off to a 2-second animated splash. Tiles slide in to form the logo, the marble rolls through and drops into the "o", the logo bounces, and a brass loading bar fills while textures are prepared and the level index loads |
| **Onboarding** (**no Skip button**) | 4 pages, Next button only, "Let's Play!" on the last page. 1) Slide the wooden tiles. 2) **Try it:** a live mini-board where you must make one slide to continue. 3) Beat the par for 3 stars and collect gems. 4) Unlock balls, boards and trails. Shown once; it can be replayed from Settings → How to Play |
| **Bottom bar** | A wooden bar with brass icons: **Shop · Levels · (raised round PLAY/Home) · Daily · Trophies**. Animated selection and badges |
| **Home** | Animated themed background, logo, a big "Level N" play plate with a mini preview, coin and gem counters, a rotating 3D preview of the equipped ball, daily-reward chest and wheel buttons (with badges), and a settings gear |
| **Levels** | A lazy grid of all 10,000 levels with sticky chapter and world headers, star counts, a **Jump to current** button and a search-by-number box. Locked levels show as stone plates with a lock |
| **Game** | Top HUD: back, LEVEL N, Moves / Par, live star preview, coins. The board and playground (§7). Bottom tools: **Undo · Restart · Hint (30 coins, first 3 free) · Pause** |
| **Win dialog** | Stars stamp in one by one with chimes, gem and coin counters tick up while coins fly to the HUD, confetti. Buttons: Next, Replay, ×2 coins (rewarded ad: fake in debug) |
| **Pause** | Resume, Restart, Levels, Home, sound and music toggles |
| **Shop** | Tabs for Balls, Boards and Trails with live previews. Buy / Equip / Owned states and a coin-pack "watch ad" tile (debug) |
| **Daily** | Daily challenge (date-seeded level, calendar, streak flame), 7-day login reward track, and a Lucky Wheel (1 free spin a day) |
| **Trophies** | 30 achievements with progress bars and claimable rewards, plus a stats card: solved, perfect, gems, hints used, play time |
| **Settings** | Sound FX, Music, Vibration, Path Glow, Ball speed (Normal/Fast), How to Play, Rate, Share, Reset progress (with confirmation), **Terms of Use**, **Privacy Policy**, version |
| **Terms / Privacy** | A new screen with a game-styled top bar and a WebView loading `assets/legal/terms.html` and `privacy.html` through WebViewAssetLoader with JavaScript off. The HTML is custom-themed: wood background, parchment card, brass headings and the bundled game font |
| **Hint** | A ghost of the next tile glows and a hand arrow shows the slide. It shows one step, never the whole path. If you are off the solution, the game searches from your current position. If that is too slow, it suggests "Undo" back toward the solution |

---

## 6. Economy and shop

| Source | Coins |
|---|---|
| New player | 200 |
| First clear | 10 + 5 per star (max 25). Replays pay only the improvement |
| Gem | 5 each, first clear only |
| Chapter chest (every 10 levels) | 50–100 |
| 7-day login | 30 / 50 / 80 / 100 / 150 / 200 / 500, plus a ball skin on the first day 7 |
| Lucky wheel | 10–300, hint tokens, or a rare trail |
| Daily challenge | 100, plus a streak bonus |
| Achievements | 50–1,000 |

| Shop | Items (prices 300–8,000) |
|---|---|
| **Balls (12)** | Steel (free), Aqua Marble (free), Ruby, Emerald, Sun Gold, Moon Rock, Frost, Candy Swirl, Lava Core, Galaxy, Neon Pulse, Rainbow Prism |
| **Boards (8)** | Golden Workshop (default), Maple Daylight, Frozen Lake, Candy Land, Neon Grid, Jade Temple, Deep Space, Volcano Forge. Each changes tiles, frame, background, particles and the music tint |
| **Trails (6)** | None, Sparkle, Bubbles, Fire, Rainbow, Stardust |

There is no real-money purchase now. The code is structured so it can be added later.

---

## 7. Art direction and the playground (the main investment)
> **Update 26 Nov 2026:** after on-device review the default look changed to **Royal Sky** (bright sky backgrounds, glossy royal-blue panels, white porcelain + amethyst tiles, gold trim). See `docs/REDESIGN_PLAN.md`. Golden Workshop (below) is now an optional shop theme.

**Default theme "Golden Workshop"**, deliberately different from the reference's flat orange wood and grey steel plates:
- **Frame:** thick walnut with real ring grain, a bevelled inner lip, brass corner caps and an engraved level plate.
- **Well:** a recessed dark felt surface with ambient occlusion, so gaps read as deep.
- **Wooden tiles:** honey maple. Each tile samples a different part of a large grain texture, so no two look identical. Rounded bevel, top-left key light and two finger-grip notches. The groove is **carved** with an inner shadow, a lit lower rim and a brass inlay edge.
- **Stone tiles:** dark slate with fractal noise and hairline cracks, four brass rivets and an embossed lock. Grooves in stone are lined with polished brass.
- **Launcher and hole:** a brass spring cannon whose plunger kicks on launch. The hole is an emerald-glow well with depth gradient and rim light, and it pulses once the path is complete.
- **Marble:** a glass body built from radial and specular gradients with an inner swirl ribbon that rotates with distance (angle = distance / radius). It has a soft contact shadow and an optional trail.
- **Background:** a cozy workshop scene with bokeh light orbs, drifting dust motes and a vignette. Each theme has its own ambience: snowflakes, fireflies, neon scanlines, embers or stars.

**Rendering:** Jetpack Compose `Canvas` with a custom renderer.
- Each theme's textures are **made in code at load**: wood grain from noise and rings, stone, brushed metal, bevel lighting and ambient occlusion. They are built on a background thread with `android.graphics` shaders into a tile atlas sized to the device's exact pixel size, so everything is sharp at any density.
- Each frame draws only cached bitmaps plus the ball, glow and particles. **The budget is under 8 ms per frame at 60 fps on the Realme.**
- Android 13+ gets extra `RuntimeShader` effects (hole vortex, lava heat shimmer). Older versions fall back to gradients.

**Animations:**
- Tile lift and drag-follow with a spring snap.
- Blocked tiles do a rubber-band shake.
- Wood dust on snap.
- Path Glow sweep.
- The launcher kicks, the ball accelerates then rolls at constant speed, picks up gems with a sparkle and spirals into the hole.
- A light wave travels back along the path, stars stamp in, coins fly, confetti falls.
- Buttons press down 3D-style. Screens transition with a wooden panel slide.
- Bottom-bar icons bounce. The wheel spins with physics deceleration. The shop's ball preview rotates.

**Haptics** (can be turned off): a light tick on snap, a medium pulse on the ball drop, a pattern on win.

---

## 8. Sound (original, made in code, no licensing risk)
`tools/audio/synth.py` (Python standard library only) synthesizes each sound from modal, FM, Karplus-Strong and filtered-noise synthesis. Effects are 44.1 kHz WAV (no encoder delay, so taps feel instant); the two music loops are lossless FLAC (gapless, about 3.6 MB together). Playback uses SoundPool for effects and two chained MediaPlayers for gapless music. `tools/audio/check_audio.py` checks peaks, clicks and loop seams.

- **Sound effects (21):** tile slide (wood scrape), snap (wood knock), blocked (dull thud), rotator click, launcher spring, rolling loop (speed-modulated), gem chime, portal whoosh, hole drop (clunk and swirl), star stamp ×3 (rising), win fanfare (marimba arpeggio), button pop, coin ding, unlock shimmer, wheel tick.
- **Music (2 seamless loops, about 60 s each):** a calm kalimba/marimba menu theme and a lighter in-game loop, with separate volume controls.

---

## 9. Technical architecture
- **Modules:**
  - `:engine`: pure Kotlin. Board model, rules, path tracer, solver, generator, difficulty score, `.sblv` codec. Unit tests.
  - `:levelgen`: JVM command-line tool that writes the level packs into the app's assets.
  - `:app`: Android, Compose.
- **Stack:** keep the existing Kotlin 2.2.10, AGP 9.4.1, Compose BOM 2026.02.01, minSdk 24, targetSdk 37. Add Navigation Compose, Lifecycle ViewModel Compose, DataStore Preferences, core-splashscreen, androidx.webkit and coroutines. The Kotlin JVM plugin is used for `:engine` and `:levelgen`.
- **App packages:**
  - `core/` (audio, haptics, ads, storage)
  - `render/` (themes, texture baker, atlas, ball, particles)
  - `game/` (GameViewModel, input, animation timeline)
  - `ui/components/` (GameButton, WoodPanel, CoinCounter, GameBottomBar, Dialog shell)
  - `ui/screens/…`
  - `data/` (LevelRepository, ProgressRepository, EconomyRepository, SettingsRepository)
- **Storage:** `progress.bin` uses 1 byte per level (stars, gems taken, unlocked-by-ad) and is written atomically. DataStore holds coins, inventory, settings and streaks. Auto Backup is on, so progress survives a reinstall.
- **Display:** portrait only, edge-to-edge with cutout insets, and immersive mode during gameplay. Survives process death.
- **Ads:** an `AdService` interface.
  - Debug uses `DebugAdService`: a full-screen "Test Ad" placeholder with a 3-second countdown that then grants the reward.
  - Release uses `NoAdService`: ad buttons are hidden.
  - A real ad network such as AdMob is added later behind the same interface.

### Lock rules (as you asked)

| | Debug | Release |
|---|---|---|
| On first install | Only Level 1 unlocked | Only Level 1 unlocked |
| Clearing level N | Unlocks N+1 | Unlocks N+1 |
| Tapping a locked level | "Watch Ad to Unlock" dialog. Watch Ad plays the fake ad, then the level unlocks and opens | "Finish Level N first" dialog (an ad button appears once real ads are integrated) |
| Developer panel (long-press the version in Settings) | Unlock all, add coins, show solution, jump to level | **Removed from the release build** |

---

## 10. Google Play compliance
- **Original name, icon, art, sound and code.** No "Unblock", "Roll the Ball®" or "Unroll Me™" in the title, icon or keywords, and no references to competitors in the listing. Screenshots show the real game.
- **Not "the same experience":** new mechanics, themes, daily content and the economy add original gameplay.
- **Ads:** no interstitial at launch or mid-level. Rewarded ads are opt-in only. Any later interstitials go only after the level-complete screen, with a frequency cap.
- **Privacy:** fully offline and no data collected. The Privacy page says so and will be updated when ads are added.
- **Target audience 13+**, so the Families policy does not apply yet. The content rating should come out as Everyone.
- Release build with R8, a keep-rules file and `debuggable=false`. You provide the signing keystore.

---

## 11. Testing and fix loop
1. **Engine unit tests:** tracer for every tile and direction, moves, each mechanic, and solver optimality checked against a brute-force solver on small boards.
2. **`LevelPackTest`:** all 10,000 levels plus 2,000 daily levels against the §4.4 guarantees.
3. **Release build check:** `assembleRelease` with R8, a smoke run, and confirmation that the developer panel is stripped.
4. **Realme device QA over adb.** The debug build logs each level's tile coordinates and solution, so an adb script can play it.
   - Splash → onboarding (confirm there is no Skip) → Home → every tab → Settings → Terms and Privacy pages.
   - **Play levels 1 to 20 automatically**, plus a sample of levels up to 10,000, and **play levels by hand** to judge feel.
   - Locked-level dialog and fake-ad unlock; buying and equipping in the shop and switching themes; daily reward, wheel and challenge.
   - Kill and relaunch to check persistence; back navigation; font scale 1.3.
   - Frame stats from `dumpsys gfxinfo`, aiming for under 5% janky frames, and `meminfo`.
   - Screenshot every screen, review it, fix the problems and retest until clean.

---

## 12. Build order (one continuous phase after approval)
1. Gradle modules, dependencies, portrait setup, fonts, theme tokens.
2. `:engine`: model, tracer, mechanics, solver, generator, difficulty, codec, tests.
3. `:levelgen`: generate and validate 10,000 + 2,000 levels, tune the curve, write the report.
4. Render engine: themes, texture baker, atlas, marble, particles, Path Glow.
5. Game screen: drag, swipe and tap input, animations, HUD, undo, restart, hint, win flow, mechanic tutorials.
6. Audio synthesis, AudioManager, haptics.
7. App icon, splash, onboarding.
8. Home, bottom bar, Levels, Shop, Daily, Trophies, Settings, Terms and Privacy HTML.
9. Economy, persistence, ad stubs, debug and release lock rules, developer panel.
10. Polish pass, then QA on the Realme and fixes.
11. Release build check and a final report with screenshots.

---

## 13. Decisions for you (my default runs if you say "approved")

| # | Question | Default |
|---|---|---|
| 1 | Studio name and support email for Terms and Privacy | **NG Studio** and a placeholder `support@example.com` until you give a real one |
| 2 | Fonts: download 2 open-licence (OFL) fonts from the official Google Fonts GitHub (*Lilita One* for titles, *Nunito* for text) | Yes, download them |
| 3 | Release build: tapping a locked level | "Finish previous level" (no ad until an SDK is added) |
| 4 | Largest board | 6×6 |
| 5 | Target audience | 13+ |

## 14. Honest limits
- All art, sound and music are **made in code**, so they are original and license-free. Effects and visuals can look premium. The music will be pleasant ambient loops, not studio compositions, and can be replaced later with licensed tracks.
- Difficulty comes from solver metrics. I will playtest a sample by hand on the Realme, but not all 10,000.
- 6×6 limits how large a puzzle can get, so after about level 5,000 the climb is gentler. It never goes down.
- This is a large build. Expect a long run, with progress updates as each part lands.
