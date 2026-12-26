package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CropLandscape
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AsyncActionState
import com.example.data.PromptLanguage
import com.example.data.StudioUiState
import com.example.data.VideoAspectRatio
import com.example.data.VideoQuality
import com.example.ui.components.AsyncStateBanner
import com.example.ui.components.LocalMp4Player
import com.example.ui.components.QuotaTransparencyCard
import com.example.ui.components.StudioPrimaryButton
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

private val DURATION_OPTIONS = listOf(6, 10, 15, 30)
private const val SAMPLE_HINDI_PROMPT =
    "एक सुंदर जंगल में दौड़ता हुआ शेर, सिनेमैटिक कैमरा और प्राकृतिक वातावरण।"

@Composable
fun Page3VideoGeneratorScreen(
    uiState: StudioUiState,
    onPromptChange: (String) -> Unit,
    onLanguageSelect: (PromptLanguage) -> Unit,
    onAspectRatioSelect: (VideoAspectRatio) -> Unit,
    onQualitySelect: (VideoQuality) -> Unit,
    onDurationSelect: (Int) -> Unit,
    onGenerate: () -> Unit,
    onOpenSelectVideo: () -> Unit
) {
    val isGenerating = uiState.videoGenState is AsyncActionState.Loading
    val latestVideo = uiState.latestGeneratedVideoId?.let { id ->
        uiState.videos.firstOrNull { it.id == id }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Generate Any Video",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "अपना Prompt Hindi या English में लिखें। Real AI Storyboard, Frames और H.264 MP4 वीडियो तैयार होगा।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }

            // Prompt input card
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Video Prompt (Hindi / English)",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                        TextButton(
                            onClick = { onPromptChange(SAMPLE_HINDI_PROMPT) },
                            modifier = Modifier.testTag("use_sample_prompt_button")
                        ) {
                            Text("Try Sample", color = StudioCyan)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.promptText,
                        onValueChange = onPromptChange,
                        placeholder = {
                            Text(
                                text = "Example: $SAMPLE_HINDI_PROMPT",
                                color = StudioTextMuted
                            )
                        },
                        minLines = 4,
                        maxLines = 7,
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioCyan,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioSurfaceElevated,
                            unfocusedContainerColor = StudioSurfaceElevated,
                            focusedTextColor = StudioTextPrimary,
                            unfocusedTextColor = StudioTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_prompt_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Supports हिन्दी & English",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted
                        )
                        Text(
                            text = "${uiState.promptText.length}/2000",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextMuted
                        )
                    }
                }
            }

            // Language selector
            SelectorSection("Prompt Language") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptLanguage.entries.forEach { lang ->
                        val selected = uiState.selectedLanguage == lang
                        FilterChip(
                            selected = selected,
                            onClick = { onLanguageSelect(lang) },
                            enabled = !isGenerating,
                            label = { Text(lang.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioCyanContainer,
                                selectedLabelColor = StudioCyan
                            ),
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }
            }

            // Aspect Ratio selector
            SelectorSection("Aspect Ratio") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoAspectRatio.entries.forEach { ratio ->
                        val selected = uiState.selectedAspectRatio == ratio
                        val icon = when (ratio) {
                            VideoAspectRatio.VERTICAL -> Icons.Default.CropPortrait
                            VideoAspectRatio.LANDSCAPE -> Icons.Default.CropLandscape
                            VideoAspectRatio.SQUARE -> Icons.Default.CropSquare
                        }
                        Surface(
                            color = if (selected) StudioCrimson.copy(alpha = 0.2f) else StudioSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) StudioCrimson else StudioBorder
                            ),
                            onClick = { if (!isGenerating) onAspectRatioSelect(ratio) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ratio_option_${ratio.ratioValue}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) StudioCrimson else StudioTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = ratio.ratioValue,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StudioTextPrimary
                                )
                                Text(
                                    text = ratio.label.substringAfter(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextMuted
                                )
                            }
                        }
                    }
                }
            }

            // Quality & Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Quality", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoQuality.entries.forEach { q ->
                            val selected = uiState.selectedQuality == q
                            FilterChip(
                                selected = selected,
                                onClick = { onQualitySelect(q) },
                                enabled = !isGenerating,
                                label = { Text(q.code) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioCyanContainer,
                                    selectedLabelColor = StudioCyan
                                ),
                                modifier = Modifier.testTag("quality_chip_${q.code}")
                            )
                        }
                    }
                }
            }

            SelectorSection("Duration") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DURATION_OPTIONS.forEach { sec ->
                        val selected = uiState.selectedDurationSeconds == sec
                        FilterChip(
                            selected = selected,
                            onClick = { onDurationSelect(sec) },
                            enabled = !isGenerating,
                            label = { Text("${sec}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioCyanContainer,
                                selectedLabelColor = StudioCyan
                            ),
                            modifier = Modifier.testTag("duration_chip_${sec}s")
                        )
                    }
                }
            }

            // Provider & quota transparency (no app-imposed arbitrary limit!)
            QuotaTransparencyCard(
                text = "Provider Pipeline: Gemini Storyboard (gemini-4-hydrogen) + Nano Banana AI Frames (gemini-nano-banana-2.1) → Hardware H.264 MP4 Encoder. No arbitrary app daily limit — subject only to real Firebase AI Logic / Gemini API quotas (image generation requires a Blaze billing plan if quota is exceeded)."
            )

            AsyncStateBanner(
                state = uiState.videoGenState,
                onRetry = { onGenerate() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioPrimaryButton(
                    text = if (isGenerating) "Generating..." else stringResource(R.string.generate_video),
                    onClick = onGenerate,
                    loading = isGenerating,
                    enabled = uiState.promptText.isNotBlank(),
                    icon = {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_video_button")
                )
            }

            // Preview latest generated video immediately
            if (latestVideo != null) {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, StudioEmerald.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Latest Generated Preview",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioEmerald
                        )
                        val ratio = VideoAspectRatio.entries
                            .firstOrNull { it.ratioValue == latestVideo.aspectRatio }
                            ?.displayRatio ?: (9f / 16f)
                        LocalMp4Player(
                            filePath = latestVideo.localFilePath,
                            aspectRatio = ratio
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onGenerate,
                                enabled = !isGenerating,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("retry_generate_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = StudioTextPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Again", color = StudioTextPrimary)
                            }
                        }
                    }
                }
            }

            if (uiState.videos.isNotEmpty()) {
                StudioPrimaryButton(
                    text = "Go to Select Video (${uiState.videos.size})",
                    onClick = onOpenSelectVideo,
                    containerColor = StudioEmerald,
                    icon = {
                        Icon(
                            if (latestVideo != null) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.VideoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("open_select_video_button")
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SelectorSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
        content()
    }
}
