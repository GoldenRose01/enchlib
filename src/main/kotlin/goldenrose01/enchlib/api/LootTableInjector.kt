package goldenrose01.enchlib.api

import java.util.concurrent.CopyOnWriteArrayList

/**
 * API per registrare iniezioni di incantamenti nelle loot table in base alla rarità.
 */
object LootTableInjector {
    data class LootEntry(
        val lootTablePattern: String,
        val enchantmentId: String,
        val minLevel: Int = 1,
        val maxLevel: Int = 1,
        val weight: Int = 10
    )

    private val entries = CopyOnWriteArrayList<LootEntry>()

    fun register(entry: LootEntry) {
        entries.add(entry)
    }

    fun getMatchingEntries(lootTableId: String): List<LootEntry> =
        entries.filter { lootTableId.contains(it.lootTablePattern) || it.lootTablePattern == "*" }
}
