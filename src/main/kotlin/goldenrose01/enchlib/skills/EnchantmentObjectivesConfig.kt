package goldenrose01.enchlib.skills

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.config.GlobalConfigIO
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.utils.EnchLogger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.ItemTags
import net.minecraft.world.Difficulty
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.level.Level
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlin.math.ceil

@OptIn(ExperimentalSerializationApi::class)
object EnchantmentObjectivesConfig {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        allowComments = true
        allowTrailingComma = true
        encodeDefaults = true
    }

    @Serializable
    enum class ConditionType {
        COUNTER,
        ORE_CATEGORIES,
        MIN_XP_LEVEL,
        CRAFT_ITEM,
        HAS_TOOL_TIER,
        FULL_ARMOR_TIER,
        EQUIPPED_WITH_ENCHANTS
    }

    @Serializable
    data class ConditionSpec(
        val type: ConditionType,
        val key: String = "",
        val target: Int = 1,
        val secondaryCount: Int = 1,
        val enchants: List<String> = emptyList(),
        val scaleWithDifficulty: Boolean = true,
        val label: String = ""
    )

    @Serializable
    data class NodeObjectiveSpec(
        val nodeId: String,
        val conditions: List<ConditionSpec> = emptyList()
    )

    @Serializable
    data class Root(
        val objectives: MutableMap<String, NodeObjectiveSpec> = defaultObjectives()
    )

    private const val FILE_NAME = "EnchantmentObjectives.json5"

    @Volatile
    private var current: Root = Root()

    fun get(): Root = current

    fun load(): Root {
        val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
        if (!Files.exists(file)) {
            current = Root()
            save()
            return current
        }
        runCatching {
            val loaded = json.decodeFromString<Root>(Files.readString(file))
            // Merge any newly added default objectives (e.g. tab unlock gates / mastery gates)
            val defaults = defaultObjectives()
            var changed = false
            for ((k, v) in defaults) {
                if (!loaded.objectives.containsKey(k)) {
                    loaded.objectives[k] = v
                    changed = true
                }
            }
            current = loaded
            if (changed) save()
        }.onFailure {
            EnchLogger.warn("Errore lettura $FILE_NAME, uso obiettivi predefiniti: ${it.message}")
            current = Root()
        }
        return current
    }

    fun save() {
        runCatching {
            val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
            Files.createDirectories(file.parent)
            Files.writeString(file, json.encodeToString(current) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        }.onFailure {
            EnchLogger.warn("Impossibile salvare $FILE_NAME: ${it.message}")
        }
    }

    @JvmStatic
    fun resolveDifficultyMultiplier(level: Level?): Double {
        val override = EnchLibOverhaulConfig.get().skillTree.skillDifficultyOverride
        if (override != null && override > 0.0) return override
        return when (level?.difficulty) {
            Difficulty.PEACEFUL -> 0.5
            Difficulty.EASY -> 1.0
            Difficulty.NORMAL -> 1.5
            Difficulty.HARD -> 2.0
            else -> 1.0
        }
    }

    @JvmStatic
    fun scaleTarget(baseTarget: Int, mult: Double, scaleWithDifficulty: Boolean): Int {
        if (!scaleWithDifficulty || baseTarget <= 1) return baseTarget
        return ceil(baseTarget * mult).toInt().coerceAtLeast(1)
    }

    fun getConditionsForNode(nodeId: String): List<ConditionSpec> {
        current.objectives[nodeId]?.let { return it.conditions }
        return when {
            nodeId.startsWith("minecraft_curse_") || nodeId.startsWith("eldrich_surge_curse_") -> emptyList()
            nodeId.startsWith("eldrich_surge_") -> listOf(
                ConditionSpec(ConditionType.COUNTER, key = "total_mob_kills", target = 50, label = "Uccidi {target} mob")
            )
            else -> emptyList()
        }
    }

    fun formatObjectiveSummary(nodeId: String, mult: Double = 1.0): String {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return "• Nessuna prova richiesta\n• Sblocco: Immediato (0 Punti Skill)"
        val lines = conds.mapIndexed { idx, c ->
            val scaled = scaleTarget(c.target, mult, c.scaleWithDifficulty)
            val text = if (c.label.isNotBlank()) c.label.replace("{target}", scaled.toString()) else "${c.key} ($scaled)"
            val counterHint = when (c.type) {
                ConditionType.COUNTER -> "0/$scaled"
                ConditionType.ORE_CATEGORIES -> "0/${c.secondaryCount}"
                ConditionType.MIN_XP_LEVEL -> "0/$scaled"
                ConditionType.FULL_ARMOR_TIER -> "0/4"
                ConditionType.CRAFT_ITEM, ConditionType.HAS_TOOL_TIER, ConditionType.EQUIPPED_WITH_ENCHANTS -> "0/1"
            }
            "• Prova ${idx + 1}: $text ($counterHint)"
        }
        return (lines + "• Sblocco: Automatico al completamento (0 Punti Skill)").joinToString("\n")
    }

    /** Single-pass snapshot of a player's inventory, equipment, and difficulty multiplier. */
    class PlayerSnapshot private constructor(
        val player: ServerPlayer,
        val mult: Double,
        private val maxTiers: Map<String, Int>,
        private val armorSlotCountsByMinTier: IntArray,
        private val itemEnchantsByCategory: Map<String, List<Set<String>>>
    ) {
        fun maxTierFor(category: String): Int = maxTiers[category] ?: -1

        fun armorSlotsAtLeast(minTier: Int): Int =
            armorSlotCountsByMinTier[minTier.coerceIn(0, armorSlotCountsByMinTier.lastIndex)]

        fun hasItemWithEnchants(category: String, required: List<String>): Boolean {
            val list = itemEnchantsByCategory[category].orEmpty()
            return list.any { active -> required.all { it in active } }
        }

        companion object {
            fun capture(player: ServerPlayer): PlayerSnapshot {
                val mult = resolveDifficultyMultiplier(player.level())
                var pickaxe = -1
                var tool = -1
                var swordOrAxe = -1
                var bow = -1
                var armor = -1
                val armorCounts = IntArray(5)
                val enchs = HashMap<String, MutableList<Set<String>>>(5)

                fun inspectStack(stack: ItemStack, isEquippedArmor: Boolean) {
                    if (stack.isEmpty) return
                    val tier = itemTier(stack)
                    val path = BuiltInRegistries.ITEM.getKey(stack.item).path
                    val isPick = stack.`is`(ItemTags.PICKAXES)
                    val isAxe = stack.`is`(ItemTags.AXES)
                    val isSword = stack.`is`(ItemTags.SWORDS)
                    val isTool = isPick || isAxe || stack.`is`(ItemTags.SHOVELS) || stack.`is`(ItemTags.HOES)
                    val isBow = stack.`is`(Items.BOW) || stack.`is`(Items.CROSSBOW)
                    val isArmorItem = stack.`is`(Items.SHIELD) ||
                        path.endsWith("_helmet") || path.endsWith("_chestplate") ||
                        path.endsWith("_leggings") || path.endsWith("_boots")

                    if (isPick && tier > pickaxe) pickaxe = tier
                    if (isTool && tier > tool) tool = tier
                    if ((isSword || isAxe) && tier > swordOrAxe) swordOrAxe = tier
                    if (isBow && tier > bow) bow = tier
                    if (isArmorItem && tier > armor) armor = tier

                    val activeEnchants = EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet()
                    if (activeEnchants.isNotEmpty()) {
                        val idSet = activeEnchants.mapNotNull { it.unwrapKey().orElse(null)?.identifier()?.toString() }.toSet()
                        if (isBow) enchs.getOrPut("bow") { mutableListOf() }.add(idSet)
                        if (isSword) enchs.getOrPut("sword") { mutableListOf() }.add(idSet)
                        if (isPick) enchs.getOrPut("pickaxe") { mutableListOf() }.add(idSet)
                        if (isAxe) enchs.getOrPut("axe") { mutableListOf() }.add(idSet)
                        if (isEquippedArmor) enchs.getOrPut("armor") { mutableListOf() }.add(idSet)
                    }
                }

                for (i in 0 until player.inventory.containerSize) {
                    inspectStack(player.inventory.getItem(i), isEquippedArmor = false)
                }
                for (slot in EquipmentSlot.entries) {
                    val s = player.getItemBySlot(slot)
                    val isArmorSlot = slot.type == EquipmentSlot.Type.HUMANOID_ARMOR
                    inspectStack(s, isEquippedArmor = isArmorSlot)
                    if (isArmorSlot && !s.isEmpty) {
                        val t = itemTier(s).coerceIn(0, 4)
                        for (req in 0..t) armorCounts[req]++
                    }
                }

                val tiers = mapOf(
                    "pickaxe" to pickaxe,
                    "tool" to tool,
                    "sword_or_axe" to swordOrAxe,
                    "bow" to bow,
                    "armor" to armor
                )
                return PlayerSnapshot(player, mult, tiers, armorCounts, enchs)
            }
        }
    }

    fun isCompleted(player: ServerPlayer, nodeId: String, snapshot: PlayerSnapshot = PlayerSnapshot.capture(player)): Boolean {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return true
        return conds.all { evalCondition(player, it, snapshot).first }
    }

    fun describeProgress(player: ServerPlayer, nodeId: String): String {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return "• Completato"
        val snapshot = PlayerSnapshot.capture(player)
        return conds.joinToString("\n") { "• ${evalCondition(player, it, snapshot).second}" }
    }

    fun evalCondition(player: ServerPlayer, cond: ConditionSpec, snapshot: PlayerSnapshot): Pair<Boolean, String> {
        val data = PlayerEnchantmentProgression.getPlayerData(player)
        val scaled = scaleTarget(cond.target, snapshot.mult, cond.scaleWithDifficulty)
        val baseLabel = if (cond.label.isNotBlank()) cond.label.replace("{target}", scaled.toString()) else cond.key
        return when (cond.type) {
            ConditionType.COUNTER -> {
                val cur = data.objectiveCounters[cond.key] ?: 0
                (cur >= scaled) to "$baseLabel ($cur/$scaled)"
            }
            ConditionType.ORE_CATEGORIES -> {
                val catsOk = data.oreCategoriesMined.values.count { it >= scaled }
                (catsOk >= cond.secondaryCount) to "$baseLabel ($catsOk/${cond.secondaryCount})"
            }
            ConditionType.MIN_XP_LEVEL -> {
                val maxLvl = maxOf(player.experienceLevel, data.objectiveCounters["max_xp_level_reached"] ?: 0)
                (maxLvl >= scaled) to "$baseLabel ($maxLvl/$scaled)"
            }
            ConditionType.CRAFT_ITEM -> {
                val crafted = data.craftedItems.contains(cond.key)
                crafted to "$baseLabel (${if (crafted) 1 else 0}/1)"
            }
            ConditionType.HAS_TOOL_TIER -> {
                val ok = snapshot.maxTierFor(cond.key) >= cond.target
                ok to "$baseLabel (${if (ok) 1 else 0}/1)"
            }
            ConditionType.FULL_ARMOR_TIER -> {
                val matchingSlots = snapshot.armorSlotsAtLeast(cond.target)
                (matchingSlots >= 4) to "$baseLabel ($matchingSlots/4)"
            }
            ConditionType.EQUIPPED_WITH_ENCHANTS -> {
                val ok = snapshot.hasItemWithEnchants(cond.key, cond.enchants)
                ok to "$baseLabel (${if (ok) 1 else 0}/1)"
            }
        }
    }

    private fun itemTier(stack: ItemStack): Int {
        val path = BuiltInRegistries.ITEM.getKey(stack.item).path
        return when {
            path.startsWith("netherite_") -> 4
            path.startsWith("diamond_") -> 3
            path.startsWith("iron_") || path.startsWith("golden_") -> 2
            path.startsWith("stone_") || path.startsWith("chainmail_") -> 1
            else -> 0
        }
    }

    private fun defaultObjectives(): MutableMap<String, NodeObjectiveSpec> = linkedMapOf(
        // Sblocco Tab da Generale (basati su possesso/craft dell'attrezzo)
        "unlock_tab_weapons" to NodeObjectiveSpec("unlock_tab_weapons", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 0, scaleWithDifficulty = false, label = "Possiedi o crafta una Spada o Ascia (Legno o superiore)")
        )),
        "unlock_tab_tools" to NodeObjectiveSpec("unlock_tab_tools", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 0, scaleWithDifficulty = false, label = "Possiedi o crafta un Piccone (Legno o superiore)")
        )),
        "unlock_tab_armor" to NodeObjectiveSpec("unlock_tab_armor", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "armor", 0, scaleWithDifficulty = false, label = "Possiedi o crafta un pezzo d'Armatura o Scudo")
        )),
        "unlock_tab_bows" to NodeObjectiveSpec("unlock_tab_bows", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "bow", 0, scaleWithDifficulty = false, label = "Possiedi o crafta un Arco o una Balestra")
        )),

        // Generici & Base
        "minecraft_unbreaking" to NodeObjectiveSpec("minecraft_unbreaking", listOf(
            ConditionSpec(ConditionType.COUNTER, "tools_at_one_durability", 5, label = "Porta {target} strumenti o armi a 1 di durabilità")
        )),
        "minecraft_feather_falling" to NodeObjectiveSpec("minecraft_feather_falling", listOf(
            ConditionSpec(ConditionType.COUNTER, "fall_survived", 3, label = "Sopravvivi a {target} cadute")
        )),
        "minecraft_mending" to NodeObjectiveSpec("minecraft_mending", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "armor", 0, scaleWithDifficulty = false, label = "Possiedi un pezzo d'Armatura"),
            ConditionSpec(ConditionType.MIN_XP_LEVEL, "xp_level", 30, label = "Raggiungi il livello XP {target}")
        )),

        // Tools (progressione a tier: Legno -> Pietra -> Ferro/Oro -> Diamante/Netherite)
        "minecraft_efficiency" to NodeObjectiveSpec("minecraft_efficiency", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 0, scaleWithDifficulty = false, label = "Devi avere almeno un Piccone di Legno"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 64, label = "Rompi {target} blocchi")
        )),
        "mastery_tools" to NodeObjectiveSpec("mastery_tools", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 1, scaleWithDifficulty = false, label = "Devi avere un Piccone di Pietra o superiore"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 128, label = "Mina {target} blocchi totali")
        )),
        "gate_tools_2" to NodeObjectiveSpec("gate_tools_2", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 2, scaleWithDifficulty = false, label = "Devi avere un Piccone di Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 512, label = "Mina {target} blocchi totali")
        )),
        "minecraft_fortune" to NodeObjectiveSpec("minecraft_fortune", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 2, scaleWithDifficulty = false, label = "Devi avere un Piccone di Ferro o d'Oro"),
            ConditionSpec(ConditionType.ORE_CATEGORIES, "ores", 32, secondaryCount = 4, label = "Mina {target} minerali di 4 categorie diverse")
        )),
        "minecraft_silk_touch" to NodeObjectiveSpec("minecraft_silk_touch", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 2, scaleWithDifficulty = false, label = "Devi avere un Piccone di Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "stone_mined", 256, label = "Mina {target} blocchi solidi")
        )),
        "eldrich_surge_veinminer" to NodeObjectiveSpec("eldrich_surge_veinminer", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 3, scaleWithDifficulty = false, label = "Devi avere un Piccone di Diamante o Netherite"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 1024, label = "Mina {target} blocchi totali")
        )),

        // Weapons (progressione a tier)
        "minecraft_sweeping_edge" to NodeObjectiveSpec("minecraft_sweeping_edge", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 0, scaleWithDifficulty = false, label = "Devi avere una Spada o Ascia (Legno+)"),
            ConditionSpec(ConditionType.COUNTER, "melee_hits", 25, label = "Colpisci {target} nemici in mischia")
        )),
        "mastery_sword" to NodeObjectiveSpec("mastery_sword", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 1, scaleWithDifficulty = false, label = "Devi avere una Spada di Pietra o superiore"),
            ConditionSpec(ConditionType.COUNTER, "sword_kills", 10, label = "Uccidi {target} mob con la Spada")
        )),
        "gate_sword_2" to NodeObjectiveSpec("gate_sword_2", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 2, scaleWithDifficulty = false, label = "Devi avere una Spada di Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "sword_kills", 100, label = "Uccidi {target} mob con la Spada")
        )),
        "mastery_axe" to NodeObjectiveSpec("mastery_axe", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 1, scaleWithDifficulty = false, label = "Devi avere un'Ascia di Pietra o superiore"),
            ConditionSpec(ConditionType.COUNTER, "axe_kills", 10, label = "Uccidi {target} mob con Ascia o Mazza")
        )),
        "gate_axe_2" to NodeObjectiveSpec("gate_axe_2", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 2, scaleWithDifficulty = false, label = "Devi avere un'Ascia di Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "axe_kills", 75, label = "Uccidi {target} mob con Ascia o Mazza")
        )),
        "mastery_spear" to NodeObjectiveSpec("mastery_spear", listOf(
            ConditionSpec(ConditionType.COUNTER, "melee_hits", 15, label = "Colpisci {target} nemici con Lancia o Tridente")
        )),
        "gate_spear_2" to NodeObjectiveSpec("gate_spear_2", listOf(
            ConditionSpec(ConditionType.COUNTER, "ranged_hits", 50, label = "Colpisci {target} nemici con Lancia o Tridente")
        )),
        "minecraft_looting" to NodeObjectiveSpec("minecraft_looting", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 2, scaleWithDifficulty = false, label = "Devi avere una Spada o Ascia di Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "total_mob_kills", 100, label = "Uccidi {target} mob")
        )),
        "eldrich_surge_katana" to NodeObjectiveSpec("eldrich_surge_katana", listOf(
            ConditionSpec(ConditionType.COUNTER, "total_mob_kills", 10000, label = "Uccidi {target} mob")
        )),
        "eldrich_surge_undead_slayer" to NodeObjectiveSpec("eldrich_surge_undead_slayer", listOf(
            ConditionSpec(ConditionType.COUNTER, "undead_kills", 7500, label = "Uccidi {target} non-morti")
        )),
        "eldrich_surge_critical_chance" to NodeObjectiveSpec("eldrich_surge_critical_chance", listOf(
            ConditionSpec(ConditionType.COUNTER, "crit_hits", 50, label = "Metti a segno {target} colpi critici")
        )),
        "eldrich_surge_critical_damage" to NodeObjectiveSpec("eldrich_surge_critical_damage", listOf(
            ConditionSpec(ConditionType.COUNTER, "crit_damage", 1500, label = "Infliggi {target} danni critici totali")
        )),

        // Armor (progressione a tier)
        "mastery_armor" to NodeObjectiveSpec("mastery_armor", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "armor", 2, scaleWithDifficulty = false, label = "Devi avere un pezzo d'Armatura in Ferro o d'Oro"),
            ConditionSpec(ConditionType.COUNTER, "armor_damage_taken", 40, label = "Assorbi {target} danni con l'armatura")
        )),
        "minecraft_thorns" to NodeObjectiveSpec("minecraft_thorns", listOf(
            ConditionSpec(ConditionType.FULL_ARMOR_TIER, "armor", 2, scaleWithDifficulty = false, label = "Indossa un set armatura completo in Ferro o superiore"),
            ConditionSpec(ConditionType.COUNTER, "unarmed_kills", 10, label = "Uccidi {target} mob a mani nude")
        )),
        "gate_armor_2" to NodeObjectiveSpec("gate_armor_2", listOf(
            ConditionSpec(ConditionType.FULL_ARMOR_TIER, "armor", 2, scaleWithDifficulty = false, label = "Indossa un set armatura completo in Ferro o superiore"),
            ConditionSpec(ConditionType.COUNTER, "armor_damage_taken", 250, label = "Assorbi {target} danni")
        )),
        "eldrich_surge_god_protection" to NodeObjectiveSpec("eldrich_surge_god_protection", listOf(
            ConditionSpec(ConditionType.FULL_ARMOR_TIER, "armor", 3, scaleWithDifficulty = false, label = "Indossa un set armatura completo in Diamante o Netherite"),
            ConditionSpec(ConditionType.COUNTER, "armor_damage_taken", 500, label = "Assorbi {target} danni")
        )),

        // Bows
        "minecraft_quick_charge" to NodeObjectiveSpec("minecraft_quick_charge", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "bow", 0, scaleWithDifficulty = false, label = "Devi avere un Arco o una Balestra"),
            ConditionSpec(ConditionType.COUNTER, "bow_shots", 20, label = "Scocca {target} frecce o dardi")
        )),
        "mastery_bow" to NodeObjectiveSpec("mastery_bow", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "bow", 0, scaleWithDifficulty = false, label = "Devi avere un Arco o una Balestra"),
            ConditionSpec(ConditionType.COUNTER, "ranged_hits", 15, label = "Colpisci {target} bersagli a distanza")
        )),
        "minecraft_power" to NodeObjectiveSpec("minecraft_power", listOf(
            ConditionSpec(ConditionType.CRAFT_ITEM, "bow", 1, scaleWithDifficulty = false, label = "Crafta o possiedi un Arco"),
            ConditionSpec(ConditionType.COUNTER, "bow_kill_at_lv30", 1, scaleWithDifficulty = false, label = "Uccidi {target} mob con l'Arco al Livello XP 30+")
        )),
        "gate_bow_2" to NodeObjectiveSpec("gate_bow_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "bow", 1, enchants = listOf("minecraft:power"), scaleWithDifficulty = false, label = "Possiedi un Arco con Power"),
            ConditionSpec(ConditionType.COUNTER, "bow_kills", 50, label = "Uccidi {target} mob con l'Arco")
        ))
    )
}
