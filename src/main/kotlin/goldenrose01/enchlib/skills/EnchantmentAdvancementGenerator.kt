package goldenrose01.enchlib.skills

import goldenrose01.enchlib.compat.PuffishSkillsCompat
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object EnchantmentAdvancementGenerator {
    private val json = Json { prettyPrint = true }
    private val grantedAdvancements = ConcurrentHashMap<UUID, MutableSet<String>>()

    data class ObjectiveRule(
        val id: String,
        val parent: String,
        val icon: String,
        val title: String,
        val description: String,
        val frame: String,
        val counterKey: String,
        val targetCount: Int
    )

    val OBJECTIVES: List<ObjectiveRule> = EnchantmentCatalogMetadata.Sector.entries.map { sector ->
        ObjectiveRule(
            id = sector.masteryId,
            parent = "root",
            icon = sector.masteryIcon,
            title = sector.masteryTitle,
            description = sector.masteryObj,
            frame = "goal",
            counterKey = sector.masteryCounter,
            targetCount = sector.masteryTarget
        )
    } + listOf(
        ObjectiveRule("focus_crit", "mastery_sword", "minecraft:flint", "Focus: Maestria Critica", "Metti a segno 15 colpi critici", "challenge", "crit_hits", 15),
        ObjectiveRule("focus_crit_damage", "focus_crit", "minecraft:netherite_axe", "Focus: Impatto Devastante", "Infliggi 250 danni critici totali", "challenge", "crit_damage", 250),
        ObjectiveRule("focus_fire", "mastery_sword", "minecraft:blaze_powder", "Focus: Elementale Fuoco", "Uccidi 10 mob infuocati", "goal", "fire_kills", 10),
        ObjectiveRule("focus_looting", "mastery_sword", "minecraft:gold_ingot", "Focus: Bottino & Fortuna", "Uccidi 30 mob con la Spada", "goal", "sword_kills", 30),
        ObjectiveRule("focus_mining", "mastery_tools", "minecraft:emerald", "Focus: Estrazione Avanzata", "Estrai 32 minerali grezzi", "goal", "ore_mined", 32),
        ObjectiveRule("focus_defense", "mastery_armor", "minecraft:cactus", "Focus: Difesa & Riflessione", "Subisci 25 colpi in mischia con l'armatura", "goal", "armor_hits_taken", 25)
    )

    fun exportAdvancements(server: MinecraftServer) {
        if (!EnchLibOverhaulConfig.get().skillTree.advancementTabEnabled) return
        val advDir = server.getWorldPath(LevelResource.ROOT)
            .resolve("datapacks")
            .resolve("enchlib_skill_tree")
            .resolve("data/enchlib/advancement/enchant_progression")
        exportToDir(advDir)
    }

    fun exportToDir(advDir: Path) {
        Files.createDirectories(advDir)
        writeAdvancement(
            advDir.resolve("root.json"),
            parent = null,
            icon = "minecraft:stick",
            title = "Enchantment Skill Tree",
            description = "Parti dal Tool Stick e completa gli obiettivi per sbloccare armi e incantesimi",
            frame = "task",
            background = "minecraft:textures/gui/advancements/backgrounds/stone.png",
            trigger = "minecraft:tick"
        )
        for (rule in OBJECTIVES) {
            writeAdvancement(
                advDir.resolve("${rule.id}.json"),
                parent = "enchlib:enchant_progression/${rule.parent}",
                icon = rule.icon,
                title = rule.title,
                description = rule.description,
                frame = rule.frame,
                trigger = "minecraft:impossible"
            )
        }
    }

    fun checkObjectiveThresholds(player: ServerPlayer) {
        val cfg = EnchLibOverhaulConfig.get().skillTree
        if (!cfg.enabled || !cfg.advancementTabEnabled) return
        for (rule in OBJECTIVES) {
            val count = PlayerEnchantmentProgression.getObjectiveCount(player, rule.counterKey)
            if (count >= rule.targetCount) {
                grantObjective(player, "enchlib:enchant_progression/${rule.id}")
            }
        }
    }

    fun checkAndGrantRewards(server: MinecraftServer) {
        val cfg = EnchLibOverhaulConfig.get().skillTree
        if (!cfg.enabled || !cfg.advancementTabEnabled) return

        for (player in server.playerList.players) {
            val granted = grantedAdvancements.computeIfAbsent(player.uuid) { mutableSetOf() }
            for (rule in OBJECTIVES) {
                val advId = "enchlib:enchant_progression/${rule.id}"
                if (granted.contains(advId)) continue
                val holder = server.advancements.get(Identifier.parse(advId)) ?: continue
                val progress = player.advancements.getOrStartProgress(holder)
                if (progress.isDone) {
                    granted.add(advId)
                    PlayerEnchantmentProgression.addSkillPoints(player, cfg.skillPointsPerAdvancement)
                    PuffishSkillsCompat.awardSkillPoints(player, cfg.skillPointsPerAdvancement)
                    PuffishSkillsCompat.awardUsageExperience(player, cfg.xpPerAdvancement)
                }
            }
        }
    }

    fun grantObjective(player: ServerPlayer, objectiveId: String) {
        val server = player.level().server
        val holder = server.advancements.get(Identifier.parse(objectiveId)) ?: return
        val progress = player.advancements.getOrStartProgress(holder)
        if (!progress.isDone) {
            for (criterion in progress.remainingCriteria) {
                player.advancements.award(holder, criterion)
            }
        }
    }

    private fun writeAdvancement(
        path: Path,
        parent: String?,
        icon: String,
        title: String,
        description: String,
        frame: String,
        background: String? = null,
        trigger: String
    ) {
        val obj = buildJsonObject {
            if (parent != null) put("parent", parent)
            put("display", buildJsonObject {
                put("icon", buildJsonObject { put("id", icon) })
                put("title", title)
                put("description", description)
                put("frame", frame)
                if (background != null) put("background", background)
                put("show_toast", parent != null)
                put("announce_to_chat", parent != null)
            })
            put("criteria", buildJsonObject {
                put("req", buildJsonObject {
                    put("trigger", trigger)
                })
            })
        }
        Files.writeString(path, json.encodeToString(obj) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
    }
}
