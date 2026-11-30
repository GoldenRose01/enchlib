package goldenrose01.enchlib.config

import goldenrose01.enchlib.api.EnchantmentGroupRegistry
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import org.slf4j.LoggerFactory

/**
 * Valida le configurazioni e i gruppi registrati all'avvio o su comando.
 */
object ConfigValidator {
    private val LOGGER = LoggerFactory.getLogger("enchlib-validator")

    data class ValidationReport(val warnings: List<String>) {
        val isClean: Boolean get() = warnings.isEmpty()
    }

    fun validate(server: MinecraftServer): ValidationReport {
        val warnings = mutableListOf<String>()
        val enchRegistry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)

        for (group in EnchantmentGroupRegistry.allGroups()) {
            if (group.enchantments.isEmpty()) {
                warnings.add("Gruppo '${group.id}' è vuoto.")
            }
            for (enchId in group.enchantments) {
                val parsed = Identifier.tryParse(enchId)
                if (parsed == null) {
                    warnings.add("ID incantamento non valido '$enchId' nel gruppo '${group.id}'.")
                } else if (!enchRegistry.containsKey(parsed)) {
                    warnings.add("Incantamento '$enchId' (gruppo '${group.id}') non trovato nel registry.")
                }
            }
        }

        if (warnings.isEmpty()) {
            LOGGER.info("[enchlib] Config validation passed with 0 warnings.")
        } else {
            warnings.forEach { LOGGER.warn("[enchlib] Validation warning: $it") }
        }
        return ValidationReport(warnings)
    }
}
