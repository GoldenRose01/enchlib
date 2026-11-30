package goldenrose01.enchlib.config

import java.util.concurrent.ConcurrentHashMap

/**
 * Unisce dinamicamente valori di tag da più mod senza sovrascrivere i datapack esistenti.
 */
object DynamicTagMerger {
    private val mergedTags = ConcurrentHashMap<String, MutableSet<String>>()

    fun addTagEntries(tagId: String, vararg entries: String) {
        val set = mergedTags.computeIfAbsent(tagId) { linkedSetOf() }
        synchronized(set) {
            set.addAll(entries)
        }
    }

    fun getTagEntries(tagId: String): Set<String> {
        val set = mergedTags[tagId] ?: return emptySet()
        return synchronized(set) { set.toSet() }
    }

    fun allTags(): Map<String, Set<String>> = mergedTags.mapValues { (_, v) ->
        synchronized(v) { v.toSet() }
    }
}
