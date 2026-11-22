package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.OptionListDto
import rw.mworozi.mobile.net.QuestionDto
import java.io.IOException

/**
 * Categories, questions, options and associations, so the registration form works with no connection:
 *  1. the server's answer, when online (kept on the phone);
 *  2. else the last answer kept on the phone;
 *  3. else the copy bundled with the app (assets/seed, taken from the live API when the app was built).
 */
class ReferenceRepository(
    private val api: MworoziApi,
    private val json: Json,
    private val context: Context,
) {
    private val prefs = context.getSharedPreferences("reference-cache", Context.MODE_PRIVATE)

    suspend fun categories(): List<CategoryDto> = cached(
        key = "categories",
        serializer = ListSerializer(CategoryDto.serializer()),
        fetch = { api.categories() },
        seed = { seedList("categories.json", CategoryDto.serializer()) },
    )

    suspend fun questions(category: String, role: String): List<QuestionDto> = cached(
        key = "questions:$category:$role",
        serializer = ListSerializer(QuestionDto.serializer()),
        fetch = { api.questions(category, role) },
        seed = { seedMap("questions.json", ListSerializer(QuestionDto.serializer()))["$category/$role"] },
    )

    suspend fun options(list: String): OptionListDto = cached(
        key = "options:$list",
        serializer = OptionListDto.serializer(),
        fetch = { api.options(list) },
        seed = { seedMap("option-lists.json", OptionListDto.serializer())[list] },
    )

    suspend fun associations(category: String): List<AssociationDto> = cached(
        key = "associations:$category",
        serializer = ListSerializer(AssociationDto.serializer()),
        fetch = { api.associations(category) },
        seed = { seedMap("associations.json", ListSerializer(AssociationDto.serializer()))[category] },
    )

    private suspend fun <T> cached(
        key: String,
        serializer: KSerializer<T>,
        fetch: suspend () -> T,
        seed: () -> T?,
    ): T {
        return try {
            fetch().also { value ->
                prefs.edit().putString(key, json.encodeToString(serializer, value)).apply()
            }
        } catch (e: IOException) {
            // Offline: the last answer kept on the phone, else the copy bundled with the app.
            val saved = prefs.getString(key, null)
            when {
                saved != null -> json.decodeFromString(serializer, saved)
                else -> seed() ?: throw e
            }
        }
    }

    private fun <T> seedList(file: String, element: KSerializer<T>): List<T>? = readAsset(file)?.let {
        json.decodeFromString(ListSerializer(element), it)
    }

    private fun <T> seedMap(file: String, value: KSerializer<T>): Map<String, T> = readAsset(file)?.let {
        json.decodeFromString(MapSerializer(String.serializer(), value), it)
    } ?: emptyMap()

    private fun readAsset(file: String): String? = try {
        context.assets.open("seed/$file").bufferedReader().use { it.readText() }
    } catch (e: IOException) {
        null
    }
}
