package ani.dantotsu.home

import ani.dantotsu.settings.saving.PrefManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistence for user-created Library categories in Zetta.
 * Maps category name -> list of Media IDs as JSON inside [PrefManager].
 */
object LibraryCategoriesStore {
    private const val PREF_KEY = "zetta_library_custom_categories_v1"

    fun load(): Map<String, List<Int>> {
        val raw = runCatching {
            PrefManager.getNullableCustomVal(PREF_KEY, null, String::class.java)
        }.getOrNull()
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, List<Int>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val name = keys.next().trim()
                if (name.isEmpty()) continue
                val arr = obj.optJSONArray(name) ?: JSONArray()
                val ids = buildList {
                    for (i in 0 until arr.length()) {
                        add(arr.optInt(i))
                    }
                }.distinct()
                result[name] = ids
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun save(map: Map<String, List<Int>>) {
        val obj = JSONObject()
        map.forEach { (name, ids) ->
            val arr = JSONArray()
            ids.distinct().forEach { arr.put(it) }
            obj.put(name, arr)
        }
        PrefManager.setCustomVal(PREF_KEY, obj.toString())
    }

    fun create(name: String): Map<String, List<Int>> {
        val trimmed = name.trim()
        val current = load().toMutableMap()
        if (trimmed.isNotEmpty() && current.keys.none { it.equals(trimmed, ignoreCase = true) }) {
            current[trimmed] = emptyList()
            save(current)
        }
        return current
    }

    fun rename(oldName: String, newName: String): Map<String, List<Int>> {
        val trimmed = newName.trim()
        val current = load()
        if (trimmed.isEmpty() || !current.containsKey(oldName)) return current
        if (trimmed.equals(oldName, ignoreCase = false)) return current
        if (current.keys.any { it != oldName && it.equals(trimmed, ignoreCase = true) }) return current
        val updated = linkedMapOf<String, List<Int>>()
        current.forEach { (k, v) ->
            if (k == oldName) updated[trimmed] = v else updated[k] = v
        }
        save(updated)
        return updated
    }

    fun delete(name: String): Map<String, List<Int>> {
        val current = load().toMutableMap()
        current.remove(name)
        save(current)
        return current
    }

    fun toggleMedia(categoryName: String, mediaId: Int): Map<String, List<Int>> {
        val current = load().toMutableMap()
        val ids = current[categoryName]?.toMutableList() ?: return current
        if (mediaId in ids) {
            ids.remove(mediaId)
        } else {
            ids.add(mediaId)
        }
        current[categoryName] = ids
        save(current)
        return current
    }
}
