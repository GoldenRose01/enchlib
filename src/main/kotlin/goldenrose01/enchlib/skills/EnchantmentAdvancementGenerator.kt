package goldenrose01.enchlib.skills

import goldenrose01.enchlib.compat.PuffishSkillsCompat
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

    private val objectiveIds = listOf(
        "enchlib:enchant_progression/root",
        "enchlib:enchant_progression/first_enchant",
        "enchlib:enchant_progression/generic_mastery",
        "enchlib:enchant_progression/weapon_branch",
        "enchlib:enchant_progression/critical_mastery"
    )

    fun exportAdvancements(server: MinecraftServer) {
        if (!EnchLibOverhaulConfig.get().skillTree.advancementTabEnabled) return
        val advDir = server.getWorldPath(LevelResource.ROOT)
            .resolve("datapacks")
            .resolve("enchlib_skill_tree")
            .resolve("data/enchlib/advancement/enchant_progression")
        Files.createDirectories(advDir)

        writeAdvancement(
            advDir.resolve("root.json"),
            parent = null,
            icon = "minecraft:stick",
            title = "Enchantment Skill Tree",
            description = "Begin your progression from the Tool Stick to unlock weapon enchantments",
            frame = "task",
            background = "minecraft:textures/gui/advancements/backgrounds/stone.png",
            trigger = "minecraft:tick"
        )

        writeAdvancement(
            advDir.resolve("first_enchant.json"),
            parent = "enchlib:enchant_progression/root",
            icon = "minecraft:enchanted_book",
            title = "First Awakening",
            description = "Enchant an item using the reworked Enchanting Table",
            frame = "task",
            trigger = "minecraft:enchanted_item"
        )

        writeAdvancement(
            advDir.resolve("generic_mastery.json"),
            parent = "enchlib:enchant_progression/first_enchant",
            icon = "minecraft:experience_bottle",
            title = "Generic Mastery",
            description = "Gain enchantment usage XP through combat or mining",
            frame = "goal",
            trigger = "minecraft:impossible"
        )

        writeAdvancement(
            advDir.resolve("weapon_branch.json"),
            parent = "enchlib:enchant_progression/generic_mastery",
            icon = "minecraft:diamond_sword",
            title = "Weapon Specialization",
            description = "Unlock a weapon branch in the circular Skill Tree",
            frame = "goal",
            trigger = "minecraft:impossible"
        )

        writeAdvancement(
            advDir.resolve("critical_mastery.json"),
            parent = "enchlib:enchant_progression/weapon_branch",
            icon = "minecraft:flint",
            title = "Critical Convergence",
            description = "Bridge weapon branches through Critical Strike mastery",
            frame = "challenge",
            trigger = "minecraft:impossible"
        )
    }

    fun checkAndGrantRewards(server: MinecraftServer) {
        val cfg = EnchLibOverhaulConfig.get().skillTree
        if (!cfg.enabled || !cfg.advancementTabEnabled) return

        for (player in server.playerList.players) {
            val granted = grantedAdvancements.computeIfAbsent(player.uuid) { mutableSetOf() }
            for (advId in objectiveIds) {
                if (granted.contains(advId)) continue
                val holder = server.advancements.get(net.minecraft.resources.Identifier.parse(advId)) ?: continue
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
        val holder = server.advancements.get(net.minecraft.resources.Identifier.parse(objectiveId)) ?: return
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
