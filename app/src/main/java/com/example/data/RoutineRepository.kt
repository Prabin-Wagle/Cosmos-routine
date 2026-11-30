package com.example.data

import android.content.Context
import com.example.domain.DefaultRoutineConfig
import com.example.domain.RoutineCalculator
import com.example.model.RoutineConfig
import com.example.model.RoutineConfigJson
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

object RoutineRepository {

    private const val ASSET_FILE_NAME = "routine.json"
    private const val CUSTOM_FILE_NAME = "routine_custom.json"

    @Volatile
    private var cachedConfig: RoutineConfig? = null

    private val routineFlow = MutableStateFlow<RoutineConfig?>(null)

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun getRoutine(context: Context): RoutineConfig {
        cachedConfig?.let { return it }
        return synchronized(this) {
            cachedConfig ?: loadBestAvailable(context.applicationContext).also {
                cachedConfig = it
                routineFlow.value = it
            }
        }
    }

    fun observeRoutine(context: Context): Flow<RoutineConfig> {
        val initial = getRoutine(context)
        return routineFlow.map { it ?: initial }
    }

    fun hasCustomRoutine(context: Context): Boolean {
        return File(context.applicationContext.filesDir, CUSTOM_FILE_NAME).exists()
    }

    suspend fun saveRoutine(context: Context, config: RoutineConfig) {
        val appContext = context.applicationContext
        val normalized = normalizeSubjects(config)
        withContext(Dispatchers.IO) {
            val jsonModel = RoutineCalculator.toJsonModel(normalized)
            val adapter = moshi.adapter(RoutineConfigJson::class.java).indent("  ")
            val jsonText = adapter.toJson(jsonModel)
            val targetFile = File(appContext.filesDir, CUSTOM_FILE_NAME)
            val tempFile = File(appContext.filesDir, "$CUSTOM_FILE_NAME.tmp")
            tempFile.writeText(jsonText)
            if (!tempFile.renameTo(targetFile)) {
                targetFile.writeText(jsonText)
                tempFile.delete()
            }
        }
        synchronized(this) {
            cachedConfig = normalized
            routineFlow.value = normalized
        }
    }

    suspend fun resetToDefault(context: Context): RoutineConfig {
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            File(appContext.filesDir, CUSTOM_FILE_NAME).delete()
        }
        val defaultConfig = loadFromAssets(appContext)
        synchronized(this) {
            cachedConfig = defaultConfig
            routineFlow.value = defaultConfig
        }
        return defaultConfig
    }

    fun parseJson(jsonText: String): RoutineConfig {
        val adapter = moshi.adapter(RoutineConfigJson::class.java)
        val parsed = adapter.fromJson(jsonText)
            ?: error("Unable to parse routine JSON")
        return RoutineCalculator.fromJsonModel(parsed)
    }

    private fun normalizeSubjects(config: RoutineConfig): RoutineConfig {
        val updatedDays = config.days.mapValues { (_, slots) ->
            slots
                .map { slot ->
                    val mappedName = config.subjects[slot.subjectCode] ?: slot.subjectName
                    slot.copy(subjectName = mappedName)
                }
                .sortedBy { it.startTime }
        }
        return config.copy(days = updatedDays)
    }

    private fun loadBestAvailable(context: Context): RoutineConfig {
        val customFile = File(context.filesDir, CUSTOM_FILE_NAME)
        if (customFile.exists()) {
            runCatching {
                parseJson(customFile.readText())
            }.onSuccess { return it }
        }
        return loadFromAssets(context)
    }

    private fun loadFromAssets(context: Context): RoutineConfig {
        return runCatching {
            val rawJson = context.assets.open(ASSET_FILE_NAME).bufferedReader().use { it.readText() }
            parseJson(rawJson)
        }.getOrElse {
            DefaultRoutineConfig.config
        }
    }
}
