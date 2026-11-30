package goldenrose01.enchlib.utils

import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * Audit log strutturato per admin SMP: registra eventi rilevanti (es. incantamenti oltre il cap vanilla).
 */
object AdminAuditLog {
    private val LOGGER = LoggerFactory.getLogger("enchlib-audit")

    @Volatile
    var enabled: Boolean = true

    private const val MAX_ENTRIES = 200
    private val recentEntries = ConcurrentLinkedDeque<String>()

    fun record(playerName: String, action: String, details: String) {
        if (!enabled) return
        val entry = "[AUDIT] player=$playerName action=$action details=$details"
        LOGGER.info(entry)
        recentEntries.addFirst(entry)
        while (recentEntries.size > MAX_ENTRIES) {
            recentEntries.pollLast()
        }
    }

    fun getRecent(limit: Int = 20): List<String> =
        recentEntries.take(limit.coerceAtLeast(1))
}
