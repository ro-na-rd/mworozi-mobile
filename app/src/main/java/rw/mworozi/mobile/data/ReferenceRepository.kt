package rw.mworozi.mobile.data

import android.content.Context
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import rw.mworozi.mobile.net.AssociationDto
import rw.mworozi.mobile.net.CategoryDto
import rw.mworozi.mobile.net.MworoziApi
import rw.mworozi.mobile.net.OptionListDto
import rw.mworozi.mobile.net.QuestionDto
import java.io.IOException

/**
 * Categories, questions, options and associations. Each successful answer is kept on the phone, so the
 * registration form still works when there is no connection (using the last answer that was received).
 */
class ReferenceRepository(
    private val api: MworoziApi,
    private val json: Json,
    context: Context,
) {
    private val prefs = context.getSharedPreferences("reference-cache", Context.MODE_PRIVATE)

    suspend fun categories(): List<CategoryDto> =
        cached("categories", ListSerializer(CategoryDto.serializer())) { api.categories() }

    suspend fun questions(category: String, role: String): List<QuestionDto> =
        cached("questions:$category:$role", ListSerializer(QuestionDto.serializer())) {
            api.questions(category, role)
        }

    suspend fun options(list: String): OptionListDto =
        cached("options:$list", OptionListDto.serializer()) { api.options(list) }

    suspend fun associations(category: String): List<AssociationDto> =
        cached("associations:$category", ListSerializer(AssociationDto.serializer())) {
            api.associations(category)
        }

    private suspend fun <T> cached(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): T {
        return try {
            fetch().also { value ->
                prefs.edit().putString(key, json.encodeToString(serializer, value)).apply()
            }
        } catch (e: IOException) {
            // Offline: use the last answer, if there is one.
            val saved = prefs.getString(key, null) ?: throw e
            json.decodeFromString(serializer, saved)
        }
    }
}
