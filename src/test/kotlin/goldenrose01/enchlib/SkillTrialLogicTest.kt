package goldenrose01.enchlib

import goldenrose01.enchlib.compat.SkillUnlockRules
import goldenrose01.enchlib.compat.SkillUnlockRules.Decision
import goldenrose01.enchlib.skills.EnchantmentObjectivesConfig
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig
import net.minecraft.SharedConstants
import net.minecraft.server.Bootstrap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkillTrialLogicTest {

    private fun decide(
        path: String,
        skill: String,
        count: Int = 0,
        completed: Boolean = false,
        threshold: Int = SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD,
        onCount: (String) -> Unit = {},
        onObjective: () -> Unit = {}
    ): Decision = SkillUnlockRules.decide(
        categoryPath = path,
        skillId = skill,
        countUnlockedIn = { p -> onCount(p); count },
        threshold = threshold,
        isObjectiveCompleted = { onObjective(); completed }
    )

    // --- Trial completion on normal skills ---

    @Test
    fun `normal skill with incomplete trial is reverted`() {
        assertEquals(Decision.RevertObjective, decide("weapons", "minecraft:sharpness", completed = false))
    }

    @Test
    fun `normal skill with completed trial is allowed`() {
        assertEquals(Decision.Allow, decide("weapons", "minecraft:sharpness", completed = true))
    }

    @Test
    fun `root skills are never gated`() {
        var objectiveChecked = false
        val result = decide("weapons", "root_weapons", completed = false, onObjective = { objectiveChecked = true })
        assertEquals(Decision.Allow, result)
        assertFalse(objectiveChecked, "root skills must not evaluate objectives")
    }

    // --- Milestone gates in General ---

    @Test
    fun `milestone gate below threshold is reverted with the real count`() {
        val result = decide("general", "milestone_weapons", count = 4)
        assertIs<Decision.RevertMilestone>(result)
        assertEquals("weapons", result.link.categoryPath)
        assertEquals(4, result.unlockedCount)
        assertEquals(SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD, result.threshold)
    }

    @Test
    fun `milestone gate at threshold is allowed`() {
        assertEquals(Decision.Allow, decide("general", "milestone_weapons", count = 5))
    }

    @Test
    fun `milestone gate counts unlocked skills in its own tab only`() {
        val counted = mutableListOf<String>()
        decide("general", "milestone_tools", count = 0, onCount = { counted += it })
        assertEquals(listOf("tools"), counted)
    }

    @Test
    fun `milestone gate passing does not evaluate its trial`() {
        // Milestones have no objectives of their own: the threshold is the whole requirement.
        var objectiveChecked = false
        val result = decide(
            "general", "milestone_armor", count = 5, completed = false,
            onObjective = { objectiveChecked = true }
        )
        assertEquals(Decision.Allow, result)
        assertFalse(objectiveChecked)
    }

    @Test
    fun `milestone ids outside General are treated as ordinary skills`() {
        assertEquals(Decision.RevertObjective, decide("weapons", "milestone_weapons", count = 9, completed = false))
    }

    // --- Tab unlock gates ---

    @Test
    fun `tab gate with incomplete trial is reverted`() {
        assertEquals(Decision.RevertObjective, decide("general", "unlock_tab_weapons", completed = false))
    }

    @Test
    fun `completed tab gate opens its tab`() {
        assertEquals(Decision.Allow, decide("general", "unlock_tab_weapons", completed = true))
        val link = SkillUnlockRules.tabToUnlock("general", "unlock_tab_weapons")
        assertNotNull(link)
        assertEquals("weapons", link.categoryPath)
        assertEquals("milestone_weapons", link.milestoneGateId)
    }

    @Test
    fun `tab gate ids outside General do not open tabs`() {
        assertNull(SkillUnlockRules.tabToUnlock("weapons", "unlock_tab_weapons"))
    }

    @Test
    fun `ordinary General skills open no tab`() {
        assertNull(SkillUnlockRules.tabToUnlock("general", "minecraft:unbreaking"))
    }

    // --- Data integrity between the rules and the layout ---

    private val layout by lazy {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()
        SkillTreeLayoutConfig.TreeLayout()
    }

    @Test
    fun `every tab link points to an existing category`() {
        val categories = layout.categories.map { it.id }.toSet()
        for (link in SkillUnlockRules.TAB_LINKS) {
            assertTrue(link.categoryPath in categories, "Category '${link.categoryPath}' missing from layout")
        }
    }

    @Test
    fun `every tab gate and milestone gate exists in General and is wired in order`() {
        val general = layout.nodes.filter { it.category == SkillUnlockRules.GENERAL_PATH }.associateBy { it.id }
        for (link in SkillUnlockRules.TAB_LINKS) {
            val unlock = general[link.unlockGateId]
            val milestone = general[link.milestoneGateId]
            assertNotNull(unlock, "Missing tab gate '${link.unlockGateId}' in General")
            assertNotNull(milestone, "Missing milestone gate '${link.milestoneGateId}' in General")
            assertEquals(listOf("root_general"), unlock.parents, "Tab gate '${unlock.id}' must hang from the General root")
            assertEquals(listOf(link.unlockGateId), milestone.parents, "Milestone '${milestone.id}' must follow its tab gate")
        }
    }

    @Test
    fun `every tab gate has an objective defined`() {
        for (link in SkillUnlockRules.TAB_LINKS) {
            assertTrue(
                EnchantmentObjectivesConfig.getConditionsForNode(link.unlockGateId).isNotEmpty(),
                "Tab gate '${link.unlockGateId}' has no trial: it would unlock for free"
            )
        }
    }

    @Test
    fun `milestone gates are not enchantment nodes`() {
        // A milestone with an enchantment attached would bypass its gate logic.
        val milestones = layout.nodes.filter { it.id in SkillUnlockRules.TAB_LINKS.map { l -> l.milestoneGateId } }
        assertTrue(milestones.isNotEmpty())
        assertTrue(milestones.all { it.enchantmentId == null })
        assertFalse(milestones.any { it.parents.isEmpty() })
    }
}
