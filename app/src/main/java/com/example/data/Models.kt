package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioPage(val stepNumber: Int, val shortTitle: String, val title: String) {
    LOGIN(1, "Login", "Google Login"),
    YOUTUBE_CONNECT(2, "YouTube", "Connect YouTube"),
    VIDEO_GENERATOR(3, "Generate", "AI Video Generator"),
    SELECT_VIDEO(4, "Select", "Select Video"),
    THUMBNAIL(5, "Thumb", "Thumbnail Studio"),
    METADATA(6, "SEO", "Title & Description"),
    FINAL_PREVIEW(7, "Preview", "Final Preview"),
    UPLOAD(8, "Upload", "Upload to YouTube")
}

enum class VideoAspectRatio(val label: String, val ratioValue: String, val displayRatio: Float) {
    VERTICAL("9:16 Vertical", "9:16", 9f / 16f),
    LANDSCAPE("16:9 Landscape", "16:9", 16f / 9f),
    SQUARE("1:1 Square", "1:1", 1f)
}

enum class VideoQuality(val label: String, val code: String, val shortEdge: Int) {
    HD_720P("720p HD", "720p", 720),
    FHD_1080P("1080p Full HD", "1080p", 1080)
}

enum class PromptLanguage(val label: String, val code: String) {
    AUTO("Auto (HI / EN)", "auto"),
    HINDI("हिन्दी (Hindi)", "hi"),
    ENGLISH("English", "en")
}

enum class VideoPrivacy(val label: String, val apiValue: String) {
    UNLISTED("Unlisted", "unlisted"),
    PRIVATE("Private", "private"),
    PUBLIC("Public", "public")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val youtubeConnected: Boolean = false,
    val youtubeChannelId: String? = null,
    val youtubeChannelTitle: String? = null,
    val youtubeChannelHandle: String? = null,
    val youtubeChannelAvatarUrl: String? = null,
    val youtubeSubscribers: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeneratedVideoRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val language: String = "auto",
    val aspectRatio: String = "9:16",
    val quality: String = "720p",
    val durationSeconds: Long = 10L,
    val providerName: String = "Gemini + Nano Banana → MP4",
    val scriptSummary: String? = null,
    val sceneCount: Long = 1L,
    val localFilePath: String = "",
    val fileSizeBytes: Long = 0L,
    val status: String = "READY",
    val thumbnailPrompt: String? = null,
    val localThumbnailPath: String? = null,
    val youtubeTitle: String? = null,
    val youtubeDescription: String? = null,
    val hashtags: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val privacyStatus: String? = "unlisted",
    val youtubeVideoId: String? = null,
    val youtubeUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class YouTubeChannel(
    val id: String,
    val title: String,
    val handle: String,
    val avatarUrl: String,
    val subscriberCount: String
)

data class StoryboardScene(
    val sceneNumber: Int,
    val visualPrompt: String,
    val cameraMovement: String,
    val captionText: String
)

data class GeneratedStoryboard(
    val titleIdea: String,
    val summary: String,
    val mood: String,
    val scenes: List<StoryboardScene>
)

data class GeneratedSeoMetadata(
    val title: String,
    val description: String,
    val hashtags: List<String>,
    val keywords: List<String>,
    val tags: List<String>
)

sealed interface AsyncActionState {
    data object Idle : AsyncActionState
    data class Loading(val statusMessage: String, val progress: Float = -1f) : AsyncActionState
    data class Success(val message: String) : AsyncActionState
    data class Error(val message: String) : AsyncActionState
}

data class UploadResult(
    val videoId: String,
    val watchUrl: String,
    val title: String,
    val privacyStatus: String,
    val thumbnailUploaded: Boolean,
    val thumbnailNote: String? = null
)

data class StudioUiState(
    val currentPage: StudioPage = StudioPage.YOUTUBE_CONNECT,
    val userDisplayName: String = "",
    val userEmail: String = "",
    val userPhotoUrl: String? = null,
    // Separate YouTube OAuth state (access token held in volatile memory only)
    val youtubeConnected: Boolean = false,
    val availableChannels: List<YouTubeChannel> = emptyList(),
    val selectedChannel: YouTubeChannel? = null,
    val youtubeAuthState: AsyncActionState = AsyncActionState.Idle,
    // Page 3: Video Generator
    val promptText: String = "",
    val selectedLanguage: PromptLanguage = PromptLanguage.AUTO,
    val selectedAspectRatio: VideoAspectRatio = VideoAspectRatio.VERTICAL,
    val selectedQuality: VideoQuality = VideoQuality.HD_720P,
    val selectedDurationSeconds: Int = 10,
    val videoGenState: AsyncActionState = AsyncActionState.Idle,
    val latestGeneratedVideoId: String? = null,
    val latestStoryboard: GeneratedStoryboard? = null,
    // Page 4: Videos list & manual selection
    val videos: List<GeneratedVideoRecord> = emptyList(),
    val videosLoadError: String? = null,
    val selectedVideoId: String? = null,
    // Page 5: Thumbnail Studio
    val thumbnailGenState: AsyncActionState = AsyncActionState.Idle,
    val generatedThumbnailPaths: List<String> = emptyList(),
    val selectedThumbnailPath: String? = null,
    val thumbnailPromptDraft: String = "",
    // Page 6: Title & Description SEO
    val metadataGenState: AsyncActionState = AsyncActionState.Idle,
    val titleDraft: String = "",
    val descriptionDraft: String = "",
    val hashtagsDraft: String = "",
    val keywordsDraft: String = "",
    val tagsDraft: String = "",
    val metadataConfirmed: Boolean = false,
    // Page 7: Final Preview
    val privacyStatus: VideoPrivacy = VideoPrivacy.UNLISTED,
    val finalPreviewApproved: Boolean = false,
    // Page 8: Upload
    val uploadState: AsyncActionState = AsyncActionState.Idle,
    val uploadResult: UploadResult? = null
) {
    val selectedVideo: GeneratedVideoRecord?
        get() = videos.firstOrNull { it.id == selectedVideoId }

    val canUploadToYouTube: Boolean
        get() = youtubeConnected &&
            selectedChannel != null &&
            selectedVideo != null &&
            !selectedThumbnailPath.isNullOrBlank() &&
            titleDraft.isNotBlank() &&
            descriptionDraft.isNotBlank() &&
            metadataConfirmed &&
            finalPreviewApproved
}
