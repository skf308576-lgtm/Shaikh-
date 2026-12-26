package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AsyncActionState
import com.example.data.StudioUiState
import com.example.ui.components.AsyncStateBanner
import com.example.ui.components.StudioPrimaryButton
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.io.File

@Composable
fun Page6MetadataScreen(
    uiState: StudioUiState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onHashtagsChange: (String) -> Unit,
    onKeywordsChange: (String) -> Unit,
    onTagsChange: (String) -> Unit,
    onGenerateDetails: () -> Unit,
    onSelectDetails: () -> Unit
) {
    val isGenerating = uiState.metadataGenState is AsyncActionState.Loading

    // Auto-generate SEO details once on entering Page 6 if fields are empty
    LaunchedEffect(uiState.selectedVideoId, uiState.selectedThumbnailPath) {
        if (uiState.selectedVideo != null &&
            uiState.titleDraft.isBlank() &&
            uiState.descriptionDraft.isBlank() &&
            uiState.metadataGenState is AsyncActionState.Idle
        ) {
            onGenerateDetails()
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Title & SEO Description",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "AI आपके चुने हुए Video और Thumbnail को समझकर Title, Description, Hashtags, Keywords और Tags तैयार करता है। आप सभी को Edit कर सकते हैं।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }

            if (!uiState.selectedThumbnailPath.isNullOrBlank()) {
                AsyncImage(
                    model = File(uiState.selectedThumbnailPath),
                    contentDescription = stringResource(R.string.cd_thumbnail_preview),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioPrimaryButton(
                    text = stringResource(R.string.generate_details),
                    onClick = onGenerateDetails,
                    loading = isGenerating,
                    icon = {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_details_button")
                )
                OutlinedButton(
                    onClick = onGenerateDetails,
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("retry_details_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.retry_details), tint = StudioCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", color = StudioCyan)
                }
            }

            AsyncStateBanner(
                state = uiState.metadataGenState,
                onRetry = onGenerateDetails
            )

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
                    SeoField(
                        label = "YouTube Title (${uiState.titleDraft.length}/100)",
                        value = uiState.titleDraft,
                        onValueChange = onTitleChange,
                        enabled = !isGenerating,
                        minLines = 1,
                        maxLines = 2,
                        tag = "seo_title_input"
                    )
                    SeoField(
                        label = "SEO Description",
                        value = uiState.descriptionDraft,
                        onValueChange = onDescriptionChange,
                        enabled = !isGenerating,
                        minLines = 4,
                        maxLines = 8,
                        tag = "seo_description_input"
                    )
                    SeoField(
                        label = "Hashtags (space separated)",
                        value = uiState.hashtagsDraft,
                        onValueChange = onHashtagsChange,
                        enabled = !isGenerating,
                        minLines = 2,
                        maxLines = 3,
                        tag = "seo_hashtags_input"
                    )
                    SeoField(
                        label = "SEO Keywords (comma separated)",
                        value = uiState.keywordsDraft,
                        onValueChange = onKeywordsChange,
                        enabled = !isGenerating,
                        minLines = 2,
                        maxLines = 3,
                        tag = "seo_keywords_input"
                    )
                    SeoField(
                        label = "YouTube Tags (comma separated)",
                        value = uiState.tagsDraft,
                        onValueChange = onTagsChange,
                        enabled = !isGenerating,
                        minLines = 2,
                        maxLines = 4,
                        tag = "seo_tags_input"
                    )
                }
            }

            StudioPrimaryButton(
                text = stringResource(R.string.select_details) + " & Preview",
                enabled = uiState.titleDraft.isNotBlank() && uiState.descriptionDraft.isNotBlank() && !isGenerating,
                onClick = onSelectDetails,
                containerColor = StudioEmerald,
                icon = {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                modifier = Modifier.testTag("select_details_button")
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SeoField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    minLines: Int,
    maxLines: Int,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        minLines = minLines,
        maxLines = maxLines,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = StudioCyan,
            unfocusedBorderColor = StudioBorder,
            focusedTextColor = StudioTextPrimary,
            unfocusedTextColor = StudioTextPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}
