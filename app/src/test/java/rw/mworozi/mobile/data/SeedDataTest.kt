package rw.mworozi.mobile.data

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.OptionListDto
import rw.mworozi.mobile.net.QuestionDto
import java.io.File

/** The copies of the API data bundled with the app must decode with the app's own settings, or offline registration fails. */
class SeedDataTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private fun seed(name: String): String = File("src/main/assets/seed/$name").readText()

    @Test
    fun categoriesHaveRolesAndQuestionsCanBeFound() {
        val categories = json.decodeFromString(ListSerializer(CategoryDto.serializer()), seed("categories.json"))
        assertTrue(categories.map { it.code }.containsAll(listOf("poultry", "piggery", "apiculture")))
        assertTrue(categories.all { !it.roles.isNullOrEmpty() })
    }

    @Test
    fun questionsDecodeForEveryRole() {
        val questions = json.decodeFromString(
            MapSerializer(String.serializer(), ListSerializer(QuestionDto.serializer())),
            seed("questions.json"),
        )
        assertTrue(questions.isNotEmpty())
        assertTrue(questions.containsKey("poultry/farmer"))
    }

    @Test
    fun associationsDecode() {
        val map = json.decodeFromString(
            MapSerializer(String.serializer(), ListSerializer(AssociationDto.serializer())),
            seed("associations.json"),
        )
        assertTrue(map.isNotEmpty())
    }

    @Test
    fun rwandaAreasDecodeWithAllVillages() {
        val areas = json.decodeFromString(
            MapSerializer(String.serializer(), ListSerializer(rw.mworozi.mobile.net.AdminAreaDto.serializer())),
            seed("areas.json"),
        )
        assertTrue(areas.getValue("root").size == 5) // the five provinces
        val villages = areas.values.flatten().count { it.level == "VILLAGE" }
        assertTrue("expected all villages, got $villages", villages > 14000)
    }

    @Test
    fun optionListsDecodeIncludingEducation() {
        val lists = json.decodeFromString(
            MapSerializer(String.serializer(), OptionListDto.serializer()),
            seed("option-lists.json"),
        )
        assertTrue(lists.containsKey("education-levels"))
        assertTrue(lists.getValue("education-levels").options.orEmpty().isNotEmpty())
    }
}
