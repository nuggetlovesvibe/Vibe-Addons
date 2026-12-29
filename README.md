# Vibe Addons

All-in-one Hypixel Skyblock client mod. Fabric, Minecraft Java 26.2 and 26.3, needs Fabric API.

## Build
`./gradlew build` (Java 25) builds for Minecraft 26.2; `./gradlew build -Pmc=26.3` for 26.3. Per-version Fabric API versions are in `versions/`, version-specific code in `src/mc<version>/java`. Jar lands in `build/libs/`. Every push is also built by GitHub Actions (download the jar from the run's artifacts).

## Install
Pick the jar for your Minecraft version:
- **[⬇ Vibe Addons for Minecraft 26.2](https://github.com/nuggetlovesvibe/vibe-addons/releases/latest/download/Vibe-Addons-26.2.jar)**
- **[⬇ Vibe Addons for Minecraft 26.3](https://github.com/nuggetlovesvibe/vibe-addons/releases/latest/download/Vibe-Addons-26.3.jar)**

Put it in your `mods` folder with [Fabric API](https://modrinth.com/mod/fabric-api) for the same Minecraft version. One jar has every module.

## Updates
The mod checks `vibe addons/version.json` on start and every 5-10 minutes. When a newer version is listed, a popup with an Update button shows in the bottom-right of menus (or run `/vibe update`).

To release: bump `version` in `gradle.properties` and push to `main`. The `release` workflow builds one jar per Minecraft version (`mc_versions`), puts them in `vibe addons/`, updates `version.json` (the updater picks the jar for the player's Minecraft version) and makes one GitHub Release per mod version with a jar for each Minecraft version (`Vibe-Addons-<mc>.jar`).

## License keys
The whole mod needs a license key. Make keys on the Vibe dashboard (License keys box), then in game type `/vibe key <key>`. A key locks to the first Minecraft account that uses it (Unbind on the dashboard frees it). The mod rechecks every 30 minutes and keeps working for 72 hours if the license server can't be reached. `/vibe key` shows the current status.

## Commands
- `/vibe` (or Right Shift) opens the menu. Pick a category on the left (Skills, Dungeons, Mining, Foraging, Farming, Combat, Slayers, Visual, Misc; each shows on/total). Click a module card to turn it on or off (lit cards are on), click its gear or right-click it for settings. Search looks across every category.
- **Edit GUI** (button in the /vibe sidebar): move and scale every on-screen element at once (Tunnel Maps list, messages). Drag to move, scroll to scale, right click to reset. Elements snap to the screen centre and to other elements' edges and centres with guide lines (hold Shift to place freely).
- `/vibe list` prints modules in chat. `/vibe toggle <id>` flips one. `/vibe disableall` turns every module off. `/vibe update` checks for and installs updates.

## Features
| Feature | Category | What it does |
|---|---|---|
| Galaxy (`galaxyhand`) | Visual | Animated galaxy texture on your hand and held items, and optionally your whole character (F5), with an outline. 16 designs (Classic, Deep Nebula, Spiral, Cosmic Silk, Star Map, Lava, Water, Lightning, Aurora, Fire, Holographic, Matrix, Crystal, Smoke, Black Hole, Neon Waves) in 17 colours, separately for hand and items, three outlines (Thin, Glow, Flow) and a see-through slider for the arm and item. `/galaxy` for settings. |
| Tunnel Maps (`tunnelmaps`) | Mining | Glacite Tunnels navigation. Open your inventory in the tunnels to pick a destination, then follow the path. `/tunnelmaps` for settings. Port of SkyHanni's Tunnel Maps (Thunderblade73 and the SkyHanni contributors), LGPL-2.1: see `features/tunnelmaps/LICENSE-LGPL-2.1.txt`. |
| Render Optimiser (`renderoptimiser`) | Visual | Text shadow toggles, container background dim, no fog, full bright, and hide falling blocks, lightning, blindness, nausea, fire, particles, potion bubbles, and dungeon healer orbs, healer fairy and soul weaver skulls. Off by default. Port of quoi! by jcnlk, GPL-3.0: see `features/renderoptimiser/LICENSE-GPL-3.0.txt`. |
| Item Animations (`itemanimations`) | Visual | Move, rotate and scale your held item, change swing speed, swing in place, no re-equip animation, optional third person. Only applies when holding an item, so an empty hand looks normal. Port of quoi!'s Item Animations (Kyleen, jcnlk), GPL-3.0. |
| Player Display (`playerdisplay`) | Visual | Hide armor/food/hearts/XP and Hypixel's action bar stats, and show health, mana, overflow mana, defense, vitality, effective health and speed as movable HUDs (Edit GUI). Port of Odin (odtheking), BSD-3-Clause. |
| Chat Commands (`chatcommands`) | Misc | Answers `!` commands in party, guild, private and co-op chat: `!warp`, `!kick`, `!pt`, `!cf`, `!8ball`, `!dice`, `!coords`, `!tps`, `!ping`, `!f7`/`!m7`/`!t5` queue, `!dt` and more. Optional chat emotes. Port of Odin (odtheking), BSD-3-Clause. |
| Command Keybinds (`commandkeybinds`) | Misc | Keys for /pets, /storage, armor and equipment wardrobe, /loadout, /stats, dungeon hub warp and /potionbag. Bind them in the module screen. Port of Odin (odtheking), BSD-3-Clause. |
| Etherwarp Overlay (`etherwarp`) | Combat | Box where your Etherwarp will land, green if it works and red if not, with styles, through-walls, an optional AOTV preview without crouching, and a custom warp sound. Port of Odin (odtheking, traversal by Bloom), BSD-3-Clause. |
| Corpse ESP (`corpseesp`) | Mining | Glows Lapis, Tungsten, Umber and Vanguard corpses in Glacite Mineshafts through walls, with per-type colors and a name and distance label. |
| Pickobulus Outline (`pickobulus`) | Mining | Outlines the ores your Pickobulus would mine where you look, sized by your Pickobulus level (Core of the Mountain read from /hotm, Blue Cheese omelette on the drill), with style, colour, through-walls and a radius override. |
| Slot Binding (`slotbinding`) | Misc | Press the bind key (R) on an inventory slot and a hotbar slot to link them, then shift-click either to swap. Port of NoammAddons (Noamm9), CC0-1.0. |
| Item Rarity (`itemrarity`) | Visual | Draws each item's rarity color behind its slot in menus and on the hotbar (filled, outline or circle). Port of NoammAddons (Noamm9), CC0-1.0. |
| Protect Item (`protectitem`) | Misc | Blocks dropping, selling or salvaging protected items. Protect with `/protectitem` or the key (L) while hovering; starred and recombobulated items can be protected automatically. Port of NoammAddons (Noamm9), CC0-1.0. |
| Auto Sell (`autosell`) | Misc | Sells items on your list in NPC shops, trades and the Booster Cookie menu as soon as you open them. Starts with quoi!'s dungeon junk list. Edit the list in its settings, with `/autosell add` / `remove [item]` (held item if no name), `/autosell list`/`clear`, or the add/remove hovered item key. Protected items (Protect Item) are never sold. Port of quoi! by jcnlk, GPL-3.0: see `features/autosell/LICENSE-GPL-3.0.txt`. |
| Auto Book Combine (`bookcombine`) | Misc | In the Anvil, combines every pair of matching enchanted books (same enchant and level) in your inventory, one pair after another. Can turn itself off and close the Anvil when done. Port of quoi! by jcnlk, GPL-3.0: see `features/bookcombine/LICENSE-GPL-3.0.txt`. |
| Chat Replacements (`chatreplacements`) | Misc | Shortens dungeon messages (blessings, keys, milestones, essence) and Party Finder messages, hides about 250 kinds of chat spam, and can hide party invites from players without a rank. Each part has its own toggle. Port of quoi! by jcnlk, GPL-3.0: see `features/chatreplacements/LICENSE-GPL-3.0.txt`. |
| Dojo (`dojo`) | Combat | Helpers for the Crimson Isle Dojo. Force: highlight and block minus-point mobs. Discipline: highlight mobs for your sword, block wrong hits, swap swords. Mastery: lines to the wool to shoot next, optional auto shoot. Swiftness: the wool path. Control: the real skeleton position, optional auto aim. Tenacity: fireball paths and landing spots. Port of quoi! by jcnlk, GPL-3.0: see `features/dojo/LICENSE-GPL-3.0.txt`. |
| Dark Mode (`darkmode`) | Visual | Adjustable black tint over the world, optionally the HUD too. Port of NoammAddons (Noamm9), CC0-1.0. |
| Player ESP (`player_esp`) | Visual | Fills and outlines other real players through walls, in your Galaxy Hand style colours. Optional player name filter (comma separated, empty = everyone) and Party ESP to highlight your party. |
| Custom Sky (`customsky`) | Visual | Replaces the sky with an animated style (gradient, starfield, aurora, nebula, Milky Way, black hole, sunset, retro grid) in your own colours. Steps aside while a shader pack is on. |
| Custom Weather (`customweather`) | Visual | Shows the weather you pick: clear, rain, storm, snow, blizzard, petals, embers, ash or fireflies. |
| Time Changer (`timechanger`) | Visual | Sets the time of day you see: fixed, your PC's clock, or your own day length. |
| Custom Crosshair (`customcrosshair`) | Visual | Seven shapes with size, gap, thickness, outline and colours, or your own drawing on a 15x15 grid. |
| Screen Filters (`screenfilters`) | Visual | Colour looks and sliders for the world: glow, saturation, warmth, tint, sharpen, vignette, film grain. The HUD is left alone. |
| Motion Blur (`motionblur`) | Visual | Light, short trails when you turn or move, the same at any FPS. |
| Held Item Name (`helditemname`) | Visual | Moves, resizes or hides the item name above the hotbar. |
| Instant Sneak (`instantsneak`) | Visual | Removes the camera slide when you sneak. |
| Picture HUD (`picturehud`) | Visual | Up to four of your own pictures or GIFs on screen, from a link or a file. |
| Rare Drop Animation (`raredropanimation`) | Visual | Rare drops spin up on screen like a totem, with name and price. Filter by rarity and value. |
| Hats (`hats`) | Cosmetics | 20 hats and head pets with your own colour. Other Vibe Addons users see yours. |
| Chat Search (`chatsearch`) | Misc | Ctrl+F searches chat; buttons show and talk in one channel. |
| Skip Command Confirm (`skipconfirm`) | Misc | Runs clicked chat commands on Hypixel without the confirm screen. |
| Armor Hider (`armor_hider`) | Visual | Hide your own armor, other players' armor, or just chosen pieces (helmet incl. skull heads, chestplate, leggings, boots). Client-side only. |
| Kippy Hat (`kippy_hat`) | Visual | A woven straw hat on your own head in third person. Only you see it. |
| Cape (`cape`) | Visual | Wear any image or GIF as a cape: paste a Discord, Giphy, Tenor, Imgur, Klipy (etc.) link in the Cape settings or run `/vibe cape <link>` (`/vibe cape off` removes it). The Cape settings screen has a fit editor: the Cape screen is a wardrobe (your character from behind, arrows to flip through saved capes, Save/Delete) with an Edit button that opens the fit editor: drag, resize or zoom a box over the image, or use the Horizontal, Vertical, Width and Height sliders, "Stretch whole image" and "Fit without stretching". Synced through the Vibe API so other Vibe Addons users see it. |
| Custom Names (`customnames`) | Visual | Names set on the Vibe dashboard (colours, `&#hex`, 2–3 colour gradients, styles) replace usernames in chat, tab, scoreboard, menus and above heads for everyone using the mod. Refreshes every 5 minutes. |
| Custom Items (`customitems`) | Cosmetics | Give your own items a custom name (`&` codes, `&#hex`, or colour / gradient / bold pickers), dye colour, animated dye, armor trim, enchant glint, head texture, item model (picked from a searchable grid of every Minecraft and SkyBlock item) or armor model. Only you see it. Hold the item and type `/customitem` for the editor, or use `/customitem name|dye|animateddye|trim|glint|head|model|armormodel|reset`. Port of Skyblocker's Custom Items (Skyblocker contributors), LGPL-3.0: see `features/customitems/LICENSE-LGPL-3.0.txt`. |
| Player Scale (`playerscale`) | Visual | Make your player wider, taller, deeper or smaller (0.1x to 3x on each axis) and spin at a set speed. Synced through the Vibe API so other Vibe Addons users see it within a minute; "Show other players' scale" turns theirs off for you. |
| Music Display (`musicdisplay`) | Misc | Shows the song playing on your PC (Spotify, YouTube in a browser, Apple Music, anything in the Windows media flyout): album cover, song, artist, progress bar, time played and time left. Optional separate Lyrics HUD with synced lyrics from LRCLIB (lrclib.net), with a timing offset. Both move in Edit GUI. Windows only (reads the media controls through a small PowerShell helper). |
| Commissions HUD (`commissionhud`) | Mining | Your commissions and their progress as a movable HUD (Edit GUI). Panel style (icons, animated bars, grid or column) or plain Text, Text + Bars and Compact styles. Reads the tab list, updates instantly from the Royal Pigeon menu when you claim, and marks commissions done from chat. Shows in the Glacite areas by default. Port of MiningQOL's Commission HUD, CC0-1.0. Background opacity, outline and text shadow like the other HUDs. |
| Completed Commissions (`commissionhighlight`) | Mining | Highlights finished commissions (ready to claim) in the Royal Pigeon / Commissions menu and the Emissary menus. Filled, outline or both, with your colour and opacity. |
| Auto Claim Commission (`autoclaimcommission`) | Mining | Clicks finished commissions in the Royal Pigeon / Commissions menu. Optional: uses the Royal Pigeon from your hotbar when a commission completes, claims, then closes the menu. Automates clicks, may be bannable. |
| FPS / Ping / TPS (`perfhud`) | Misc | Your FPS, ping and the server's TPS. Each toggles on its own; show them together (side by side or stacked) or as three separate HUDs, each movable in Edit GUI. Labels, colours (or green/yellow/red by value), background, outline. |
| Custom Scoreboard (`customscoreboard`) | Visual | Replaces the sidebar with a rounded dark panel: centred title, no red numbers, optional www.hypixel.net hiding, line alignment, opacity, outline and corner roundness. Movable and scalable in Edit GUI. |
| No Recipe Book (`norecipebook`) | Misc | Removes the recipe book and its button from your inventory and crafting table. |
| Custom Inventory (`custominventory`) | Visual | Draws your inventory and every menu (chests, Pets, Storage, crafting, SkyBlock menus) as a dark rounded panel with rounded slots and light titles instead of the grey textures. Opacity, roundness, outline, slot style and brightness. Creative mode keeps the vanilla look. |
| Inventory HUD (`inventoryhud`) | Visual | Your inventory on screen while playing: player character, equipment (armor + off-hand), inventory and hotbar, each toggleable. Movable in Edit GUI. |
| Storage Overlay (`storageoverlay`) | Misc | Replaces the /storage menu with a full-screen view of every Ender Chest page and backpack (3 per row by default), remembered from when you last opened each one. Scroll, hover for tooltips, click a page to open it. |
| Command Shortcuts (`commandshortcuts`) | Misc | Your own short commands (/d = /warp dungeon_hub; anything after the shortcut is passed on, /pt Steve = /party transfer Steve), each with an optional key (G = /storage). SkyBlock presets (warps, menus, party, f1-f7, m1-m7, Kuudra t1-t5) you can turn on and off one by one. |
| Item Value (`itemvalue`) | Misc | Adds the price to the bottom of item tooltips: Bazaar instant buy / sell (Hypixel API, every minute) or the lowest Auction House BIN (lb.tricked.dev and Coflnet, every 5 minutes). Pets by tier and enchanted books by level. Optional whole-stack price. |
| Item Finder (`itemfinder`) | Misc | `/finditem [item]` searches everything you own that you have opened once (ender chest, backpacks, sacks, wardrobe, accessory bag, island chests) and marks the slot or chest it is in. |
| Missing Accessories (`missingaccessories`) | Misc | `/missingmp` or the button in the Accessory Bag: accessories, upgrades and recombs you lack, by coins per Accessory Power. |
| Missing Museum (`missingmuseum`) | Misc | `/missingmuseum`: undonated items by coins per museum XP. Reads the museum pages you open. |
| Missing Enchants (`missingenchants`) | Misc | Hold Shift on an item to see the enchants it lacks or does not have maxed. |
| Item Pickup Log (`pickuplog`) | Misc | HUD list of items gained and lost, with value. |
| Forge & Cake Reminders (`itemreminders`) | Misc | Timers and alerts for the Forge, Kat and Century Cakes. |
| Pets Grid (`petsgrid`) | Misc | Every pet from every page beside the Pets menu, with search and favourites. Click to summon, right-click to favourite. |
| Auction Price Guard (`auctionguard`) | Misc | Blocks listing far below or buying far above the lowest BIN. Hold Ctrl to override. |
| Bazaar Orders (`bazaarorders`) | Misc | Order totals, and marks beaten orders with the price to be first again. |
| Search Suggestions (`searchsuggestions`) | Misc | Item suggestions with prices beside Auction House and Bazaar search signs. |
| Toggle Sprint (`togglesprint`) | Misc | Always sprint when moving forward. |
| Enchant Colours (`enchantcolors`) | Visual | Colours enchants in item lore by level (max, above good, good, below good), bold or rainbow max level, levels as numbers. Port of NoammAddons' Enchant Colors, CC0-1.0; enchant data from the SkyHanni-REPO. |
| Mining Ability Alert (`abilityalert`) | Mining | Big title and a sound when your pickaxe ability is available again. Port of quoi!'s Ability Alert, GPL-3.0. |
| Auto Fish (`autofish`) | Fishing | Reels in when the "!!!" bite marker appears over your own bobber, after a random delay, and casts again. Off in Dungeons and Kuudra; stops if you swap items or open a menu. Port of quoi! by jcnlk, GPL-3.0: see `features/autofish/LICENSE-GPL-3.0.txt`. |
| Particle Hider (`particlehider`) | Visual | Hide all particles, or turn particles off one by one from a searchable list. |
| Custom Break Sounds (`breaksounds`) | Mining | Replace, mute or keep block break and mining sounds with a preset (incl. the bundled creamy mining sound and a clay/stone-hit preset) or any sound id. Optional: only on break / Hypixel's XP-pickup ding, never while digging. |
| Organ Donor Mute (`organdonor`) | Mining | Mutes the Organ Donor accessory's corpse ding in Glacite Mineshafts; pick the exact sound from what you just heard. |
| Sound Toggles (`soundtoggles`) | Misc | Mute every sound at once, whole groups (blocks, mobs, music...), or single sounds from a searchable list. |
| Deployable Timer (`deployables`) | Combat | HUD with the time left on the power orb, flare, Will-o'-wisp or Umberella you're in, plus a title, sound and fading bubble when it is about to expire. Detection follows SkyHanni; flare textures come from SkyHanni-REPO. |
| Arrows (`arrows`) | Combat | HUD with your selected arrow type and how many are left in your quiver, plus a centre-screen popup and sound when the count drops below a threshold you set. Quiver patterns follow SkyHanni. |
| DPS Meter (`dps`) | Combat | Damage per second from the damage numbers around you, with peak, total and fight time, as a bubble or a simple HUD. |
| Break Ticks (`breakticks`) | Mining | Ticks (and ms) to break the block you look at from your tab-list mining speed, plus a swipe countdown for ping gliding that starts when you start breaking and hits 0 when you can move to the next block. |
| Profit Tracker (`profittracker`) | Misc | Counts items gained in your inventory and sacks, prices them with Bazaar / lowest BIN, and shows total and profit per hour. |
| Party Slayer Alert (`partyslayer`) | Slayers | Bubble notification, sound, tracer and box when a party member's (or listed player's) slayer boss spawns. |
| Dungeon Map (`dungeonmap`) | Dungeons | quoi!'s live dungeon map HUD. Every room the world has sent shows up right away in its real shape, darkened until you find it, and in dungeons the mod asks the server for a 16-chunk radius so the whole layout loads at the start. Doors, room names / secrets / checkmarks, the Mimic room (F6/F7, optional chest ESP), teammates' heads, and a secrets / crypts / deaths line. Movable in Edit GUI. The Leap Menu has a "Dungeon map" layout: click a head to leap to that player. Port of quoi! by jcnlk (GPL-3.0), whose scanner and layout come from Odin by odtheking (BSD 3-Clause): see `features/dungeons/qmap/`. |
| Auto Close Chest (`autoclosechest`) | Dungeons | Closes dungeon secret chests the moment they open; the secret still counts and the menu never shows. Port of quoi! by jcnlk, GPL-3.0: see `features/autoclosechest/LICENSE-GPL-3.0.txt`. |
| Gyro Overlay (`gyro`) | Dungeons | While holding a Gyrokinetic Wand, draws Gravity Storm's 10-block pull ring on the block you aim at (25 blocks), red with a timer while on cooldown. Colour, opacity, height, width, through-walls. Port of Odin (odtheking), BSD-3-Clause. |
| Secret Waypoints (`secretwaypoints`) | Dungeons | Boxes on the secrets (chests, items, bats, essence, levers, redstone keys) of the room you're in, ticked off as you get them. Port of NoammAddons (Noamm9), CC0-1.0. |
| Dungeon Waypoints (`dungeonwaypoints`) | Dungeons | Your own waypoints in dungeon rooms. Edit waypoints closes the menu: left click a block to add one, right click one for its name, number, colour, on/off or delete, Esc to finish. Saved per room relative to its corner and rotation, so they're on the same blocks every run (boss rooms too). Copy and import share codes (also reads Odin room packs; on 26.3 SecretRoutes and Waypoints module dungeon codes too). Outline, filled outline or filled, any colour. |
| Puzzle Solvers (`puzzlesolvers`) | Dungeons | Blaze order, Three Weirdos, Creeper Beams, Boulder, Quiz (answer + timer, blocks wrong answers), Teleport Maze, Water Board (lever order and timings), Tic Tac Toe, Ice Path, Ice Fill, and the F5 Livid finder. Each on its own toggle. Port of NoammAddons (Noamm9), CC0-1.0. |
| Terminal Solvers (`terminalsolvers`) | Dungeons | Full NoammAddons terminal solver: custom terminal menu (scale, gaps, slot styles, colours), hovered and drop-key clicks, first click delay, break timeout, custom sounds, optional Auto Terminal with click orders and Melody skip, Fake InvWalk HUD, and the Terminal Simulator (`/termsim`). Port of NoammAddons (Noamm9), CC0-1.0. |
| F7 Devices (`f7devices`) | Dungeons | F7 device solvers in one module, each with its own toggle and settings. Simon Says: button order, SS skip support, wrong click blocking, stage HUD, break / restart alerts. Arrow Align: clicks left on each frame, wrong click blocking. Lights Device: hides useless levers, highlights unlit ones, optional triggerbot. I4 Solver: highlights the emerald to shoot, done blocks and a predicted next block, with a done title. Ports of NoammAddons (Noamm9, CC0-1.0) and quoi! (jcnlk, GPL-3.0: see `features/quoi/LICENSE-GPL-3.0.txt`). |
| Auto I4 (`autoi4`) | Dungeons | Fully automated F7 4th device: aims and shoots the emeralds (plus a predicted next one), rod/mask swap, leaps out when done, optional Last Breath debuff. Turns your camera and clicks for you: **may be bannable**, off by default. Port of NoammAddons (Noamm9, CC0-1.0). |
| Maxor Crystals (`maxorcrystals`) | Dungeons | Crystal spawn timer, placement time with a PB, and a place reminder bubble. Port of NoammAddons (Noamm9), CC0-1.0. |
| F7 Titles (`f7titles`) | Dungeons | F7 crystal, wither stun / death, lightning and terminal / device / lever titles as bubble notifications, plus a lightning timer. Port of NoammAddons (Noamm9), CC0-1.0. |
| Terminal Waypoints (`terminalwaypoints`) | Dungeons | Highlights inactive terminals in your Goldor section, with a label and a flash on click. Port of NoammAddons (Noamm9), CC0-1.0. |
| Splits (`splits`) | Dungeons | Run splits for blood, portal and each boss phase, with server tick times and a run done bubble. Port of quoi! by jcnlk, GPL-3.0: see `features/quoi/LICENSE-GPL-3.0.txt`. |
| Tick Timers (`ticktimers`) | Dungeons | Death tick (clear), Maxor start, Storm pad, Goldor start and Goldor death tick timers. Port of quoi! by jcnlk, GPL-3.0. |
| Clicked Secrets (`clickedsecrets`) | Dungeons | Box and chime on every secret you collect (chests, levers, essence, items, bats), red box when the chest is locked. |
| Dungeon Recap (`dungeonrecap`) | Dungeons | Chat summary after a run: rooms each player cleared (hover for names), puzzles, deaths, your secrets and the team's, new best room times and time lost to lag. |
| Sack Refill (`sackrefill`) | Dungeons | Refills pearls, leaps, superboom and jerries from your sacks (`/gfs`) when they run low in a dungeon. Only items you brought. |
| Architect Draft (`architectdraft`) | Dungeons | Gets an Architect's First Draft from your sacks when you fail a puzzle. |
| Spirit Bow Highlight (`spiritbow`) | Dungeons | F4/M4: box, tracer and alert when the Spirit Bow drops. |
| Hide Witherborn (`hidewitherborn`) | Dungeons | Hides the small wither from wither armor. |
| Blood Camp Helper (`bloodcamp`) | Dungeons | Where and when each blood mob lands, a kill timer and Kill Mobs title, and a highlight on the mobs. Flight values and head textures from NoammAddons (GPL-3.0) and Odin (BSD-3-Clause). |
| Score Calculator (`scorecalculator`) | Dungeons | Live dungeon score with breakdown, secrets needed for 300, and 270 / 300 bubbles. Port of quoi! by jcnlk, GPL-3.0. |
| Rag Axe Timer (`ragaxetimer`) | Dungeons | Ragnarock Axe cast, buff and cooldown timer with start, end and cancel bubbles. |
| Mask Timers (`masktimers`) | Dungeons | Bonzo's Mask, Spirit Mask and Phoenix cooldowns with proc and ready bubbles. Idea from wabisabi. |
| Party Finder Helper (`partyfinderhelper`) | Dungeons | Missing class letters and level requirement on each party, members coloured by class level and a Missing list in tooltips, highlights parties that need your class. Port of NoammAddons (Noamm9), CC0-1.0. |
| Party Finder Overlay (`partyfinderoverlay`) | Dungeons | Shows Hypixel's dungeon Party Finder as cards with floor, classes, requirement and note. Hover a party for its full note and members. Filters for parties that need your class or that you can join. Member stats need your own Hypixel API key. |
| Party Queue Display (`partyqueuedisplay`) | Dungeons | HUD with your group's classes, levels and missing classes while it's queued. |
| Party Join Profile (`partyjoinprofile`) | Dungeons | Mini profile when someone joins your group: class, S / S+ times, magical power, secrets, armor and hotbar (stats need a Hypixel API key: `/vibe hypixelkey <key>`). |
| Party Requirements (`partyrequirements`) | Dungeons | While you lead, kicks joiners below the floor's class level, Catacombs level, S+ time, secrets, magical power or item requirements. Optional duplicate class kick. Never kicks someone whose stats couldn't be loaded. |
| Party Blacklist (`partyblacklist`) | Dungeons | Kicks blacklisted players when they join your group and warns you when you join theirs. `/vibe blacklist add <name> [reason]`, `remove`, `list`. |
| Big Hitboxes (`bighitboxes`) | Dungeons | Bigger click hitboxes for levers, buttons and mushrooms (and optionally essence and redstone key skulls), with lever and button size sliders. Collision doesn't change. |
| Big Party Names (`bigpartynames`) | Dungeons | Your dungeon party's names, big and through walls, the same size on screen at any distance, with their class above and health below. Size, class, health, class colours, distance and boss-only options. |
| Position Messages (`positionmessages`) | Dungeons | Sends a party message once per run when you reach a saved spot in a boss room. `/vibe posmsg add <message>`, `remove <number>`, `list`. |
| Skyblock Kick (`skyblockkick`) | Misc | Countdown until you can rejoin SkyBlock after a kick, plus a warp cooldown timer. |
| Screen Stretch (`screenstretch`) | Visual | Stretched resolution in game: 4:3, 5:4, 5:3, 16:10 or custom. Optionally keeps mod HUDs in place when the resolution or aspect ratio changes. |
| Chat Tweaks (`chattweaks`) | Misc | Hides useless Hypixel messages (NoammAddons' list), repeated blank lines and your own regex hiders, and shows Explosive Shot damage per hit. Port of NoammAddons (Noamm9), CC0-1.0. |
| Pack Disabler (`packdisabler`) | Misc | Skips Hypixel's forced SkyBlock resource pack (tells the server it loaded) so joining is faster and your own packs stay in charge. Items keep their classic vanilla look and head textures; the SkyBlock pack is mounted quietly at the bottom so nothing shows missing. Keep the SkyBlock look for chosen items. Port of PackDisabler (Noamm9), CC0-1.0; item table from the NotEnoughUpdates repo. |

Keybinds for all modules are in Controls > Vibe Addons.

## Layout
- `com.vibeaddons.core.ui` - `VibeScreen` (shared look for every settings screen), `VibeMenuScreen` (main menu), `Draw`.
- `com.vibeaddons.core.update` - self-updater.
- `com.vibeaddons.core` - feature system: `Feature`, `Category`, `FeatureManager`, `FeatureConfig` (on/off state in `config/vibeaddons/features.json`).
- `com.vibeaddons.features.<id>` - one package per feature.
- `com.vibeaddons.mixin.<id>` - that feature's mixins (listed in `vibeaddons.mixins.json`).

Adding a feature: make a `Feature` subclass in its own package, register it in `VibeAddons.onInitializeClient`, check `isEnabled()` in its hooks, and give it a settings screen that extends `VibeScreen`. It shows up in `/vibe` automatically.

## License
Copyright (C) 2025-2026 nug. Licensed under the GNU GPL v3.0 only, with extra terms reserving the Vibe Addons name and branding: see [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE). Forks, copies and AI-made reproductions must stay open source under GPL-3.0, credit Vibe Addons, and use a different name. The author does not consent to AI training on this code. Versions up to 1.34.19 were CC0-1.0. Third-party code keeps its own licenses: see [THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt).
