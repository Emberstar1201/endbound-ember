# Endbound Ember

<p align="center">
  <img src="src/main/resources/logo_mod.png" alt="Endbound Ember Logo" width="100%">
</p>

<p align="center">
  <a href="README.md"><img src="https://img.shields.io/badge/%E4%B8%AD%E6%96%87%E7%89%88-%E5%88%87%E6%8D%A2-2ea44f?style=for-the-badge" alt="中文版"></a>
  <a href="README_EN.md"><img src="https://img.shields.io/badge/English-Current-0969da?style=for-the-badge" alt="English"></a>
</p>

<p align="center">
  <img src="src/main/resources/icon_mod.png" alt="Endbound Ember Mod Icon" width="128">
</p>

Endbound Ember is a vanilla-expansion mod for Minecraft 1.21.1 NeoForge and the official remake of Enchant-expansion.

**Current version: 1.4.3 beta 3.0 (public beta)** | **Mod icon:** `icon_mod.png` | **In-game menu banner:** `logo_mod.png`

## 📦 Public Beta and Release Status

> **1.4.3 beta 3.0 is now open for public testing. Feedback is welcome.**
>
> - Development and source updates continue throughout the beta.
> - Use the public test JAR and restart after updating. Multiplayer clients and servers should use the same version.
> - Content, balance, animations and compatibility may still change; this is not a stable release.
> - Please include the version, reproduction steps, logs and relevant mod or shader information in bug reports.

Independent meteors and meteor showers appear on clear Overworld nights, with separate configuration, cooldowns and `/embermeteor` admin commands. Inspired by the MIT-licensed Celestria and Stellar View designs, they mix swift white-blue streaks, longer cyan trails and rare warm fireballs with tiny visual fragments. Waves contain 4–8 staggered meteors by default (configurable, up to 12), with a shared falling direction for the night and meteors spread across a wide area of the surrounding sky. Appearance and timing are server-synchronized. Meteors coexist with special moons and use the standard particle pipeline for shader compatibility, without terrain damage or loot. See [meteor documentation and credits (Chinese)](docs/METEORS.md).

All 109 Xingying ruin diaries are expanded: 12 core entries now have six pages and the other 97 have four, with dated headings and follow-up travel notes. Previously collected books update when they enter the player's inventory or are picked up, preserving collection progress. Books stored in chests update after being taken out.

New: Xingying blessing maids support optional YSM hair and clothing physics. A loaded local original Xingying pack takes priority, preserving its outfits and Z-key wheel. Otherwise the mod exports and uses `config/yes_steve_model/custom/endbound_ember_xingying.zip`, whose controls cover the bundled older model's expressions, stockings, shoes, ears and tail, not outfits exclusive to newer packs. The owner requests selection through TLM's native server-synchronized process, respecting its model-change permission. Existing Xingying maids are eligible; other manually selected models are preserved. Without YSM, loaded assets or a compatible interface, Gecko remains the fallback. The adapter targets YSM 2.6.5; in-game physics and wheel behavior still need verification.

### New in beta 3.0

- Zombie Girl camps: updated the base design and added a `_1` variant, selected with equal 50% weight for new camps. Both share population, loot, farmland protection and terrain handling. Existing camps are preserved.
- Celestial effects: seven special moons plus independent meteor showers with varied appearances, staggered waves, server synchronization and Complementary compatibility.
- Endbound Book: removed the lunar category in favor of the standalone guide; fixed LF control glyphs in witch diary pages.
- Companion interaction: affection-stage memories and daily gifts remain available. Eligible gifts go to the owner's inventory first, then a nearby chest if needed, with an item and storage-location notification.

### Updating and Trying the Beta

- Requires Minecraft **1.21.1 / NeoForge**. Back up existing worlds before updating; look in previously unexplored areas for the updated camps and their variant.
- `maximumMeteorsPerWave` now defaults to 8, with a maximum of 12. Existing configuration values are preserved; an older value of 3 does not automatically become 8.
- Administrators can check lunar events with `/embermoon status` and test showers with `/embermeteor start`. Observe meteors outdoors on a clear night.
- See the [meteor guide](docs/METEORS.md) and [lunar guide](docs/LUNAR_EVENTS.md) for Complementary compatibility details. Other shader packs and TaCZ night-vision scopes still need separate verification.

## ⚠️ Special Notice

<span style="color:orange">**🎮 This mod modifies some vanilla mechanics** (player movement feel, enchantment growth, combat values, etc.), so the experience is not exactly vanilla.</span>

<span style="color:orange">**🏃 Challenge / speedrun players:** please go through the config files item by item before starting a run, and turn off whatever you don't want.</span>

<span style="color:orange">**🤷 If someone calls you a cheater because you skipped the config… well, that's really not my problem~**</span>

<span style="color:orange">**😴 Why is it like this?** Because I'm too lazy to install a pile of extra mods, so I bundled every mechanic I wanted into this one. 🧩</span>

> **Multiplayer server warning:** This mod changes and adds vanilla mechanics, including movement, block placement, combat, enchantments and trading. Server anti-cheat systems may flag these changes and issue warnings, kicks or bans. Members and assistant admins should check the server rules and test cautiously only in an environment where the mod is permitted. The server staff's rules take precedence.

### 1.4.0 → 1.4.3 beta 3.0 Cumulative Changes (Public Beta)

These are the main changes since the 1.4.0 test build last documented in this README. Intermediate versions are grouped together; the original 1.4.0 notes remain below.

### Lunar Events

