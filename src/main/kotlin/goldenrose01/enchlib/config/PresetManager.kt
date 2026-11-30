package goldenrose01.enchlib.config

import goldenrose01.enchlib.api.XpCostCalculator
import org.slf4j.LoggerFactory

/**
 * Gestisce profili/preset di bilanciamento caricabili a runtime.
 */
object PresetManager {
    private val LOGGER = LoggerFactory.getLogger("enchlib-presets")

    enum class PresetProfile(val id: String, val anvilCap: Int, val removeCap: Boolean) {
        VANILLA("vanilla", 39, false),
        HARDCORE("hardcore", 50, false),
        MODDED("modded", 100, true),
        CUSTOM("custom", 39, false)
    }

    @Volatile
    var activeProfile: PresetProfile = PresetProfile.VANILLA
        private set

    fun applyProfile(profileId: String): Boolean {
        val profile = PresetProfile.entries.firstOrNull { it.id.equals(profileId, ignoreCase = true) } ?: return false
        activeProfile = profile
        XpCostCalculator.anvilMaxCostCap = profile.anvilCap
        XpCostCalculator.removeTooExpensiveCap = profile.removeCap
        LOGGER.info("[enchlib] Applied preset profile: ${profile.id} (anvilCap=${profile.anvilCap}, removeCap=${profile.removeCap})")
        return true
    }

    fun availableProfiles(): List<String> = PresetProfile.entries.map { it.id }
}
