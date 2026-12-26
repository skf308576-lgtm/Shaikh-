package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiStudioService
import com.example.data.AsyncActionState
import com.example.data.GeneratedVideoRecord
import com.example.data.PromptLanguage
import com.example.data.StudioPage
import com.example.data.StudioRepository
import com.example.data.StudioUiState
import com.example.data.VideoAspectRatio
import com.example.data.VideoPrivacy
import com.example.data.VideoQuality
import com.example.data.VideoRenderer
import com.example.data.YouTubeApiClient
import com.example.data.YouTubeChannel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "StudioViewModel"

class StudioViewModel(
    private val repository: StudioRepository,
    private val aiService: AiStudioService,
    private val videoRenderer: VideoRenderer,
    private val youtubeApi: YouTubeApiClient,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    initialPhotoUrl: String?
) : ViewModel() {

    // Kept strictly in volatile memory — NEVER stored in Firestore or logs.
    private var youtubeAccessToken: String? = null

    private val _uiState = MutableStateFlow(
        StudioUiState(
            currentPage = StudioPage.YOUTUBE_CONNECT,
            userDisplayName = initialDisplayName.ifBlank { "Creator" },
            userEmail = initialEmail,
            userPhotoUrl = initialPhotoUrl
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.upsertUserProfileOnSignIn(initialDisplayName, initialEmail, initialPhotoUrl)
        }
        observeVideosStream()
        observeProfileStream()
    }

    private fun observeProfileStream() {
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observation error", fsError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _uiState.update { state ->
                            state.copy(
                                userDisplayName = profile.displayName.ifBlank { state.userDisplayName },
                                userEmail = profile.email ?: state.userEmail,
                                userPhotoUrl = profile.photoUrl ?: state.userPhotoUrl
                            )
                        }
                    }
                }
        }
    }

    private fun observeVideosStream() {
        viewModelScope.launch {
            repository.observeVideos(currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val root = fsError ?: error
                    Log.w(TAG, "Videos observation error", root)
                    _uiState.update {
                        it.copy(videosLoadError = root.message ?: "Failed to load videos.")
                    }
                }
                .collect { videos ->
                    _uiState.update { state ->
                        val stillExists = state.selectedVideoId?.let { id -> videos.any { it.id == id } } ?: false
                        state.copy(
                            videos = videos,
                            videosLoadError = null,
                            selectedVideoId = if (stillExists) state.selectedVideoId else null
                        )
                    }
                }
        }
    }

    // --- Navigation (strictly gated per step) ---
    fun navigateTo(page: StudioPage) {
        val s = _uiState.value
        val allowed = when (page) {
            StudioPage.LOGIN -> false
            StudioPage.YOUTUBE_CONNECT -> true
            StudioPage.VIDEO_GENERATOR -> s.youtubeConnected && s.selectedChannel != null
            StudioPage.SELECT_VIDEO -> s.youtubeConnected && s.videos.isNotEmpty()
            StudioPage.THUMBNAIL -> s.selectedVideo != null
            StudioPage.METADATA -> s.selectedVideo != null && !s.selectedThumbnailPath.isNullOrBlank()
            StudioPage.FINAL_PREVIEW -> s.selectedVideo != null &&
                !s.selectedThumbnailPath.isNullOrBlank() &&
                s.metadataConfirmed &&
                s.titleDraft.isNotBlank() &&
                s.descriptionDraft.isNotBlank()
            StudioPage.UPLOAD -> s.canUploadToYouTube
        }
        if (allowed) {
            _uiState.update { it.copy(currentPage = page) }
        }
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value.currentPage
        val prev = when (current) {
            StudioPage.LOGIN, StudioPage.YOUTUBE_CONNECT -> return false
            StudioPage.VIDEO_GENERATOR -> StudioPage.YOUTUBE_CONNECT
            StudioPage.SELECT_VIDEO -> StudioPage.VIDEO_GENERATOR
            StudioPage.THUMBNAIL -> StudioPage.SELECT_VIDEO
            StudioPage.METADATA -> StudioPage.THUMBNAIL
            StudioPage.FINAL_PREVIEW -> StudioPage.METADATA
            StudioPage.UPLOAD -> StudioPage.FINAL_PREVIEW
        }
        _uiState.update { it.copy(currentPage = prev) }
        return true
    }

    // --- PAGE 2: Separate YouTube OAuth Connection ---
    fun setYouTubeAuthLoading(message: String = "Connecting to YouTube...") {
        _uiState.update { it.copy(youtubeAuthState = AsyncActionState.Loading(message)) }
    }

    fun setYouTubeAuthError(message: String) {
        youtubeAccessToken = null
        _uiState.update {
            it.copy(
                youtubeConnected = false,
                youtubeAuthState = AsyncActionState.Error(message)
            )
        }
    }

    fun onYouTubeAccessTokenReceived(accessToken: String) {
        youtubeAccessToken = accessToken
        _uiState.update {
            it.copy(youtubeAuthState = AsyncActionState.Loading("Fetching your YouTube channels..."))
        }
        viewModelScope.launch {
            val result = youtubeApi.fetchMyChannels(accessToken)
            result.fold(
                onSuccess = { channels ->
                    if (channels.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                youtubeConnected = false,
                                availableChannels = emptyList(),
                                selectedChannel = null,
                                youtubeAuthState = AsyncActionState.Error(
                                    "No YouTube channel found on this Google account. Create a channel on YouTube first and retry."
                                )
                            )
                        }
                    } else {
                        val firstChannel = channels.first()
                        repository.saveYouTubeChannelLink(firstChannel)
                        _uiState.update {
                            it.copy(
                                youtubeConnected = true,
                                availableChannels = channels,
                                selectedChannel = firstChannel,
                                youtubeAuthState = AsyncActionState.Success("CONNECTED TO YOUTUBE ✓")
                            )
                        }
                    }
                },
                onFailure = { error ->
                    youtubeAccessToken = null
                    _uiState.update {
                        it.copy(
                            youtubeConnected = false,
                            availableChannels = emptyList(),
                            selectedChannel = null,
                            youtubeAuthState = AsyncActionState.Error(
                                error.localizedMessage ?: "Failed to verify YouTube channel."
                            )
                        )
                    }
                }
            )
        }
    }

    fun selectYouTubeChannel(channel: YouTubeChannel) {
        _uiState.update { it.copy(selectedChannel = channel, youtubeConnected = true) }
        viewModelScope.launch {
            repository.saveYouTubeChannelLink(channel)
        }
    }

    fun disconnectYouTube() {
        youtubeAccessToken = null
        _uiState.update {
            it.copy(
                youtubeConnected = false,
                availableChannels = emptyList(),
                selectedChannel = null,
                youtubeAuthState = AsyncActionState.Idle,
                finalPreviewApproved = false,
                currentPage = StudioPage.YOUTUBE_CONNECT
            )
        }
        viewModelScope.launch {
            repository.clearYouTubeChannelLink()
        }
    }

    // --- PAGE 3: AI Video Generator ---
    fun updatePrompt(text: String) {
        _uiState.update { it.copy(promptText = text.take(2000)) }
    }

    fun selectLanguage(language: PromptLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun selectAspectRatio(ratio: VideoAspectRatio) {
        _uiState.update { it.copy(selectedAspectRatio = ratio) }
    }

    fun selectQuality(quality: VideoQuality) {
        _uiState.update { it.copy(selectedQuality = quality) }
    }

    fun selectDuration(seconds: Int) {
        _uiState.update { it.copy(selectedDurationSeconds = seconds) }
    }

    fun generateVideo(overridePrompt: String? = null) {
        val snapshot = _uiState.value
        val prompt = (overridePrompt ?: snapshot.promptText).trim()
        if (prompt.isEmpty()) {
            _uiState.update {
                it.copy(videoGenState = AsyncActionState.Error("Please enter a video prompt in Hindi or English."))
            }
            return
        }
        if (overridePrompt != null) {
            _uiState.update { it.copy(promptText = overridePrompt) }
        }

        viewModelScope.launch {
            val sceneBitmaps = mutableListOf<android.graphics.Bitmap>()
            try {
                _uiState.update {
                    it.copy(
                        currentPage = StudioPage.VIDEO_GENERATOR,
                        videoGenState = AsyncActionState.Loading(
                            "Step 1/3: Directing storyboard with Gemini...",
                            0.10f
                        )
                    )
                }

                val storyboard = aiService.generateStoryboard(
                    userPrompt = prompt,
                    language = snapshot.selectedLanguage,
                    aspectRatio = snapshot.selectedAspectRatio,
                    durationSeconds = snapshot.selectedDurationSeconds
                )
                _uiState.update { it.copy(latestStoryboard = storyboard) }

                val totalScenes = storyboard.scenes.size.coerceAtLeast(1)
                storyboard.scenes.forEachIndexed { idx, scene ->
                    val frac = 0.15f + (idx.toFloat() / totalScenes) * 0.50f
                    _uiState.update {
                        it.copy(
                            videoGenState = AsyncActionState.Loading(
                                "Step 2/3: Synthesizing AI scene ${idx + 1}/$totalScenes (Nano Banana)...",
                                frac
                            )
                        )
                    }
                    val bmp = aiService.generateFrameImage(
                        visualPrompt = scene.visualPrompt,
                        aspectRatio = snapshot.selectedAspectRatio
                    )
                    sceneBitmaps.add(bmp)
                }

                _uiState.update {
                    it.copy(
                        videoGenState = AsyncActionState.Loading(
                            "Step 3/3: Encoding H.264 MP4 on device...",
                            0.68f
                        )
                    )
                }

                val mp4File = videoRenderer.renderMp4FromScenes(
                    sceneBitmaps = sceneBitmaps,
                    scenes = storyboard.scenes,
                    aspectRatio = snapshot.selectedAspectRatio,
                    quality = snapshot.selectedQuality,
                    durationSeconds = snapshot.selectedDurationSeconds
                ) { encodeProgress ->
                    _uiState.update {
                        it.copy(
                            videoGenState = AsyncActionState.Loading(
                                "Step 3/3: Encoding H.264 MP4 (${(encodeProgress * 100).toInt()}%)...",
                                0.68f + encodeProgress * 0.28f
                            )
                        )
                    }
                }

                val record = GeneratedVideoRecord(
                    userId = currentUserId,
                    prompt = prompt,
                    language = snapshot.selectedLanguage.code,
                    aspectRatio = snapshot.selectedAspectRatio.ratioValue,
                    quality = snapshot.selectedQuality.code,
                    durationSeconds = snapshot.selectedDurationSeconds.toLong(),
                    providerName = "Gemini + Nano Banana → MP4",
                    scriptSummary = storyboard.summary.ifBlank { storyboard.titleIdea },
                    sceneCount = totalScenes.toLong(),
                    localFilePath = mp4File.absolutePath,
                    fileSizeBytes = mp4File.length(),
                    status = "READY"
                )

                val saveResult = repository.createVideoRecord(record)
                saveResult.fold(
                    onSuccess = { newId ->
                        _uiState.update {
                            it.copy(
                                latestGeneratedVideoId = newId,
                                videoGenState = AsyncActionState.Success(
                                    "Video ready! Open Select Video to review & choose your clip."
                                )
                            )
                        }
                    },
                    onFailure = { e ->
                        _uiState.update {
                            it.copy(
                                videoGenState = AsyncActionState.Error(
                                    "Video rendered locally, but failed saving to cloud: ${e.localizedMessage}"
                                )
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI video generation failed", e)
                _uiState.update {
                    it.copy(videoGenState = AsyncActionState.Error(aiService.formatFriendlyError(e)))
                }
            } finally {
                sceneBitmaps.forEach { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
    }

    // --- PAGE 4: Select Video (strictly manual user choice) ---
    fun selectVideoAndProceed(video: GeneratedVideoRecord) {
        _uiState.update {
            it.copy(
                selectedVideoId = video.id,
                selectedThumbnailPath = video.localThumbnailPath,
                thumbnailPromptDraft = video.thumbnailPrompt.orEmpty(),
                titleDraft = video.youtubeTitle.orEmpty(),
                descriptionDraft = video.youtubeDescription.orEmpty(),
                hashtagsDraft = video.hashtags.joinToString(" "),
                keywordsDraft = video.keywords.joinToString(", "),
                tagsDraft = video.tags.joinToString(", "),
                metadataConfirmed = !video.youtubeTitle.isNullOrBlank() && !video.youtubeDescription.isNullOrBlank(),
                finalPreviewApproved = false,
                uploadResult = null,
                uploadState = AsyncActionState.Idle,
                thumbnailGenState = AsyncActionState.Idle,
                metadataGenState = AsyncActionState.Idle,
                generatedThumbnailPaths = listOfNotNull(video.localThumbnailPath),
                currentPage = StudioPage.THUMBNAIL
            )
        }
        viewModelScope.launch {
            if (video.status == "READY") {
                repository.updateVideoSelectionAndThumbnail(videoId = video.id, status = "SELECTED")
            }
        }
    }

    fun retryVideoFromRecord(video: GeneratedVideoRecord) {
        val ratio = VideoAspectRatio.entries.firstOrNull { it.ratioValue == video.aspectRatio }
            ?: VideoAspectRatio.VERTICAL
        val quality = VideoQuality.entries.firstOrNull { it.code == video.quality }
            ?: VideoQuality.HD_720P
        val lang = PromptLanguage.entries.firstOrNull { it.code == video.language }
            ?: PromptLanguage.AUTO
        _uiState.update {
            it.copy(
                promptText = video.prompt,
                selectedAspectRatio = ratio,
                selectedQuality = quality,
                selectedLanguage = lang,
                selectedDurationSeconds = video.durationSeconds.toInt().coerceIn(4, 60)
            )
        }
        generateVideo(overridePrompt = video.prompt)
    }

    fun deleteVideo(video: GeneratedVideoRecord) {
        viewModelScope.launch {
            try {
                if (video.localFilePath.isNotBlank()) {
                    File(video.localFilePath).takeIf { it.exists() }?.delete()
                }
                if (!video.localThumbnailPath.isNullOrBlank()) {
                    File(video.localThumbnailPath).takeIf { it.exists() }?.delete()
                }
            } catch (_: Exception) {
            }
            repository.deleteVideoRecord(video.id)
            _uiState.update { state ->
                if (state.selectedVideoId == video.id) {
                    state.copy(selectedVideoId = null, selectedThumbnailPath = null, finalPreviewApproved = false)
                } else state
            }
        }
    }

    // --- PAGE 5: Automatic Thumbnail Generator ---
    fun updateThumbnailPromptDraft(text: String) {
        _uiState.update { it.copy(thumbnailPromptDraft = text.take(1000)) }
    }

    fun generateThumbnail(useExistingPromptDraft: Boolean = false) {
        val video = _uiState.value.selectedVideo ?: run {
            _uiState.update {
                it.copy(thumbnailGenState = AsyncActionState.Error("Please select a video first."))
            }
            return
        }

        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        thumbnailGenState = AsyncActionState.Loading(
                            "Reading video prompt & designing thumbnail concept...",
                            0.25f
                        )
                    )
                }
                val thumbPrompt = if (useExistingPromptDraft && _uiState.value.thumbnailPromptDraft.isNotBlank()) {
                    _uiState.value.thumbnailPromptDraft.trim()
                } else {
                    aiService.craftThumbnailPrompt(video.prompt, video.scriptSummary)
                }

                _uiState.update {
                    it.copy(
                        thumbnailPromptDraft = thumbPrompt,
                        thumbnailGenState = AsyncActionState.Loading(
                            "Generating 16:9 thumbnail image with Nano Banana...",
                            0.60f
                        )
                    )
                }

                val bitmap = aiService.generateThumbnailImage(thumbPrompt)
                val savedFile = videoRenderer.saveThumbnailBitmap(bitmap, "thumb_${video.id.take(6)}")
                bitmap.recycle()

                _uiState.update { state ->
                    val updatedList = (listOf(savedFile.absolutePath) + state.generatedThumbnailPaths).distinct()
                    state.copy(
                        generatedThumbnailPaths = updatedList,
                        thumbnailGenState = AsyncActionState.Success("AI thumbnail ready! Tap a thumbnail to select it.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail generation failed", e)
                _uiState.update {
                    it.copy(thumbnailGenState = AsyncActionState.Error(aiService.formatFriendlyError(e)))
                }
            }
        }
    }

    fun extractVideoFrameAsThumbnailOption() {
        val video = _uiState.value.selectedVideo ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(thumbnailGenState = AsyncActionState.Loading("Extracting key frame from rendered MP4..."))
            }
            val frame = videoRenderer.extractKeyFrame(video.localFilePath)
            if (frame == null) {
                _uiState.update {
                    it.copy(thumbnailGenState = AsyncActionState.Error("Could not extract frame from MP4 file."))
                }
            } else {
                val saved = videoRenderer.saveThumbnailBitmap(frame, "frame_${video.id.take(6)}")
                frame.recycle()
                _uiState.update { state ->
                    state.copy(
                        generatedThumbnailPaths = (listOf(saved.absolutePath) + state.generatedThumbnailPaths).distinct(),
                        thumbnailGenState = AsyncActionState.Success("Extracted real key frame from your video!")
                    )
                }
            }
        }
    }

    fun selectThumbnailPath(path: String) {
        _uiState.update { it.copy(selectedThumbnailPath = path, finalPreviewApproved = false) }
    }

    fun confirmThumbnailAndProceed() {
        val state = _uiState.value
        val video = state.selectedVideo ?: return
        val path = state.selectedThumbnailPath ?: run {
            _uiState.update {
                it.copy(thumbnailGenState = AsyncActionState.Error("Select a thumbnail before continuing."))
            }
            return
        }
        viewModelScope.launch {
            if (video.status != "UPLOADED") {
                repository.updateVideoSelectionAndThumbnail(
                    videoId = video.id,
                    status = "SELECTED",
                    thumbnailPrompt = state.thumbnailPromptDraft,
                    localThumbnailPath = path
                )
            }
            _uiState.update { it.copy(currentPage = StudioPage.METADATA) }
        }
    }

    // --- PAGE 6: Title & Description SEO Generator ---
    fun updateTitleDraft(v: String) = _uiState.update {
        it.copy(titleDraft = v.take(100), metadataConfirmed = false, finalPreviewApproved = false)
    }

    fun updateDescriptionDraft(v: String) = _uiState.update {
        it.copy(descriptionDraft = v.take(5000), metadataConfirmed = false, finalPreviewApproved = false)
    }

    fun updateHashtagsDraft(v: String) = _uiState.update {
        it.copy(hashtagsDraft = v, metadataConfirmed = false, finalPreviewApproved = false)
    }

    fun updateKeywordsDraft(v: String) = _uiState.update {
        it.copy(keywordsDraft = v, metadataConfirmed = false, finalPreviewApproved = false)
    }

    fun updateTagsDraft(v: String) = _uiState.update {
        it.copy(tagsDraft = v, metadataConfirmed = false, finalPreviewApproved = false)
    }

    fun generateSeoDetails() {
        val state = _uiState.value
        val video = state.selectedVideo ?: run {
            _uiState.update { it.copy(metadataGenState = AsyncActionState.Error("No video selected.")) }
            return
        }
        viewModelScope.launch {
            var thumbBmp: android.graphics.Bitmap? = null
            try {
                _uiState.update {
                    it.copy(
                        metadataGenState = AsyncActionState.Loading(
                            "Analyzing selected video & thumbnail with Gemini..."
                        )
                    )
                }
                thumbBmp = videoRenderer.loadBitmap(state.selectedThumbnailPath)
                val lang = PromptLanguage.entries.firstOrNull { it.code == video.language }
                    ?: state.selectedLanguage
                val seo = aiService.generateSeoMetadata(
                    originalPrompt = video.prompt,
                    scriptSummary = video.scriptSummary,
                    thumbnailBitmap = thumbBmp,
                    language = lang
                )
                _uiState.update {
                    it.copy(
                        titleDraft = seo.title.take(100),
                        descriptionDraft = seo.description.take(5000),
                        hashtagsDraft = seo.hashtags.joinToString(" "),
                        keywordsDraft = seo.keywords.joinToString(", "),
                        tagsDraft = seo.tags.joinToString(", "),
                        metadataConfirmed = false,
                        metadataGenState = AsyncActionState.Success("AI SEO details ready! Edit freely or select to proceed.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "SEO generation failed", e)
                _uiState.update {
                    it.copy(metadataGenState = AsyncActionState.Error(aiService.formatFriendlyError(e)))
                }
            } finally {
                thumbBmp?.recycle()
            }
        }
    }

    fun confirmMetadataAndProceed() {
        val state = _uiState.value
        val video = state.selectedVideo ?: return
        if (state.titleDraft.isBlank() || state.descriptionDraft.isBlank()) {
            _uiState.update {
                it.copy(metadataGenState = AsyncActionState.Error("Title and Description cannot be empty."))
            }
            return
        }
        val hashtags = state.hashtagsDraft.split(Regex("[\\s,]+")).filter { it.isNotBlank() }.take(30)
        val keywords = state.keywordsDraft.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(40)
        val tags = state.tagsDraft.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(40)

        viewModelScope.launch {
            if (video.status != "UPLOADED") {
                repository.updateVideoMetadata(
                    videoId = video.id,
                    title = state.titleDraft,
                    description = state.descriptionDraft,
                    hashtags = hashtags,
                    keywords = keywords,
                    tags = tags,
                    privacyStatus = state.privacyStatus.apiValue
                )
            }
            _uiState.update {
                it.copy(
                    metadataConfirmed = true,
                    finalPreviewApproved = false,
                    currentPage = StudioPage.FINAL_PREVIEW
                )
            }
        }
    }

    // --- PAGE 7: Final Preview ---
    fun selectPrivacy(privacy: VideoPrivacy) {
        _uiState.update { it.copy(privacyStatus = privacy) }
    }

    fun approveFinalPreview() {
        _uiState.update { it.copy(finalPreviewApproved = true) }
    }

    fun proceedToUploadPage() {
        if (_uiState.value.canUploadToYouTube) {
            _uiState.update { it.copy(currentPage = StudioPage.UPLOAD) }
        }
    }

    // --- PAGE 8: Upload to YouTube ---
    fun uploadSelectedVideoToYouTube() {
        val state = _uiState.value
        if (!state.canUploadToYouTube) {
            _uiState.update {
                it.copy(uploadState = AsyncActionState.Error("Complete all 6 required checks before uploading."))
            }
            return
        }
        val token = youtubeAccessToken ?: run {
            _uiState.update {
                it.copy(
                    uploadState = AsyncActionState.Error(
                        "YouTube OAuth session expired or not active. Return to Page 2 and reconnect YouTube."
                    )
                )
            }
            return
        }
        val video = state.selectedVideo ?: return
        val videoFile = File(video.localFilePath)
        val hashtags = state.hashtagsDraft.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
        val tags = state.tagsDraft.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val fullDescription = buildString {
            append(state.descriptionDraft.trim())
            if (hashtags.isNotEmpty()) {
                append("\n\n")
                append(hashtags.joinToString(" "))
            }
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(uploadState = AsyncActionState.Loading("Starting resumable YouTube upload...", 0.02f))
            }

            val uploadRes = youtubeApi.uploadVideoResumable(
                accessToken = token,
                videoFile = videoFile,
                title = state.titleDraft.trim(),
                description = fullDescription,
                tags = tags,
                privacyStatus = state.privacyStatus.apiValue
            ) { progress ->
                _uiState.update {
                    it.copy(
                        uploadState = AsyncActionState.Loading(
                            "Uploading video to YouTube (${(progress * 100).toInt()}%)...",
                            progress * 0.90f
                        )
                    )
                }
            }

            uploadRes.fold(
                onSuccess = { uploaded ->
                    var thumbOk = false
                    var thumbNote: String? = null
                    val thumbPath = state.selectedThumbnailPath
                    if (!thumbPath.isNullOrBlank()) {
                        _uiState.update {
                            it.copy(uploadState = AsyncActionState.Loading("Uploading custom thumbnail...", 0.94f))
                        }
                        val thumbRes = youtubeApi.uploadThumbnail(token, uploaded.videoId, File(thumbPath))
                        thumbRes.fold(
                            onSuccess = { thumbOk = true },
                            onFailure = { err -> thumbNote = err.localizedMessage }
                        )
                    }

                    val finalResult = uploaded.copy(
                        thumbnailUploaded = thumbOk,
                        thumbnailNote = thumbNote
                    )
                    repository.markVideoUploaded(
                        videoId = video.id,
                        youtubeVideoId = uploaded.videoId,
                        youtubeUrl = uploaded.watchUrl,
                        privacyStatus = uploaded.privacyStatus
                    )
                    _uiState.update {
                        it.copy(
                            uploadResult = finalResult,
                            uploadState = AsyncActionState.Success("VIDEO UPLOADED SUCCESSFULLY ✓")
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            uploadState = AsyncActionState.Error(
                                err.localizedMessage ?: "YouTube upload failed."
                            )
                        )
                    }
                }
            )
        }
    }

    fun startNewVideoProject() {
        _uiState.update {
            it.copy(
                promptText = "",
                videoGenState = AsyncActionState.Idle,
                selectedVideoId = null,
                selectedThumbnailPath = null,
                generatedThumbnailPaths = emptyList(),
                thumbnailPromptDraft = "",
                thumbnailGenState = AsyncActionState.Idle,
                titleDraft = "",
                descriptionDraft = "",
                hashtagsDraft = "",
                keywordsDraft = "",
                tagsDraft = "",
                metadataConfirmed = false,
                metadataGenState = AsyncActionState.Idle,
                finalPreviewApproved = false,
                uploadResult = null,
                uploadState = AsyncActionState.Idle,
                currentPage = StudioPage.VIDEO_GENERATOR
            )
        }
    }
}