**Lunar event design credit:** Thanks to **Corgi Taco (CorgiTaco) and the Enhanced Celestials contributors**. The Blood, Harvest, Blue and super-series events draw on the gameplay design of [Enhanced Celestials](https://github.com/CorgiTaco-MC/Enhanced-Celestials) and are independently implemented here. The upstream code is licensed under LGPL-3.0; its code, art and audio are not copied or bundled with this feature. This acknowledgement does not imply upstream involvement, endorsement or maintenance. See [third-party notices](THIRD-PARTY-NOTICES.md).

Lunar event gameplay remains available, but the Lunar Events category has been removed from the Endbound Book. Effects, occurrence rules, configuration and test commands are documented below and in the detailed guide.

| Moon | Default effects |
| --- | --- |
| Blood | 2.25x natural monster capacity; sleep cannot skip the night by default. |
| Harvest | 2x eligible mature-crop produce. |
| Blue | Luck I, 2x XP, 0.5x anvil/enchanting level consumption, 1.5x horizontal beacon range. |
| Super | Approximately 2x moon diameter; surface slime spawning in more Overworld areas. |
| Super Blood | Giant red moon; 4.5x natural monster capacity; no skipping by sleep by default. |
| Super Harvest | Giant golden moon; 4x eligible mature-crop produce. |
| Super Blue | Giant cyan moon; Luck V, 4x XP, 0.25x level consumption, 2x horizontal beacon range. |

All super variants have approximately twice the ordinary moon diameter, naturally occur only on full moons, and share a minimum 20-world-day cooldown. All special events also share a 4-day cooldown. Super bonuses replace ordinary bonuses. Paid level fees round up to at least 1; enchanting requirements, power and lapis costs are unchanged. Server configuration can adjust defaults. See the [detailed guide](docs/LUNAR_EVENTS.md).

1.4.3 beta 3.0 is a public beta.

> Lunar events now include Super Blood, Super Harvest and Super Blue Moons, with stronger effects and approximately twice the visible moon diameter, including the existing Complementary adapter. See the [lunar event guide](docs/LUNAR_EVENTS.md).

> This test build removes Drowned Girls, their spawns and their separate spawn egg. Legacy entities and eggs migrate to Zombie Girls and their egg. Already cured Human Girls retain their identity and diary history. Combat, inventory, affection and daily gifts remain available for Zombie Girls and Human Girls. Drowned Girl mentions in older changelog entries describe previous versions.

> This version includes standalone Blood, Harvest, Blue and Super Moon events with no additional dependencies. See the [lunar event guide (Chinese)](docs/LUNAR_EVENTS.md) for configuration and administrator test commands. This version is available for public testing.

#### Companion Combat AI Rework

- Natural following: companions accelerate and sprint across larger gaps, then slow down near their owner. They stop around 2.25 blocks away and resume beyond 3.5 blocks to reduce jitter and pushing. Paths update periodically; safe teleporting remains for excessive distance or prolonged separation.
- Eating visuals: zombie and human girls show vanilla-style hand-to-mouth motion, chewing, food particles and sounds after idle inventory eating or owner feeding. Duration follows the food's use time. Food still heals 8 health immediately; automatic meals wait for the current animation to finish. Combat, sleep or weapon use interrupts the pose. Weapons and off-hand ammunition stay in their real slots; visual food is never added to inventory.

- Taming food has changed. Zombie girls now require raw meat, including modded items in the common `c:foods/raw_meat` item tag. Rotten flesh still heals tamed girls but can no longer tame them. Human girls accept vanilla or modded items that provide food properties.

- Zombie girls and human girls now share targeting rules inspired by Touhou Little Maid's attack task. They acquire the nearest visible hostile. Neutral creatures become targets for self-defense or assistance with the owner's combat. Players, companion girls, maids, pets, and NPCs remain protected.
- One combat controller handles melee, bows, crossbows, tridents, and TaCZ guns, including pursuit, weapon changes, lost visibility, and cleanup. Companions abandon persistently hidden or unreachable targets and briefly delay retries. Following companions and camp guards respect the owner's combat area and camp boundaries respectively.
- Ranged companions check their firing line, try safe lateral movement around friendly blockers, and may switch to a closer eligible enemy blocking the shot. Stay orders and sleep stop active combat.
- Fixed reserve-arrow detection and ammunition consumption for crossbows. Offhand items can supply arrows and gun ammunition, and human girls now register ammunition pickup behavior. Corrected high-speed bow trajectory compensation and added recovery from orphaned reload states.

#### Xingying, Witch Diaries, and Blessing

- The Stardust Halo gains the passive Void Echo. Effective attacks deal an additional 10% of their damage before the target's reductions as Void damage, so a 100-damage attack adds 10 Void damage. It supports players and companions with halo-passive support, retaining the original attacker's damage credit. Fully blocked or canceled hits, Void bonus damage, and Void Erasure do not trigger another echo. Damage events and target-specific protections still apply, and the original attack's hurt cooldown is preserved.

- Added an embedded model renderer for the Stardust Witch, refined animations and YSM halo rendering, and added constellation lines to the eight-pointed halo.
- Expanded witch and reunion dialogue with pagination, a free-will topic, and further Starsea Anchoring presentation.
- Diary entries now match the actual explored structure, including supported vanilla and modded structures. Eligible structure chests have a 35% chance to contain the matching diary; reused loot tables alone do not determine its origin.
- Added a Witch Diaries archive to the Endbound Book. Only collected entries appear, and records remain after the physical books are lost. Legacy diaries migrate using their known entry identities.
- Twelve distinct diaries satisfy the diary requirement for the witch's blessing without requiring expansion-mod entries. With Touhou Little Maid installed and the dialogue conditions met, players can claim Xingying's Soul Charm, containing a maid with the Xingying model and a Stardust Halo.
- The Xingying maid's model and animations are now handled by Touhou Little Maid's native Gecko animation system. An embedded model pack is prepared automatically at startup, so walking, running, sitting, swimming and other states use the maid's native state machine instead of this mod taking over the maid renderer. Blinking, expressions, clothing visibility and ear motion are mapped to native parallel animation slots; hair and tail effects that depend on YSM-specific physics functions are not enabled yet and will be adapted later.

#### Talents and Starting Points

- Added the server option `talentWebInitialPoints` (default 20, range 0–1000000). The center node starts active for free; other nodes cost 5 points each. Set this to 0 to start with only the center node.
- Edit `serverconfig/endbound_ember-server.toml` in the world directory while the world or server is stopped. Points are granted only at first initialization. Saved totals are preserved, and respawning or creating or switching loadouts does not grant them again.
- Adjusted combat combos and gathering talents. Treasure now rolls for a rare bonus when opening a naturally generated loot chest: 10% base chance, guaranteed on the fifth chest without a proc. Rewards go into the chest first and drop beside it if full.
- The Gathering capstone's extra drops are restricted to ores and mature crops, excluding duplication of block items to reduce place-and-break reward loops.

#### Anahita Combat

- Reduced passive damage reduction and health recovery while increasing damage on some active attacks and shortening some attack intervals.
- Reworked danmaku into rings with side openings and traversable fan patterns, with directions locked for each warning wave, updated sword-qi visuals, and clearer wave feedback.
- Added an escape maneuver after consecutive hits. Rounds containing the fifth discipline end with a brief paralysis window that pauses attacks, disciplines, and recovery. Updated the Endbound Book's combat descriptions.

#### Free Camera, HUD, and Other Fixes

- Added a rebindable F6 free camera with independent movement, smooth acceleration, and a smooth return to the player view.
- Reworked the FPS / debug HUD, refined frame-rate and hardware information, and improved minimap compatibility and related screen details.
- Added a server option controlling whether undead girls count toward the vanilla mob cap, and corrected targeting and reinforcement behavior.
- Adjusted the Life Halo's food protection implementation while retaining protection against food and saturation loss.

### 1.4.0 beta-1.0 Changelog

- **Talent Web:** Combat, Survival, Gathering, and Exploration each have a straight main path, with more space between the redesigned diagonal branches. Each loadout can unlock up to two capstones. The Combat, Survival, and Gathering capstones are balanced by a bonus damage cap, a cooldown, and a limit on extra drops, respectively.
- **Last Stand:** This former advancement is now the Exploration capstone. Iron Bones stores up to eight dashes, restores one charge every five seconds, and extends dash range to 22.5 blocks on the ground and 45 in the air.
- **Companion integrations:** Endbound Ember now requires Timeless and Classics Zero (TaCZ) 1.2.0-hotfix2 or newer. Launching without TaCZ or Curios is blocked by NeoForge. Equip a gun in a companion's main-hand slot and put matching ammo in her backpack so she can shoot and reload automatically. With Create installed, use the backpack screen to assign her to a nearby hand crank.
- **Tax-Free Anvil:** Combining and repairing still cost experience levels, but the vanilla “Too Expensive!” cutoff no longer blocks the operation. The default cap is 30 levels per operation and can be changed in the server config with `anvilMaxLevelCost`.
- **Villager restocking:** Better Villager Trading keeps faster restocking without replacing the entire vanilla restock check, reducing the chance of mod conflicts.

#### Companion GUI and Disenchantment Table

- The companion backpack is redesigned to a 176×251 layout with INVENTORY / FOLLOW / CONFIG tabs at the bottom. Follow, stay, configuration, renaming, and hand-crank assignment controls move into this screen, and the old G-key panel is removed.
- The disenchantment-table GUI and paginated interactions are rebuilt following EnchantmentCustomTable, while keeping this mod's own block ID, model, textures, and recipes. The GUI background and paginated merge / split / export interactions follow the upstream MIT license; original attribution is in THIRD-PARTY-NOTICES.md.

#### Optional Inventory Profiles Next Integration

- When IPN is installed, the companion backpack is auto-detected as a sortable container: IPN's sort buttons appear in the top-right, and the "Move all to container" button is automatically relocated from the edge of the player backpack to beneath the top-right button row so it no longer covers item slots.
- The Follow and Config tabs automatically hide all IPN widgets to prevent accidental interaction; they reappear when switching back to the Inventory tab.
- The companion's six equipment slots (helmet, chestplate, leggings, boots, main hand, off hand) are excluded from sorting — sort, sort-by-row, sort-by-column, and bulk-move never touch equipment.
- No hard dependency is introduced; when IPN is absent, Endbound Ember never loads any IPN classes.

#### Undead Girl Spawning Rework

- New server options: `undeadGirlNaturalSpawnEnabled` toggles wild replenishment spawning, `undeadGirlSpawnIntervalTicks` sets the check interval (default 200 ticks), and `undeadGirlMaxNearby` caps wild girls within 96 blocks of a player (default 8; set to 0 to disable).
- Replenishment runs in the Overworld only and rotates through one player per check, spreading the cost on multiplayer servers. Candidates are limited to already-loaded chunks, so height queries never trigger synchronous chunk loading.
- Zombie girls and drowned girls spawn under separate half-caps to stay balanced. Wild girls farther than 96 blocks from every player are removed, using the same radius for counting and cleanup so distant populations do not pile up; cleanup scans only loaded entities instead of a wide area.

#### Camp Generation Improvements

- Camps no longer require a completely flat footprint: the corner height-difference check is removed (corner biome and water checks remain, keeping camps out of oceans, rivers, and steep mountains), and beard_thin terrain adaptation blends the surrounding terrain into the camp.
- The camp template sits lower and its foundation is extended downward with dirt (up to 32 blocks) until it meets solid world terrain, both during world generation and when placed in an existing world, so camps no longer float on slopes. Buried template air and structure blocks no longer hollow out the foundation or leave holes at the surface.

#### Ironclad Frame Feel

- Post-dash coast is now an exponential decay (×0.85 per tick) instead of dropping to about half speed in the very first tick. A dash that reaches its distance now glides naturally for roughly 8–10 blocks before settling back into normal movement.

#### Stardust Halo Active Skill: Void Erasure

- With the Stardust Halo equipped, press Numpad 4 (default, rebindable) to cast. A spherical void domain with a default radius of 8 blocks opens centered on the entity or block hit within 32 blocks of the crosshair, lasting 60 seconds with a 60-second cooldown; casting again first settles the previous domain.
- The domain deals a default 2.0 Void erosion damage per tick (about 40 per second) that bypasses armor, resistance, Resistance potions, vanilla damage immunity, and the empowered Ender Dragon's crystal resonance reduction, while still respecting damage events and other reductions. Projectiles entering the domain are consumed.
- Targets inside are pulled toward the center by 0.55 blocks per tick (the Gravity Black Hole pulls at 0.25). The caster, all undead girls (wild, tamed, and subclasses such as drowned girls), Anahita, and creative/spectator players are unaffected.
- Erosion accumulates from the health and absorption actually lost, then settles one final hit when the domain ends (default multiplier 1.0; accumulation caps at 5× the caster's maximum health, and a final hit cannot exceed 80% of the target's maximum health). Setting the final multiplier to 0 disables only the final hit, not the collapse animation.
- Radius, duration, cooldown, erosion per tick, and final multiplier can be adjusted in the common config with `stardustHaloVoidRadius`, `stardustHaloVoidDuration`, `stardustHaloVoidCooldown`, `stardustHaloVoidDps`, and `stardustHaloVoidFinalMultiplier`.
- Rendered client-side with the ritual vector pipeline: multiple counter-rotating ground seal rings, and a spherical star mist built from the ritual's wide, low-opacity haze bands wrapped around the dome. The core reuses the Gravity Black Hole's dark sphere with its lens post-processing, surrounded by two counter-rotating accretion bands, orbital star shards and pulsing star glints drawn on the ritual vector layer. At the end the domain gathers into a single point and bursts outward as a spherical shock shell, radial rays, and a full-sphere scatter of star shards; all players see it in multiplayer.

> Historical 1.4.0 test status: the TaCZ integration and IPN compatibility layer compiled but had not yet been tested in-game. The current 1.4.3 beta 3.0 build is open for public testing.

### 1.3.3 Changelog

#### L2 Hostility Integration

- Added the Illumination Sonnet. Loot-eligible mobs with the Ragnarok trait can drop it when killed; obtaining it unlocks its advancement.
- Right-click while holding the Sonnet to open the rules screen. Use the slider to cap mob levels, or suppress and restore individual traits. Hover over a trait action to see what it changes. Rules apply to the entire world and only operators can change them in multiplayer. Raising the cap does not raise mob levels by itself.
- Added Level Exploitation, a weapon enchantment with five levels that lowers the target's current L2 Hostility level on hit. Upgraded Sword of the Free Will hits, certain Dawn Break arrows, and attacks while wearing designated halos, amulets, or Dawn armor can strip traits and drop their symbols.
- Put trait symbols in a tamed zombie girl's backpack to grant her those traits. Her trait display updates when symbols are added or removed. Duplicate symbols do not stack, and suppressed traits have no effect.

> This integration supports L2 Hostility 3.0.18. L2 Hostility is optional and is not required to play Endbound Ember.

#### Halos, Amulets, and the Endbound Book

- The Stardust Halo, Life Halo, Time Halo, Dawn Amulet, and Anahita's Amulet now grant immunity to harmful status effects from vanilla Minecraft and L2 Hostility.
- Each halo has its own entry in the book's Items category, hidden until the player has obtained the halo and completed its associated advancement. Obtaining the Life Halo unlocks the new advancement “The Meaning of Life: Finale.” The Time and Stardust halos use their existing associated advancements.
- Added a guide to obtaining and using the Illumination Sonnet. Story passages now show the crossover through what characters encounter, while the item entries explain the mechanics.

#### Compatibility Fix

- Fixed a dedicated-server error caused by loading the client-side screen for Anahita's pre-duel sonnet.

### 1.3.1–1.3.2 Changelog

#### Dawn and Dawn's Judgment Enhancements

- The Dawn enchantment now supports ranged weapons such as bows and crossbows. Dawn's Judgment also gains the ranged scatter skill.
- With full energy, the next eligible shot consumes the energy and activates scatter for 5 minutes. Each shot during this period fires 4 additional scatter arrows.
- Each scatter arrow deals independent area damage without also stacking its own direct-hit damage.
- Dawn's melee sweeping range is increased by 200%.

#### Repeatable Church Coordinate Lookup

- The initial south-entrance notification is retained. Sneak-right-click while holding the Dawn Amulet to look up the coordinates again, even after leaving and rejoining a server.
- Sneak-right-clicking the upgraded Anahita amulet also privately reports the church coordinates while opening the discipline screen, without replacing its existing controls.
- The Dawn Amulet chapter of the Endbound Book now includes a clickable lookup link. Each request reads the current server world's saved coordinates, works after rejoining, and is also available to existing players.
- Added `/endbound_ember church`, a player lookup command requiring no administrator permissions. Appropriate messages are shown if the church is still generating or generation has failed.

#### Encouragement and Combat Fixes

- Expanded Encouragement: Fourteen Lines. Right-clicking Anahita opens a screen where you can choose up to 4 buffs before the duel, or start without any.
- The fourteen lines correspond to the fourteen disciplines, providing movement speed, attack speed, projectile defense, absorption, lifesteal and damage-reduction piercing.
- Line XIV, "Hymn of Humanity", provides Eternal Spark II; a higher enchantment level on the weapon takes precedence.
- Fixed armor and damage reduction excessively suppressing damage when Anahita and HIM attack each other.
- Fixed girls being unable to deal supporting damage to Anahita during a valid challenge, while retaining protection outside valid challenges.

#### Anvil and Guide Fixes

- Fixed Better Anvil Mechanics failing to remove the "Too Expensive!" restriction. Combining, repairing and enchanting now work at costs of 40 levels or more, provided the player has enough experience.
- Fixed the client display to show the actual level cost instead of "Too Expensive!". Normal experience checks and costs remain, and free renaming is unchanged.
- These anvil fixes use the existing `anvilMechanicsEnabled` option, enabled by default. In multiplayer, update both the client and server and keep this setting consistent.
- Updated the relevant guide content in Simplified Chinese, Traditional Chinese, Hong Kong Traditional Chinese and English.

### 1.3.0 Changelog

#### Saintess Anahita and the Church

- A 52×45×52 church now generates in the Overworld at least 1600 blocks from world spawn; Saintess Anahita resides inside, with no spawn egg or ritual required.
- After obtaining or holding the Dawn Amulet, you receive the coordinates of the church's south entrance; if the church is still generating, the message is delivered once generation completes.
- Right-click Anahita to begin a duel after a 50-tick preparation. Creative and Spectator players cannot challenge her, and only one challenger is accepted at a time.
- Anahita has 2750 health, 50 armor, a 40-block follow range, 60% damage reduction and a 150 single-hit damage cap. She restores 100 health every 20 ticks; the amount is halved while the challenger wears the Dawn Amulet or Anahita Firstlight Liddell.
- Combat: melee within 4 blocks (about every 24 ticks), bow shots within 24 blocks (30-tick charge, 50-tick cooldown, 10 damage per arrow), a 15-tick charged Sword Qi (18 damage, 30-block range, 140-tick cooldown), and a shockwave triggered within 6 blocks (30-tick warning, 10-block radius, 160-tick cooldown). Below 50% health she becomes empowered.
- Sword Qi only targets the challenger and does not hit other players; the shockwave also hits the challenger's tamed creatures inside its radius.
- After the first victory, right-click Anahita again to claim the Sword of the Free Will and 300,000 experience, unlocking the "Passing the Torch" advancement.

#### The Fourteen Disciplines

- Each round selects 2 or 3 disciplines at random without duplicates, with a 25% chance to enable all 14 at once. All active disciplines take effect together and end together. An all-14 round lasts 120 ticks; a normal round uses the longest duration among its disciplines.
- Wearing the Stardust Halo or standing inside the 4-block field of a landed Quartz Cross grants immunity to all disciplines; Anahita's normal attacks still apply.
- Up to 3 Quartz Crosses exist at once. They fall from the sky, project a protective field, and replenish every 300 ticks. Anahita warns for 30 ticks before destroying one (100-tick cooldown).
- Rotations normally change when the full round ends. Only II, III, VIII and XIII can participate in an early rotation, and every active discipline must meet its condition.
- The fourteen disciplines:
  - I The Silent Prelude: current enemy movement speed -20%.
  - II Rhyme Out of Balance: current enemy attack speed -35%.
  - III The Belated Echo: incoming projectile damage -30%.
  - IV The Unclaimed Verse: after a 30-tick charge, fires 3 dawn arrows every 8 ticks (damage input 10).
  - V Peace Be with You: eligible enemies cannot harm the discipline holder; when Anahita uses it, players cannot effectively attack her.
  - VI Line Break: using a non-blocking item continuously for about 10 ticks is forcibly interrupted.
  - VII The Weighty Pause: current enemy movement speed -25% (stacks with I) and jump strength -100%.
  - VIII Refrain: after 3 consecutive hits of the same damage type from one enemy, further damage of that type is reduced by 35%.
  - IX The Blank Page: an enemy strafing to the same side for 20 ticks leaves a mark; after 30 ticks Anahita teleports 2–5 blocks beside it (once per round).
  - X A Gift in Rhyme: counters a normal melee hit after a 30-tick warning, dealing 12 base damage within 4 blocks; 60-tick cooldown.
  - XI Reading in Reverse: the portion of a single hit above 35 damage is halved before other defenses apply.
  - XII Silent Punctuation: lightning marks appear under enemies within 12 blocks; after 30 ticks they deal 12 base damage in a 2-block radius (±2 vertically), at most twice per round.
  - XIII The Unfulfilled Wish: a 60-point pool each round absorbs 25% of each resolved hit.
  - XIV The Finale Never Falls: own movement speed +20%, increased to +35% at or below 25% health.

#### Encouragement: Fourteen Lines

- Right-clicking Anahita now opens the Fourteen Lines screen; choose up to 4 buffs before the duel begins (you may also start with none).
- Each line answers one discipline at roughly half its strength, covering movement, attack speed, projectile defense, absorption, lifesteal and damage-reduction piercing.
- Line XIV "Hymn of Humanity": treated as Eternal Spark II (5% max health) and ignores Anahita's damage reduction; the first trigger reduces her max health by that amount instead, once. A higher weapon enchantment level is used if present.

#### Anahita Amulet: Discipline Wheel

- The amulet gains the fourteen-discipline wheel: press U by default (rebindable), or sneak and right-click while holding the amulet.
- Players use a fixed selection. NPCs (girls and maids) have a 10% chance per equipment session to enable all 14 disciplines, otherwise 1–3 random disciplines.
- Disciplines persist across rounds; at the end of a full round the pool, counters and adaptations reset together. Changing the selection or briefly unequipping does not refresh the current round's ledger.
- Other players, Anahita, allies and tamed animals are unaffected; disciplines pause while a player challenges Anahita.

#### Life Halo

- Adds the head accessory "Life Halo", also equippable in the halo Curios slot; girls and Touhou Little Maid maids can wear it too.
- Obtained through a display-pedestal ritual: a Life Star at the center, any flowers at the corners, enchanted golden apples at the edge midpoints, and the Life Star's 7×7 natural-block base rules. The item appears at tick 520 of the 600-tick ritual.
- Passives:
  - Breath of Life: +180 maximum health (200 for a standard player), restoring 1 health every 8 ticks. Maximum health and base regeneration do not stack with the Life Star.
  - Living Truce: creatures no longer target the wearer unprovoked, but still retaliate when attacked.
  - Unending Vitality: hunger and saturation are not consumed.
  - Wings of Freedom: creative-style flight, with no underwater or airborne mining penalties and no slowdowns.
  - Life's Sanctuary: immune to harmful status effects and Judgement Thunder; Ragnarok cannot seal equipment, and Myriad Lord cannot steal this halo.
- Active skills (default keypad 4 / 5, independently rebindable):
  - Morning Dew Revival: heals creatures within 16 blocks for 10 seconds, storing excess healing as dew. At 250+ dew, recast to deal damage, up to 500. Cooldown: 60 seconds.
  - Forbidden Nectar of Life: records your tamed creatures' deaths while worn, keeping the latest 100 echoes. Select an echo, channel for 5 seconds and spend 80 health to revive it. Cooldown: 120 seconds; dropped items are not restored.
- Adds the Life Halo HUD and echo list: dew storage, cooldowns, channel progress and paginated echo selection.

#### Enchanting Refresh and Preview

- The three enchanting rows gain "↻ refresh" and "> direction" buttons.
- Refresh rerolls that row's candidates: up to 3 times per row in the same enchanting cycle (reset after a successful enchant). Each refresh costs an extra 1 experience level and 1 lapis lazuli, adjustable or disableable in the server config.
- The direction button switches candidate direction for free; Creative mode has unlimited refreshes.
- The feature is shown only while "better enchanting table mechanics" (`betterLuckEnchantment`) is enabled.

#### Eternal Spark Rework

- Eternal Spark enchanted books can now be applied through an anvil to swords, axes, tridents and maces, no longer limited to the Sword of the Free Will.
- The first hit only puts an overhead mark on the target and deals no extra damage. After that, any weapon used by the mark's owner (including unenchanted weapons) triggers the original effect: 2% / 5% / 10% of maximum health as void damage based on the mark's level.
- When the mark's owner kills a marked target, the ember ring spreads the mark within a 7-block horizontal radius (a 14-block-diameter circle, ±7 blocks vertically). The attacker, tamed creatures, and wild or tamed Touhou Little Maid maids are excluded.
- Adds an overhead mark icon; it is re-sent when the entity re-enters view, on login or on respawn.

#### Other Mechanics and Fixes

- Adds the "Classic Bar" HUD (`classicBarEnabled`, on by default): replaces health, absorption, armor, hunger, air and mount health with bars. `classicBarShowValues` shows numeric values, and `classicBarYOffset` moves the bars up by 0–200 GUI pixels.
- Adds an elytra steering bank effect (`elytraRollEnabled`, on by default), tilting the camera and player model together.
- Offhand attacks now use the actual offhand weapon for the damage source, so enchantments and damage types no longer incorrectly follow the main hand. Dual wielding remains controlled by `dualWieldEnabled`, triggered by V by default or by right-clicking while both hands hold the same weapon.
- Adds Carry On compatibility: an empty-handed carry request takes priority over opening a girl's backpack.
- Iris compatibility: black-hole rendering is skipped during the shadow pass to reduce artifacts under shaders.
- Girl improvements: they can open doors; ranged weapon checks are unified at 16 blocks (18 for tridents), and they can use the Dawn Break bow with dawn arrows, automatically receiving its default enchantments and repairs while holding it; babies spawned from spawn eggs receive one of 19 random skins; fleeing now requires being hit within the last 100 ticks, within 10 blocks and in line of sight.
- Experience Gift now applies correctly when a girl kills with the Dawn Break bow, without requiring the nearest-player hit check.
- Boss music expansion: adds an Anahita-exclusive track. Both boss fights support importing custom OGG files under `config/endbound_ember/boss_music` and `anahita_boss_music` and selecting a track. Starting boss music pauses the player's own playlist track and resumes it from the same position after combat; a track paused manually by the player is not resumed automatically.
- Removes flour, wet fried flour, dry fried flour and all related recipes.
- Removes the Mother Wither Skull and Wither Empowerment implementations.

### 1.2.2 Release Changelog

#### Display-Pedestal Rituals and Magic Circles

- The Ocean Star and Void Star are now obtained through display-pedestal rituals, replacing their workbench recipes. Guidebook entries in all four languages include ritual instructions and base layouts.
- The Ocean Star uses a 7×7 prismarine base (prismarine, prismarine bricks, dark prismarine, sea lanterns and their stairs and slabs), with a conduit at the center, prismarine shards at the corners and nautilus shells at the edge midpoints.
- The Void Star uses a 7×7 end stone base, with a chorus fruit at the center, obsidian at the corners and ender pearls at the edge midpoints.
- Both rituals last 360 ticks (18 seconds), produce the item at tick 280 (14 seconds) and cost no experience.
- The Stardust Halo and Life Star share an eight-pointed star circle surrounded by three layers of broken arcs. The Life Star uses dark green and light green, retaining the vine-and-leaf patterns in all eight directions and its floating leaf crown.
- The Life Star now follows the Stardust Halo's timing: 600 ticks (30 seconds) in total, contraction beginning at tick 320 (16 seconds), item creation at tick 520 (26 seconds), then 4 seconds of afterglow.
- The Ocean Star uses blue-cyan ripples, the Void Star deep-purple counter-rotating orbits, the Dawn Amulet warm golden dawn rays, and the Anahita Amulet lilac stardust interwoven with dawn gold. Converging particles match each theme.

#### High-Resolution Assets

- The high-resolution option now covers every existing 64×64 item icon: Life Star, End Star, Ocean Star, Starlight Star and Dawn Arrow.
- These icons share the existing `highResolutionFlameParticles` setting with the high-resolution flame particles, Accelerator Torch and Dawn Arrow entity textures. The option remains off by default, preserving the original textures when disabled.
- Configuration descriptions are updated in Simplified Chinese, Traditional Chinese, Hong Kong Traditional Chinese and English.

#### Story, Hidden Clues and Advancements

- The Story category adds four fragments: "The Daylight Between Two Seconds", "The Knot Without an Answer", "The Crown Without a Throne" and "Passing the Flame", revealing the time turbulence, the stardust cord bracelet and the halos through a traveler's experiences.
- Clues to the Anahita Amulet's ritual materials are woven into "Passing the Flame" instead of listing the ritual steps directly in the item guide.
- Obtaining the Anahita Firstlight Liddell unlocks the "Passing the Torch" advancement.

### 1.2.1 Changelog

#### Chain Mining

- Press the grave/tilde key to toggle chain mining; hold `Shift` and scroll the mouse wheel to cycle modes.
- Includes Vein, Tunnel, Stair Up, Stair Down and Farming modes. The server revalidates chain targets and processes up to 64 extra blocks.
- Farming mode can till an 8×8 area from the clicked position and plant seeds across connected farmland.
- The client previews the blocks affected by the current chain action with an outline colored `#F0F8FF`.

#### Starlight Star

- When held, placed in the offhand, or equipped in a Curios slot, grants Night Vision and 20% movement speed in areas with maximum local brightness ≤14.
- Night Vision and the movement speed bonus remain for 8 minutes after leaving the qualifying conditions or unequipping the star.
- Doubles experience from mob kills.

#### Wind Ripple Made Innate

- Removes the Wind Ripple enchantment and its enchanted-book sources. The land and water movement bonus is now a global built-in feature controlled by `windRippleEnabled` (enabled by default).
- Speed values match the former enchantment; turning the option off restores vanilla speed exactly.

#### Multi-Jump Polish

- Air-jump charges are now authoritative on the server. Each request carries an increasing sequence number so a late confirmation cannot overwrite a newer prediction, fixing both eaten and extra jumps during rapid input.
- Charges refill on landing, respawn and dimension changes; duplicate or same-tick requests are ignored.
- Air jumps no longer clear fall distance, so a jump from a greater height still deals fall damage.
- Successful air jumps broadcast cloud particles and a sweep sound from the server; the client prediction stays silent.
- While multi-jump is enabled it takes precedence over bunny-hop so the two mechanics never compete for the same input; eligibility checks and jump power now live in one shared rule set.

#### Other Fixes and Mechanics

- Adds `zombieGirlNaturalSpawnMaxY` (default 100) to limit natural zombie-girl spawns, keeping them out of high-altitude farms.
- Guide book entries in all four languages no longer list Wind Ripple as an enchantment conflicting with Depth Strider.
- Fixes the ignored local-tool directory pattern in `.gitignore`.
- Renders the black-hole sphere with a standard translucent entity material for shader compatibility and adds its display name, "Black Hole".
- Ironclad Frame has a longer dash while flying in Creative mode. Existing configurable features such as zoom, moving light, sword blocking, enchanting-table changes, and villager trading remain available.

#### Bedrock Bridging Restored

- Restores Bedrock-style midair bridging. The `bedrockBridgingEnabled` common-config option is enabled by default and can be turned off.
- While holding a block in the main hand and pressing the vanilla use key, if the crosshair is not targeting a block, the game walks the block positions along the view direction, finds an attachable block face, and places the held block through the vanilla placement path.
- A short cooldown follows each successful attempt to prevent one held input from consuming blocks continuously. Normal block survival and item-consumption rules still apply.
- Ported and adapted from Bridging Mod 2.7.0 (branch `ver/1.21.1`), used under the MIT License. Original copyright: `Copyright (c) 2023 Will Scully`. See [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) for the source, scope of changes, and full license text.

#### Accelerator Torch

- Adds a crafting recipe. The common config can enable or disable the torch and adjust its effect radius and speed multiplier; the multiplier advances the original recipe time, so a 30-second recipe takes about 15 seconds at 2x or 7.5 seconds at 4x (20 TPS).
- Speeds random ticks, campfire cooking, and modded work blocks that use standard server-side block entity ticks. Machines based on absolute time or independent schedulers need separate compatibility, so not every modded machine is guaranteed to accelerate.
- Can be placed upright on the ground or mounted on any of the four horizontal walls. It is removed when its support is broken, following torch behavior.
- Uses a dedicated flame particle, so vanilla fire is unaffected. Item, block, and particle textures can be edited independently.

#### Ironclad Frame Improvements

- Completing the “Last Stand” advancement unlocks the upgrade and grants 10,000 experience. The ability can store up to three charges and restores one charge every 5 seconds.
- Post-dash invulnerability is extended to 20 ticks. An airborne release buffer reduces the abrupt loss of horizontal control at the end of a dash.
- Dash distance is increased to 16 blocks while flying in Creative mode; other states retain the normal dash distance.

#### Enchantment and Combat Adjustments

- Dawn uses non-linear damage scaling to reduce runaway high-level damage and one-hit kills.
- Stasis Pierce reduces hurt resistance for any living entity rather than only Herobrine.
- Up to five Undead Pillars can exist at once and are resummoned over the course of the fight. The locator particle is less persistent to reduce visual clutter.
- The real Herobrine glows during the clone phase, and the Myriad Lord no longer steals Dawn armor.
- The Herobrine altar no longer blocks summoning based on structure or material checks; interacting with its altar core can summon the boss.

#### Tool Classes and Silk Touch

- Pedestals are assigned to pickaxe or axe mining categories by material: stone, brick, ore, snow brick, ice brick, and concrete variants use pickaxes; wood, bamboo, and hyphae variants use axes.
- Glass slabs, stairs, vertical slabs, and panes require Silk Touch to drop themselves. Non-glass wood and stone vertical slabs retain their normal axe or pickaxe category.

### Current Additional Mechanics

- **Chain mining**: Vein, Tunnel, Stair Up/Down and Farming modes; toggle with the grave/tilde key, cycle with Shift+scroll, up to 64 extra blocks.
- **Starlight Star**: grants Night Vision and 20% movement speed at maximum local brightness ≤14; both remain for 8 minutes after conditions end, and mob-kill XP is doubled.
- **Anahita boss**: an auto-generated church; right-click the Saintess to duel; choose up to 4 Fourteen Lines buffs before the fight, then face 2–3 or all 14 disciplines per round with Quartz Cross shelter; a Sword of the Free Will plus 300,000 XP on victory.
- **Life Halo**: active in the head or halo slot; +180 maximum health, unending vitality, creative flight, living truce and life's sanctuary; Morning Dew healing/burst and Nectar revival.
- **Stardust Halo — Void Erasure**: with the halo equipped, press Numpad 4 (rebindable) to open a spherical void domain that pulls targets, consumes projectiles, and deals erosion that bypasses armor, resistance, damage immunity and the empowered Ender Dragon's crystal reduction. When it ends, accumulated actual damage settles as a final hit and the domain bursts outward in a sphere; radius, duration, cooldown, damage and final multiplier are configurable.
- **Enchanting table improvements**: improved enchantment candidates with previews; each row can refresh candidates for experience and lapis and switch direction for free; configurable maximum enchantments and refresh count.
- **Classic Bar**: bar-style health, absorption, armor, hunger, air and mount health, with optional values and adjustable height.
- **Enchantment compatibility**: adjusted compatibility between selected weapons and enchantments.
- **Villager trading**: permanent discounts, rare Fool villagers, automatic and faster restocking, and profession reset changes.
- **Anvil improvements**: free renaming, no too-expensive limit, and reduced anvil damage.
- **Sword blocking**: right-click blocking, damage reduction, perfect parry bar reset, and deflection of incoming arrows.
- **Movement mechanics**: Wind Ripple (innate land and water speed), momentum glide, bunny hop, multi-jump, better air control, Bedrock-style midair bridging, and wall jump. The new mechanics have separate config switches; the wall-jump key is rebindable.
- **Zoom and moving light**: hold C to zoom (rebindable); light-emitting blocks provide moving light when held.
- **Built-in Ironclad Frame**: dash on R by default (rebindable), with a 5-second cooldown and immunity while dashing. Hitting mobs deals kinetic impact, and the dash leaves residual momentum plus a Kinetic Release window.
- **Mob and world additions**: girls assist in defense, and the Time Turbulence biome is added.

## 1.2.0 (Historical)

> This historical release focused on quality-of-life and mechanic polish: enchantment compatibility, villager trading, anvil improvements, plus sword blocking, movement feel, zoom and moving light. All of the following mechanics are **enabled by default** and can each be disabled in the config file.

### Enchantment Compatibility

- Tridents can receive Sharpness, Smite and Bane of Arthropods.
- Swords can receive Impaling.
- Bows can receive Multishot and Quick Charge.

### Better Villager Trading (`betterVillagerTrading`, on by default)

- **Permanent discounts**: after winning a raid or a zombie siege, villager prices permanently drop by 20%, stacking up to 80% off.
- **Fool villagers**: a very rare naturally spawning villager (reusing the vanilla nitwit model) with extremely generous trades, such as 1 dirt for 7 emeralds, 1 iron ingot for 1 diamond, 8 apples for 1 enchanted golden apple, or a diamond chestplate with Protection IV.
- **Fool restocking**: fools automatically restock to full every 1–2 in-game days, with no conditions attached.
- **Faster restocking**: normal villagers restock faster overall.
- **Better job switching**: if your standing with a villager is below Master, breaking its workstation (with no other workstation of the same type nearby) turns it back into an unemployed villager, clearing its level and resetting its profession.

### Better Anvil Mechanics (`anvilMechanicsEnabled`, on by default)

- Renaming items costs no experience.
- Tax-free anvil: the "Too Expensive!" limit is removed, and the maximum level required for one operation is set by the server config `anvilMaxLevelCost` (default 30). If the cost exceeds that value, both the displayed cost and the amount charged are capped to it.
- Anvil damage chance after use is greatly reduced (about 5% of the original chance).

### Disenchantment Table

- A regular enchanted item produces one enchanted book containing all of its enchantments; claiming it clears the input item's enchantments and consumes one plain book.
- A multi-enchanted book is processed one enchantment at a time: the output contains the remaining enchantments, while the input becomes a book containing only the removed enchantment. Enchanted books need at least two enchantments to be accepted.
- Each operation costs 25 experience points (free in Creative mode) and uses no lapis lazuli. The experience rules and repair-cost reset can be adjusted in the mod config.
- Legacy results from the former 27 output slots are migrated to a separate recovery queue and can be claimed one by one; new disenchanting is blocked until the queue is empty.

### Sword Right-Click Blocking (`swordBlockingEnabled`, on by default)

- Hold right-click with a sword to enter a blocking stance, reducing frontal damage by 60% (you take 40% of the original damage).
- A blocking bar HUD shows the current blocking state.

### Player Movement Mechanics (`movementTweaksEnabled` master switch, on by default)

- **Momentum glide** (`movementMomentumGlide`): after releasing the movement keys while sprinting, or after landing from a jump, horizontal speed is preserved and gradually decays.
- **Bunny hop** (`movementBunnyHop`): pressing jump just before touching the ground while falling launches another jump immediately, keeping most horizontal speed.
- **Better air control** (`movementAirControl`): directional input in mid-air turns the movement direction more smoothly.

### Other Improvements

- **Zoom** (`zoomEnabled`, on by default): hold the zoom key (default C, rebindable in Controls) to narrow your field of view.
- **Moving light** (`movingLightEnabled`, on by default): holding a torch, glowstone or another light-emitting block lights up the ground around your feet, and goes out when you move away.
- **Girls assist in defense**: all three girls (Zombie Girl, Drowned Girl, Human Girl) actively attack illagers and help players defend against raids, whether tamed or not.
- **Time Turbulence biome**: adds a Time Turbulence dimension biome and re-attaches the biome during chunk loading so the map shows the correct dimension name.

## 1.1.0

### Herobrine

#### Summoning

- No natural spawning, no spawn egg and no structure generation; it can only be summoned through a ritual.
- Ritual layout: place 1 Nether Star on the central display pedestal, plus 1 Nether Star on each of the four diagonal pedestals (5 in total), and the entire area directly beneath all 5 pedestals must be Nether-themed blocks.
- The ritual lasts 300 ticks; at tick 240 (about 12 seconds) it consumes the 5 Nether Stars and summons Herobrine.
- Base stats: 1500 health, 24 armor, 15 attack damage, 0.3 movement speed, 0.5 knockback resistance, 64 block follow range.
- It does not despawn on Peaceful difficulty, nor is it removed for being too far away.

#### Title Phases (10 Tiers)

- Each 10% of maximum health lost (150 points) advances one tier, and it **never goes back down**; the boss bar name shows the current title.
- Order: Undead Lord → Thunder Lord → Plague Lord → Flesh Glutton → Legion Lord → Phantom Wraith → Arrow Marshal → Undying Grudge → Bane of Dawn → Myriad Lord.
- Only players within 10 chunks can see the white boss bar; leaving the range removes the bar and its associated debuffs.

#### Detailed Effects of the Ten Titles

1. **Undead Lord** (starting title)
   - The base phase: only Herobrine's base mechanics plus 20% title damage reduction.
   - Regenerates 10 health every 25 ticks; summons 2–3 undead elites every 10 seconds, up to 8 nearby.
   - Undead elites wear full diamond armor with Protection III and Unbreaking II; skeletons carry Power IV, Punch II bows, zombies carry Sharpness III diamond swords.

2. **Thunder Lord**
   - Judgement Thunder interval is shortened to 70% of the base interval.
   - Lightning damage is increased to 7.
   - Players struck by lightning receive a brief Slowness effect.
   - The base thunder mark, duration and summoning mechanics are unchanged.

3. **Plague Lord**
   - Judgement Thunder is removed entirely and replaced by Wither for 60 ticks applied to players inside the boss bar range every 120 ticks.
   - Healing received by players is reduced by 15%.
   - Both the Wither and the healing reduction skip players carrying the Dawn Amulet or this mod's halos.

4. **Flesh Glutton**
   - Undead regeneration interval is shortened from 25 to 15 ticks, still restoring 10 health each time.
   - Each successful undead elite summon applies Weakness for 60 ticks to players inside the boss bar range.
   - Summon count and the nearby elite cap remain 2–3 and 8.

5. **Legion Lord**
   - Each wave summons 4–5 undead elites, and the nearby cap rises to 12.
   - When an undead elite dies, it leaves a 60-tick wraith zone within 4 blocks of its death position, granting Slowness I to players inside.
   - Each nearby living undead elite makes Herobrine restore an extra 25 health per regeneration and shortens the interval by 5 ticks.

6. **Phantom Wraith**
   - Movement speed increases to 1.4× the base value.
   - Teleports next to the target (about 8 blocks away) every 100 ticks (5 seconds).
   - Players within 4 blocks of the arrival point receive Blindness for 30 ticks.
   - The teleport keeps the original soul particles and enderman teleport sound, and never truly despawns the boss.

7. **Arrow Marshal**
   - Each volley fires 14 arrows, and the gap between volleys shortens to 20 ticks.
   - Players hit by special arrows cannot sprint for 40 ticks.
   - Arrow base damage remains 8, and shots lead the target based on movement speed and distance.

8. **Undying Grudge**
   - Triggers only once per fight.
   - Instead of dying to lethal damage, health is locked at 1 and 25% of maximum health (375) is restored immediately.
   - On trigger, players inside the boss bar range receive Darkness for 100 ticks.
   - This health lock does not block void damage; Smite still bypasses Herobrine's damage reduction normally.

9. **Bane of Dawn**
   - Deals 1.2× damage to players holding the Sword of the Free Will, wearing the Dawn Amulet, or using dawn-related equipment.
   - The bonus only applies to qualifying players and does not change damage against anyone else.
   - All other title parameters return to that phase's base values.

10. **Myriad Lord** (final title)
    - Combines all effects of the previous 9 titles and further strengthens them: title damage reduction rises to 25%, summon cap +2 (14), regeneration interval reduced by another 3 ticks, thunder interval multiplier multiplied by another 0.8, volley size +2 (16 arrows), movement speed multiplier +0.1 (1.5× total).
    - Healing reduction rises to 25%; Judgement Thunder and the Plague Lord's Wither aura are both retained.
    - At combat start it plunders the four armor pieces, End Star and Life Star from players inside the boss bar range (including matching items in curio slots).
    - Plundered items are never lost permanently: after Herobrine dies, a chest is buried at a safe spot below the death point and the items are returned; anything that does not fit is dropped on the ground.
    - Sophisticated Backpacks items, the Stardust Halo, Time Halo and Dawn Amulet are always protected; other items can be whitelisted via the `herobrinePlunderProtected` config.

#### Combat Behavior

- **Melee**: switches to melee within 4 blocks, swings within 3 blocks, about 1 second between swings, 15 damage.
- **Arrow volleys**: fires alternately beyond 4.5 blocks, one arrow every 2 ticks, 10 arrows per volley with a 30-tick gap between volleys; arrow base damage 8, leading the target's movement. Arrow Marshal fires 14 arrows and Myriad Lord 16.
- **Ranged positioning**: keeps 7–20 blocks of distance, circles sideways and periodically reverses direction.
- **Judgement Thunder**: players inside the boss bar are continuously marked for about 10 minutes, struck every 200 / 150 / 40 ticks depending on difficulty for 5 damage by default; Thunder Lord deals 0.7× damage and adds Slowness, while Plague Lord disables the lightning and uses a Wither aura instead.
- **Undead call**: summons 2–3 fully diamond-geared undead elites every 10 seconds, up to 8 within 24 blocks; Flesh Glutton adds Weakness, Legion Lord summons 4–5 with a cap of 12, Myriad Lord caps at 14.
- **Teleport (Phantom Wraith)**: teleports next to the target every 5 seconds, blinding nearby players for 30 ticks.
- **Wraith zone (Legion Lord)**: dying elites slow players around them.

#### Special Mechanics

- **Damage reduction**: 40% base + 20% from the title (25% for Myriad Lord), for 60% / 65% total; void damage and Smite damage ignore this reduction.
- **Single-hit damage cap of 150**, unless the attacker holds the Sword of the Free Will or wears the Dawn Amulet.
- **Smite**: each level additionally delays regeneration by 75 ticks (up to level 12).
- **Undead regeneration**: restores 10 health every 25 ticks by default, faster with more nearby elites (15 ticks for Flesh Glutton, 12 for Myriad Lord).
- **Undying Grudge**: once per fight, locks health at 1 on lethal damage, then restores 25% of maximum health and blinds all players.
- **Bane of Dawn**: 1.2× damage against players with the Dawn Amulet or dawn enchantments.
- **Arrow Marshal**: hit players cannot sprint for a short time.
- **Myriad Lord**: at combat start, plunders four armor pieces, the End Star and the Life Star from spectating players (including curio slots); after defeat it buries a chest below the death point to return them. Sophisticated Backpacks items, the Stardust Halo, Time Halo and Dawn Amulet are always protected, and other items can be whitelisted via the `herobrinePlunderProtected` config.

#### Drops and Rewards

- 16–32 diamonds, 32–64 Netherite Ingots, 1 Eternal Totem (affected by `doMobLoot`; the main-hand weapon does not drop).
- 150000 experience points, dropped in batches of 500 over 80 ticks.
- A roughly 9-second death animation plays after the kill.

## 1.0.0

### Mobs

- Added Zombie Girl.
- Added Drowned Girl.
- Added Human Girl.
- Zombie Girl and Drowned Girl use the Alex/slim player model and 64×64 two-layer skins.
- Supports `zombie_girl.png` and `zombie_girl_1.png` through `zombie_girl_19.png`.
- Supports `human_girl.png` and `human_girl_1.png` through `human_girl_19.png`.
- Baby variants use the same numbered skins.

### Combat and Behavior

- Zombie Girl and Drowned Girl are undead creatures and keep the extra damage relationship with the Smite enchantment.
- They do not attack players, friendly mobs, villagers or their own kind.
- They have increased health, attack damage and movement speed.
- They can fight with melee weapons, bows, crossbows and tridents.
- Bows consume arrows from the companion backpack and can recover missed arrows during combat.
- Drowned Girl can sink and swim underwater and tries to reach the surface depending on the environment.
- Wild individuals wander on their own when no enemies are around.
- At low health they may flee from damage sources not caused by players.

### Taming, Backpack and Equipment

- Zombie girls and drowned girls require raw meat for taming, including vanilla and modded items in the common `c:foods/raw_meat` item tag. Rotten flesh still heals tamed girls but can no longer tame them.
- Human girls accept any vanilla or modded item that provides food properties for taming.
- After taming, right-click to open the companion backpack.
- Provides 6 equipment slots and 64 slots of companion storage.
- The first four equipment slots correspond to helmet, chestplate, leggings and boots.
- Equipment grants vanilla attributes and enchantment effects but is not rendered on the entity model.
- Drowned Girl spawns holding a trident.

### Curing and Infection

- Right-clicking a Zombie Girl or Drowned Girl with the Life Star starts the curing process.
- The curing process includes zombie villager curing sounds, green particles and a white smoke particle stage.
- On completion it turns into a Human Girl, keeping the matching skin number, owner, equipment and backpack.
- A Human Girl that is hit by undead mobs and drops to half health or below becomes infected again.
- A Human Girl cured from a Drowned Girl turns back into a Drowned Girl when infected.

### Spawning

- Zombie Girl and Drowned Girl have their own respawn logic around nearby players.
- Respawning is limited to the area around players, with a population cap and distant cleanup to prevent unlimited accumulation and lag.
- Special respawning is also allowed on Peaceful difficulty.
- Zombie Girl can still spawn in high-light areas.

## Texture Placement

Place entity textures in:

```text
src/main/resources/assets/endbound_ember/textures/entity/
```

Place item textures in:

```text
src/main/resources/assets/endbound_ember/textures/item/
```

## Development Environment

- Minecraft 1.21.1
- NeoForge 21.1.268
- Java 21
- Gradle Wrapper

## License

This project's code is licensed under the GNU General Public License v3.0 (GPLv3). The full license text is in [LICENSE](LICENSE).

### Art Assets

Project-authored art assets explicitly covered by this release, including block textures and models, item textures and icons, and GUI assets, are licensed under **Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (CC BY-NC-SA 4.0)**. Reuse is limited to noncommercial purposes and requires credit, a license link, and an indication of changes. Share adaptations under the same or a compatible license. See [LICENSE-ASSETS](LICENSE-ASSETS) for the full terms. Rights previously granted under CC BY 4.0 are unaffected. Upstream Dis-Enchanting-Table GUI and block textures remain under the Unlicense described in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES.md).

