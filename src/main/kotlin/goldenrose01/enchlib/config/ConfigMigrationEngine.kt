package goldenrose01.enchlib.config

/**
 * Motore di migrazione per aggiornare vecchi file .config/.json5 tra versioni dello schema.
 */
object ConfigMigrationEngine {
    fun interface MigrationStep {
        fun migrate(content: String): String
    }

    private val steps = sortedMapOf<Int, MigrationStep>()

    fun registerStep(targetVersion: Int, step: MigrationStep) {
        steps[targetVersion] = step
    }

    fun migrate(content: String, fromVersion: Int, toVersion: Int): String {
        var current = content
        for ((version, step) in steps) {
            if (version in (fromVersion + 1)..toVersion) {
                current = step.migrate(current)
            }
        }
        return current
    }
}
