package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.StudioUiState
import com.example.data.VideoAspectRatio
import com.example.data.VideoPrivacy
import com.example.ui.components.LocalMp4Player
import com.example.ui.components.StudioPrimaryButton
import com.example.ui.components.YouTubeConnectedBadge
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.io.File

@Composable
fun Page7FinalPreviewScreen(
    uiState: StudioUiState,
    onPrivacySelect: (VideoPrivacy) -> Unit,
    onBackToEdit: () -> Unit,
    onApprovePreview: () -> Unit,
    onGoToUpload: () -> Unit
) {
    val video = uiState.selectedVideo
    val ratio = VideoAspectRatio.entries
        .firstOrNull { it.ratioValue == video?.aspectRatio }
        ?.displayRatio ?: (9f / 16f)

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Final Video Preview",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (uiState.youtubeConnected) {
                    YouTubeConnectedBadge(compact = true)
                }
            }

            if (video != null) {
                LocalMp4Player(
                    filePath = video.localFilePath,
                    aspectRatio = ratio
                )
            }

            // Selected Thumbnail + Metadata summary card
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!uiState.selectedThumbnailPath.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "SELECTED THUMBNAIL",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioCyan
                            )
                            AsyncImage(
                                model = File(uiState.selectedThumbnailPath),
                                contentDescription = stringResource(R.string.cd_thumbnail_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }

                    DetailBlock("YOUTUBE CHANNEL", uiState.selectedChannel?.title ?: "Not Connected") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = StudioCrimson, modifier = Modifier.size(18.dp))
                            Text(
                                text = listOfNotNull(
                                    uiState.selectedChannel?.title,
                                    uiState.selectedChannel?.handle?.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary
                            )
                        }
                    }

                    DetailBlock("TITLE", uiState.titleDraft)
                    DetailBlock("DESCRIPTION", uiState.descriptionDraft)
                    if (uiState.hashtagsDraft.isNotBlank()) {
                        DetailBlock("HASHTAGS", uiState.hashtagsDraft)
                    }
                    if (uiState.tagsDraft.isNotBlank()) {
                        DetailBlock("TAGS", uiState.tagsDraft)
                    }
                }
            }

            // Visibility / Privacy selector
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "YouTube Visibility",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoPrivacy.entries.forEach { priv ->
                            val selected = uiState.privacyStatus == priv
                            FilterChip(
                                selected = selected,
                                onClick = { onPrivacySelect(priv) },
                                label = { Text(priv.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioCyanContainer,
                                    selectedLabelColor = StudioCyan
                                ),
                                modifier = Modifier.testTag("privacy_chip_${priv.apiValue}")
                            )
                        }
                    }
                    Text(
                        text = "Default is Unlisted so you can review on YouTube before publishing publicly.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextMuted
                    )
                }
            }

            // Approval toggle card
            Surface(
                color = if (uiState.finalPreviewApproved) StudioEmeraldContainer else StudioSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (uiState.finalPreviewApproved) StudioEmerald else StudioBorder
                ),
                onClick = onApprovePreview,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("approve_final_preview_button")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.finalPreviewApproved) Icons.Default.Verified else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (uiState.finalPreviewApproved) StudioEmerald else StudioTextMuted,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.finalPreviewApproved)
                                "Final Preview Approved ✓"
                            else stringResource(R.string.approve_final_preview),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (uiState.finalPreviewApproved) StudioEmerald else StudioTextPrimary
                        )
                        Text(
                            text = "Confirm video, thumbnail, title, description & channel before uploading.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToEdit,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("back_to_edit_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = StudioTextPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Edit", color = StudioTextPrimary)
                }

                StudioPrimaryButton(
                    text = stringResource(R.string.upload_to_youtube),
                    enabled = uiState.canUploadToYouTube,
                    onClick = onGoToUpload,
                    containerColor = if (uiState.canUploadToYouTube) StudioCrimson else StudioBorder,
                    icon = {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("proceed_to_upload_button")
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DetailBlock(
    label: String,
    value: String,
    customContent: (@Composable () -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
        if (customContent != null) {
            customContent()
        } else {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
        }
    }
}
