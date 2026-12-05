package com.medicineapp.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.data.models.AiSaveRequest
import com.medicineapp.data.network.ApiResult
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed interface ScanState {
    data object Ready : ScanState
    data object Reading : ScanState
    data object Identifying : ScanState
    data class Result(
        val name: String,
        val ingredient: String?,
        val confidence: String?,
        val saving: Boolean = false,
        val errorRes: Int? = null
    ) : ScanState
    data class Failed(val messageRes: Int) : ScanState
}

data class ScannedMedicine(val catalogId: Int, val name: String, val ingredient: String?)

/**
 * Camera photo → ML Kit on-device text recognition → backend Gemini "identify-medicine"
 * → result card → find it in the catalog (or save the AI result as a new catalog entry).
 */
class ScanViewModel : ViewModel() {
    private val repo = MediTrackApp.graph.medicineRepository
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val _state = MutableStateFlow<ScanState>(ScanState.Ready)
    val state: StateFlow<ScanState> = _state
    private val _picked = Channel<ScannedMedicine>(Channel.BUFFERED)
    val picked = _picked.receiveAsFlow()

    fun reset() { _state.value = ScanState.Ready }

    fun process(image: InputImage) {
        _state.value = ScanState.Reading
        viewModelScope.launch {
            val text = recognize(image)?.trim().orEmpty()
            if (text.length < 3) {
                _state.value = ScanState.Failed(R.string.scan_no_text)
                return@launch
            }
            identify(text)
        }
    }

    private suspend fun recognize(image: InputImage): String? = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { cont.resume(it.text) }
            .addOnFailureListener { cont.resume(null) }
    }

    private suspend fun identify(text: String) {
        _state.value = ScanState.Identifying
        // Gemini only needs the readable part; keep the request small
        when (val r = repo.identify(text.take(1500))) {
            is ApiResult.Success -> {
                val name = r.data.standardName?.trim()
                if (name.isNullOrEmpty() || name.equals("unknown", true)) {
                    _state.value = ScanState.Failed(R.string.scan_not_found)
                } else {
                    _state.value = ScanState.Result(name, r.data.activeIngredient?.trim()?.ifEmpty { null }, r.data.confidence)
                }
            }
            ApiResult.NetworkError -> _state.value = ScanState.Failed(R.string.error_network)
            is ApiResult.Error -> _state.value = ScanState.Failed(R.string.scan_not_found)
        }
    }

    /** "Use this medicine": match the catalog first, otherwise save the AI result to the catalog. */
    fun useResult() {
        val res = _state.value as? ScanState.Result ?: return
        _state.value = res.copy(saving = true, errorRes = null)
        viewModelScope.launch {
            val match = (repo.search(res.name) as? ApiResult.Success)?.data?.let { list ->
                list.firstOrNull { it.name.equals(res.name, ignoreCase = true) }
                    ?: list.firstOrNull { it.name.startsWith(res.name, ignoreCase = true) }
            }
            if (match != null) {
                _picked.send(ScannedMedicine(match.catalogId, match.name, match.activeIngredient ?: res.ingredient))
                return@launch
            }
            when (val saved = repo.aiSave(AiSaveRequest(res.name, res.ingredient ?: res.name))) {
                is ApiResult.Success -> _picked.send(ScannedMedicine(saved.data.catalogId, saved.data.name, res.ingredient))
                ApiResult.NetworkError -> _state.value = res.copy(saving = false, errorRes = R.string.error_network)
                is ApiResult.Error -> _state.value = res.copy(saving = false, errorRes = R.string.error_generic)
            }
        }
    }

    override fun onCleared() {
        recognizer.close()
    }
}
