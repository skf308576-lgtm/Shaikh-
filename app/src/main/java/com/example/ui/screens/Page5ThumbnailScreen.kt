package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AsyncActionState
import com.example.data.StudioUiState
import com.example.ui.components.AsyncStateBanner
import com.example.ui.components.QuotaTransparencyCard
import com.example.ui.components.StudioPrimaryButton
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.io.File

@Composable
fun Page5ThumbnailScreen(
    uiState: StudioUiState,
    onPromptDraftChange: (String) -> Unit,
    onGenerateThumbnail: (Boolean) -> Unit,
    onExtractVideoFrame: () -> Unit,
    onSelectThumbnail: (String) -> Unit,
    onConfirmAndProceed: () -> Unit
) {
    val selectedVideo = uiState.selectedVideo
    val isGenerating = uiState.thumbnailGenState is AsyncActionState.Loading

    // Automatically start background thumbnail generation on first visit if none exist yet
    LaunchedEffect(selectedVideo?.id) {
        if (selectedVideo != null &&
            uiState.generatedThumbnailPaths.isEmpty() &&
            uiState.thumbnailGenState is AsyncActionState.Idle
        ) {
            onGenerateThumbnail(false)
        }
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
                    text = "Automatic Thumbnail Generator",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "AI चुने गए वीडियो और उसके Original Prompt से high-CTR 16:9 YouTube Thumbnail बनाता है।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }

            if (selectedVideo != null) {
                Surface(
                    color = StudioSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SELECTED VIDEO PROMPT",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioCyan
                        )
                        Text(
                            text = selectedVideo.prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextPrimary,
                            maxLines = 3
                        )
                    }
                }
            }

            OutlinedTextField(
                value = uiState.thumbnailPromptDraft,
                onValueChange = onPromptDraftChange,
                label = { Text("AI Thumbnail Prompt (auto-crafted, editable)") },
                placeholder = { Text("Will be generated automatically from your video prompt...") },
                minLines = 3,
                maxLines = 5,
                enabled = !isGenerating,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioCyan,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurface,
                    unfocusedContainerColor = StudioSurface,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("thumbnail_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioPrimaryButton(
                    text = if (uiState.generatedThumbnailPaths.isEmpty())
                        stringResource(R.string.generate_thumbnail)
                    else stringResource(R.string.retry_thumbnail),
                    onClick = { onGenerateThumbnail(uiState.thumbnailPromptDraft.isNotBlank()) },
                    loading = isGenerating,
                    icon = {
                        Icon(
                            if (uiState.generatedThumbnailPaths.isEmpty()) Icons.Default.AutoAwesome else Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_thumbnail_button")
                )
            }

            OutlinedButton(
                onClick = onExtractVideoFrame,
                enabled = !isGenerating && selectedVideo != null,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("extract_frame_button")
            ) {
                Icon(Icons.Default.Image, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Or Use Real Key Frame From MP4", color = StudioCyan)
            }

            AsyncStateBanner(
                state = uiState.thumbnailGenState,
                onRetry = { onGenerateThumbnail(false) }
            )

            if (uiState.generatedThumbnailPaths.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Tap a Thumbnail to Select (${uiState.generatedThumbnailPaths.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary
                    )
                    uiState.generatedThumbnailPaths.forEachIndexed { idx, path ->
                        val isSelected = uiState.selectedThumbnailPath == path
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(StudioSurfaceElevated)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) StudioEmerald else StudioBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSelectThumbnail(path) }
                                .testTag("thumbnail_option_$idx")
                        ) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = stringResource(R.string.cd_thumbnail_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = if (isSelected) StudioEmeraldContainer else Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(999.dp),
                                border = if (isSelected) BorderStroke(1.dp, StudioEmerald) else null,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = StudioEmerald,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isSelected) "SELECTED ✓" else "Tap to Select",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) StudioEmerald else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (!isGenerating) {
                QuotaTransparencyCard(
                    text = "AI thumbnail generation uses gemini-nano-banana-2.1 (16:9). If your Firebase project is on the Spark plan without Blaze billing, you can also extract a real key frame directly from your rendered MP4 above."
                )
            }

            StudioPrimaryButton(
                text = "Select Thumbnail & Continue",
                enabled = !uiState.selectedThumbnailPath.isNullOrBlank(),
                onClick = onConfirmAndProceed,
                containerColor = if (!uiState.selectedThumbnailPath.isNullOrBlank()) StudioEmerald else StudioCrimson,
                icon = {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                modifier = Modifier.testTag("confirm_thumbnail_button")
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