Suggested attribution format:

```text
Endbound Ember art assets by Emberstar, licensed under CC BY-NC-SA 4.0.
License: https://creativecommons.org/licenses/by-nc-sa/4.0/
Source: https://github.com/Emberstar1201/endbound-ember
```

Notes:

- The license above only covers art assets created for this project.
- Assets provided by third parties (for example the Zombie Girl skin, provided by Wildcanyon) remain the property of their original authors and are outside this license; please obtain permission from the original author before use.
- For audio, entity skins and other assets without an explicit statement, please contact the author to confirm licensing.

Minecraft, NeoForge and their related assets belong to their respective rights holders. This project does not claim ownership of Mojang's or NeoForged's trademarks or official assets.

### Third-Party Open-Source Components

The companion combat AI references and adapts the attack tasks and gun-combat flow of **Touhou Little Maid**. Thanks to tartaric_acid (TartaricAcid) and the contributors. The referenced version is `1.5.3-neoforge+mc1.21.1`, whose upstream code is licensed under MIT. The original notice, `Copyright (c) 2019-2024 tartaric_acid, for the code part`, and the reference and adaptation scope are documented in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES.md#touhou-little-maid车万女仆). The unchanged upstream license is bundled in the JAR at `META-INF/licenses/TouhouLittleMaid-MIT.txt`. Upstream art assets remain subject to their separately stated licenses. [Upstream source](https://github.com/TartaricAcid/TouhouLittleMaid)

