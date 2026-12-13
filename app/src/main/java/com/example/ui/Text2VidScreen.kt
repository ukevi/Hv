package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.video.VideoDownloadHelper
import com.example.domain.VideoGenerationState
import com.example.ui.components.HistorySection
import com.example.ui.components.PromptInputCard
import com.example.ui.components.StudioHeader
import com.example.ui.components.VideoControlsCard
import com.example.ui.components.VideoResultCard
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun Text2VidScreen(
    uiState: Text2VidUiState,
    viewModel: Text2VidViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    var resultSectionTopPx by remember { mutableIntStateOf(0) }
    val copiedMessage = stringResource(R.string.msg_prompt_copied)

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWideScreen = maxWidth >= 840.dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 1160.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StudioHeader(
                        isDarkMode = uiState.isDarkMode,
                        onToggleTheme = viewModel::toggleDarkMode
                    )

                    if (isWideScreen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1.05f),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                PromptInputCard(
                                    promptText = uiState.promptText,
                                    enhanceState = uiState.enhanceState,
                                    onPromptChange = viewModel::onPromptChanged,
                                    onClearPrompt = viewModel::clearPrompt,
                                    onEnhancePrompt = viewModel::enhancePrompt,
                                    onSelectExample = viewModel::applyExample
                                )

                                VideoControlsCard(
                                    selectedStyle = uiState.selectedStyle,
                                    selectedAspectRatio = uiState.selectedAspectRatio,
                                    selectedDuration = uiState.selectedDuration,
                                    isGenerating = uiState.generationState is VideoGenerationState.Processing,
                                    onSelectStyle = viewModel::selectStyle,
                                    onSelectAspectRatio = viewModel::selectAspectRatio,
                                    onSelectDuration = viewModel::selectDuration,
                                    onGenerateClick = viewModel::generateVideo
                                )
                            }

                            Column(
                                modifier = Modifier.weight(0.95f),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                VideoResultCard(
                                    generationState = uiState.generationState,
                                    isSavingVideo = uiState.isSavingVideo,
                                    onRetry = viewModel::generateVideo,
                                    onDownload = viewModel::downloadVideo,
                                    onCopyPrompt = { prompt ->
                                        clipboardManager.setText(AnnotatedString(prompt))
                                        viewModel.showMessage(copiedMessage)
                                    },
                                    onShareVideo = { result ->
                                        VideoDownloadHelper.shareVideo(
                                            context = context,
                                            filePath = result.videoFilePath,
                                            prompt = result.prompt
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        PromptInputCard(
                            promptText = uiState.promptText,
                            enhanceState = uiState.enhanceState,
                            onPromptChange = viewModel::onPromptChanged,
                            onClearPrompt = viewModel::clearPrompt,
                            onEnhancePrompt = viewModel::enhancePrompt,
                            onSelectExample = viewModel::applyExample
                        )

                        VideoControlsCard(
                            selectedStyle = uiState.selectedStyle,
                            selectedAspectRatio = uiState.selectedAspectRatio,
                            selectedDuration = uiState.selectedDuration,
                            isGenerating = uiState.generationState is VideoGenerationState.Processing,
                            onSelectStyle = viewModel::selectStyle,
                            onSelectAspectRatio = viewModel::selectAspectRatio,
                            onSelectDuration = viewModel::selectDuration,
                            onGenerateClick = {
                                viewModel.generateVideo()
                                if (uiState.promptText.isNotBlank()) {
                                    coroutineScope.launch {
                                        scrollState.animateScrollTo(resultSectionTopPx)
                                    }
                                }
                            }
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    resultSectionTopPx = coords.positionInParent().y.roundToInt()
                                }
                        ) {
                            VideoResultCard(
                                generationState = uiState.generationState,
                                isSavingVideo = uiState.isSavingVideo,
                                onRetry = viewModel::generateVideo,
                                onDownload = viewModel::downloadVideo,
                                onCopyPrompt = { prompt ->
                                    clipboardManager.setText(AnnotatedString(prompt))
                                    viewModel.showMessage(copiedMessage)
                                },
                                onShareVideo = { result ->
                                    VideoDownloadHelper.shareVideo(
                                        context = context,
                                        filePath = result.videoFilePath,
                                        prompt = result.prompt
                                    )
                                }
                            )
                        }
                    }

                    HistorySection(
                        items = uiState.historyItems,
                        onReloadItem = { item ->
                            viewModel.reloadFromHistory(item)
                            coroutineScope.launch {
                                scrollState.animateScrollTo(0)
                            }
                        },
                        onDeleteItem = viewModel::deleteHistoryItem,
                        onClearAll = viewModel::clearHistory
                    )
                }
            }
        }
    }
}
