package goldenrose01.enchlib.utils

/**
 * Helper per generare un nome leggibile di fallback quando manca una chiave di traduzione.
 */
object LocalizationFallback {

    fun formatFallbackName(enchantmentId: String): String {
        val path = enchantmentId.substringAfter(':', enchantmentId)
        return path.split('_', '-', '.')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { c -> c.uppercaseChar() }
            }
    }
}
