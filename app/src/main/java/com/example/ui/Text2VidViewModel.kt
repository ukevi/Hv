package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryRepository
import com.example.data.local.ThemePreferences
import com.example.data.remote.VideoService
import com.example.data.video.VideoDownloadHelper
import com.example.domain.GeneratedVideoResult
import com.example.domain.GenerationStage
import com.example.domain.PromptEnhanceState
import com.example.domain.PromptExample
import com.example.domain.VideoAspectRatio
import com.example.domain.VideoDuration
import com.example.domain.VideoGenerationState
import com.example.domain.VideoStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException

private const val TAG = "Text2VidViewModel"
const val MAX_PROMPT_LENGTH = 600

data class Text2VidUiState(
    val promptText: String = "",
    val selectedStyle: VideoStyle = VideoStyle.CINEMATIC,
    val selectedAspectRatio: VideoAspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
    val selectedDuration: VideoDuration = VideoDuration.FIVE_SEC,
    val enhanceState: PromptEnhanceState = PromptEnhanceState.Idle,
    val generationState: VideoGenerationState = VideoGenerationState.Idle,
    val historyItems: List<GeneratedVideoResult> = emptyList(),
    val isDarkMode: Boolean = true,
    val isSavingVideo: Boolean = false,
    val snackbarMessage: String? = null
)

class Text2VidViewModel(application: Application) : AndroidViewModel(application) {

