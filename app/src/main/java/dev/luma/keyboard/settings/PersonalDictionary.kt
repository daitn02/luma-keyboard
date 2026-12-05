package dev.luma.keyboard.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dev.luma.keyboard.engine.PersonalWord
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.personalDictionaryStore by preferencesDataStore(name="personal_dictionary")
class PersonalDictionary(context: Context) {
    private val data=context.applicationContext.personalDictionaryStore
    private val key=stringPreferencesKey("entries")
    val entries=data.data.catch { if(it is IOException)emit(emptyPreferences())else throw it }.map { decode(it[key]) }
    suspend fun put(word: String,shortcut: String,language: String,id: String=UUID.randomUUID().toString()) {
        val clean=word.trim().take(300);if(clean.isEmpty())return
        data.edit { p ->
            val entries=decode(p[key]).filter { it.id!=id && !(it.language==language && it.word==clean) }
            p[key]=encode((entries+PersonalWord(id,clean,shortcut.trim().take(40),language)).takeLast(2000))
        }
    }
    suspend fun delete(id: String) { data.edit { it[key]=encode(decode(it[key]).filter { word -> word.id!=id }) } }
    private fun encode(values: List<PersonalWord>)=JSONArray().apply { values.forEach { put(JSONObject().put("id",it.id).put("word",it.word).put("shortcut",it.shortcut).put("language",it.language)) } }.toString()
    private fun decode(raw: String?): List<PersonalWord> = runCatching {
        val a=JSONArray(raw ?: "[]");(0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { PersonalWord(it.getString("id"),it.getString("word"),it.optString("shortcut"),it.optString("language","vi")) } }
    }.getOrDefault(emptyList())
}
