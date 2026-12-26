package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AsyncActionState
import com.example.data.StudioUiState
import com.example.data.YouTubeChannel
import com.example.data.buildYouTubeAuthorizationRequest
import com.example.data.findActivity
import com.example.data.getYouTubeAuthClient
import com.example.ui.components.AsyncStateBanner
import com.example.ui.components.QuotaTransparencyCard
import com.example.ui.components.StudioPrimaryButton
import com.example.ui.components.YouTubeConnectedBadge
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
fun Page2YouTubeConnectScreen(
    uiState: StudioUiState,
    onStartAuthLoading: (String) -> Unit,
    onAuthTokenReceived: (String) -> Unit,
    onAuthError: (String) -> Unit,
    onSelectChannel: (YouTubeChannel) -> Unit,
    onDisconnect: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current

    val authResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val activity = context.findActivity()
        if (result.resultCode == Activity.RESULT_OK && result.data != null && activity != null) {
            try {
                val authResult = getYouTubeAuthClient(activity)
                    .getAuthorizationResultFromIntent(result.data!!)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    onAuthTokenReceived(token)
                } else {
                    onAuthError("YouTube authorization returned no access token.")
                }
            } catch (e: Exception) {
                onAuthError(e.localizedMessage ?: "Failed to complete YouTube OAuth.")
            }
        } else {
            onAuthError("YouTube permission was cancelled. Grant access to connect your channel.")
        }
    }

    fun launchYouTubeOAuth() {
        val activity = context.findActivity() ?: run {
            onAuthError("Activity context unavailable for YouTube authorization.")
            return
        }
        onStartAuthLoading("Opening Google OAuth for YouTube...")
        val request = buildYouTubeAuthorizationRequest()
        getYouTubeAuthClient(activity)
            .authorize(request)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pendingIntent = authResult.pendingIntent
                    if (pendingIntent != null) {
                        authResolutionLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        onAuthError("Missing OAuth consent intent from Google Play Services.")
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        onAuthTokenReceived(token)
                    } else {
                        onAuthError("YouTube authorization did not provide a valid token.")
                    }
                }
            }
            .addOnFailureListener { e ->
                onAuthError(
                    "YouTube OAuth failed: ${e.localizedMessage ?: "Ensure YouTube Data API v3 is enabled in your Google Cloud project."}"
                )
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
            // Signed-in Google Account summary (clearly separated from YouTube!)
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!uiState.userPhotoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = uiState.userPhotoUrl,
                            contentDescription = "Google account photo",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(StudioCyan.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiState.userDisplayName.firstOrNull()?.uppercase() ?: "G",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioCyan
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google Account Signed In",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioEmerald
                        )
                        Text(
                            text = uiState.userDisplayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                        if (uiState.userEmail.isNotBlank()) {
                            Text(
                                text = uiState.userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(R.string.cd_step_complete),
                        tint = StudioEmerald
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Connect Your YouTube Channel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioTextPrimary
                )
                Text(
                    text = "Gmail Login और YouTube Authorization अलग-अलग चरण हैं। नीचे YouTube की अलग अनुमति (OAuth 2.0) दें ताकि आपका असली चैनल चुना जा सके।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
            }

            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiState.youtubeConnected) StudioEmerald.copy(alpha = 0.6f) else StudioBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircleFilled,
                                contentDescription = null,
                                tint = StudioCrimson,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "YouTube Data API v3",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary
                            )
                        }
                        if (uiState.youtubeConnected) {
                            YouTubeConnectedBadge(compact = true)
                        } else {
                            Text(
                                text = "NOT CONNECTED",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextMuted
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = StudioCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Requested scopes: youtube.readonly, youtube.upload",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }

                    if (!uiState.youtubeConnected) {
                        StudioPrimaryButton(
                            text = stringResource(R.string.connect_youtube),
                            onClick = { launchYouTubeOAuth() },
                            loading = uiState.youtubeAuthState is AsyncActionState.Loading,
                            icon = {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                            },
                            modifier = Modifier.testTag("connect_youtube_button")
                        )
                    } else {
                        OutlinedButton(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("disconnect_youtube_button")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, tint = StudioTextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text("Disconnect / Switch Channel", color = StudioTextSecondary)
                        }
                    }
                }
            }

            AsyncStateBanner(
                state = uiState.youtubeAuthState,
                onRetry = { launchYouTubeOAuth() }
            )

            // Real YouTube channel selection
            if (uiState.availableChannels.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Select YouTube Channel",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary
                    )
                    uiState.availableChannels.forEach { channel ->
                        val isSelected = uiState.selectedChannel?.id == channel.id
                        Surface(
                            color = if (isSelected) StudioEmeraldContainer.copy(alpha = 0.7f) else StudioSurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) StudioEmerald else StudioBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSelectChannel(channel) }
                                .testTag("youtube_channel_card_${channel.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = channel.avatarUrl.ifBlank { null },
                                    contentDescription = stringResource(R.string.cd_channel_avatar),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(StudioBorder),
                                    contentScale = ContentScale.Crop
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = channel.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StudioTextPrimary
                                    )
                                    Text(
                                        text = listOf(channel.handle, channel.subscriberCount)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected channel",
                                        tint = StudioEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            QuotaTransparencyCard(
                text = "YouTube OAuth requires YouTube Data API v3 enabled on your Google Cloud project and your Gmail listed as a test user while the OAuth consent screen is in Testing mode. Access tokens stay strictly in memory."
            )

            Spacer(Modifier.height(4.dp))

            StudioPrimaryButton(
                text = "Continue to Video Generator",
                enabled = uiState.youtubeConnected && uiState.selectedChannel != null,
                onClick = onContinue,
                containerColor = if (uiState.youtubeConnected) StudioEmerald else StudioCrimson,
                icon = {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                modifier = Modifier.testTag("page2_continue_button")
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}
