package goldenrose01.enchlib.item

/**
 * Classificatore generico di incantamenti per organizzare i libri incantati nei Creative Tab
 * in base a categoria o namespace.
 */
object EnchantmentCreativeClassifier {

    enum class Bucket {
        COMBAT,
        TOOLS,
        ARMOR,
        RANGED,
        CURSE,
        OTHER
    }

    fun classifyById(enchantmentId: String): Bucket {
        val path = enchantmentId.substringAfter(':', enchantmentId).lowercase()
        return when {
            "curse" in path -> Bucket.CURSE
            anyIn(path, "sharpness", "smite", "bane", "fire_aspect", "knockback", "looting", "sweeping", "breach", "density") -> Bucket.COMBAT
            anyIn(path, "efficiency", "silk_touch", "fortune", "unbreaking", "mending") -> Bucket.TOOLS
            anyIn(path, "protection", "thorns", "respiration", "aqua_affinity", "feather_falling", "depth_strider", "frost_walker", "soul_speed") -> Bucket.ARMOR
            anyIn(path, "power", "punch", "flame", "infinity", "multishot", "piercing", "quick_charge", "loyalty", "impaling", "riptide", "channeling") -> Bucket.RANGED
            else -> Bucket.OTHER
        }
    }

    private fun anyIn(text: String, vararg keys: String): Boolean = keys.any { it in text }
}
