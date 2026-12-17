# Skyblock feature list (open-source mods)

Every notable feature from open-source Hypixel Skyblock mods, grouped by category, with which mods have it and whether Vibe Addons already does. Built Dec 12 2026 (updated Dec 13 for Vibe 1.33.9) from each mod's README / Modrinth page. ● = mod has it, # = how many of the listed mods have it, ✅ = in Vibe Addons. Coverage is best-effort; small sub-features are folded into the closest row.

**Totals:** 175 features listed from 12 mods. Vibe covers 85 of them (checked against the code on Dec 15 2026, v1.11.02).

## Mods

| Code | Mod | License | Source | Notes |
|---|---|---|---|---|
| OD | Odin | BSD-3-Clause | [odtheking/Odin](https://github.com/odtheking/Odin) | Dungeons, F7, Kuudra |
| NA | NoammAddons | CC0-1.0 | [Noamm9/NoammAddons](https://github.com/Noamm9/NoammAddons) | Dungeons, F7, QoL, visual |
| QU | quoi! | GPL-3.0 | [jcnlk/quoi](https://github.com/jcnlk/quoi) | Many "Auto" features are macros (see bottom) |
| SH | SkyHanni | LGPL-2.1 | [hannibal002/SkyHanni](https://github.com/hannibal002/SkyHanni) | Biggest feature set, every skill |
| ST | Skytils | AGPL-3.0 | [Skytils/SkytilsMod](https://github.com/Skytils/SkytilsMod) | Mostly broken on 1.21.10+ |
| MQ | MiningQOL | CC0-1.0 | [Rinity9801/MiningQOL](https://github.com/Rinity9801/MiningQOL) | Mining |
| SB | Skyblocker | LGPL-3.0 | [SkyblockerMod/Skyblocker](https://github.com/SkyblockerMod/Skyblocker) | Broad, all areas |
| FM | Firmament | GPL-3.0-or-later | [nea89o/Firmament](https://github.com/nea89o/Firmament) | NEU-style item list, storage |
| NEU | NotEnoughUpdates | LGPL-3.0 | [NotEnoughUpdates/NotEnoughUpdates](https://github.com/NotEnoughUpdates/NotEnoughUpdates) | 1.8.9 only |
| SBA | SkyblockAddons (Unofficial) | LGPL-3.0 | [Fix3dll/SkyblockAddons](https://github.com/Fix3dll/SkyblockAddons) | Minimal maintenance |
| SO | SkyOcean | see repo LICENSE.md | [meowdding/SkyOcean](https://github.com/meowdding/SkyOcean) | Light QoL, retextures |
| SS | Skysoft | LGPL-3.0 | [Akinsoft/Skysoft](https://github.com/Akinsoft/Skysoft) | Item list, Bazaar tracker, storage, inventory QoL |

Porting: CC0 and BSD-3 code can be ported with credit (BSD needs the notice kept). GPL/LGPL/AGPL code carries those licenses' terms, as with the existing quoi! and SkyHanni ports.

## Biggest gaps (most common features Vibe doesn't have)

1. **Inventory search** (Inventory & items) — in 5 mods
2. **Waypoints** (Visual / render) — in 5 mods
3. **Crystal Hollows waypoints / scanner** (Mining) — in 4 mods
4. **Metal detector solver** (Mining) — in 4 mods
5. **Puzzler / Fetchur solver** (Mining) — in 4 mods
6. **Mob highlight / ESP** (Combat) — in 4 mods
7. **Boss highlight** (Slayer) — in 4 mods
8. **Chest profit / Croesus** (Dungeons) — in 4 mods
9. **Item list / recipe viewer** (Inventory & items) — in 4 mods
10. **Craft helper** (Inventory & items) — in 4 mods
11. **Crystal Hollows map** (Mining) — in 3 mods
12. **Powder / HOTM display** (Mining) — in 3 mods
13. **Mining profit / powder tracker** (Mining) — in 3 mods
14. **Pest tracker / waypoints** (Farming / Garden) — in 3 mods
15. **Bobber timer / hook display** (Fishing) — in 3 mods

## Mining

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Commissions HUD |  |  | ● | ● |  |  | ● |  | ● |  | ● |  | 5 | ✅ |
| Completed commission highlight |  |  |  | ● |  |  |  |  |  |  |  |  | 1 | ✅ |
| Pickaxe ability alert / cooldown |  |  | ● | ● |  | ● | ● |  |  | ● |  |  | 5 | ✅ |
| Corpse ESP / waypoints (Mineshafts) |  |  | ● | ● |  | ● |  |  |  |  | ● |  | 4 | ✅ |
| Glacite Tunnels maps / overlay |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Custom break sounds |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Break ticks / ping-glide countdown |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Pickobulus outline |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Organ Donor mute |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Crystal Hollows map |  |  | ● |  | ● |  | ● |  |  |  |  |  | 3 |  |
| Crystal Hollows waypoints / scanner |  |  | ● | ● | ● |  | ● |  |  |  |  |  | 4 |  |
| Metal detector solver |  |  |  | ● | ● |  | ● |  |  |  | ● |  | 4 |  |
| Puzzler / Fetchur solver |  |  |  | ● | ● |  | ● |  |  |  | ● |  | 4 |  |
| Powder / HOTM display |  |  |  | ● |  |  | ● |  |  |  | ● |  | 3 |  |
| Mining profit / powder tracker |  |  |  | ● |  | ● | ● |  |  |  |  |  | 3 |  |
| Efficient miner overlay |  |  |  | ● |  | ● |  |  |  |  |  |  | 2 |  |
| Fossil excavator solver |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Ghost / creeper ESP |  |  | ● |  | ● |  |  |  |  |  |  |  | 2 |  |
| Gemstone & area retextures, desync fix |  |  | ● |  |  |  |  |  |  |  | ● |  | 2 |  |
| Mining event display |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |
| Lobby finder |  |  |  |  |  | ● |  |  |  |  |  |  | 1 |  |

## Farming / Garden

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Visitor helper |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Farming HUD (BPS, speed, milestones) |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Pest tracker / waypoints |  |  |  | ● |  |  | ● |  |  |  | ● |  | 3 |  |
| Jacob's contest display |  |  |  | ● |  |  |  |  | ● |  |  |  | 2 |  |
| Rancher's boots / mouse lock |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Composter display |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |
| Farming weight |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |

## Fishing

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Bobber timer / hook display |  |  |  | ● |  |  | ● |  |  |  | ● |  | 3 |  |
| Sea creature alerts & HP |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |
| Trophy fish tracker |  |  |  | ● |  |  |  |  |  |  | ● |  | 2 |  |
| Fishing particle helper |  |  |  | ● |  |  | ● | ● |  |  |  |  | 3 |  |
| Lava → water (Crimson) |  | ● |  |  |  |  |  |  |  |  | ● |  | 2 |  |
| Hide other bobbers |  |  |  | ● |  |  |  |  |  |  | ● |  | 2 |  |

## Foraging

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Galatea / forest helpers & waypoints |  |  |  | ● |  |  | ● |  |  |  | ● |  | 3 |  |
| HOTF display |  |  |  | ● |  |  |  |  |  |  | ● |  | 2 |  |
| Treecapitator cooldown |  |  |  | ● |  |  |  |  |  | ● |  |  | 2 |  |
| Lotum helper |  |  |  |  |  |  |  |  |  |  |  | ● | 1 |  |

## Combat

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Etherwarp overlay | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 | ✅ |
| Deployable timer (orb/flare) |  |  |  | ● |  |  |  |  |  | ● |  |  | 2 | ✅ |
| Damage splash / compact damage |  | ● |  | ● | ● |  | ● |  |  |  |  |  | 4 | ✅ |
| Mob highlight / ESP |  |  | ● | ● | ● |  | ● |  |  |  |  |  | 4 |  |
| Ability cooldown HUD |  |  |  |  |  |  | ● |  |  | ● |  |  | 2 |  |
| Quiver / low arrows alert |  |  |  | ● |  |  |  |  |  | ● |  |  | 2 | ✅ |
| DPS meter |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Ragnarock / Tac timers |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Arrow trajectories |  |  | ● |  |  |  |  |  |  |  |  |  | 1 |  |

## Slayer

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Boss highlight |  |  |  | ● | ● |  | ● |  |  |  | ● |  | 4 |  |
| Miniboss / spawn alerts |  |  |  | ● | ● |  | ● |  |  |  | ● |  | 4 | ✅ |
| Party slayer alert |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Arrow poison reminder |  |  |  |  |  |  | ● |  |  |  |  |  | 1 | ✅ |
| Enderman ferocity tracker |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Boss bar / slayer HUD |  |  |  | ● |  |  | ● |  |  | ● |  |  | 3 |  |
| Enderman & Blaze helpers |  |  | ● | ● | ● |  | ● |  |  |  |  |  | 4 | ✅ |
| Vampire helpers |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Slayer profit tracker |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |

## Dungeons

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dungeon map |  | ● | ● |  | ● |  | ● |  | ● | ● |  |  | 6 | ✅ |
| Score calculator | ● | ● | ● |  | ● |  | ● |  |  |  |  |  | 5 | ✅ |
| Secret waypoints / routes | ● | ● |  |  |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Star mob highlight | ● | ● | ● |  | ● |  | ● |  |  |  |  |  | 5 | ✅ |
| Teammate / class highlight |  | ● |  |  |  |  | ● |  |  |  |  |  | 2 |  |
| Leap menu | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 | ✅ |
| Blood camp helper | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 |  |
| Livid solver | ● | ● |  |  | ● |  | ● |  |  |  |  |  | 4 | ✅ |
| Chest profit / Croesus |  | ● |  | ● | ● |  | ● |  |  |  |  |  | 4 |  |
| Party finder |  | ● |  | ● |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Run splits |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 | ✅ |
| Terracotta timer | ● | ● |  |  |  |  |  |  |  |  |  |  | 2 |  |
| Blessing display | ● | ● |  |  |  |  |  |  |  |  |  |  | 2 |  |
| Mimic detection | ● |  |  |  | ● |  |  |  |  |  |  |  | 2 | ✅ |
| Mask timers (Bonzo/Spirit) |  | ● |  |  | ● |  |  |  |  | ● |  |  | 3 | ✅ |
| Spring boots display | ● | ● |  |  |  |  |  |  |  |  |  |  | 2 |  |
| Warp cooldown |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 | ✅ |
| Key / door highlight | ● | ● |  |  |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Mage beam |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Hide dungeon damage / mob tags |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Fire Freeze timer |  |  | ● |  |  |  | ● |  |  |  |  |  | 2 |  |
| Salvage overlay |  | ● |  |  | ● |  | ● |  |  |  |  |  | 3 |  |

## Dungeon puzzles

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Blaze, Weirdos, Beams, Water, TP Maze, Quiz, Boulder, Ice Fill | ● | ● | ● |  | ● |  | ● |  |  |  |  |  | 5 | ✅ |
| Tic Tac Toe, Ice Path |  |  | ● |  | ● |  | ● |  |  |  |  |  | 3 | ✅ |

## Floor 7 / M7

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Terminal solver | ● | ● | ● |  | ● |  | ● |  |  |  |  |  | 5 | ✅ |
| Simon Says | ● | ● | ● |  | ● |  | ● |  |  |  |  |  | 5 | ✅ |
| Arrow Align | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 | ✅ |
| Lights device |  |  | ● |  |  |  | ● |  |  |  |  |  | 2 | ✅ |
| Wither dragons (timers/prio) | ● | ● |  |  |  |  |  |  |  |  |  |  | 2 |  |
| Tick timers | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 | ✅ |
| Relics |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 |  |
| Melody alert | ● | ● |  |  |  |  |  |  |  |  |  |  | 2 |  |
| Terminal waypoints / highlight | ● | ● |  |  |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Maxor crystals |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 | ✅ |
| Terminal simulator | ● |  |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |

## Kuudra / Crimson Isle

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Kuudra waypoints (supplies, pearls) | ● |  |  | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Kuudra build helper | ● |  |  |  |  |  |  |  |  |  |  |  | 1 |  |
| Dojo helper |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 | ✅ |
| Vanquisher alert |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |
| Reputation / daily quest helper |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |

## Rift

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Enigma soul waypoints |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Mirrorverse solvers |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Wilted Berberis / Rift timer |  |  | ● | ● |  |  |  |  |  |  |  |  | 2 |  |

## Events

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Diana / Mythological burrows |  |  |  | ● | ● |  | ● |  |  |  |  |  | 3 |  |
| Chocolate factory |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Carnival |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Jerry / Great Spook |  |  | ● | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Calendar notifications |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |

## Inventory & items

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Storage overlay |  | ● |  |  |  |  | ● | ● | ● | ● |  | ● | 6 | ✅ |
| Protect item / slot lock |  | ● |  |  |  |  | ● | ● | ● | ● |  |  | 5 | ✅ |
| Slot binding |  | ● |  |  |  |  |  | ● |  |  |  | ● | 3 | ✅ |
| Item rarity background |  | ● |  |  |  |  | ● |  |  | ● |  |  | 3 | ✅ |
| Enchant colours |  | ● |  | ● |  |  |  |  | ● | ● |  |  | 4 | ✅ |
| Item price tooltip |  |  |  | ● | ● |  | ● |  | ● |  | ● |  | 5 | ✅ |
| Pet display |  | ● |  | ● |  |  |  |  |  | ● |  |  | 3 | ✅ |
| Inventory HUD |  |  | ● |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| No recipe book |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Keep cursor position |  |  |  |  |  |  | ● | ● |  |  |  | ● | 3 | ✅ |
| Item list / recipe viewer |  |  |  |  |  |  | ● | ● | ● |  |  | ● | 4 |  |
| Inventory buttons |  |  |  |  |  |  |  |  |  |  | ● | ● | 2 |  |
| Full inventory warning |  |  |  | ● |  |  |  |  |  | ● |  | ● | 3 |  |
| Separate inventory / tooltip scale |  |  |  |  |  |  |  |  |  |  |  | ● | 1 |  |
| Inventory search |  | ● | ● | ● |  |  | ● |  | ● |  |  |  | 5 |  |
| Wardrobe / loadout / pet keybinds | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 |  |
| Experiment solvers |  |  |  | ● | ● |  | ● |  |  |  |  |  | 3 |  |
| Sack value / display |  |  |  | ● |  |  |  |  |  |  | ● |  | 2 |  |
| Auction price input / sign calc |  | ● |  | ● |  |  | ● |  |  |  |  |  | 3 |  |
| Craft helper |  |  |  |  |  |  | ● | ● | ● |  | ● |  | 4 |  |
| Item rename / custom dyes |  |  |  |  |  |  | ● |  |  |  | ● |  | 2 |  |
| Pet XP / pet menu |  | ● |  | ● |  |  |  |  | ● |  |  |  | 3 |  |

## Chat

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Party chat commands (!warp, !pt…) | ● |  |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Command shortcuts |  | ● |  | ● |  |  |  |  |  |  |  |  | 2 | ✅ |
| Command keybinds | ● |  |  |  |  | ● |  |  |  |  |  |  | 2 | ✅ |
| Chat peek |  |  | ● |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Chat filters / compact chat |  |  | ● | ● | ● |  | ● |  | ● | ● |  |  | 6 | ✅ |
| Copy chat / infinite history |  |  | ● | ● |  |  |  |  |  |  |  |  | 2 | ✅ |
| Party helper |  | ● |  | ● |  |  |  |  |  |  |  |  | 2 |  |
| Image preview |  |  |  | ● |  |  |  | ● |  |  |  |  | 2 |  |
| Custom chat rules |  |  |  |  |  |  | ● |  |  |  |  |  | 1 |  |
| Smooth chat animation |  |  |  |  |  |  |  |  |  |  |  | ● | 1 |  |

## HUD & info

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Player stats display (HP/mana/def) | ● | ● | ● |  |  |  | ● |  |  | ● |  |  | 5 | ✅ |
| FPS / ping / TPS | ● | ● | ● |  |  |  |  |  |  |  |  |  | 3 | ✅ |
| Custom scoreboard |  | ● |  | ● |  |  |  |  |  |  |  |  | 2 | ✅ |
| Music display |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Fancy tab list |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Discord rich presence |  |  |  | ● | ● |  | ● |  |  |  |  |  | 3 |  |
| Action bar background |  |  |  |  |  |  |  |  |  |  |  | ● | 1 |  |

## Visual / render

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Render optimiser (fog, effects, orbs) |  | ● | ● | ● |  |  | ● |  |  |  |  |  | 4 | ✅ |
| Particle hider |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 | ✅ |
| Item animations |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 | ✅ |
| Dark mode |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Player ESP |  |  | ● |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Armor hider |  |  |  | ● |  |  |  |  |  |  | ● |  | 2 | ✅ |
| Zoom |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Hide players |  |  | ● | ● | ● |  |  |  |  |  |  |  | 3 |  |
| Nick / name hider | ● |  | ● |  |  | ● |  |  |  |  |  |  | 3 |  |
| Waypoints | ● |  | ● | ● | ● |  | ● |  |  |  |  |  | 5 |  |
| Time changer |  | ● |  |  |  |  |  |  |  |  |  |  | 1 |  |
| Block overlay |  | ● |  |  |  |  |  |  |  |  |  |  | 1 |  |
| Glass pane sync |  |  |  |  |  | ● |  |  |  |  |  |  | 1 |  |
| 1.8 hitboxes |  |  |  |  |  |  | ● |  |  |  |  |  | 1 |  |
| Nametag tweaks |  | ● | ● |  |  |  |  |  |  |  |  |  | 2 | ✅ |
| Screen stretch |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |

## Cosmetics (Vibe-only)

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Galaxy hand/body |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Cape |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Custom names |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Player scale |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Kippy hat |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Custom inventory look |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |

## Misc / QoL

| Feature | OD | NA | QU | SH | ST | MQ | SB | FM | NEU | SBA | SO | SS | # | Vibe |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Toggle sprint |  | ● | ● |  |  |  |  |  |  |  |  | ● | 3 | ✅ |
| Profile viewer |  |  |  |  |  |  | ● |  | ● |  |  |  | 2 |  |
| Warp menu / quicknav |  |  |  | ● |  |  | ● |  |  |  |  |  | 2 |  |
| Bazaar helpers / order tracker |  |  |  | ● |  |  | ● |  |  |  |  | ● | 3 |  |
| Pack disabler |  |  |  |  |  |  |  |  |  |  |  |  | 0 | ✅ |
| Minion helper |  |  |  | ● |  |  |  |  |  |  |  |  | 1 |  |
| Profit tracker (inventory + sacks) |  |  |  | ● |  |  |  |  |  |  |  |  | 1 | ✅ |
| Gummy Bear timer |  |  |  | ● |  |  |  |  |  |  |  |  | 1 | ✅ |
| Sound manager / toggles |  | ● |  |  |  |  |  |  |  |  |  |  | 1 | ✅ |
| Arrow hit sound |  | ● |  |  |  |  |  |  |  |  |  |  | 1 |  |

## ⚠ Automation / macro features (not in the tables above)

These break Hypixel rules and can get accounts banned. ✅ = Vibe already has it.

- **quoi!:** Auto Croesus, Auto Door Opener, Auto Blood Rush, Auto Routes, Secret Aura / Triggerbot, Auto Leap / Fast Leap, Auto Invincibility, Auto Clicker, Auto Sell (removed), Auto Wardrobe, Auto Loadout, Auto GFS, Auto Book Combine ✅, Auto Close Chest ✅, Auto Fish ✅, Auto Hotbar, Auto Kick, Auto Carnival, Chat bypass.
- **NoammAddons:** Auto Terminal (inside the terminal solver) (removed).
- **Vibe-only:** Dojo Mastery auto shoot ✅.
- **MiningQOL:** Click Lock (the README says it may break rules).
