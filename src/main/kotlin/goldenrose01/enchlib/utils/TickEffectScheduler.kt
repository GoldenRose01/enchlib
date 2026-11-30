package goldenrose01.enchlib.utils

import net.minecraft.server.MinecraftServer
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Scheduler periodico leggero per eseguire effetti a intervalli regolari di tick.
 */
object TickEffectScheduler {
    private data class ScheduledTask(
        val id: String,
        val intervalTicks: Int,
        val action: (MinecraftServer) -> Unit
    )

    private val tasks = CopyOnWriteArrayList<ScheduledTask>()
    private var tickCounter: Long = 0L

    fun register(id: String, intervalTicks: Int, action: (MinecraftServer) -> Unit) {
        if (intervalTicks <= 0) return
        tasks.removeIf { it.id == id }
        tasks.add(ScheduledTask(id, intervalTicks, action))
    }

    fun unregister(id: String) {
        tasks.removeIf { it.id == id }
    }

    fun tick(server: MinecraftServer) {
        tickCounter++
        for (task in tasks) {
            if (tickCounter % task.intervalTicks == 0L) {
                task.action(server)
            }
        }
    }
}
