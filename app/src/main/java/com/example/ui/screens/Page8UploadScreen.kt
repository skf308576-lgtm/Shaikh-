package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AsyncActionState
import com.example.data.StudioUiState
import com.example.ui.components.AsyncStateBanner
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

@Composable
fun Page8UploadScreen(
    uiState: StudioUiState,
    onUploadNow: () -> Unit,
    onReconnectYouTube: () -> Unit,
    onCreateAnother: () -> Unit
) {
    val context = LocalContext.current
    val isUploading = uiState.uploadState is AsyncActionState.Loading
    val uploadProgress = (uiState.uploadState as? AsyncActionState.Loading)?.progress ?: 0f
    val uploadResult = uiState.uploadResult

    val checks = listOf(
        "1. Google Login authenticated" to true,
        "2. YouTube OAuth connected (${uiState.selectedChannel?.title ?: "None"})" to (uiState.youtubeConnected && uiState.selectedChannel != null),
        "3. Video selected" to (uiState.selectedVideo != null),
        "4. Thumbnail selected" to !uiState.selectedThumbnailPath.isNullOrBlank(),
        "5. Title & SEO Description ready" to (uiState.titleDraft.isNotBlank() && uiState.descriptionDraft.isNotBlank() && uiState.metadataConfirmed),
        "6. Final Preview approved by you" to uiState.finalPreviewApproved
    )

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
                    text = "Upload to YouTube",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "YouTube Data API v3 Resumable Upload — आपके आधिकारिक चैनल पर सीधा अपलोड।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }

            // 6-item Prerequisite Verification Card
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
                    Text(
                        text = "UPLOAD SECURITY CHECKLIST",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                    checks.forEach { (label, passed) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (passed) StudioEmerald else StudioTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (passed) StudioTextPrimary else StudioTextMuted
                            )
                        }
                    }
                }
            }

            if (isUploading) {
                Surface(
                    color = StudioSurfaceElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = (uiState.uploadState as AsyncActionState.Loading).statusMessage,
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(uploadProgress.coerceIn(0f, 1f) * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioCyan
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uploadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = StudioCrimson,
                            trackColor = StudioBorder
                        )
                    }
                }
            } else {
                AsyncStateBanner(
                    state = uiState.uploadState,
                    onRetry = onUploadNow
                )
            }

            if (uploadResult == null) {
                StudioPrimaryButton(
                    text = stringResource(R.string.upload_to_youtube),
                    enabled = uiState.canUploadToYouTube && !isUploading,
                    loading = isUploading,
                    onClick = onUploadNow,
                    containerColor = StudioCrimson,
                    icon = {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    modifier = Modifier.testTag("start_youtube_upload_button")
                )

                if (uiState.uploadState is AsyncActionState.Error) {
                    OutlinedButton(
                        onClick = onReconnectYouTube,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reconnect_youtube_button")
                    ) {
                        Text("Reconnect YouTube OAuth (Page 2)", color = StudioTextPrimary)
                    }
                }
            } else {
                // Real Upload Success Card (only rendered after YouTube API returns a real videoId!)
                Surface(
                    color = StudioEmeraldContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, StudioEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_success_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StudioEmerald,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.video_uploaded_success),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = StudioEmerald
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("TITLE", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                            Text(uploadResult.title, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                            Text("VIDEO ID · ${uploadResult.videoId} · ${uploadResult.privacyStatus.uppercase()}", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                            Text("LINK", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                            Text(uploadResult.watchUrl, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                            Text(
                                text = if (uploadResult.thumbnailUploaded)
                                    "Custom thumbnail uploaded ✓"
                                else "Thumbnail note: ${uploadResult.thumbnailNote ?: "YouTube requires channel phone verification for custom thumbnails."}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }

                        StudioPrimaryButton(
                            text = stringResource(R.string.watch_on_youtube),
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uploadResult.watchUrl))
                                context.startActivity(intent)
                            },
                            containerColor = StudioCrimson,
                            icon = {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            modifier = Modifier.testTag("watch_on_youtube_button")
                        )

                        OutlinedButton(
                            onClick = onCreateAnother,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StudioEmerald.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_another_video_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = StudioEmerald)
                            Spacer(Modifier.width(8.dp))
                            Text("Create Another Video", color = StudioEmerald)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
