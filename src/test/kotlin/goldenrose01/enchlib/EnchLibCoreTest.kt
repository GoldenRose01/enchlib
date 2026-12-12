package goldenrose01.enchlib

import goldenrose01.enchlib.api.ComboStackCounter
import goldenrose01.enchlib.api.EnchantmentCooldownManager
import goldenrose01.enchlib.api.XpCostCalculator
import goldenrose01.enchlib.api.registerEnchantmentGroup
import goldenrose01.enchlib.api.EnchantmentGroupRegistry
import goldenrose01.enchlib.config.ConfigMigrationEngine
import goldenrose01.enchlib.utils.LocalizationFallback
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnchLibCoreTest {

    @Test
    fun `xp cost calculator respects cap and rarity`() {
        XpCostCalculator.removeTooExpensiveCap = false
        XpCostCalculator.anvilMaxCostCap = 39
        assertEquals(7, XpCostCalculator.calculateLevelCost(5, 2, "common"))
        assertEquals(30, XpCostCalculator.calculateLevelCost(20, 3, "legendary"))
        assertEquals(39, XpCostCalculator.calculateLevelCost(200, 3, "legendary"))
        assertTrue(XpCostCalculator.isTooExpensive(40))
    }

    @Test
    fun `logarithmic cost grows every level but less each time`() {
        val costs = (0..200).map { XpCostCalculator.logarithmicCost(it) }
        assertTrue(costs.zipWithNext().all { (a, b) -> b >= a })
        val firstHalfGrowth = costs[100] - costs[0]
        val secondHalfGrowth = costs[200] - costs[100]
        assertTrue(secondHalfGrowth < firstHalfGrowth)
        assertTrue(costs[200] < 200)
    }

    @Test
    fun `enchantment group dsl registers mutually exclusive groups`() {
        EnchantmentGroupRegistry.clear()
        registerEnchantmentGroup("test_damage") {
            mutuallyExclusive = true
            include("minecraft:sharpness", "minecraft:smite")
        }
        assertTrue(EnchantmentGroupRegistry.areIncompatible("minecraft:sharpness", "minecraft:smite"))
        assertFalse(EnchantmentGroupRegistry.areIncompatible("minecraft:sharpness", "minecraft:unbreaking"))
    }

    @Test
    fun `combo stack counter and cooldown manager work per player`() {
        val id = UUID.randomUUID()
        assertEquals(1, ComboStackCounter.increment(id, "strike", maxStacks = 3))
        assertEquals(2, ComboStackCounter.increment(id, "strike", maxStacks = 3))
        ComboStackCounter.reset(id, "strike")
        assertEquals(0, ComboStackCounter.getStacks(id, "strike"))

        EnchantmentCooldownManager.setCooldown(id, "dash", 5000L)
        assertTrue(EnchantmentCooldownManager.isOnCooldown(id, "dash"))
        EnchantmentCooldownManager.clearPlayer(id)
        assertFalse(EnchantmentCooldownManager.isOnCooldown(id, "dash"))
    }

    @Test
    fun `config migration and localization fallback`() {
        ConfigMigrationEngine.registerStep(2) { it.replace("old_key", "new_key") }
        assertEquals("new_key=1", ConfigMigrationEngine.migrate("old_key=1", 1, 2))
        assertEquals("Void Strike", LocalizationFallback.formatFallbackName("eldrich:void_strike"))
    }
}
