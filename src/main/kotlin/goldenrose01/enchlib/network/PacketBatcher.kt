package goldenrose01.enchlib.network

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Raggruppa più aggiornamenti di stato/config per giocatore in un unico batch
 * per ridurre il traffico di rete nei server affollati.
 */
object PacketBatcher {
    data class BatchEntry(val channel: String, val payload: String)

    private val queues = ConcurrentHashMap<UUID, ConcurrentLinkedQueue<BatchEntry>>()

    fun enqueue(playerId: UUID, channel: String, payload: String) {
        queues.computeIfAbsent(playerId) { ConcurrentLinkedQueue() }
            .add(BatchEntry(channel, payload))
    }

    fun flush(playerId: UUID): List<BatchEntry> {
        val queue = queues[playerId] ?: return emptyList()
        val drained = mutableListOf<BatchEntry>()
        while (true) {
            val item = queue.poll() ?: break
            drained.add(item)
        }
        return drained
    }

    fun clear(playerId: UUID) {
        queues.remove(playerId)
    }
}
