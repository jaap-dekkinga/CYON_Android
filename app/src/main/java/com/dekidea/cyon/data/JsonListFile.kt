package com.dekidea.cyon.data

import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * A list persisted as one JSON file in app storage. The Android counterpart of the
 * iOS `*.plist` files (Favorites, Bookmarks, Downloads, Reporting): small, read
 * whole and rewritten whole, atomically.
 */
class JsonListFile<T>(private val file: File, private val gson: Gson, elementType: Class<T>) {

    private val listType = TypeToken.getParameterized(List::class.java, elementType).type

    @Synchronized
    fun read(): List<T> = try {
        if (!file.exists()) emptyList() else gson.fromJson<List<T>>(file.readText(), listType) ?: emptyList()
    } catch (e: Exception) {
        Log.w("CYON-Store", "error reading ${file.name}", e)
        emptyList()
    }

    @Synchronized
    fun write(items: List<T>) {
        try {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(gson.toJson(items, listType))
            if (!tmp.renameTo(file)) {
                file.delete(); tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.w("CYON-Store", "error writing ${file.name}", e)
        }
    }
}
