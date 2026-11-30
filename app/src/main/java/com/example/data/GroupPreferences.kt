package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.StudentGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.routineDataStore: DataStore<Preferences> by preferencesDataStore(name = "routine_prefs")

object GroupPreferences {

    private val KEY_STUDENT_GROUP = stringPreferencesKey("student_group")

    fun observeGroup(context: Context): Flow<StudentGroup> {
        return context.applicationContext.routineDataStore.data.map { prefs ->
            val raw = prefs[KEY_STUDENT_GROUP] ?: StudentGroup.A.name
            runCatching { StudentGroup.valueOf(raw) }.getOrDefault(StudentGroup.A)
        }
    }

    suspend fun getGroup(context: Context): StudentGroup {
        return observeGroup(context).first()
    }

    suspend fun setGroup(context: Context, group: StudentGroup) {
        context.applicationContext.routineDataStore.edit { prefs ->
            prefs[KEY_STUDENT_GROUP] = group.name
        }
    }
}
