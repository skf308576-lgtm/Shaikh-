package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiStudioService
import com.example.data.StudioPage
import com.example.data.StudioRepository
import com.example.data.VideoRenderer
import com.example.data.YouTubeApiClient
import com.example.data.signOutFromGoogle
import com.example.ui.StudioViewModel
import com.example.ui.components.StudioTopHeader
import com.example.ui.screens.Page1LoginScreen
import com.example.ui.screens.Page2YouTubeConnectScreen
import com.example.ui.screens.Page3VideoGeneratorScreen
import com.example.ui.screens.Page4SelectVideoScreen
import com.example.ui.screens.Page5ThumbnailScreen
import com.example.ui.screens.Page6MetadataScreen
import com.example.ui.screens.Page7FinalPreviewScreen
import com.example.ui.screens.Page8UploadScreen
import com.example.ui.theme.AIStudio13ProTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            AIStudio13ProTheme {
                StudioAppRoot()
            }
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun StudioAppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        // Page 1: Google Login (unauthenticated gate — no Firestore queries run before sign-in)
        Page1LoginScreen(
            onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ }
        )
    } else {
        // Authenticated session keyed strictly by UID so account switch resets ViewModel & listeners cleanly
        key(user.uid) {
            AuthenticatedStudioFlow(user = user)
        }
    }
}

@Composable
private fun AuthenticatedStudioFlow(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(
                    repository = StudioRepository(db),
                    aiService = AiStudioService(),
                    videoRenderer = VideoRenderer(app),
                    youtubeApi = YouTubeApiClient(),
                    currentUserId = user.uid,
                    initialDisplayName = user.displayName ?: "Creator",
                    initialEmail = user.email.orEmpty(),
                    initialPhotoUrl = user.photoUrl?.toString()
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Handle system Back button strictly across secondary steps (Pages 3..8)
    BackHandler(enabled = uiState.currentPage != StudioPage.YOUTUBE_CONNECT) {
        viewModel.navigateBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            StudioTopHeader(
                currentPage = uiState.currentPage,
                youtubeConnected = uiState.youtubeConnected,
                showBack = uiState.currentPage != StudioPage.YOUTUBE_CONNECT,
                onBack = { viewModel.navigateBack() },
                onSignOut = {
                    signOutFromGoogle(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = uiState.currentPage,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "studioPageTransition"
            ) { page ->
                when (page) {
                    StudioPage.LOGIN -> Unit
                    StudioPage.YOUTUBE_CONNECT -> Page2YouTubeConnectScreen(
                        uiState = uiState,
                        onStartAuthLoading = viewModel::setYouTubeAuthLoading,
                        onAuthTokenReceived = viewModel::onYouTubeAccessTokenReceived,
                        onAuthError = viewModel::setYouTubeAuthError,
                        onSelectChannel = viewModel::selectYouTubeChannel,
                        onDisconnect = viewModel::disconnectYouTube,
                        onContinue = { viewModel.navigateTo(StudioPage.VIDEO_GENERATOR) }
                    )
                    StudioPage.VIDEO_GENERATOR -> Page3VideoGeneratorScreen(
                        uiState = uiState,
                        onPromptChange = viewModel::updatePrompt,
                        onLanguageSelect = viewModel::selectLanguage,
                        onAspectRatioSelect = viewModel::selectAspectRatio,
                        onQualitySelect = viewModel::selectQuality,
                        onDurationSelect = viewModel::selectDuration,
                        onGenerate = { viewModel.generateVideo() },
                        onOpenSelectVideo = { viewModel.navigateTo(StudioPage.SELECT_VIDEO) }
                    )
                    StudioPage.SELECT_VIDEO -> Page4SelectVideoScreen(
                        uiState = uiState,
                        onSelectVideo = viewModel::selectVideoAndProceed,
                        onRetryVideo = viewModel::retryVideoFromRecord,
                        onDeleteVideo = viewModel::deleteVideo,
                        onGenerateNew = { viewModel.navigateTo(StudioPage.VIDEO_GENERATOR) }
                    )
                    StudioPage.THUMBNAIL -> Page5ThumbnailScreen(
                        uiState = uiState,
                        onPromptDraftChange = viewModel::updateThumbnailPromptDraft,
                        onGenerateThumbnail = viewModel::generateThumbnail,
                        onExtractVideoFrame = viewModel::extractVideoFrameAsThumbnailOption,
                        onSelectThumbnail = viewModel::selectThumbnailPath,
                        onConfirmAndProceed = viewModel::confirmThumbnailAndProceed
                    )
                    StudioPage.METADATA -> Page6MetadataScreen(
                        uiState = uiState,
                        onTitleChange = viewModel::updateTitleDraft,
                        onDescriptionChange = viewModel::updateDescriptionDraft,
                        onHashtagsChange = viewModel::updateHashtagsDraft,
                        onKeywordsChange = viewModel::updateKeywordsDraft,
                        onTagsChange = viewModel::updateTagsDraft,
                        onGenerateDetails = viewModel::generateSeoDetails,
                        onSelectDetails = viewModel::confirmMetadataAndProceed
                    )
                    StudioPage.FINAL_PREVIEW -> Page7FinalPreviewScreen(
                        uiState = uiState,
                        onPrivacySelect = viewModel::selectPrivacy,
                        onBackToEdit = { viewModel.navigateTo(StudioPage.METADATA) },
                        onApprovePreview = viewModel::approveFinalPreview,
                        onGoToUpload = viewModel::proceedToUploadPage
                    )
                    StudioPage.UPLOAD -> Page8UploadScreen(
                        uiState = uiState,
                        onUploadNow = viewModel::uploadSelectedVideoToYouTube,
                        onReconnectYouTube = { viewModel.navigateTo(StudioPage.YOUTUBE_CONNECT) },
                        onCreateAnother = viewModel::startNewVideoProject
                    )
                }
            }
        }
    }
}
