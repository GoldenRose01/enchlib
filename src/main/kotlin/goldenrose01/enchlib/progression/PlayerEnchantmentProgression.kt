package goldenrose01.enchlib.progression

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.config.GlobalConfigIO
import goldenrose01.enchlib.network.PlayerProgressionSyncPayload
import goldenrose01.enchlib.skills.EnchantmentCatalogMetadata
import goldenrose01.enchlib.utils.EnchLogger
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object PlayerEnchantmentProgression {
    @Serializable
    data class PlayerData(
        val unlockedLevels: MutableMap<String, Int> = mutableMapOf(),
        val usageXp: MutableMap<String, Int> = mutableMapOf(),
        val objectiveCounters: MutableMap<String, Int> = mutableMapOf(),
        val oreCategoriesMined: MutableMap<String, Int> = mutableMapOf(),
        val craftedItems: MutableSet<String> = mutableSetOf(),
        val toolsSeenAtOne: MutableSet<String> = mutableSetOf(),
        val unlockedNodes: MutableSet<String> = mutableSetOf(),
        var skillPoints: Int = 0
    )

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val serverStates = ConcurrentHashMap<UUID, PlayerData>()

    @Volatile
    private var clientState: PlayerData = PlayerData()

    @JvmStatic
    fun getPlayerData(player: ServerPlayer): PlayerData =
        serverStates.computeIfAbsent(player.uuid) { loadFromDisk(player.uuid) }

    @JvmStatic
    fun getClientData(): PlayerData = clientState

    @JvmStatic
    fun applyClientSync(payload: PlayerProgressionSyncPayload) {
        clientState = PlayerData(
            unlockedLevels = payload.unlockedLevels.toMutableMap(),
            usageXp = payload.usageXp.toMutableMap(),
            skillPoints = payload.skillPoints
        )
    }

    @JvmStatic
    fun clearClientSync() {
        clientState = PlayerData()
    }

    @JvmStatic
    fun getUnlockedLevel(player: Player?, enchantmentId: String): Int {
        if (player == null) return 0
        return if (player is ServerPlayer) {
            getPlayerData(player).unlockedLevels[enchantmentId] ?: 0
        } else {
            clientState.unlockedLevels[enchantmentId] ?: 0
        }
    }

    @JvmStatic
    fun isUnlocked(player: Player?, enchantmentId: String): Boolean =
        getUnlockedLevel(player, enchantmentId) > 0

    @JvmStatic
    fun getUsageXp(player: Player?, enchantmentId: String): Int {
        if (player == null) return 0
        return if (player is ServerPlayer) {
            getPlayerData(player).usageXp[enchantmentId] ?: 0
        } else {
            clientState.usageXp[enchantmentId] ?: 0
        }
    }

    @JvmStatic
    fun xpRequiredForNextLevel(currentLevel: Int): Int {
        val cfg = EnchLibOverhaulConfig.get().progressiveEnchanting
        val lvl = max(1, currentLevel)
        return (cfg.xpPerLevelBase * cfg.xpPerLevelMultiplier.pow((lvl - 1).toDouble())).toInt().coerceAtLeast(10)
    }

    @JvmStatic
    fun setUnlockedLevel(player: ServerPlayer, enchantmentId: String, level: Int) {
        val data = getPlayerData(player)
        if (level <= 0) {
            data.unlockedLevels.remove(enchantmentId)
        } else {
            data.unlockedLevels[enchantmentId] = level
        }
        saveToDisk(player.uuid, data)
        syncToClient(player)
    }

    @JvmStatic
    fun incrementObjective(player: ServerPlayer, counterKey: String, amount: Int = 1): Int {
        if (amount <= 0) return getObjectiveCount(player, counterKey)
        val data = getPlayerData(player)
        val next = (data.objectiveCounters[counterKey] ?: 0) + amount
        data.objectiveCounters[counterKey] = next
        saveToDisk(player.uuid, data)
        return next
    }

    @JvmStatic
    fun getObjectiveCount(player: ServerPlayer, counterKey: String): Int =
        getPlayerData(player).objectiveCounters[counterKey] ?: 0

    @JvmStatic
    fun recordOreCategoryMined(player: ServerPlayer, category: String) {
        val data = getPlayerData(player)
        data.oreCategoriesMined[category] = (data.oreCategoriesMined[category] ?: 0) + 1
        saveToDisk(player.uuid, data)
    }

    @JvmStatic
    fun recordCraftedItem(player: ServerPlayer, category: String) {
        val data = getPlayerData(player)
        if (data.craftedItems.add(category)) {
            saveToDisk(player.uuid, data)
        }
    }

    @JvmStatic
    fun recordToolAtOneDurability(player: ServerPlayer, toolSignature: String) {
        val data = getPlayerData(player)
        if (data.toolsSeenAtOne.add(toolSignature)) {
            data.objectiveCounters["tools_at_one_durability"] = data.toolsSeenAtOne.size
            saveToDisk(player.uuid, data)
        }
    }

    @JvmStatic
    fun updateMaxXpLevel(player: ServerPlayer) {
        val data = getPlayerData(player)
        val cur = data.objectiveCounters["max_xp_level_reached"] ?: 0
        if (player.experienceLevel > cur) {
            data.objectiveCounters["max_xp_level_reached"] = player.experienceLevel
            saveToDisk(player.uuid, data)
        }
    }

    @JvmStatic
    /** Skill tree nodes unlocked by the player (server side). */
    fun unlockedNodes(player: ServerPlayer): Set<String> = getPlayerData(player).unlockedNodes.toSet()

    fun unlockNode(player: ServerPlayer, nodeId: String): Boolean {
        val data = getPlayerData(player)
        if (!data.unlockedNodes.add(nodeId)) return false
        saveToDisk(player.uuid, data)
        return true
    }

    fun addSkillPoints(player: ServerPlayer, amount: Int) {
        if (amount == 0) return
        val data = getPlayerData(player)
        data.skillPoints = max(0, data.skillPoints + amount)
        saveToDisk(player.uuid, data)
        syncToClient(player)
    }

    /**
     * Adds Penchant-style usage XP to an active enchantment and converts completed thresholds
     * into skill tree XP / progression notifications.
     */
    @JvmStatic
    fun addUsageXp(player: ServerPlayer, enchantmentId: String, amount: Int, onThresholdReached: ((ServerPlayer, String, Int) -> Unit)? = null) {
        if (amount <= 0) return
        val cfg = EnchLibOverhaulConfig.get().progressiveEnchanting
        if (!cfg.enabled) return
        val data = getPlayerData(player)
        val unlockedLevel = data.unlockedLevels[enchantmentId] ?: 0
        if (unlockedLevel <= 0) return

        val nextXp = (data.usageXp[enchantmentId] ?: 0) + amount
        val threshold = xpRequiredForNextLevel(unlockedLevel)
        if (nextXp >= threshold) {
            data.usageXp[enchantmentId] = nextXp - threshold
            data.skillPoints += 1
            val maxAllowed = EnchantmentCatalogMetadata.ALL.firstOrNull { it.id == enchantmentId }?.maxLevel ?: 10
            val newLevel = (unlockedLevel + 1).coerceAtMost(maxAllowed)
            data.unlockedLevels[enchantmentId] = newLevel
            onThresholdReached?.invoke(player, enchantmentId, newLevel)
        } else {
            data.usageXp[enchantmentId] = nextXp
        }
        saveToDisk(player.uuid, data)
        syncToClient(player)
    }

    /**
     * Computes the effective enchantment level on an item held/equipped by [player].
     * - Locked enchantments (skillLevel == 0) are disabled (returns 0).
     * - If syncEquippedItemLevelsToPlayerSkill is enabled, active enchantments scale to the player's skill level,
     *   while looted items with higher levels are capped unless the player has reached that skill level.
     */
    @JvmStatic
    fun resolveEffectiveLevel(player: Player?, enchantmentId: String, itemStoredLevel: Int): Int {
        if (itemStoredLevel <= 0) return 0
        val cfg = EnchLibOverhaulConfig.get()
        if (!cfg.progressiveEnchanting.enabled || player == null) return itemStoredLevel

        val skillLevel = getUnlockedLevel(player, enchantmentId)
        if (skillLevel <= 0) {
            return if (cfg.progressiveEnchanting.disableLockedEnchantments) 0 else itemStoredLevel
        }

        if (cfg.skillTree.syncEquippedItemLevelsToPlayerSkill) {
            return if (cfg.progressiveEnchanting.capLootedEnchantmentsToSkillLevel && itemStoredLevel > skillLevel) {
                skillLevel
            } else {
                skillLevel
            }
        }
        return if (cfg.progressiveEnchanting.capLootedEnchantmentsToSkillLevel) {
            min(itemStoredLevel, skillLevel)
        } else {
            itemStoredLevel
        }
    }

    @JvmStatic
    fun syncToClient(player: ServerPlayer) {
        if (!ServerPlayNetworking.canSend(player, PlayerProgressionSyncPayload.TYPE)) return
        val data = getPlayerData(player)
        ServerPlayNetworking.send(
            player,
            PlayerProgressionSyncPayload(
                unlockedLevels = HashMap(data.unlockedLevels),
                usageXp = HashMap(data.usageXp),
                skillPoints = data.skillPoints
            )
        )
    }

    fun onPlayerJoin(player: ServerPlayer) {
        serverStates[player.uuid] = loadFromDisk(player.uuid)
        syncToClient(player)
    }

    fun onPlayerDisconnect(player: ServerPlayer) {
        serverStates.remove(player.uuid)?.let { saveToDisk(player.uuid, it) }
    }

    fun onServerStopping(server: MinecraftServer) {
        serverStates.forEach { (uuid, data) -> saveToDisk(uuid, data) }
        serverStates.clear()
    }

    private fun playerFile(uuid: UUID): Path =
        GlobalConfigIO.baseDir().resolve("player_progression").resolve("$uuid.json")

    private fun loadFromDisk(uuid: UUID): PlayerData {
        val file = playerFile(uuid)
        if (!Files.exists(file)) return PlayerData()
        return runCatching {
            json.decodeFromString<PlayerData>(Files.readString(file))
        }.getOrElse {
            EnchLogger.warn("Impossibile caricare progressione player $uuid: ${it.message}")
            PlayerData()
        }
    }

    private fun saveToDisk(uuid: UUID, data: PlayerData) {
        runCatching {
            val file = playerFile(uuid)
            Files.createDirectories(file.parent)
            Files.writeString(
                file,
                json.encodeToString(data) + "\n",
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
            )
        }.onFailure {
            EnchLogger.warn("Impossibile salvare progressione player $uuid: ${it.message}")
        }
    }
}
