package goldenrose01.enchlib.api

import java.util.concurrent.ConcurrentHashMap

/**
 * DSL e registro dinamico per gruppi di compatibilità e categorie di incantamenti.
 * Permette alle mod dipendenti di definire regole via codice oltre che via JSON5.
 */
object EnchantmentGroupRegistry {

    data class GroupDefinition(
        val id: String,
        val enchantments: Set<String>,
        val mutuallyExclusive: Boolean,
        val category: String?
    )

    private val groups = ConcurrentHashMap<String, GroupDefinition>()

    fun register(definition: GroupDefinition) {
        groups[definition.id] = definition
    }

    fun getGroup(id: String): GroupDefinition? = groups[id]

    fun allGroups(): Collection<GroupDefinition> = groups.values

    fun areIncompatible(enchA: String, enchB: String): Boolean {
        if (enchA == enchB) return false
        return groups.values.any { group ->
            group.mutuallyExclusive && enchA in group.enchantments && enchB in group.enchantments
        }
    }

    fun clear() {
        groups.clear()
    }
}

class EnchantmentGroupBuilder(private val id: String) {
    private val enchantments = linkedSetOf<String>()
    var mutuallyExclusive: Boolean = false
    var category: String? = null

    fun include(vararg enchantmentIds: String) {
        enchantments.addAll(enchantmentIds)
    }

    fun build(): EnchantmentGroupRegistry.GroupDefinition =
        EnchantmentGroupRegistry.GroupDefinition(id, enchantments.toSet(), mutuallyExclusive, category)
}

fun registerEnchantmentGroup(id: String, block: EnchantmentGroupBuilder.() -> Unit): EnchantmentGroupRegistry.GroupDefinition {
    val builder = EnchantmentGroupBuilder(id).apply(block)
    return builder.build().also { EnchantmentGroupRegistry.register(it) }
}