The disenchantment table retains attribution to **Dis-Enchanting-Table** (Cursee Development, Minecraft 1.21.1 branch, Unlicense), including its short-table top and side textures. The current GUI assets and paginated merging, splitting and export interactions are adapted from **EnchantmentCustomTable** (River Quinn / HatanoKawa, declared MIT). The upstream license text and its MDK-template scope caveat are preserved in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES.md).

The rendering approach and physical behavior of the Stardust Halo are based on **Halo Mod** (by Azusa_Ke, MIT License, <https://github.com/AzusaKe/Halo>). As required by the MIT License, the original copyright notice and full license text are in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES.md).

The placement-assist logic for Bedrock-style bridging is ported and adapted from **Bridging Mod** (by Will Scully / CG360, MIT License, <https://github.com/squeeglii/BridgingMod>, version 2.7.0 on the `ver/1.21.1` branch). As required by the MIT License, the original copyright notice and full license text are in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES.md).

<span style="color:red">**⚠️ WARNING (Disclaimer): The Zombie Girl's hurt sound is EXTREMELY embarrassing. Do NOT play it out loud in public! If you really want to play, please wear headphones!**</span>

<span style="color:orange">**⚠️ Audio Warning: The bell sounds in this mod have a lingering resonance effect. When wearing headphones, it may cause potential hearing damage. Please adjust the volume appropriately.**</span>

<span style="color:red">**⚠️ Elytra Steering Visual Warning: This mod adds a synchronized camera and player-model banking visual effect when steering left and right during elytra gliding. This may trigger dizziness, nausea, vomiting or other discomfort in people with vestibular sensitivity or a history of motion sickness or 3D-sickness. If you experience any adverse reaction, please stop playing immediately and disable this feature (config key: `elytraRollEnabled`, enabled by default).**</span>

## Connect With Me

- 📺 **Bilibili**: submissions are welcome on my personal page: <https://b23.tv/6agWJVH>
- 💖 **Afdian support** (if this helped you, a little support is appreciated):
  - Support link: <https://www.ifdian.net/a/Emberstar>
  - Afdian homepage: <https://www.ifdian.net/a/Emberstar>

---

## 🙏 Acknowledgements

**Production involvement**: Shasnow

**Open-source thanks**: Azusa_Ke, author of [Halo Mod](https://github.com/AzusaKe/Halo). The rendering approach and physical behavior of the Stardust Halo are based on that project (MIT License); we thank them and retain the original copyright notice.

**Disenchantment table thanks**: Cursee Development, for the implementation reference and GUI/block textures from [Dis-Enchanting-Table](https://github.com/Cursee-Development/Dis-Enchanting-Table/tree/1.21.1). Although the Unlicense does not require attribution, we are glad to acknowledge their work here.

**Hidden lighting thanks**: Thanks to DcZipPL for [Lamps](https://github.com/DcZipPL/lightestlampsmod) (MIT License) and the inspiration for our hidden lighting for builders. We implemented the feature independently without using its code or assets. See the [third-party acknowledgements](THIRD-PARTY-NOTICES.md#lamps).

**Additional thanks**: Wildcanyon, for providing the Zombie Girl skin. [Bilibili page](https://space.bilibili.com/622498204?spm_id_from=333.788.upinfo.head.click)

**Beta testers**: Shixiangye, Shasnow, andan_, 鸿銞

**Sponsors** (in no particular order):

| Sponsor | Amount |
|---------|--------|
| andan_ | ¥23.14 |
| 鸿銞 | ¥15 |
| 。乄夜幽魂。☆ | ¥5 |
| 丝羽珍 | ¥14.5 |
|@我是💩，我写的东西全是？ | ¥5 |
| 拾璃 | ¥9.5 |

**Feedback contributors**: Shasnow, andan_, 鸿銞, Shixiangye

Thanks to the beta group for their feedback and support, and to my friends for their creative ideas.

---

## AI Relay Promotion — Source of Development Models

- AI relay website: <https://rcolaapi.top/sign-up?aff=lp3B/>
- Operator: Zch
- Relay group: **272395232**
