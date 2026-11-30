package goldenrose01.enchlib.config

import java.nio.file.Files
import java.nio.file.Path

/**
 * Genera file .schema.json per i file di configurazione JSON5 di EnchLib,
 * offrendo autocompilazione e validazione in VS Code.
 */
object JsonSchemaGenerator {

    fun generateEnchantmentDetailsSchema(outputPath: Path): Path {
        val schema = """
            {
              "${"$"}schema": "https://json-schema.org/draft/2020-12/schema",
              "title": "EnchLib Enchantment Details",
              "type": "object",
              "additionalProperties": {
                "type": "object",
                "properties": {
                  "maxLevel": { "type": "integer", "minimum": 1 },
                  "rarity": { "type": "string", "enum": ["common", "uncommon", "rare", "very_rare", "epic", "legendary"] },
                  "enabled": { "type": "boolean" }
                }
              }
            }
        """.trimIndent()
        Files.createDirectories(outputPath.parent)
        Files.writeString(outputPath, schema)
        return outputPath
    }
}
