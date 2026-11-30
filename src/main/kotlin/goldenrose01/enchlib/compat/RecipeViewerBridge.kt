package goldenrose01.enchlib.compat

import goldenrose01.enchlib.api.EnchantmentGroupRegistry

/**
 * Stub opzionale per esporre regole di compatibilità e metadati a REI / EMI / JEI.
 */
object RecipeViewerBridge {
    data class EnchantmentInfoEntry(
        val groupId: String,
        val enchantments: Set<String>,
        val mutuallyExclusive: Boolean
    )

    fun collectInfoEntries(): List<EnchantmentInfoEntry> =
        EnchantmentGroupRegistry.allGroups().map {
            EnchantmentInfoEntry(it.id, it.enchantments, it.mutuallyExclusive)
        }
}
