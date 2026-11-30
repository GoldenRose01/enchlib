package goldenrose01.enchlib.config

import goldenrose01.enchlib.api.EnchantmentGroupRegistry
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path

/**
 * Esporta le regole di EnchLib (gruppi, tag di compatibilità) come Datapack vanilla-compatibile.
 */
object DatapackExporter {

    fun exportToWorld(server: MinecraftServer, packName: String = "enchlib_exported"): Path {
        val datapacksDir = server.getWorldPath(LevelResource.DATAPACK_DIR)
        val root = datapacksDir.resolve(packName)
        val tagsDir = root.resolve("data/enchlib/tags/enchantment")
        Files.createDirectories(tagsDir)

        val mcmeta = """
            {
              "pack": {
                "pack_format": 61,
                "description": "EnchLib exported enchantment rules"
              }
            }
        """.trimIndent()
        Files.writeString(root.resolve("pack.mcmeta"), mcmeta)

        for (group in EnchantmentGroupRegistry.allGroups()) {
            val valuesJson = group.enchantments.joinToString(",\n    ") { "\"$it\"" }
            val tagJson = """
                {
                  "replace": false,
                  "values": [
                    $valuesJson
                  ]
                }
            """.trimIndent()
            val safeName = group.id.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")
            Files.writeString(tagsDir.resolve("$safeName.json"), tagJson)
        }

        return root
    }
}
