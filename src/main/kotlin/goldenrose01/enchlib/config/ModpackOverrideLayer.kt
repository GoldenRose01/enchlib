package goldenrose01.enchlib.config

import java.nio.file.Files
import java.nio.file.Path

/**
 * Livello di configurazione prioritario per modpack maker (config/enchlib/overrides/).
 * Se un file esiste negli override, ha la precedenza sulle impostazioni di default.
 */
object ModpackOverrideLayer {

    fun resolveConfigFile(defaultFile: Path, overridesDir: Path): Path {
        val overrideCandidate = overridesDir.resolve(defaultFile.fileName)
        return if (Files.exists(overrideCandidate)) overrideCandidate else defaultFile
    }

    fun hasOverride(fileName: String, overridesDir: Path): Boolean =
        Files.exists(overridesDir.resolve(fileName))
}
