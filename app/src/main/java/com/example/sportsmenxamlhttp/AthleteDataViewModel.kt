package com.example.sportsmenxamlhttp

import android.app.Application
import android.util.AtomicFile
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class AthleteDataViewModel(application: Application) : AndroidViewModel(application) {
    enum class SaveResult { SAVED, INVALID_JSON, WRITE_ERROR }

    data class Data(
        val athletes: List<Athlete> = emptyList(),
        val jsonOutput: String? = null,
        val loading: Boolean = false,
        val loadFailed: Boolean = false,
        val saving: Boolean = false,
        val saveResult: SaveResult? = null
    )

    private val storage = AtomicFile(File(application.filesDir, "athletes.json"))
    private val mutableData = MutableLiveData(Data(loading = true))
    val observableData: LiveData<Data> = mutableData
    val data: Data get() = checkNotNull(mutableData.value)

    var editorDraft: String? = null
        private set

    init {
        viewModelScope.launch {
            mutableData.value = withContext(Dispatchers.IO) { load(application) }
        }
    }

    private fun load(application: Application): Data {
        return try {
            val saved = try {
                storage.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (error: FileNotFoundException) {
                if (storage.baseFile.exists()) throw error
                null
            }
            val source = saved ?: application.resources.openRawResource(R.raw.data)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            Data(athletes = JsonParser.decodeAthletes(source), jsonOutput = saved)
        } catch (error: IOException) {
            loadError(error)
        } catch (error: SerializationException) {
            loadError(error)
        }
    }

    private fun loadError(error: Exception): Data {
        Log.e(TAG, "Failed to load athletes", error)
        return Data(loadFailed = true)
    }

    fun openEditor() {
        editorDraft = currentJson()
    }

    fun updateDraft(text: String) {
        if (editorDraft != null && !data.saving) editorDraft = text
    }

    fun hasUnsavedEdits(): Boolean = editorDraft?.let { it != currentJson() } ?: false

    fun closeEditor() {
        editorDraft = null
        if (data.saveResult == SaveResult.INVALID_JSON) {
            mutableData.value = data.copy(saveResult = null)
        }
    }

    fun addAthlete(athlete: Athlete) {
        val updated = data.athletes + athlete
        val json = data.jsonOutput?.let { JsonParser.appendAthlete(it, athlete, updated.size) }
            ?: JsonParser.encodeAthletes(updated)
        mutableData.value = data.copy(athletes = updated, jsonOutput = json, saveResult = null)
        json.lineSequence().forEach { Log.i(TAG, it) }
    }

    fun save() {
        val previous = data
        if (previous.loading || previous.saving || (previous.loadFailed && editorDraft == null)) return
        val draft = editorDraft
        mutableData.value = previous.copy(saving = true, saveResult = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { saveData(previous, draft) }
            if (draft != null && result.saveResult == SaveResult.SAVED) {
                editorDraft = result.jsonOutput
            }
            mutableData.value = result
        }
    }

    private fun saveData(previous: Data, draft: String?): Data {
        val updated = if (draft == null) {
            previous.athletes
        } else {
            try {
                JsonParser.decodeAthletes(draft)
            } catch (error: SerializationException) {
                Log.w(TAG, "Invalid JSON draft", error)
                return previous.copy(saveResult = SaveResult.INVALID_JSON)
            }
        }
        if (draft != null && (
                updated.any { it.name.isBlank() || it.goals < 0 } ||
                    updated.map { it.id }.toSet().size != updated.size
                )
        ) {
            return previous.copy(saveResult = SaveResult.INVALID_JSON)
        }

        val json = if (draft != null) {
            JsonParser.normalizeEditedJson(draft, updated.size)
        } else {
            previous.jsonOutput ?: JsonParser.encodeAthletes(updated)
        }
        return try {
            val stream = storage.startWrite()
            try {
                stream.write(json.toByteArray(Charsets.UTF_8))
                storage.finishWrite(stream)
            } catch (error: IOException) {
                storage.failWrite(stream)
                throw error
            }
            Data(athletes = updated, jsonOutput = json, saveResult = SaveResult.SAVED)
        } catch (error: IOException) {
            Log.e(TAG, "Failed to save athletes", error)
            previous.copy(saveResult = SaveResult.WRITE_ERROR)
        }
    }

    private fun currentJson(): String = data.jsonOutput ?: JsonParser.encodeAthletes(data.athletes)

    companion object {
        private const val TAG = "JsonLab15"
    }
}
