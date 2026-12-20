package com.tulsigroups.apphub

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The list of apps and their icons, kept so that the shelf opens at once: the list is read from a small file in the
 * cache folder (and refreshed in the background), the icons are held in memory and loaded one by one, off the screen thread.
 */
object AppCache {
    private const val FILE = "app_list_cache.json"
    private val icons = LruCache<String, Bitmap>(160)
    @Volatile private var apps: List<Apps.App>? = null

    fun iconKey(packageName: String, component: ComponentName?, dp: Int) = (component?.flattenToString() ?: packageName) + ":" + dp

    fun peekIcon(key: String): Bitmap? = icons.get(key)

    /** Call off the screen thread. */
    fun icon(context: Context, packageName: String, component: ComponentName?, dp: Int): Bitmap? {
        val key = iconKey(packageName, component, dp)
        icons.get(key)?.let { return it }
        val bitmap = try {
            Apps.icon(context.applicationContext, packageName, component, dp)
        } catch (e: Exception) {
            null
        } ?: return null
        icons.put(key, bitmap)
        return bitmap
    }

    /** What is known now: memory, else the file. Empty if neither. Call off the screen thread the first time. */
    fun cached(context: Context): List<Apps.App> {
        apps?.let { return it }
        val read = readFile(context.applicationContext)
        if (read.isNotEmpty()) apps = read
        return read
    }

    /** Asks the phone again, off the screen thread, and keeps the answer in the file. */
    suspend fun refresh(context: Context): List<Apps.App> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val list = Apps.installed(app)
        apps = list
        writeFile(app, list)
        list
    }

    private fun readFile(context: Context): List<Apps.App> {
        val file = File(context.cacheDir, FILE)
        if (!file.isFile || file.length() > 400_000) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            val list = ArrayList<Apps.App>(array.length())
            for (i in 0 until array.length()) {
                val one = array.optJSONObject(i) ?: continue
                val component = ComponentName.unflattenFromString(one.optString("c")) ?: continue
                list.add(Apps.App(component, one.optString("l")))
            }
            list
        } catch (e: Exception) {
            file.delete() // a damaged file starts again
            emptyList()
        }
    }

    private fun writeFile(context: Context, list: List<Apps.App>) {
        try {
            val array = JSONArray()
            for (app in list) array.put(JSONObject().put("c", app.component.flattenToString()).put("l", app.label))
            val side = File(context.cacheDir, "$FILE.tmp")
            side.writeText(array.toString())
            if (!side.renameTo(File(context.cacheDir, FILE))) side.delete()
        } catch (e: Exception) {
            // The list stays in memory.
        }
    }
}
