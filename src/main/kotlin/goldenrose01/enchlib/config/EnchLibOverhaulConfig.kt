package goldenrose01.enchlib.config

import goldenrose01.enchlib.utils.EnchLogger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

@OptIn(ExperimentalSerializationApi::class)
object EnchLibOverhaulConfig {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        allowComments = true
        allowTrailingComma = true
        encodeDefaults = true
    }

    @Serializable
    data class ProgressiveEnchantingSettings(
        val enabled: Boolean = true,
        val xpPerAttack: Int = 2,
        val xpPerKill: Int = 8,
        val xpPerBlockBreak: Int = 1,
        val xpPerDamageTaken: Int = 3,
        val xpPerBowShot: Int = 2,
        val xpPerLevelBase: Int = 30,
        val xpPerLevelMultiplier: Double = 1.5,
        val disableLockedEnchantments: Boolean = true,
        val capLootedEnchantmentsToSkillLevel: Boolean = true,
        val grayOutLockedTooltips: Boolean = true
    )

    @Serializable
    data class TableReworkSettings(
        val enabled: Boolean = true,
        val bookshelfRadius: Int = 4,
        val allowChiseledBookshelves: Boolean = true,
        val allowDisenchanting: Boolean = true,
        val noRngDeterministicSelection: Boolean = true,
        val xpCostPerEnchantment: Int = 2,
        val lapisCostPerEnchantment: Int = 1,
        val requireBookInShelvesToUnlock: Boolean = false
    )

    @Serializable
    data class SkillTreeSettings(
        val enabled: Boolean = true,
        val puffishIntegrationEnabled: Boolean = true,
        val advancementTabEnabled: Boolean = true,
        val autoGenerateTreeFromConfig: Boolean = true,
        val syncEquippedItemLevelsToPlayerSkill: Boolean = true,
        val xpPerAdvancement: Int = 30,
        val skillPointsPerAdvancement: Int = 1,
        val bypassObjectiveCost: Int = 5,
        val autoUnlockOnObjective: Boolean = false,
        var skillDifficultyOverride: Double? = null,
        val layoutVersion: Int = 2
    )

    @Serializable
    data class CriticalStrikeSettings(
        val enabled: Boolean = true,
        val disableVanillaJumpCrits: Boolean = true,
        val baseCritChance: Double = 0.05,
        val baseCritDamage: Double = 1.5,
        val enableCachePerTick: Boolean = true,
        val meleeSoundVolume: Float = 1.0f,
        val rangedSoundVolume: Float = 1.0f,
        val particlesEnabled: Boolean = true,
        val potionsEnabled: Boolean = true,
        val sparkleColor: Int = 0xFFD93D,
        val circleColor: Int = 0xFF5533,
        val skullColor: Int = 0xFFFFFF
    )

    @Serializable
    data class Root(
        val progressiveEnchanting: ProgressiveEnchantingSettings = ProgressiveEnchantingSettings(),
        val tableRework: TableReworkSettings = TableReworkSettings(),
        val skillTree: SkillTreeSettings = SkillTreeSettings(),
        val criticalStrike: CriticalStrikeSettings = CriticalStrikeSettings()
    )

    private const val FILE_NAME = "EnchLibOverhaul.json5"

    @Volatile
    private var serverConfig: Root = Root()

    @Volatile
    private var clientOverride: Root? = null

    @JvmStatic
    fun get(): Root = clientOverride ?: serverConfig

    @JvmStatic
    fun load() {
        val file = configFile()
        if (!Files.exists(file)) {
            serverConfig = Root()
            save()
            return
        }
        runCatching {
            val text = Files.readString(file)
            serverConfig = json.decodeFromString<Root>(text)
        }.onFailure {
            EnchLogger.warn("Errore lettura $FILE_NAME, uso valori predefiniti: ${it.message}")
            serverConfig = Root()
        }
    }

    @JvmStatic
    fun save() {
        runCatching {
            val file = configFile()
            Files.createDirectories(file.parent)
            val encoded = json.encodeToString(serverConfig)
            Files.writeString(
                file,
                encoded + "\n",
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
            )
        }.onFailure {
            EnchLogger.warn("Impossibile salvare $FILE_NAME: ${it.message}")
        }
    }

    fun encodeSnapshot(): String = json.encodeToString(serverConfig)

    fun applyClientSnapshot(raw: String) {
        runCatching {
            clientOverride = json.decodeFromString<Root>(raw)
        }.onFailure {
            EnchLogger.warn("Impossibile applicare snapshot EnchLibOverhaul lato client: ${it.message}")
        }
    }

    fun clearClientSnapshot() {
        clientOverride = null
    }

    private fun configFile(): Path = GlobalConfigIO.baseDir().resolve(FILE_NAME)
}
