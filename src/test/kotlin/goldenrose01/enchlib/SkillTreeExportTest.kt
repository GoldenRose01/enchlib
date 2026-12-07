package goldenrose01.enchlib

import goldenrose01.enchlib.skills.EnchantmentAdvancementGenerator
import goldenrose01.enchlib.skills.EnchantmentCatalogMetadata
import goldenrose01.enchlib.skills.EnchantmentObjectivesConfig
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.minecraft.SharedConstants
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.server.Bootstrap
import java.nio.file.Files
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkillTreeExportTest {
    @Test
    fun multiTabLayoutHasNoOverlappingNodesAndExportsResources() {
        SharedConstants.tryDetectVersion()
        Bootstrap.bootStrap()

        val layout = SkillTreeLayoutConfig.TreeLayout()
        assertEquals(
            listOf("general", "weapons", "armor", "bows", "tools", "fusion_altar"),
            layout.categories.map { it.id }
        )
        assertTrue(layout.categories.first { it.id == "general" }.unlockedByDefault)
        assertTrue(layout.categories.filter { it.id != "general" }.none { it.unlockedByDefault })

        assertTrue(
            layout.nodes.size >= EnchantmentCatalogMetadata.ALL.size,
            "Expected all catalog enchantments in layout (${layout.nodes.size} vs ${EnchantmentCatalogMetadata.ALL.size})"
        )

        val enchIds = layout.nodes.mapNotNull { it.enchantmentId }.toSet()
        for (entry in EnchantmentCatalogMetadata.ALL) {
            assertTrue(entry.id in enchIds, "Missing catalog enchantment '${entry.id}' from layout")
        }
        assertFalse("minecraft:sharpness" in enchIds)
        assertFalse("minecraft:smite" in enchIds)
        assertFalse("minecraft:bane_of_arthropods" in enchIds)
        assertTrue("eldrich-surge:katana" in enchIds)
        assertTrue("eldrich-surge:undead_slayer" in enchIds)

        val nodeIds = layout.nodes.map { it.id }.toSet()
        assertTrue("unlock_tab_weapons" in nodeIds)
        assertTrue("unlock_tab_tools" in nodeIds)
        assertTrue("unlock_tab_armor" in nodeIds)
        assertTrue("unlock_tab_bows" in nodeIds)
        assertTrue("milestone_weapons" in nodeIds)
        assertTrue("milestone_tools" in nodeIds)
        assertTrue("milestone_armor" in nodeIds)
        assertTrue("milestone_bows" in nodeIds)
        assertTrue("gate_sword_2" in nodeIds)
        assertTrue("gate_bow_2" in nodeIds)
        assertTrue("gate_tools_2" in nodeIds)
        assertTrue("gate_armor_2" in nodeIds)

        // Check flakes are in armor category at distinct locations
        val flakes = layout.nodes.filter { it.id.endsWith("_flakes") }
        assertEquals(4, flakes.size)

        // Check Fusion Altar legendaries are in fusion_altar category and NOT in general/weapons/tools
        val fusionNodes = layout.nodes.filter { it.category == "fusion_altar" }.map { it.enchantmentId }.toSet()
        assertEquals(
            setOf(
                "eldrich-surge:deathbreak",
                "eldrich-surge:blade_of_apocalypse",
                "eldrich-surge:star_fate",
                "eldrich-surge:gream_reaper"
            ),
            fusionNodes
        )
        val otherEnchs = layout.nodes.filter { it.category != "fusion_altar" }.mapNotNull { it.enchantmentId }.toSet()
        assertTrue(fusionNodes.none { it in otherEnchs })

        // Verify no overlapping nodes within each category & valid item icons
        for (cat in layout.categories) {
            val catNodes = layout.nodes.filter { it.category == cat.id }
            assertTrue(catNodes.isNotEmpty(), "Category '${cat.id}' should have nodes")
            val coords = mutableListOf(0.0 to 0.0)
            for (node in catNodes) {
                val itemIdent = Identifier.parse(node.iconItem)
                assertTrue(
                    BuiltInRegistries.ITEM.containsKey(itemIdent),
                    "Invalid iconItem '${node.iconItem}' on node '${node.id}'"
                )

                val x = node.x.toDouble()
                val y = node.y.toDouble()
                for ((ox, oy) in coords) {
                    val dist = hypot(x - ox, y - oy)
                    assertTrue(dist >= 48.0, "Node ${node.id} in ${cat.id} overlaps another node (dist=$dist)")
                }
                coords.add(x to y)
                assertTrue(node.description.isNotBlank(), "Node ${node.id} missing description")
                assertTrue(node.objectiveText.isNotBlank(), "Node ${node.id} missing objectiveText")
            }
        }

        val disabledNodes = SkillTreeLayoutConfig.generateAllNodes(setOf("minecraft:fortune"))
        val fortuneGate = disabledNodes.first { it.id == "minecraft_fortune" }
        assertNull(fortuneGate.enchantmentId)
        assertTrue(fortuneGate.title.contains("Gate"))

        assertEquals(256, EnchantmentObjectivesConfig.scaleTarget(512, 0.5, true))
        assertEquals(512, EnchantmentObjectivesConfig.scaleTarget(512, 1.0, true))
        assertEquals(768, EnchantmentObjectivesConfig.scaleTarget(512, 1.5, true))
        assertEquals(1024, EnchantmentObjectivesConfig.scaleTarget(512, 2.0, true))

        val tmp = Files.createTempDirectory("enchlib-skill-test")
        try {
            val puffishDir = tmp.resolve("puffish_skills")
            val advDir = tmp.resolve("advancement/enchant_progression")
            SkillTreeLayoutConfig.exportToPuffishDir(puffishDir, layout)
            EnchantmentAdvancementGenerator.exportToDir(advDir)

            // Cross-check all connections reference valid skills in each category
            for (cat in layout.categories) {
                val catDir = puffishDir.resolve("categories/${cat.id}")
                assertTrue(Files.exists(catDir.resolve("category.json")), "Missing category.json for ${cat.id}")
                assertTrue(Files.exists(catDir.resolve("definitions.json")), "Missing definitions.json for ${cat.id}")
                assertTrue(Files.exists(catDir.resolve("skills.json")), "Missing skills.json for ${cat.id}")
                assertTrue(Files.exists(catDir.resolve("connections.json")), "Missing connections.json for ${cat.id}")

                val skillsJson = Json.parseToJsonElement(Files.readString(catDir.resolve("skills.json"))).jsonObject
                val connsJson = Json.parseToJsonElement(Files.readString(catDir.resolve("connections.json"))).jsonObject
                val bidi = connsJson["normal"]!!.jsonObject["bidirectional"]!!.jsonArray
                for (pair in bidi) {
                    val a = pair.jsonArray[0].jsonPrimitive.content
                    val b = pair.jsonArray[1].jsonPrimitive.content
                    assertTrue(skillsJson.containsKey(a), "Connection endpoint '$a' missing in ${cat.id}/skills.json")
                    assertTrue(skillsJson.containsKey(b), "Connection endpoint '$b' missing in ${cat.id}/skills.json")
                }
            }

            if (System.getProperty("enchlib.syncResources") == "true") {
                val resData = java.nio.file.Path.of("src/main/resources/data/enchlib")
                val advPath = resData.resolve("advancement/enchant_progression")
                if (Files.exists(advPath)) {
                    advPath.toFile().deleteRecursively()
                }
                SkillTreeLayoutConfig.exportToPuffishDir(resData.resolve("puffish_skills"), layout)
                EnchantmentAdvancementGenerator.exportToDir(advPath)
            }

            assertTrue(Files.exists(puffishDir.resolve("config.json")))
            assertTrue(Files.exists(advDir.resolve("root.json")))
            assertTrue(Files.exists(advDir.resolve("focus_crit.json")))
        } finally {
            tmp.toFile().deleteRecursively()
        }
    }
}