    private val videoService = VideoService(application.applicationContext)
    private val historyRepository = HistoryRepository(
        AppDatabase.getInstance(application.applicationContext).videoHistoryDao()
    )
    private val themePreferences = ThemePreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(Text2VidUiState())
    val uiState: StateFlow<Text2VidUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            historyRepository.historyItems.collect { items ->
                _uiState.update { it.copy(historyItems = items) }
            }
        }
        viewModelScope.launch {
            themePreferences.observeIsDarkMode(defaultDark = true).collect { dark ->
                _uiState.update { it.copy(isDarkMode = dark) }
            }
        }
    }

    fun onPromptChanged(newText: String) {
        val clipped = newText.take(MAX_PROMPT_LENGTH)
        _uiState.update {
            it.copy(
                promptText = clipped,
                enhanceState = PromptEnhanceState.Idle
            )
        }
    }

    fun clearPrompt() {
        _uiState.update {
            it.copy(
                promptText = "",
                enhanceState = PromptEnhanceState.Idle
            )
        }
    }

    fun applyExample(example: PromptExample) {
        _uiState.update {
            it.copy(
                promptText = example.promptText.take(MAX_PROMPT_LENGTH),
                selectedStyle = example.recommendedStyle,
                enhanceState = PromptEnhanceState.Idle
            )
        }
    }

    fun selectStyle(style: VideoStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun selectAspectRatio(aspectRatio: VideoAspectRatio) {
        _uiState.update { it.copy(selectedAspectRatio = aspectRatio) }
    }

    fun selectDuration(duration: VideoDuration) {
        _uiState.update { it.copy(selectedDuration = duration) }
    }

    fun toggleDarkMode() {
        val next = !_uiState.value.isDarkMode
        _uiState.update { it.copy(isDarkMode = next) }
        viewModelScope.launch {
            themePreferences.setDarkMode(next)
        }
    }

    fun enhancePrompt() {
        val currentPrompt = _uiState.value.promptText.trim()
        if (currentPrompt.isBlank()) {
            _uiState.update {
                it.copy(snackbarMessage = "يرجى كتابة وصف للفيديو أولاً")
            }
            return
        }

        if (_uiState.value.enhanceState is PromptEnhanceState.Loading) return

        viewModelScope.launch {
            _uiState.update { it.copy(enhanceState = PromptEnhanceState.Loading) }
            try {
                val enhanced = videoService.enhancePrompt(
                    rawPrompt = currentPrompt,
                    style = _uiState.value.selectedStyle
                )
                _uiState.update {
                    it.copy(
                        promptText = enhanced.take(MAX_PROMPT_LENGTH),
                        enhanceState = PromptEnhanceState.Idle,
                        snackbarMessage = "تم تحسين الوصف بنجاح"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Prompt enhancement timed out", e)
                _uiState.update {
                    it.copy(
                        enhanceState = PromptEnhanceState.Error(
                            "انتهت مهلة الاتصال أثناء تحسين الوصف. حاول مرة أخرى."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt enhancement failed", e)
                _uiState.update {
                    it.copy(
                        enhanceState = PromptEnhanceState.Error(
                            e.localizedMessage ?: "تعذر تحسين الوصف حالياً. يرجى المحاولة لاحقاً."
                        )
                    )
                }
            }
        }
    }

    fun generateVideo() {
        val state = _uiState.value
        val trimmedPrompt = state.promptText.trim()
        if (trimmedPrompt.isBlank()) {
            _uiState.update {
                it.copy(snackbarMessage = "يرجى كتابة وصف للفيديو أولاً")
            }
            return
        }

        if (state.generationState is VideoGenerationState.Processing) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    generationState = VideoGenerationState.Processing(
                        stage = GenerationStage.PREPARING_PROMPT,
                        progress = 0.08f
                    )
                )
            }

            try {
                val result = videoService.generateVideo(
                    prompt = trimmedPrompt,
                    style = state.selectedStyle,
                    aspectRatio = state.selectedAspectRatio,
                    duration = state.selectedDuration
                ) { stage, progress ->
                    _uiState.update {
                        it.copy(
                            generationState = VideoGenerationState.Processing(
                                stage = stage,
                                progress = progress.coerceIn(0f, 1f)
                            )
                        )
                    }
                }

                val savedId = historyRepository.saveResult(result)
                val persistedResult = result.copy(id = savedId)

                _uiState.update {
                    it.copy(
                        generationState = VideoGenerationState.Success(persistedResult)
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Video generation timed out", e)
                _uiState.update {
                    it.copy(
                        generationState = VideoGenerationState.Error(
                            message = "انتهت مهلة الاتصال أثناء توليد الفيديو. يرجى المحاولة مرة أخرى.",
                            isTimeout = true
                        )
                    )
                }
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Socket timeout during video generation", e)
                _uiState.update {
                    it.copy(
                        generationState = VideoGenerationState.Error(
                            message = "انتهت مهلة الاتصال أثناء توليد الفيديو.",
                            isTimeout = true
                        )
                    )
                }
            } catch (e: IOException) {
                Log.e(TAG, "Network failure during video generation", e)
                _uiState.update {
                    it.copy(
                        generationState = VideoGenerationState.Error(
                            message = "فشل الاتصال بالشبكة: ${e.localizedMessage ?: "تحقق من اتصال الإنترنت"}",
                            isTimeout = false
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video generation failed", e)
                _uiState.update {
                    it.copy(
                        generationState = VideoGenerationState.Error(
                            message = e.localizedMessage ?: "حدث خطأ غير متوقع أثناء توليد الفيديو."
                        )
                    )
                }
            }
        }
    }

    fun reloadFromHistory(item: GeneratedVideoResult) {
        _uiState.update {
            it.copy(
                promptText = item.prompt.take(MAX_PROMPT_LENGTH),
                selectedStyle = item.style,
                selectedAspectRatio = item.aspectRatio,
                selectedDuration = item.duration,
                enhanceState = PromptEnhanceState.Idle,
                generationState = VideoGenerationState.Success(item),
                snackbarMessage = "تم تحميل الوصف والإعدادات في الصندوق"
            )
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteById(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
            _uiState.update { it.copy(snackbarMessage = "تم مسح سجل المحاولات") }
        }
    }

    fun downloadVideo(result: GeneratedVideoResult) {
        if (_uiState.value.isSavingVideo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingVideo = true) }
            val outcome = VideoDownloadHelper.saveToDeviceMovies(
                context = getApplication(),
                sourcePath = result.videoFilePath
            )
            outcome.onSuccess { fileName ->
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        snackbarMessage = "تم حفظ الفيديو في معرض الأفلام: $fileName"
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to save video", err)
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        snackbarMessage = "تعذر حفظ الفيديو على الجهاز"
                    )
                }
            }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
