package goldenrose01.enchlib.skills

import goldenrose01.enchlib.config.GlobalConfigIO
import goldenrose01.enchlib.utils.EnchLogger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalSerializationApi::class)
object SkillTreeLayoutConfig {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        allowComments = true
        allowTrailingComma = true
        encodeDefaults = true
    }

    @Serializable
    data class SkillNodeSpec(
        val id: String,
        val title: String,
        val enchantmentId: String,
        val iconItem: String = "minecraft:enchanted_book",
        val maxLevel: Int = 5,
        val parents: List<String> = emptyList(),
        val bridges: List<String> = emptyList()
    )

    @Serializable
    data class WeaponSectorSpec(
        val id: String,
        val title: String,
        val startAngleDeg: Double,
        val endAngleDeg: Double,
        val baseRadius: Double = 180.0,
        val radiusStep: Double = 78.0,
        val nodes: List<SkillNodeSpec> = emptyList()
    )

    @Serializable
    data class TreeLayout(
        val rootId: String = "root_stick",
        val rootTitle: String = "Tool Stick",
        val rootIconItem: String = "minecraft:stick",
        val genericRadius: Double = 96.0,
        val genericNodes: List<SkillNodeSpec> = defaultGenericNodes(),
        val sectors: List<WeaponSectorSpec> = defaultSectors()
    )

    private fun defaultGenericNodes(): List<SkillNodeSpec> = listOf(
        SkillNodeSpec("gen_unbreaking", "Unbreaking", "minecraft:unbreaking", "minecraft:anvil", 3, listOf("root_stick")),
        SkillNodeSpec("gen_mending", "Mending", "minecraft:mending", "minecraft:experience_bottle", 1, listOf("root_stick")),
        SkillNodeSpec("gen_efficiency", "Efficiency", "minecraft:efficiency", "minecraft:golden_pickaxe", 5, listOf("root_stick"))
    )

    private fun defaultSectors(): List<WeaponSectorSpec> = listOf(
        WeaponSectorSpec(
            id = "sword",
            title = "Sword Branch",
            startAngleDeg = -35.0,
            endAngleDeg = 35.0,
            nodes = listOf(
                SkillNodeSpec("sword_sharpness", "Sharpness", "minecraft:sharpness", "minecraft:iron_sword", 5, listOf("gen_unbreaking")),
                SkillNodeSpec("sword_knockback", "Knockback", "minecraft:knockback", "minecraft:piston", 2, listOf("sword_sharpness")),
                SkillNodeSpec("sword_fire", "Fire Aspect", "minecraft:fire_aspect", "minecraft:blaze_powder", 2, listOf("sword_sharpness"), listOf("bow_flame")),
                SkillNodeSpec("sword_looting", "Looting", "minecraft:looting", "minecraft:emerald", 3, listOf("sword_knockback"), listOf("tool_fortune")),
                SkillNodeSpec("bridge_crit_chance", "Critical Hit", "eldrich-surge:critical_chance", "minecraft:flint", 5, listOf("sword_sharpness"), listOf("axe_smite", "bow_power"))
            )
        ),
        WeaponSectorSpec(
            id = "axe",
            title = "Axe Branch",
            startAngleDeg = 45.0,
            endAngleDeg = 105.0,
            nodes = listOf(
                SkillNodeSpec("axe_smite", "Smite", "minecraft:smite", "minecraft:iron_axe", 5, listOf("gen_unbreaking")),
                SkillNodeSpec("axe_bane", "Bane of Arthropods", "minecraft:bane_of_arthropods", "minecraft:spider_eye", 5, listOf("axe_smite")),
                SkillNodeSpec("bridge_crit_damage", "Critical Impact", "eldrich-surge:critical_damage", "minecraft:diamond_axe", 5, listOf("axe_smite"), listOf("bridge_crit_chance"))
            )
        ),
        WeaponSectorSpec(
            id = "bow",
            title = "Bow & Crossbow Branch",
            startAngleDeg = 115.0,
            endAngleDeg = 185.0,
            nodes = listOf(
                SkillNodeSpec("bow_power", "Power", "minecraft:power", "minecraft:bow", 5, listOf("gen_unbreaking")),
                SkillNodeSpec("bow_punch", "Punch", "minecraft:punch", "minecraft:arrow", 2, listOf("bow_power")),
                SkillNodeSpec("bow_flame", "Flame", "minecraft:flame", "minecraft:fire_charge", 1, listOf("bow_power")),
                SkillNodeSpec("bow_infinity", "Infinity", "minecraft:infinity", "minecraft:spectral_arrow", 1, listOf("bow_punch"))
            )
        ),
        WeaponSectorSpec(
            id = "tools",
            title = "Tools Branch",
            startAngleDeg = 195.0,
            endAngleDeg = 255.0,
            nodes = listOf(
                SkillNodeSpec("tool_fortune", "Fortune", "minecraft:fortune", "minecraft:diamond_pickaxe", 3, listOf("gen_efficiency")),
                SkillNodeSpec("tool_silk", "Silk Touch", "minecraft:silk_touch", "minecraft:feather", 1, listOf("gen_efficiency"))
            )
        ),
        WeaponSectorSpec(
            id = "armor",
            title = "Armor Branch",
            startAngleDeg = 265.0,
            endAngleDeg = 320.0,
            nodes = listOf(
                SkillNodeSpec("armor_protection", "Protection", "minecraft:protection", "minecraft:iron_chestplate", 4, listOf("gen_mending")),
                SkillNodeSpec("armor_feather", "Feather Falling", "minecraft:feather_falling", "minecraft:leather_boots", 4, listOf("armor_protection")),
                SkillNodeSpec("armor_thorns", "Thorns", "minecraft:thorns", "minecraft:cactus", 3, listOf("armor_protection"))
            )
        )
    )

    private const val FILE_NAME = "SkillTreeLayout.json5"

    @Volatile
    var currentLayout: TreeLayout = TreeLayout()
        private set

    fun load(): TreeLayout {
        val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
        if (!Files.exists(file)) {
            currentLayout = TreeLayout()
            save()
            return currentLayout
        }
        runCatching {
            currentLayout = json.decodeFromString<TreeLayout>(Files.readString(file))
        }.onFailure {
            EnchLogger.warn("Errore lettura $FILE_NAME, uso layout predefinito: ${it.message}")
            currentLayout = TreeLayout()
        }
        return currentLayout
    }

    fun save() {
        runCatching {
            val file = GlobalConfigIO.baseDir().resolve(FILE_NAME)
            Files.createDirectories(file.parent)
            Files.writeString(file, json.encodeToString(currentLayout) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        }.onFailure {
            EnchLogger.warn("Impossibile salvare $FILE_NAME: ${it.message}")
        }
    }

    /**
     * Generates the Pufferfish's Skills circular category datapack inside the active world's datapacks folder.
     */
    fun exportPuffishDatapack(server: MinecraftServer) {
        val layout = load()
        val packRoot = server.getWorldPath(LevelResource.ROOT).resolve("datapacks").resolve("enchlib_skill_tree")
        val catDir = packRoot.resolve("data/enchlib/puffish_skills/categories/enchanting")
        Files.createDirectories(catDir)

        // pack.mcmeta
        val packMeta = """
            {
              "pack": {
                "pack_format": 71,
                "description": "EnchLib Circular Enchantment Skill Tree & Advancements"
              }
            }
        """.trimIndent()
        Files.writeString(packRoot.resolve("pack.mcmeta"), packMeta + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)

        // category.json
        val categoryJson = buildJsonObject {
            put("unlocked_by_default", true)
            put("title", "Enchanting Skill Tree")
            put("icon", buildJsonObject {
                put("type", "item")
                put("data", buildJsonObject { put("item", layout.rootIconItem) })
            })
            put("background", "minecraft:textures/block/obsidian.png")
        }
        writeJson(catDir.resolve("category.json"), categoryJson)

        // experience.json
        val experienceJson = buildJsonObject {
            put("experience_per_level", buildJsonObject {
                put("type", "expression")
                put("data", buildJsonObject { put("expression", "25 + level * 15") })
            })
            put("sources", buildJsonArray {
                add(buildJsonObject {
                    put("type", "enchlib:enchantment_usage")
                    put("data", buildJsonObject {})
                })
            })
        }
        writeJson(catDir.resolve("experience.json"), experienceJson)

        // definitions.json, skills.json, connections.json
        val definitions = mutableMapOf<String, JsonObject>()
        val skills = mutableMapOf<String, JsonObject>()
        val normalConnections = mutableListOf<JsonArray>()

        // Root Stick node at (0, 0)
        definitions[layout.rootId] = buildJsonObject {
            put("title", layout.rootTitle)
            put("icon", buildJsonObject {
                put("type", "item")
                put("data", buildJsonObject { put("item", layout.rootIconItem) })
            })
            put("rewards", buildJsonArray {})
        }
        skills[layout.rootId] = buildJsonObject {
            put("definition", layout.rootId)
            put("x", 0)
            put("y", 0)
            put("root", true)
        }

        // Generic ring (Ring 1)
        val genCount = layout.genericNodes.size.coerceAtLeast(1)
        layout.genericNodes.forEachIndexed { index, node ->
            val angle = (2.0 * Math.PI * index) / genCount
            val x = (cos(angle) * layout.genericRadius).roundToInt()
            val y = (sin(angle) * layout.genericRadius).roundToInt()
            addSkillNode(node, x, y, definitions, skills, normalConnections)
        }

        // Weapon sectors (Outer rings)
        for (sector in layout.sectors) {
            val count = sector.nodes.size.coerceAtLeast(1)
            sector.nodes.forEachIndexed { idx, node ->
                val t = if (count == 1) 0.5 else idx.toDouble() / (count - 1).toDouble()
                val angleDeg = sector.startAngleDeg + (sector.endAngleDeg - sector.startAngleDeg) * t
                val angleRad = Math.toRadians(angleDeg)
                val radius = sector.baseRadius + (idx % 2) * sector.radiusStep
                val x = (cos(angleRad) * radius).roundToInt()
                val y = (sin(angleRad) * radius).roundToInt()
                addSkillNode(node, x, y, definitions, skills, normalConnections)
            }
        }

        writeJson(catDir.resolve("definitions.json"), JsonObject(definitions))
        writeJson(catDir.resolve("skills.json"), JsonObject(skills))
        writeJson(catDir.resolve("connections.json"), buildJsonObject {
            put("normal", buildJsonObject {
                put("bidirectional", JsonArray(normalConnections))
            })
        })
    }

    private fun addSkillNode(
        node: SkillNodeSpec,
        x: Int,
        y: Int,
        definitions: MutableMap<String, JsonObject>,
        skills: MutableMap<String, JsonObject>,
        connections: MutableList<JsonArray>
    ) {
        definitions[node.id] = buildJsonObject {
            put("title", node.title)
            put("icon", buildJsonObject {
                put("type", "item")
                put("data", buildJsonObject { put("item", node.iconItem) })
            })
            put("rewards", buildJsonArray {
                add(buildJsonObject {
                    put("type", "enchlib:unlock_enchantment")
                    put("data", buildJsonObject {
                        put("enchantment", node.enchantmentId)
                        put("max_level", node.maxLevel)
                    })
                })
            })
        }
        skills[node.id] = buildJsonObject {
            put("definition", node.id)
            put("x", x)
            put("y", y)
            put("root", false)
        }
        for (parent in node.parents) {
            connections.add(buildJsonArray {
                add(JsonPrimitive(parent))
                add(JsonPrimitive(node.id))
            })
        }
        for (bridge in node.bridges) {
            connections.add(buildJsonArray {
                add(JsonPrimitive(node.id))
                add(JsonPrimitive(bridge))
            })
        }
    }

    private fun writeJson(path: Path, element: kotlinx.serialization.json.JsonElement) {
        Files.writeString(path, json.encodeToString(element) + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
    }
}
