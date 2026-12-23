# Changelog

## 2.3

Release per Minecraft 26.4 (`26.4` e patch `26.4.x`), compatibile con Eldrich Surge 2.3.

- **Port Minecraft 26.4**: Loom 1.20.1, Fabric API 0.169.3+26.4, Kotlin 2.5.0, Gradle 9.9.4.
- **Progressione incantamenti**: progressione multi-tab degli incantamenti e overhaul del progressive enchanting e del combattimento.
- **Albero delle abilità nativo**: sostituisce Puffish Skills; sblocchi basati su prove (trial).
- **Costo XP**: curva logaritmica del costo in livelli nel `XpCostCalculator`.
- **Pulizia**: rimossi i JAR di rilascio dal repository (ora in `jar/`), rimossa una mod id errata da `suggests`.

## 2.0.0

- **Eldrich Surge 2.0.0 Compatibility**: Verified and aligned with Eldrich Surge 2.0.0's `EnchLibIntegration` and `EnchLibMobCategories` API calls.
- **Performance Optimization**: Added in-memory caching in `GlobalConfigIO` for `AvailableEnch` and `EnchantmentsDetails`, eliminating repeated disk reads and JSON5 parsing during gameplay.
- **Improved Config GUI**: Reorganized Cloth Config into divided tabs (`Available`, `Max Levels`, `Rarity`, `Tables`, `Villagers`, `Items`, `Incompatibilities`, `Mobs`, `Gameplay`) and grouped enchantments and mobs by mod namespace.
- **Mod Ecosystem Compatibility**: Verified compatibility with Mod Menu, Cloth Config, YACL v3, Visual Workbench, and XPlus AutoFish.

## 1.8.0

- Integrated Axes as Weapons feature natively (`AxesAreWeaponsConfig`):
  - Axes lose only 1 point of durability when attacking entities (just like swords), eliminating the default mining-tool penalty of 2 durability.
  - Axes now accept sword enchantments (e.g. Looting, Fire Aspect, Knockback, Sharpness, Smite, Bane of Arthropods, Sweeping Edge, and all modded sword enchantments) both in the Enchanting Table and in the Anvil with books.
  - Added `/gameset axesarewepons <true|false>` (also `/gameset axesareweapons <true|false>`) command and dedicated Mod Menu configuration pages (Cloth Config and YACL) to toggle the feature on/off.
- Added configurable tree felling and chopping system (`TreeCutHandler`):
  - Sneak with any axe above wooden tier (stone, iron, gold, diamond, netherite, modded non-wooden) on tree logs to activate.
  - Dedicated `/gameset treecut <off|fell|chop>` command and Mod Menu configuration screens (Cloth Config and YACL).
  - `fell` mode: single log cut with the tree column/structure falling log by log into place.
  - `chop` mode: breaks the whole connected tree (logs and leaves), respecting durability safeguards.
  - Creative mode: sneaking with a valid axe always chops the whole tree.
  - Automatic Eldritch Surge integration: when Eldritch Surge is present, sneaking with a proper axe automatically fells trees without enchantment, and seamlessly upgrades to whole-tree chop when enchanted with Lumberjack (`eldrich-surge:lumberjack`).
- Complete overhaul and update of vanilla mob categorization (`MobCategory.config`) for all 90 living entities up to Minecraft snapshot 26.4 (including `creaking`, `breeze`, `bogged`, `armadillo`, `nautilus`, `zombie_nautilus`, `camel_husk`, `parched`, `happy_ghast`, `sulfur_cube`, `copper_golem`, `giant`).
- Added support for new geographical and habitat mob categories (`surface`, `underground`, `aquatic`, `aerial`, `nether`, `end`, `arid`, `cold`).
- Standardized mob identifiers with explicit `minecraft:<id>` registry paths for robust matching across vanilla and modded entities.
- Synchronized default mob categories with Eldritch Surge 1.8.0.

## 1.7.0

- Added per-enchantment villager trade settings, with separate controls for enchanted books and enchanted items in both Cloth Config and YACL.
- Enchantments tagged `minecraft:curse` are excluded from new villager offers by default, including vanilla, modded, and datapack enchantments. Individual overrides can allow them again.
- Trade settings are saved per world and use the existing server-authoritative configuration synchronization. Globally disabled enchantments remain excluded.
- Existing configurations automatically use the tag-based defaults; resetting trade settings restores those defaults.
- Newly generated offers containing an excluded enchantment are skipped as a whole. Existing offers and purchased items are unchanged; enabling an enchantment does not add it to trade generation pools.
- Added builds for Minecraft 26.3 and 26.4 Snapshot 7. The snapshot build uses Fabric API 0.165.4+26.4 and Fabric Loader 0.20.0.

## 1.6.1

- Follow-up release for Minecraft 26.3 with the current command parsing, enchantment application, and inventory synchronization fixes.

## 1.6.0

- Enchantment commands now resolve unqualified IDs against the live registry, including unique modded enchantments.
- Namespaced autocomplete suggestions are quoted so command parsing accepts them reliably.
- Applying and removing enchantments now synchronizes inventory changes to the client.
- Failures while applying or removing enchantments are recorded in the log for easier diagnosis.
