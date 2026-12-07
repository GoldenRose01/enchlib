package goldenrose01.enchlib.skills

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.config.GlobalConfigIO
import goldenrose01.enchlib.utils.EnchLogger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

@OptIn(ExperimentalSerializationApi::class)
object SkillTreeLayoutConfig {
    const val CURRENT_LAYOUT_VERSION = 5
    const val MILESTONE_SKILL_THRESHOLD = 5

    val CATEGORY_ORDER = listOf("general", "weapons", "armor", "bows", "tools", "fusion_altar")

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        allowComments = true
        allowTrailingComma = true
        encodeDefaults = true
    }

    @Serializable
    data class TreeCategorySpec(
        val id: String,
        val title: String,
        val iconItem: String,
        val unlockedByDefault: Boolean,
        val startingPoints: Int = 1,
        val rootId: String,
        val rootTitle: String,
        val rootIconItem: String,
        val rootDescription: String,
        val defaultBackgroundTexture: String = "minecraft:textures/gui/advancements/backgrounds/stone.png"
    )

    @Serializable
    data class SkillNodeSpec(
        val id: String,
        val category: String = "general",
        val title: String,
        val enchantmentId: String? = null,
        val iconItem: String = "minecraft:enchanted_book",
        val maxLevel: Int = 5,
        val x: Int = 0,
        val y: Int = 0,
        val description: String = "",
        val objectiveText: String = "",
        val cost: Int = 1,
        val size: Double = 1.0,
        val parents: List<String> = emptyList(),
        val bridges: List<String> = emptyList()
    )

    @Serializable
    data class TreeLayout(
        val layoutVersion: Int = CURRENT_LAYOUT_VERSION,
        val categories: List<TreeCategorySpec> = defaultCategories(),
        val nodes: List<SkillNodeSpec> = generateAllNodes()
    )

    fun defaultCategories(): List<TreeCategorySpec> = listOf(
        TreeCategorySpec(
            id = "general",
            title = "Generale",
            iconItem = "minecraft:nether_star",
            unlockedByDefault = true,
            startingPoints = 1,
            rootId = "root_general",
            rootTitle = "Origine dell'Incantamento",
            rootIconItem = "minecraft:stick",
            rootDescription = "Centro della progressione. Sblocca i tab Armi, Armature, Archi e Strumenti; raggiungendo 5 skill in un tab sbloccherai la rispettiva Sintonia in Generale."
        ),
        TreeCategorySpec(
            id = "weapons",
            title = "Armi",
            iconItem = "minecraft:diamond_sword",
            unlockedByDefault = false,
            startingPoints = 1,
            rootId = "root_weapons",
            rootTitle = "Maestria Armi",
            rootIconItem = "minecraft:iron_sword",
            rootDescription = "Incantesimi per Spade, Asce, Mazze, Lance e Tridenti."
        ),
        TreeCategorySpec(
            id = "armor",
            title = "Armature",
            iconItem = "minecraft:diamond_chestplate",
            unlockedByDefault = false,
            startingPoints = 1,
            rootId = "root_armor",
            rootTitle = "Maestria Armature",
            rootIconItem = "minecraft:iron_chestplate",
            rootDescription = "Incantesimi per Armature e Scudi, divisi per affinità elementale e bioma."
        ),
        TreeCategorySpec(
            id = "bows",
            title = "Archi & Balestre",
            iconItem = "minecraft:bow",
            unlockedByDefault = false,
            startingPoints = 1,
            rootId = "root_bows",
            rootTitle = "Maestria Archi",
            rootIconItem = "minecraft:bow",
            rootDescription = "Incantesimi per Archi, Balestre e combattimento a distanza."
        ),
        TreeCategorySpec(
            id = "tools",
            title = "Strumenti & Pesca",
            iconItem = "minecraft:diamond_pickaxe",
            unlockedByDefault = false,
            startingPoints = 1,
            rootId = "root_tools",
            rootTitle = "Maestria Strumenti",
            rootIconItem = "minecraft:iron_pickaxe",
            rootDescription = "Incantesimi per Picconi, Pale, Asce da lavoro, Zappe e Canne da Pesca."
        ),
        TreeCategorySpec(
            id = "fusion_altar",
            title = "Altare di Fusione",
            iconItem = "minecraft:respawn_anchor",
            unlockedByDefault = false,
            startingPoints = 1,
            rootId = "root_fusion_altar",
            rootTitle = "Altare di Fusione",
            rootIconItem = "minecraft:respawn_anchor",
            rootDescription = "Incantesimi Leggendari e Fusioni speciali (DeathBreak, Blade of Apocalypse, Star Fate, Gream Reaper)."
        )
    )

    private fun enchNodeId(id: String): String = id.replace(':', '_').replace('-', '_')

    fun generateAllNodes(disabledEnchantments: Set<String> = emptySet()): List<SkillNodeSpec> {
        val result = mutableListOf<SkillNodeSpec>()
        val byId = EnchantmentCatalogMetadata.ALL.associateBy { it.id }
        val bypassCost = EnchLibOverhaulConfig.get().skillTree.bypassObjectiveCost

        fun addEnch(
            enchId: String,
            category: String,
            x: Int,
            y: Int,
            parents: List<String>,
            bridges: List<String> = emptyList(),
            sizeOverride: Double? = null
        ) {
            val entry = byId[enchId] ?: error("Unknown enchantment in SkillTreeLayoutConfig: $enchId")
            val nodeId = enchNodeId(entry.id)
            val isDisabled = disabledEnchantments.contains(entry.id)
            val objSummary = EnchantmentObjectivesConfig.get().objectives[nodeId]?.let {
                EnchantmentObjectivesConfig.formatObjectiveSummary(nodeId)
            } ?: entry.unlockObjective

            result += SkillNodeSpec(
                id = nodeId,
                category = category,
                title = if (isDisabled) "${entry.title} (Gate)" else entry.title,
                enchantmentId = if (isDisabled) null else entry.id,
                iconItem = if (isDisabled) entry.sector.masteryIcon else entry.iconItem,
                maxLevel = entry.maxLevel,
                x = x,
                y = y,
                description = if (isDisabled) "Placeholder Gate (${entry.sector.title})" else "Focus: ${entry.focus} | Livelli: 1 -> ${entry.maxLevel} (sale con l'uso).",
                objectiveText = if (entry.isCurse) "Maledizione opzionale (0 punti)" else "Sblocco (1 pt): $objSummary\nSkip anticipato: $bypassCost Punti Skill",
                cost = if (entry.isCurse) 0 else 1,
                size = sizeOverride ?: if (entry.tier == 3) 1.15 else 1.0,
                parents = parents,
                bridges = bridges
            )
        }

        fun addGate(
            id: String,
            category: String,
            title: String,
            iconItem: String,
            x: Int,
            y: Int,
            description: String,
            objectiveText: String,
            parents: List<String>,
            cost: Int = 1,
            size: Double = 1.25
        ) {
            result += SkillNodeSpec(
                id = id,
                category = category,
                title = title,
                enchantmentId = null,
                iconItem = iconItem,
                maxLevel = 1,
                x = x,
                y = y,
                description = description,
                objectiveText = objectiveText,
                cost = cost,
                size = size,
                parents = parents
            )
        }

        // ==================== TAB 1: GENERAL ====================
        // 4 Tab Unlock Gates from root_general (0, 0)
        addGate(
            id = "unlock_tab_weapons",
            category = "general",
            title = "Sblocca: Armi",
            iconItem = "minecraft:iron_sword",
            x = -150, y = -90,
            description = "Apre il tab dedicato a Spade, Asce, Mazze, Lance e Tridenti.",
            objectiveText = "Costo: 1 Punto Skill",
            parents = listOf("root_general")
        )
        addGate(
            id = "unlock_tab_tools",
            category = "general",
            title = "Sblocca: Strumenti & Pesca",
            iconItem = "minecraft:iron_pickaxe",
            x = 150, y = -90,
            description = "Apre il tab dedicato a Scavo, Raccolta e Pesca.",
            objectiveText = "Costo: 1 Punto Skill",
            parents = listOf("root_general")
        )
        addGate(
            id = "unlock_tab_armor",
            category = "general",
            title = "Sblocca: Armature",
            iconItem = "minecraft:iron_chestplate",
            x = -150, y = 90,
            description = "Apre il tab dedicato a Armature, Scudi e Affinità Elementali.",
            objectiveText = "Costo: 1 Punto Skill",
            parents = listOf("root_general")
        )
        addGate(
            id = "unlock_tab_bows",
            category = "general",
            title = "Sblocca: Archi & Balestre",
            iconItem = "minecraft:bow",
            x = 150, y = 90,
            description = "Apre il tab dedicato a Archi e Balestre.",
            objectiveText = "Costo: 1 Punto Skill",
            parents = listOf("root_general")
        )

        // 4 Cross-tab Milestone Gates (auto-unlocked when reaching MILESTONE_SKILL_THRESHOLD skills in that tab)
        addGate(
            id = "milestone_weapons",
            category = "general",
            title = "Sintonia Bellica",
            iconItem = "minecraft:netherite_sword",
            x = -290, y = -150,
            description = "Si sblocca automaticamente raggiungendo $MILESTONE_SKILL_THRESHOLD skill nel tab Armi.",
            objectiveText = "Richiede $MILESTONE_SKILL_THRESHOLD skill sbloccate in Armi",
            parents = listOf("unlock_tab_weapons"),
            cost = 0
        )
        addGate(
            id = "milestone_tools",
            category = "general",
            title = "Sintonia Mineraria",
            iconItem = "minecraft:netherite_pickaxe",
            x = 290, y = -150,
            description = "Si sblocca automaticamente raggiungendo $MILESTONE_SKILL_THRESHOLD skill nel tab Strumenti.",
            objectiveText = "Richiede $MILESTONE_SKILL_THRESHOLD skill sbloccate in Strumenti",
            parents = listOf("unlock_tab_tools"),
            cost = 0
        )
        addGate(
            id = "milestone_armor",
            category = "general",
            title = "Sintonia Difensiva",
            iconItem = "minecraft:netherite_chestplate",
            x = -290, y = 150,
            description = "Si sblocca automaticamente raggiungendo $MILESTONE_SKILL_THRESHOLD skill nel tab Armature.",
            objectiveText = "Richiede $MILESTONE_SKILL_THRESHOLD skill sbloccate in Armature",
            parents = listOf("unlock_tab_armor"),
            cost = 0
        )
        addGate(
            id = "milestone_bows",
            category = "general",
            title = "Sintonia Balistica",
            iconItem = "minecraft:crossbow",
            x = 290, y = 150,
            description = "Si sblocca automaticamente raggiungendo $MILESTONE_SKILL_THRESHOLD skill nel tab Archi.",
            objectiveText = "Richiede $MILESTONE_SKILL_THRESHOLD skill sbloccate in Archi",
            parents = listOf("unlock_tab_bows"),
            cost = 0
        )

        // Advanced branches gated behind each Milestone
        addEnch("eldrich-surge:ragnarok", "general", -410, -190, listOf("milestone_weapons"))
        addEnch("eldrich-surge:red_moon", "general", -410, -90, listOf("milestone_weapons"))

        addEnch("eldrich-surge:welding", "general", 410, -150, listOf("milestone_tools"))
        addEnch("eldrich-surge:enduring", "general", 520, -200, listOf("eldrich_surge_welding"))
        addEnch("eldrich-surge:trench_spell", "general", 520, -100, listOf("eldrich_surge_welding"))

        addEnch("eldrich-surge:soulbond", "general", -410, 150, listOf("milestone_armor"))
        addEnch("eldrich-surge:vacuum", "general", -520, 150, listOf("eldrich_surge_soulbond"))
        addEnch("eldrich-surge:siphon", "general", -630, 100, listOf("eldrich_surge_vacuum"))
        addEnch("eldrich-surge:refill", "general", -630, 200, listOf("eldrich_surge_vacuum"))
        addEnch("eldrich-surge:cocktail_spell", "general", -410, 250, listOf("eldrich_surge_soulbond"))

        addEnch("eldrich-surge:happy_boost", "general", 410, 150, listOf("milestone_bows"))
        addEnch("eldrich-surge:engine", "general", 520, 100, listOf("eldrich_surge_happy_boost"))
        addEnch("eldrich-surge:storm_spell", "general", 520, 200, listOf("eldrich_surge_happy_boost"))

        // Early general & curses (Top & Bottom vertical axis)
        addEnch("minecraft:unbreaking", "general", 0, -110, listOf("root_general"))
        addEnch("eldrich-surge:magnetic", "general", 0, -210, listOf("minecraft_unbreaking"))
        addEnch("minecraft:vanishing_curse", "general", -80, -290, listOf("eldrich_surge_magnetic"))
        addEnch("eldrich-surge:curse_of_fragility", "general", 0, -310, listOf("eldrich_surge_magnetic"))
        addEnch("eldrich-surge:curse_of_incompatibility", "general", 80, -290, listOf("eldrich_surge_magnetic"))
        addEnch("eldrich-surge:curse_of_slippery", "general", -80, -380, listOf("minecraft_vanishing_curse"))
        addEnch("eldrich-surge:curse_of_fatigue", "general", 0, -400, listOf("eldrich_surge_curse_of_fragility"))
        addEnch("eldrich-surge:curse_of_the_forest", "general", 80, -380, listOf("eldrich_surge_curse_of_incompatibility"))

        addEnch("minecraft:feather_falling", "general", 0, 110, listOf("root_general"))
        addEnch("eldrich-surge:armored", "general", 0, 210, listOf("minecraft_feather_falling"))
        addEnch("eldrich-surge:kinetic_protection", "general", 0, 310, listOf("eldrich_surge_armored"))

        // ==================== TAB 2: WEAPONS ====================
        // Branch A: Sword (Left / Center-Left -> Dirt/Stone -> End at top, Nether at right)
        addEnch("minecraft:sweeping_edge", "weapons", -110, 0, listOf("root_weapons"))
        addGate(
            id = "mastery_sword", category = "weapons", title = "Maestria Spada",
            iconItem = "minecraft:diamond_sword", x = -210, y = 0,
            description = "Sblocca gli incantesimi della Spada.",
            objectiveText = "Obiettivo (1 pt): Uccidi 10 mob con la Spada\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_sweeping_edge")
        )
        addEnch("eldrich-surge:katana", "weapons", -310, -70, listOf("mastery_sword"))
        addEnch("eldrich-surge:dash", "weapons", -310, 0, listOf("mastery_sword"))
        addEnch("eldrich-surge:inking", "weapons", -310, 70, listOf("mastery_sword"))
        addEnch("eldrich-surge:butcher", "weapons", -410, -140, listOf("eldrich_surge_katana"))
        addEnch("eldrich-surge:creeping_threat", "weapons", -410, -70, listOf("eldrich_surge_katana"))
        addEnch("eldrich-surge:exorcist", "weapons", -410, 0, listOf("eldrich_surge_dash"))
        addEnch("eldrich-surge:flogging", "weapons", -410, 70, listOf("eldrich_surge_inking"))
        addEnch("eldrich-surge:herbicide", "weapons", -510, -140, listOf("eldrich_surge_butcher"))
        addEnch("eldrich-surge:smoother", "weapons", -510, -70, listOf("eldrich_surge_creeping_threat"))
        addEnch("eldrich-surge:witch_hunter", "weapons", -510, 0, listOf("eldrich_surge_exorcist"))
        addEnch("eldrich-surge:catapult", "weapons", -510, 70, listOf("eldrich_surge_flogging"))

        addGate(
            id = "gate_sword_2", category = "weapons", title = "Spada II",
            iconItem = "minecraft:netherite_sword", x = -610, y = 0,
            description = "Gate intermedio Spada: sblocca gli incantesimi avanzati.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_sword_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("eldrich_surge_witch_hunter")
        )
        addEnch("minecraft:knockback", "weapons", -710, -110, listOf("gate_sword_2"))
        addEnch("eldrich-surge:backslash", "weapons", -710, -35, listOf("gate_sword_2"))
        addEnch("eldrich-surge:fear", "weapons", -710, 35, listOf("gate_sword_2"))
        addEnch("eldrich-surge:midas_touch", "weapons", -710, 110, listOf("gate_sword_2"))
        addEnch("eldrich-surge:superweight", "weapons", -810, -110, listOf("minecraft_knockback"))
        addEnch("minecraft:looting", "weapons", -810, -35, listOf("eldrich_surge_backslash"))
        addEnch("eldrich-surge:launch", "weapons", -810, 35, listOf("eldrich_surge_fear"))
        addEnch("eldrich-surge:quick_hit", "weapons", -810, 110, listOf("eldrich_surge_midas_touch"))
        addEnch("eldrich-surge:dual_sweeping", "weapons", -910, -70, listOf("eldrich_surge_superweight"))
        addEnch("eldrich-surge:triumph", "weapons", -910, 0, listOf("minecraft_looting"))
        addEnch("eldrich-surge:experienced", "weapons", -910, 70, listOf("eldrich_surge_quick_hit"))
        addEnch("eldrich-surge:curse_of_perish", "weapons", -1010, -35, listOf("eldrich_surge_dual_sweeping"))
        addEnch("eldrich-surge:curse_of_spider", "weapons", -1010, 35, listOf("eldrich_surge_experienced"))

        // End Weapons (Top -> End Stone / End Stone Bricks, y < -220)
        addEnch("eldrich-surge:bane_of_end", "weapons", -70, -250, listOf("root_weapons"))
        addEnch("eldrich-surge:void_sweep", "weapons", 0, -340, listOf("eldrich_surge_bane_of_end"))

        // Nether / Fire Weapons (Right -> Netherrack / Nether Bricks, x > 240)
        addEnch("minecraft:fire_aspect", "weapons", 270, -60, listOf("root_weapons"))
        addEnch("eldrich-surge:bloody_mary", "weapons", 370, -110, listOf("minecraft_fire_aspect"))
        addEnch("eldrich-surge:payback", "weapons", 370, -20, listOf("minecraft_fire_aspect"))
        addEnch("eldrich-surge:lunge", "weapons", 370, 70, listOf("minecraft_fire_aspect"))
        addEnch("eldrich-surge:comet_slam", "weapons", 480, -60, listOf("eldrich_surge_bloody_mary"))

        // Branch B: Axes & Maces (Bottom -> Deepslate, y > 220, x >= -200)
        addEnch("eldrich-surge:heavy_impact", "weapons", 0, 120, listOf("root_weapons"))
        addGate(
            id = "mastery_axe", category = "weapons", title = "Maestria Ascia & Mazza",
            iconItem = "minecraft:diamond_axe", x = 0, y = 230,
            description = "Sblocca gli incantesimi di Asce e Mazze.",
            objectiveText = "Obiettivo (1 pt): Uccidi 10 mob con Ascia o Mazza\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("eldrich_surge_heavy_impact")
        )
        addEnch("eldrich-surge:undead_slayer", "weapons", -90, 320, listOf("mastery_axe"))
        addEnch("minecraft:breach", "weapons", 0, 320, listOf("mastery_axe"))
        addEnch("minecraft:density", "weapons", 90, 320, listOf("mastery_axe"))
        addGate(
            id = "gate_axe_2", category = "weapons", title = "Ascia & Mazza II",
            iconItem = "minecraft:netherite_axe", x = 0, y = 420,
            description = "Gate intermedio Ascia & Mazza: sblocca gli incantesimi avanzati.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_axe_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_breach")
        )
        addEnch("eldrich-surge:critical_chance", "weapons", -110, 510, listOf("gate_axe_2"))
        addEnch("minecraft:wind_burst", "weapons", 0, 510, listOf("gate_axe_2"))
        addEnch("eldrich-surge:spirit_cast", "weapons", 110, 510, listOf("gate_axe_2"))
        addEnch("eldrich-surge:critical_damage", "weapons", -110, 600, listOf("eldrich_surge_critical_chance"))
        addEnch("eldrich-surge:gravity_well", "weapons", 0, 600, listOf("minecraft_wind_burst"))
        addEnch("eldrich-surge:leeching_aspect", "weapons", 110, 600, listOf("eldrich_surge_spirit_cast"))
        addEnch("eldrich-surge:seismic_wave", "weapons", -55, 690, listOf("eldrich_surge_gravity_well"))
        addEnch("eldrich-surge:wrath_of_the_abyss", "weapons", 55, 690, listOf("eldrich_surge_leeching_aspect"))

        // Branch C: Spears, Tridents & Water/Ice (Bottom-Left -> Prismarine, x < -200, y > 180)
        addEnch("minecraft:impaling", "weapons", -230, 210, listOf("root_weapons"))
        addGate(
            id = "mastery_spear", category = "weapons", title = "Maestria Lancia & Tridente",
            iconItem = "minecraft:trident", x = -320, y = 270,
            description = "Sblocca gli incantesimi di Lance e Tridenti.",
            objectiveText = "Obiettivo (1 pt): Colpisci 15 nemici con Lancia/Tridente\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_impaling")
        )
        addEnch("minecraft:loyalty", "weapons", -430, 230, listOf("mastery_spear"))
        addEnch("minecraft:riptide", "weapons", -430, 310, listOf("mastery_spear"))
        addEnch("minecraft:channeling", "weapons", -320, 380, listOf("mastery_spear"))
        addEnch("eldrich-surge:sea_breeze", "weapons", -530, 230, listOf("minecraft_loyalty"))
        addEnch("eldrich-surge:freeze_aspect", "weapons", -530, 310, listOf("minecraft_riptide"))
        addGate(
            id = "gate_spear_2", category = "weapons", title = "Lancia & Tridente II",
            iconItem = "minecraft:trident", x = -430, y = 440,
            description = "Gate intermedio Lancia & Tridente.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_spear_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_channeling")
        )
        addEnch("eldrich-surge:phalanx_stance", "weapons", -540, 440, listOf("gate_spear_2"))
        addEnch("eldrich-surge:impaler_reach", "weapons", -540, 520, listOf("eldrich_surge_phalanx_stance"))
        addEnch("eldrich-surge:hole_in_one", "weapons", -430, 520, listOf("gate_spear_2"))
        addEnch("eldrich-surge:heartseeker", "weapons", -320, 520, listOf("gate_spear_2"))
        addEnch("eldrich-surge:vanguard_charge", "weapons", -430, 600, listOf("eldrich_surge_hole_in_one"))
        addEnch("eldrich-surge:neptunes_will", "weapons", -540, 600, listOf("eldrich_surge_impaler_reach"))

        // ==================== TAB 3: ARMOR ====================
        // Core Overworld/Stone Branch (Center & Left)
        addEnch("minecraft:mending", "armor", -110, 0, listOf("root_armor"))
        addGate(
            id = "mastery_armor", category = "armor", title = "Maestria Armatura & Scudi",
            iconItem = "minecraft:diamond_chestplate", x = -210, y = 0,
            description = "Sblocca la difesa avanzata di Armature e Scudi.",
            objectiveText = "Obiettivo (1 pt): Subisci 40 danni con l'armatura\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_mending")
        )
        addEnch("minecraft:protection", "armor", -310, -70, listOf("mastery_armor"))
        addEnch("minecraft:projectile_protection", "armor", -310, 0, listOf("mastery_armor"))
        addEnch("eldrich-surge:smithcrafts", "armor", -310, 70, listOf("mastery_armor"))
        addEnch("minecraft:thorns", "armor", -410, -140, listOf("minecraft_protection"))
        addEnch("eldrich-surge:fuse_cutter", "armor", -410, -70, listOf("minecraft_protection"))
        addEnch("eldrich-surge:weapon_protection", "armor", -410, 0, listOf("minecraft_projectile_protection"))
        addEnch("eldrich-surge:dodge", "armor", -410, 70, listOf("eldrich_surge_smithcrafts"))
        addGate(
            id = "gate_armor_2", category = "armor", title = "Armatura II",
            iconItem = "minecraft:netherite_chestplate", x = -520, y = 0,
            description = "Gate intermedio Armatura: sblocca gli incantesimi avanzati.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_armor_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("eldrich_surge_weapon_protection")
        )
        addEnch("eldrich-surge:health_upgrade", "armor", -620, -110, listOf("gate_armor_2"))
        addEnch("eldrich-surge:healing_aura", "armor", -620, -35, listOf("gate_armor_2"))
        addEnch("eldrich-surge:immortality", "armor", -620, 35, listOf("gate_armor_2"))
        addEnch("eldrich-surge:god_protection", "armor", -620, 110, listOf("gate_armor_2"))
        addEnch("eldrich-surge:rabbit_foot", "armor", -720, -110, listOf("eldrich_surge_health_upgrade"))
        addEnch("eldrich-surge:soil_falling", "armor", -720, -35, listOf("eldrich_surge_healing_aura"))
        addEnch("eldrich-surge:soft_falling", "armor", -720, 35, listOf("eldrich_surge_immortality"))
        addEnch("eldrich-surge:hicker", "armor", -720, 110, listOf("eldrich_surge_god_protection"))
        addEnch("eldrich-surge:villager_forged", "armor", -820, -70, listOf("eldrich_surge_rabbit_foot"))
        addEnch("eldrich-surge:sun_blessing", "armor", -820, 0, listOf("eldrich_surge_soil_falling"))
        addEnch("eldrich-surge:blessing_of_the_night", "armor", -820, 70, listOf("eldrich_surge_soft_falling"))
        addEnch("minecraft:binding_curse", "armor", -920, -35, listOf("eldrich_surge_villager_forged"))
        addEnch("eldrich-surge:curse_of_corrosion", "armor", -920, 35, listOf("eldrich_surge_blessing_of_the_night"))

        // End Armor Branch (Top -> End Stone / End Stone Bricks, y < -220)
        addEnch("eldrich-surge:heart_of_the_sky", "armor", 0, -130, listOf("root_armor"))
        addEnch("eldrich-surge:end_adaptability", "armor", 0, -250, listOf("eldrich_surge_heart_of_the_sky"))
        addEnch("eldrich-surge:end_blessing", "armor", 0, -340, listOf("eldrich_surge_end_adaptability"))
        addEnch("eldrich-surge:end_forged", "armor", -70, -440, listOf("eldrich_surge_end_blessing"))
        addEnch("eldrich-surge:end_flakes", "armor", 70, -440, listOf("eldrich_surge_end_blessing"))

        // Nether Armor Branch (Right -> Netherrack / Nether Bricks, x > 240)
        addEnch("minecraft:fire_protection", "armor", 140, 0, listOf("root_armor"))
        addEnch("minecraft:blast_protection", "armor", 260, -60, listOf("minecraft_fire_protection"))
        addEnch("minecraft:soul_speed", "armor", 260, 60, listOf("minecraft_fire_protection"))
        addEnch("eldrich-surge:combustion_protection", "armor", 360, 0, listOf("minecraft_blast_protection"))
        addEnch("eldrich-surge:hell_blessing", "armor", 460, -60, listOf("eldrich_surge_combustion_protection"))
        addEnch("eldrich-surge:heart_of_nether", "armor", 460, 60, listOf("eldrich_surge_combustion_protection"))
        addEnch("eldrich-surge:nether_forged", "armor", 570, -60, listOf("eldrich_surge_hell_blessing"))
        addEnch("eldrich-surge:hell_flakes", "armor", 570, 60, listOf("eldrich_surge_heart_of_nether"))

        // Deep / Dwarf / Frost Armor Branch (Bottom -> Deepslate, y > 220, x >= -200)
        addEnch("minecraft:frost_walker", "armor", 0, 120, listOf("root_armor"))
        addEnch("eldrich-surge:ice_speed", "armor", -90, 240, listOf("minecraft_frost_walker"))
        addEnch("eldrich-surge:snowshoeing", "armor", 90, 240, listOf("minecraft_frost_walker"))
        addEnch("minecraft:swift_sneak", "armor", 0, 250, listOf("minecraft_frost_walker"))
        addEnch("eldrich-surge:seeker_blessing", "armor", -90, 340, listOf("minecraft_swift_sneak"))
        addEnch("eldrich-surge:vision_blessing", "armor", 90, 340, listOf("minecraft_swift_sneak"))
        addEnch("eldrich-surge:heart_of_depth", "armor", 0, 420, listOf("eldrich_surge_seeker_blessing"))
        addEnch("eldrich-surge:dwarf_forged", "armor", -70, 510, listOf("eldrich_surge_heart_of_depth"))
        addEnch("eldrich-surge:dwarf_flakes", "armor", 70, 510, listOf("eldrich_surge_heart_of_depth"))

        // Sea / Ocean Armor Branch (Bottom-Left -> Prismarine, x < -200, y > 180)
        addEnch("minecraft:respiration", "armor", -230, 210, listOf("root_armor"))
        addEnch("minecraft:aqua_affinity", "armor", -330, 270, listOf("minecraft_respiration"))
        addEnch("minecraft:depth_strider", "armor", -430, 230, listOf("minecraft_aqua_affinity"))
        addEnch("eldrich-surge:blessing_of_the_sea", "armor", -430, 320, listOf("minecraft_aqua_affinity"))
        addEnch("eldrich-surge:heart_of_the_sea", "armor", -540, 280, listOf("eldrich_surge_blessing_of_the_sea"))
        addEnch("eldrich-surge:sea_flakes", "armor", -540, 370, listOf("eldrich_surge_blessing_of_the_sea"))

        // ==================== TAB 4: BOWS ====================
        addEnch("minecraft:quick_charge", "bows", -120, 0, listOf("root_bows"))
        addGate(
            id = "mastery_bow", category = "bows", title = "Maestria Arco & Balestra",
            iconItem = "minecraft:bow", x = -220, y = 0,
            description = "Sblocca gli incantesimi di Arco e Balestra.",
            objectiveText = "Obiettivo (1 pt): Colpisci 15 bersagli a distanza\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_quick_charge")
        )
        addEnch("minecraft:power", "bows", -320, -70, listOf("mastery_bow"))
        addEnch("minecraft:multishot", "bows", -320, 0, listOf("mastery_bow"))
        addEnch("minecraft:piercing", "bows", -320, 70, listOf("mastery_bow"))
        addEnch("eldrich-surge:sniper", "bows", -420, -70, listOf("minecraft_power"))
        addEnch("eldrich-surge:replenish", "bows", -420, 0, listOf("minecraft_multishot"))
        addEnch("eldrich-surge:curse_of_target", "bows", -420, 70, listOf("minecraft_piercing"))
        addGate(
            id = "gate_bow_2", category = "bows", title = "Arco II",
            iconItem = "minecraft:bow", x = -520, y = 0,
            description = "Gate intermedio Arco & Balestra.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_bow_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("eldrich_surge_replenish")
        )
        addEnch("minecraft:punch", "bows", -620, -60, listOf("gate_bow_2"))
        addEnch("eldrich-surge:elasticity", "bows", -620, 60, listOf("gate_bow_2"))
        addEnch("eldrich-surge:swiftness", "bows", -720, 0, listOf("eldrich_surge_elasticity"))

        // Top (End Stone)
        addEnch("eldrich-surge:accuracy_shot", "bows", 0, -240, listOf("root_bows"))
        addEnch("minecraft:infinity", "bows", 0, -340, listOf("eldrich_surge_accuracy_shot"))

        // Right (Netherrack / Nether Bricks)
        addEnch("minecraft:flame", "bows", 260, 0, listOf("root_bows"))
        addEnch("eldrich-surge:pop", "bows", 360, -60, listOf("minecraft_flame"))
        addEnch("eldrich-surge:theft", "bows", 360, 60, listOf("minecraft_flame"))
        addEnch("eldrich-surge:nineleven", "bows", 470, 0, listOf("eldrich_surge_pop"))

        // ==================== TAB 5: TOOLS ====================
        addEnch("minecraft:efficiency", "tools", -120, 0, listOf("root_tools"))
        addGate(
            id = "mastery_tools", category = "tools", title = "Maestria Strumenti",
            iconItem = "minecraft:diamond_pickaxe", x = -220, y = 0,
            description = "Sblocca gli incantesimi avanzati degli Strumenti.",
            objectiveText = "Obiettivo (1 pt): Mina 128 blocchi con gli strumenti\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("minecraft_efficiency")
        )
        addEnch("eldrich-surge:pruning", "tools", -320, -70, listOf("mastery_tools"))
        addEnch("eldrich-surge:digger", "tools", -320, 0, listOf("mastery_tools"))
        addEnch("eldrich-surge:lumberjack", "tools", -320, 70, listOf("mastery_tools"))
        addGate(
            id = "gate_tools_2", category = "tools", title = "Strumenti II",
            iconItem = "minecraft:netherite_pickaxe", x = -430, y = 0,
            description = "Gate intermedio Strumenti: sblocca gli incantesimi avanzati.",
            objectiveText = "Sblocco (1 pt): ${EnchantmentObjectivesConfig.formatObjectiveSummary("gate_tools_2")}\nSkip anticipato: $bypassCost Punti Skill",
            parents = listOf("eldrich_surge_digger")
        )
        addEnch("minecraft:fortune", "tools", -530, -80, listOf("gate_tools_2"))
        addEnch("minecraft:silk_touch", "tools", -530, 0, listOf("gate_tools_2"))
        addEnch("eldrich-surge:excavator", "tools", -530, 80, listOf("gate_tools_2"))

        // Bottom (Deepslate)
        addEnch("eldrich-surge:veinminer", "tools", 0, 250, listOf("root_tools"))
        addEnch("eldrich-surge:smelting", "tools", 0, 350, listOf("eldrich_surge_veinminer"))

        // Right (Netherrack)
        addEnch("eldrich-surge:sickened_of_hell", "tools", 280, 0, listOf("root_tools"))

        // Bottom-Left (Prismarine - Fishing)
        addEnch("minecraft:lure", "tools", -240, 210, listOf("root_tools"))
        addEnch("minecraft:luck_of_the_sea", "tools", -340, 270, listOf("minecraft_lure"))
        addEnch("eldrich-surge:fanatic", "tools", -440, 270, listOf("minecraft_luck_of_the_sea"))
        addEnch("eldrich-surge:fisherman", "tools", -540, 270, listOf("eldrich_surge_fanatic"))

        // ==================== TAB 6: FUSION ALTAR (Legendary / Fusion) ====================
        addEnch("eldrich-surge:blade_of_apocalypse", "fusion_altar", -130, -140, listOf("root_fusion_altar"))
        addEnch("eldrich-surge:star_fate", "fusion_altar", 130, -140, listOf("root_fusion_altar"))
        addEnch(
            "eldrich-surge:gream_reaper",
            "fusion_altar",
            0,
            -290,
            listOf("eldrich_surge_blade_of_apocalypse"),
            bridges = listOf("eldrich_surge_star_fate")
        )
        addEnch("eldrich-surge:deathbreak", "fusion_altar", 0, 170, listOf("root_fusion_altar"))

        return result
    }

    private const val FILE_NAME = "SkillTreeLayout.json5"

    @Volatile
    var currentLayout: TreeLayout = TreeLayout()
        private set

    fun load(): TreeLayout {
        val disabled = runCatching {
            GlobalConfigIO.readAvailable().filter { !it.enabled }.map { it.id }.toSet()
        }.getOrDefault(emptySet())

        val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
        if (!Files.exists(file)) {
            currentLayout = TreeLayout(nodes = generateAllNodes(disabled))
            save()
            return currentLayout
        }
        runCatching {
            val loaded = json.decodeFromString<TreeLayout>(Files.readString(file))
            if (loaded.layoutVersion < CURRENT_LAYOUT_VERSION) {
                EnchLogger.info("Aggiornamento automatico $FILE_NAME da v${loaded.layoutVersion} a v$CURRENT_LAYOUT_VERSION")
                currentLayout = TreeLayout(nodes = generateAllNodes(disabled))
                save()
            } else {
                currentLayout = loaded
            }
        }.onFailure {
            EnchLogger.warn("Errore lettura $FILE_NAME, uso layout multi-tab predefinito: ${it.message}")
            currentLayout = TreeLayout(nodes = generateAllNodes(disabled))
        }
        return currentLayout
    }

    fun save() {
        runCatching {
            val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
            Files.createDirectories(file.parent)
            Files.writeString(file, json.encodeToString(currentLayout) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        }.onFailure {
            EnchLogger.warn("Impossibile salvare $FILE_NAME: ${it.message}")
        }
    }

    fun exportPuffishDatapack(server: MinecraftServer) {
        val layout = load()
        val packRoot = server.getWorldPath(LevelResource.ROOT).resolve("datapacks").resolve("enchlib_skill_tree")
        Files.createDirectories(packRoot)

        val packMeta = """
            {
              "pack": {
                "pack_format": 71,
                "description": "EnchLib Multi-Tab Enchantment Skill Tree & Advancements"
              }
            }
        """.trimIndent()
        Files.writeString(packRoot.resolve("pack.mcmeta"), packMeta + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)

        exportToPuffishDir(packRoot.resolve("data/enchlib/puffish_skills"), layout)
    }

    fun exportToPuffishDir(puffishRoot: Path, layout: TreeLayout = currentLayout) {
        Files.createDirectories(puffishRoot)

        // Clean stale legacy categories (e.g. old 'enchanting' category)
        val categoriesRoot = puffishRoot.resolve("categories")
        val legacyEnchanting = categoriesRoot.resolve("enchanting")
        if (Files.exists(legacyEnchanting)) {
            legacyEnchanting.toFile().deleteRecursively()
        }

        writeJson(puffishRoot.resolve("config.json"), buildJsonObject {
            put("version", 3)
            put("categories", buildJsonArray {
                for (cat in layout.categories) {
                    add(JsonPrimitive(cat.id))
                }
            })
        })

        val nodesByCategory = layout.nodes.groupBy { it.category }

        for (cat in layout.categories) {
            val catDir = categoriesRoot.resolve(cat.id)
            Files.createDirectories(catDir)

            val categoryJson = buildJsonObject {
                put("unlocked_by_default", cat.unlockedByDefault)
                put("title", cat.title)
                put("starting_points", cat.startingPoints)
                put("icon", buildJsonObject {
                    put("type", "item")
                    put("data", buildJsonObject { put("item", cat.iconItem) })
                })
                put("background", buildJsonObject {
                    put("texture", cat.defaultBackgroundTexture)
                    put("width", 16)
                    put("height", 16)
                    put("position", "tile")
                })
                put("colors", buildJsonObject {
                    put("connections", buildJsonObject {
                        put("locked", buildJsonObject {
                            put("fill", "#23211d")
                            put("stroke", "#272521")
                        })
                        put("available", buildJsonObject {
                            put("fill", "#595856")
                            put("stroke", "#605e5c")
                        })
                        put("unlocked", buildJsonObject {
                            put("fill", "#b37d12")
                            put("stroke", "#bf8c26")
                        })
                        put("excluded", buildJsonObject {
                            put("fill", "#b31212")
                            put("stroke", "#bf2626")
                        })
                    })
                })
            }
            writeJson(catDir.resolve("category.json"), categoryJson)

            val experienceJson = buildJsonObject {
                put("experience_per_level", buildJsonObject {
                    put("type", "expression")
                    put("data", buildJsonObject { put("expression", "25 + level * 15") })
                })
                put("sources", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "enchlib:enchantment_usage")
                        put("data", buildJsonObject {})
                    })
                })
            }
            writeJson(catDir.resolve("experience.json"), experienceJson)

            val definitions = mutableMapOf<String, JsonObject>()
            val skills = mutableMapOf<String, JsonObject>()
            val normalConnections = mutableListOf<JsonArray>()

            definitions[cat.rootId] = buildJsonObject {
                put("title", cat.rootTitle)
                put("description", cat.rootDescription)
                put("cost", 0)
                put("size", 1.5)
                put("icon", buildJsonObject {
                    put("type", "item")
                    put("data", buildJsonObject { put("item", cat.rootIconItem) })
                })
                put("rewards", buildJsonArray {})
            }
            skills[cat.rootId] = buildJsonObject {
                put("definition", cat.rootId)
                put("x", 0)
                put("y", 0)
                put("root", true)
            }

            for (node in nodesByCategory[cat.id].orEmpty()) {
                addSkillNode(node, node.x, node.y, definitions, skills, normalConnections)
            }

            writeJson(catDir.resolve("definitions.json"), JsonObject(definitions))
            writeJson(catDir.resolve("skills.json"), JsonObject(skills))
            writeJson(catDir.resolve("connections.json"), buildJsonObject {
                put("normal", buildJsonObject {
                    put("bidirectional", JsonArray(normalConnections))
                })
            })
        }
    }

    private fun addSkillNode(
        node: SkillNodeSpec,
        x: Int,
        y: Int,
        definitions: MutableMap<String, JsonObject>,
        skills: MutableMap<String, JsonObject>,
        connections: MutableList<JsonArray>
    ) {
        val fullExtra = buildString {
            if (node.objectiveText.isNotBlank()) append(node.objectiveText)
            if (node.parents.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Richiede: ").append(node.parents.joinToString(", "))
            }
        }

        definitions[node.id] = buildJsonObject {
            put("title", node.title)
            if (node.description.isNotBlank()) put("description", node.description)
            if (fullExtra.isNotBlank()) put("extra_description", fullExtra)
            put("cost", node.cost)
            if (node.size != 1.0) put("size", node.size)
            put("icon", buildJsonObject {
                put("type", "item")
                put("data", buildJsonObject { put("item", node.iconItem) })
            })
            put("rewards", buildJsonArray {
                val enchId = node.enchantmentId
                if (!enchId.isNullOrBlank()) {
                    add(buildJsonObject {
                        put("type", "enchlib:unlock_enchantment")
                        put("data", buildJsonObject {
                            put("enchantment", enchId)
                            put("max_level", node.maxLevel)
                        })
                    })
                }
            })
        }
        skills[node.id] = buildJsonObject {
            put("definition", node.id)
            put("x", x)
            put("y", y)
            put("root", false)
        }
        for (parent in node.parents) {
            connections.add(buildJsonArray {
                add(JsonPrimitive(parent))
                add(JsonPrimitive(node.id))
            })
        }
        for (bridge in node.bridges) {
            connections.add(buildJsonArray {
                add(JsonPrimitive(node.id))
                add(JsonPrimitive(bridge))
            })
        }
    }

    private fun writeJson(path: Path, element: kotlinx.serialization.json.JsonElement) {
        Files.writeString(path, json.encodeToString(element) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
    }
}
