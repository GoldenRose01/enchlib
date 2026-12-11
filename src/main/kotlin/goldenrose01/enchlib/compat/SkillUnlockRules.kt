package goldenrose01.enchlib.compat

/**
 * Pure rules for the trial-based skill tree (Pufferfish's Skills integration).
 *
 * This file must not reference Minecraft or Puffish types: the decisions are
 * computed from plain data so they can be unit-tested without a running server.
 * [PuffishSkillsCompat] feeds the live player state into [decide] and applies the result.
 */
internal object SkillUnlockRules {
    const val GENERAL_PATH = "general"
    const val ROOT_PREFIX = "root_"

    data class TabLink(
        val categoryPath: String,
        val displayName: String,
        val unlockGateId: String,
        val milestoneGateId: String,
        val milestoneTitle: String
    )

    val TAB_LINKS: List<TabLink> = listOf(
        TabLink("weapons", "Armi", "unlock_tab_weapons", "milestone_weapons", "Sintonia Bellica"),
        TabLink("tools", "Strumenti & Pesca", "unlock_tab_tools", "milestone_tools", "Sintonia Mineraria"),
        TabLink("armor", "Armature", "unlock_tab_armor", "milestone_armor", "Sintonia Difensiva"),
        TabLink("bows", "Archi & Balestre", "unlock_tab_bows", "milestone_bows", "Sintonia Balistica")
    )

    private val LINK_BY_UNLOCK_GATE: Map<String, TabLink> = TAB_LINKS.associateBy { it.unlockGateId }
    private val LINK_BY_MILESTONE_GATE: Map<String, TabLink> = TAB_LINKS.associateBy { it.milestoneGateId }

    sealed interface Decision {
        /** The unlock goes through. */
        data object Allow : Decision

        /** A milestone gate in General needs more unlocked skills in its tab. */
        data class RevertMilestone(val link: TabLink, val unlockedCount: Int, val threshold: Int) : Decision

        /** The skill's trial is not completed yet. */
        data object RevertObjective : Decision
    }

    fun isRootSkill(skillId: String): Boolean = skillId.startsWith(ROOT_PREFIX)

    fun milestoneLinkFor(skillId: String): TabLink? = LINK_BY_MILESTONE_GATE[skillId]

    /**
     * Decides whether an unlock of [skillId] in [categoryPath] is allowed.
     *
     * Order is intentional and mirrors the original handler:
     * 1. root skills are never gated;
     * 2. in General, a milestone gate is checked against its tab's unlocked count only;
     *    if it passes, the objective is NOT checked (milestones have no trial of their own);
     * 3. every other skill must have its trial completed.
     *
     * [countUnlockedIn] receives the category path of the milestone's tab.
     * [isObjectiveCompleted] is only evaluated when it is needed.
     */
    fun decide(
        categoryPath: String,
        skillId: String,
        countUnlockedIn: (String) -> Int,
        threshold: Int,
        isObjectiveCompleted: () -> Boolean
    ): Decision {
        if (isRootSkill(skillId)) return Decision.Allow

        if (categoryPath == GENERAL_PATH) {
            val milestone = milestoneLinkFor(skillId)
            if (milestone != null) {
                val count = countUnlockedIn(milestone.categoryPath)
                return if (count < threshold) {
                    Decision.RevertMilestone(milestone, count, threshold)
                } else {
                    Decision.Allow
                }
            }
        }

        return if (isObjectiveCompleted()) Decision.Allow else Decision.RevertObjective
    }

    /**
     * After an allowed unlock: returns the tab that should open, if [skillId] is a tab gate in General.
     */
    fun tabToUnlock(categoryPath: String, skillId: String): TabLink? =
        if (categoryPath == GENERAL_PATH) LINK_BY_UNLOCK_GATE[skillId] else null
}
