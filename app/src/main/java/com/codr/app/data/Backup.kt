package com.codr.app.data

import com.codr.app.project.ProjectStore
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class BackupException(message: String) : Exception(message)

/**
 * One JSON file holding progress and every 3D project. API keys are left out on purpose:
 * they're encrypted for this phone only, and the file may end up in a cloud drive.
 */
object Backup {
    private const val FORMAT = "codr-backup"
    private const val VERSION = 1

    fun create(progress: Progress, projects: ProjectStore): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("progress", progress.export())
        put("projects", projects.exportAll())
    }.toString()

    /** Replaces progress with the file's. Projects are added; ones with the same id are overwritten. */
    fun restore(text: String, progress: Progress, projects: ProjectStore): Int {
        val (saved, places) = try {
            val o = JSONObject(text)
            if (o.optString("format") != FORMAT) throw BackupException("That isn't a Codr backup file.")
            if (o.getInt("version") > VERSION) throw BackupException("That backup was made by a newer version of Codr.")
            o.getJSONObject("progress") to o.getJSONObject("projects")
        } catch (e: JSONException) {
            throw BackupException("That isn't a Codr backup file, or it's damaged.")
        }
        // projects are checked before anything is written, so a bad file changes nothing
        val count = try {
            projects.importAll(places)
        } catch (e: JSONException) {
            throw BackupException("That backup is damaged, so nothing was restored.")
        } catch (e: IllegalArgumentException) {
            throw BackupException("That backup is damaged, so nothing was restored.")
        }
        progress.import(saved)
        return count
    }
}

/** SharedPreferences values with their types, so they can be written back the same way. */
internal fun prefsToJson(all: Map<String, *>): JSONObject = JSONObject().apply {
    for ((k, v) in all) when (v) {
        is String -> put(k, JSONArray().put("s").put(v))
        is Int -> put(k, JSONArray().put("i").put(v))
        is Boolean -> put(k, JSONArray().put("b").put(v))
        is Set<*> -> put(k, JSONArray().put("set").put(JSONArray(v)))
    }
}
