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
import net.minecraft.resources.Identifier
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
            current = json.decodeFromString<Root>(Files.readString(file))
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
        // Fallback by prefix/tier
        return when {
            nodeId.startsWith("minecraft_curse_") || nodeId.startsWith("eldrich_surge_curse_") -> emptyList()
            nodeId.startsWith("eldrich_surge_") -> listOf(
                ConditionSpec(ConditionType.COUNTER, key = "total_mob_kills", target = 50, label = "Uccidi 50 mob (base Easy)")
            )
            else -> emptyList()
        }
    }

    fun formatObjectiveSummary(nodeId: String, mult: Double = 1.0): String {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return "Nessun requisito aggiuntivo (0/1 pt)."
        return conds.joinToString(" E ") { c ->
            val scaled = scaleTarget(c.target, mult, c.scaleWithDifficulty)
            if (c.label.isNotBlank()) c.label.replace("{target}", scaled.toString()) else "${c.key} >= $scaled"
        }
    }

    fun isCompleted(player: ServerPlayer, nodeId: String): Boolean {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return true
        val mult = resolveDifficultyMultiplier(player.level())
        return conds.all { evalCondition(player, it, mult).first }
    }

    fun describeProgress(player: ServerPlayer, nodeId: String): String {
        val conds = getConditionsForNode(nodeId)
        if (conds.isEmpty()) return "Completato"
        val mult = resolveDifficultyMultiplier(player.level())
        return conds.joinToString(" | ") { evalCondition(player, it, mult).second }
    }

    fun evalCondition(player: ServerPlayer, cond: ConditionSpec, mult: Double): Pair<Boolean, String> {
        val data = PlayerEnchantmentProgression.getPlayerData(player)
        val scaled = scaleTarget(cond.target, mult, cond.scaleWithDifficulty)
        return when (cond.type) {
            ConditionType.COUNTER -> {
                val cur = data.objectiveCounters[cond.key] ?: 0
                (cur >= scaled) to "${cond.key}: $cur/$scaled"
            }
            ConditionType.ORE_CATEGORIES -> {
                val catsOk = data.oreCategoriesMined.values.count { it >= scaled }
                (catsOk >= cond.secondaryCount) to "Categorie minerali (>= $scaled): $catsOk/${cond.secondaryCount}"
            }
            ConditionType.MIN_XP_LEVEL -> {
                val maxLvl = maxOf(player.experienceLevel, data.objectiveCounters["max_xp_level_reached"] ?: 0)
                (maxLvl >= scaled) to "Livello XP: $maxLvl/$scaled"
            }
            ConditionType.CRAFT_ITEM -> {
                val crafted = data.craftedItems.contains(cond.key)
                crafted to "Crafta ${cond.key}: ${if (crafted) "SI" else "NO"}"
            }
            ConditionType.HAS_TOOL_TIER -> {
                val ok = hasToolOfTier(player, cond.key, cond.target)
                ok to "Possiedi ${cond.key} tier >= ${cond.target}: ${if (ok) "SI" else "NO"}"
            }
            ConditionType.FULL_ARMOR_TIER -> {
                val ok = hasFullArmorOfTier(player, cond.target)
                ok to "Set armatura completo tier >= ${cond.target}: ${if (ok) "SI" else "NO"}"
            }
            ConditionType.EQUIPPED_WITH_ENCHANTS -> {
                val ok = hasItemWithEnchants(player, cond.key, cond.enchants)
                ok to "Oggetto (${cond.key}) con ${cond.enchants.joinToString("+")}: ${if (ok) "SI" else "NO"}"
            }
        }
    }

    private fun hasToolOfTier(player: ServerPlayer, category: String, minTier: Int): Boolean {
        for (i in 0 until player.inventory.containerSize) {
            val stack = player.inventory.getItem(i)
            if (stack.isEmpty) continue
            val matchesCat = when (category) {
                "pickaxe" -> stack.`is`(ItemTags.PICKAXES)
                "sword_or_axe" -> stack.`is`(ItemTags.SWORDS) || stack.`is`(ItemTags.AXES)
                "bow" -> stack.`is`(Items.BOW) || stack.`is`(Items.CROSSBOW)
                else -> false
            }
            if (matchesCat && itemTier(stack) >= minTier) return true
        }
        return false
    }

    private fun hasFullArmorOfTier(player: ServerPlayer, minTier: Int): Boolean {
        val armorSlots = EquipmentSlot.entries.filter { it.type == EquipmentSlot.Type.HUMANOID_ARMOR }
        return armorSlots.all { slot ->
            val s = player.getItemBySlot(slot)
            !s.isEmpty && itemTier(s) >= minTier
        }
    }

    private fun hasItemWithEnchants(player: ServerPlayer, category: String, requiredEnchants: List<String>): Boolean {
        val stacks = (0 until player.inventory.containerSize).map { player.inventory.getItem(it) } +
            EquipmentSlot.entries.map { player.getItemBySlot(it) }
        for (stack in stacks) {
            if (stack.isEmpty) continue
            val matches = when (category) {
                "bow" -> stack.`is`(Items.BOW) || stack.`is`(Items.CROSSBOW)
                "sword" -> stack.`is`(ItemTags.SWORDS)
                "pickaxe" -> stack.`is`(ItemTags.PICKAXES)
                "armor" -> EquipmentSlot.entries.any { it.type == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(it) === stack }
                "axe" -> stack.`is`(ItemTags.AXES)
                else -> true
            }
            if (!matches) continue
            val active = EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet()
                .mapNotNull { it.unwrapKey().orElse(null)?.identifier()?.toString() }
                .toSet()
            if (requiredEnchants.all { it in active }) return true
        }
        return false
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
        // Generici & Base
        "minecraft_unbreaking" to NodeObjectiveSpec("minecraft_unbreaking", listOf(
            ConditionSpec(ConditionType.COUNTER, "tools_at_one_durability", 5, label = "Porta {target} strumenti/armi a 1 di durabilità")
        )),
        "minecraft_mending" to NodeObjectiveSpec("minecraft_mending", listOf(
            ConditionSpec(ConditionType.MIN_XP_LEVEL, "xp_level", 50, label = "Raggiungi il livello XP {target}")
        )),
        "minecraft_efficiency" to NodeObjectiveSpec("minecraft_efficiency", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 1, scaleWithDifficulty = false, label = "Possiedi almeno un Piccone di Pietra"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 512, label = "Rompi {target} blocchi con i tools")
        )),
        "minecraft_fortune" to NodeObjectiveSpec("minecraft_fortune", listOf(
            ConditionSpec(ConditionType.CRAFT_ITEM, "pickaxe", 1, scaleWithDifficulty = false, label = "Crafta un Piccone"),
            ConditionSpec(ConditionType.ORE_CATEGORIES, "ores", 64, secondaryCount = 4, label = "Mina {target} minerali di 4 categorie diverse")
        )),
        "minecraft_silk_touch" to NodeObjectiveSpec("minecraft_silk_touch", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "pickaxe", 2, scaleWithDifficulty = false, label = "Possiedi un Piccone di Ferro+"),
            ConditionSpec(ConditionType.COUNTER, "stone_mined", 256, label = "Mina {target} blocchi solidi")
        )),
        "minecraft_looting" to NodeObjectiveSpec("minecraft_looting", listOf(
            ConditionSpec(ConditionType.HAS_TOOL_TIER, "sword_or_axe", 0, scaleWithDifficulty = false, label = "Impugna Spada o Ascia"),
            ConditionSpec(ConditionType.COUNTER, "total_mob_kills", 100, label = "Uccidi {target} mob")
        )),
        "minecraft_thorns" to NodeObjectiveSpec("minecraft_thorns", listOf(
            ConditionSpec(ConditionType.FULL_ARMOR_TIER, "armor", 2, scaleWithDifficulty = false, label = "Set armatura completo in Ferro o superiore"),
            ConditionSpec(ConditionType.COUNTER, "unarmed_kills", 10, label = "Uccidi {target} mob a mani nude")
        )),
        "eldrich_surge_katana" to NodeObjectiveSpec("eldrich_surge_katana", listOf(
            ConditionSpec(ConditionType.COUNTER, "total_mob_kills", 10000, label = "Uccidi {target} mob")
        )),
        "eldrich_surge_undead_slayer" to NodeObjectiveSpec("eldrich_surge_undead_slayer", listOf(
            ConditionSpec(ConditionType.COUNTER, "undead_kills", 7500, label = "Uccidi {target} non-morti")
        )),
        "minecraft_power" to NodeObjectiveSpec("minecraft_power", listOf(
            ConditionSpec(ConditionType.CRAFT_ITEM, "bow", 1, scaleWithDifficulty = false, label = "Crafta un Arco"),
            ConditionSpec(ConditionType.COUNTER, "bow_kill_at_lv30", 1, scaleWithDifficulty = false, label = "Uccidi un mob con l'Arco al Livello XP 30+")
        )),
        "eldrich_surge_critical_chance" to NodeObjectiveSpec("eldrich_surge_critical_chance", listOf(
            ConditionSpec(ConditionType.COUNTER, "crit_hits", 50, label = "Metti a segno {target} colpi critici")
        )),
        "eldrich_surge_critical_damage" to NodeObjectiveSpec("eldrich_surge_critical_damage", listOf(
            ConditionSpec(ConditionType.COUNTER, "crit_damage", 1500, label = "Infliggi {target} danni critici totali")
        )),

        // Nodi Gate Intermedi (simbolo tool senza enchant diretto)
        "gate_sword_2" to NodeObjectiveSpec("gate_sword_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "sword", 1, enchants = listOf("eldrich-surge:katana", "minecraft:knockback"), scaleWithDifficulty = false, label = "Spada con Katana + Knockback"),
            ConditionSpec(ConditionType.COUNTER, "sword_kills", 250, label = "Uccidi {target} mob con la Spada")
        )),
        "gate_bow_2" to NodeObjectiveSpec("gate_bow_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "bow", 1, enchants = listOf("minecraft:power", "minecraft:punch"), scaleWithDifficulty = false, label = "Arco con Power + Punch"),
            ConditionSpec(ConditionType.COUNTER, "bow_kills", 100, label = "Uccidi {target} mob con l'Arco")
        )),
        "gate_tools_2" to NodeObjectiveSpec("gate_tools_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "pickaxe", 1, enchants = listOf("minecraft:efficiency", "minecraft:fortune"), scaleWithDifficulty = false, label = "Piccone con Efficiency + Fortune"),
            ConditionSpec(ConditionType.COUNTER, "blocks_mined", 1024, label = "Mina {target} blocchi")
        )),
        "gate_armor_2" to NodeObjectiveSpec("gate_armor_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "armor", 1, enchants = listOf("minecraft:protection", "minecraft:thorns"), scaleWithDifficulty = false, label = "Armatura con Protection + Thorns"),
            ConditionSpec(ConditionType.COUNTER, "armor_damage_taken", 500, label = "Assorbi {target} danni")
        )),
        "gate_axe_2" to NodeObjectiveSpec("gate_axe_2", listOf(
            ConditionSpec(ConditionType.EQUIPPED_WITH_ENCHANTS, "axe", 1, enchants = listOf("minecraft:breach"), scaleWithDifficulty = false, label = "Ascia/Mazza con Breach"),
            ConditionSpec(ConditionType.COUNTER, "axe_kills", 100, label = "Uccidi {target} mob con Ascia/Mazza")
        )),
        "gate_spear_2" to NodeObjectiveSpec("gate_spear_2", listOf(
            ConditionSpec(ConditionType.COUNTER, "ranged_hits", 50, label = "Colpisci {target} nemici con Lancia/Tridente")
        ))
    )
}
