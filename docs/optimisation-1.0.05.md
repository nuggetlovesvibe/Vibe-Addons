# Vibe Addons 1.0.05 optimisation report

1.0.05 changes 43 files (74 lines added, 90 removed), and none of the changes is meant to alter what the mod does. Earlier passes had already tuned most of the busy code, so this pass is small and safe. 1.0.06 followed and only changes the mod author to "F1zz3y_ & Six".
Versions: Minecraft 26.3, Java 25, Fabric Loader 0.20.1, Loom 1.19-SNAPSHOT. Commits: c77b23c, 64c7185.

## Files changed

| Group | Files | What changed | Why |
| --- | --- | --- | --- |
| Text patterns prepared once | MaskTimers, Area, CustomScoreboard, CompactDamage, ItemValue, PetDisplay, F7Titles, CommissionHud, Lyrics, PartySlayer | `replaceAll`/`matches`/`split` with regex literals now use a `Pattern` compiled once. Same regexes. | Java recompiles the regex on every call otherwise; these run per frame, per chat message, per sidebar line or per damage tag. |
| HUD text built once per frame | core/hud/TextHud | `draw()` built the lines, then `size()` built them again. Now built once and sized from the same list. | Every timer HUD did the work twice per frame. |
| Dead code removed | TextHud, UpdatePopup, BreakTicks, EndermanFerocity, SimonSays, GalaxyData, PreviewWorker, PlayerEspLayer, KippyHatLayer, LightsDevice, VibeMenuScreen, DungeonScan, PartySlayer, WaveyCapesCompat | Write-only fields, unused constants, unused private methods and unused locals. | Less memory and less to read. None are saved settings fields. |
| Tidy-up | 22 files | 23 unused imports, 9 redundant casts, 1 stray comment removed. | Cleaner code; same compiled behaviour. |

No mixin, injection point, priority, mixin config, setting, default, command, keybind or network request changed.

## Tests

| Check | Result |
| --- | --- |
| Build before and after (`./gradlew build`, Java 25) | Passed, no new warnings |
| Automated tests | None exist in the project |
| Mixin audit (`VIBE_MIXIN_AUDIT=1`, Xvfb) | `VIBE_AUDIT_OK` |
| Old vs new regex results | 510 checks over 34 sample strings, 0 differences |
| PMD 7.20 static scan after 1.0.04 | Only false positives left |
| Jar contents vs 1.0.04 | Same 777 files |
| Played in game | Not done |

## Gains

Measured: a microbenchmark on Java 25 (sidebar clean-up plus Bonzo chat check) went from about 570 ns to 255 ns, about 2.2x faster. This was outside the game, not an FPS test.
Expected, not measured: half the HUD line building and font-width measuring per frame for timer HUDs; fewer short-lived objects for the garbage collector; slightly less memory. Players should not notice an FPS change.

## Left alone on purpose

| Idea | Risk |
| --- | --- |
| Read the sidebar once per tick and share it | HUDs could show data up to 50 ms old |
| Cache Custom Scoreboard lines between frames | Sidebar would update a frame late |
| PetDisplay `trim().isEmpty()` to `isBlank()` | Different handling of some Unicode spaces |
| Remove write-only assignments in License, Updater, BreakSounds, BreakTicks, ArrowAlign, ProfitTracker | State changes in network/timing code, need in-game testing |
| Primitive maps for entity ids | Needs a new dependency or a rewrite, tiny gain |
| Mixin targets/priorities | Asked not to change; no cost found |
| Folder/package layout | Kept close to Vibe's for upstream copies |

## Remaining bottlenecks

1. Text hooks (custom names, fonts, text shadow) run for all text; already cached with early exits.
2. Custom Scoreboard rebuilds and sorts the sidebar each frame while on.
3. Slayer and dungeon features loop over all entities each tick while on.
4. Menus re-measure text each frame, only while open.

Profile a real client (for example with Spark) in a busy hub or dungeon before changing more.
