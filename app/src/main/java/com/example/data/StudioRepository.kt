package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeVideos(userId: String): Flow<List<GeneratedVideoRecord>> = flow {
        val path = "users/$userId/videos"
        emitAll(
            db.collection("users").document(userId).collection("videos")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GeneratedVideoRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfileOnSignIn(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val existing = ref.get().await()
            val safeName = displayName.trim().ifBlank { "Creator" }.take(120)
            val safeEmail = email?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val safePhoto = photoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            if (!existing.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "youtubeConnected" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val updates = mapOf<String, Any?>(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveYouTubeChannelLink(channel: YouTubeChannel): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val updates = mapOf<String, Any?>(
                "youtubeConnected" to true,
                "youtubeChannelId" to channel.id.take(120),
                "youtubeChannelTitle" to channel.title.take(160),
                "youtubeChannelHandle" to channel.handle.take(120),
                "youtubeChannelAvatarUrl" to channel.avatarUrl.take(500).takeIf { it.isNotBlank() },
                "youtubeSubscribers" to channel.subscriberCount.take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearYouTubeChannelLink(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "youtubeConnected" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createVideoRecord(record: GeneratedVideoRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("videos").document()
            docPath = ref.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "prompt" to record.prompt.trim().take(2000),
                "language" to record.language.takeIf { it in listOf("hi", "en", "auto") }.orEmpty().ifEmpty { "auto" },
                "aspectRatio" to record.aspectRatio.takeIf { it in listOf("9:16", "16:9", "1:1") }.orEmpty().ifEmpty { "9:16" },
                "quality" to record.quality.takeIf { it in listOf("720p", "1080p") }.orEmpty().ifEmpty { "720p" },
                "durationSeconds" to record.durationSeconds.coerceIn(4L, 60L),
                "providerName" to record.providerName.take(120).ifBlank { "Gemini + Nano Banana → MP4" },
                "scriptSummary" to record.scriptSummary?.take(2000)?.takeIf { it.isNotBlank() },
                "sceneCount" to record.sceneCount.coerceIn(1L, 12L),
                "localFilePath" to record.localFilePath.take(500),
                "fileSizeBytes" to record.fileSizeBytes.coerceIn(0L, 500_000_000L),
                "status" to "READY",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVideoSelectionAndThumbnail(
        videoId: String,
        status: String = "SELECTED",
        thumbnailPrompt: String? = null,
        localThumbnailPath: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            require(videoId.isNotBlank()) { "Video ID is required." }
            val ref = db.collection("users").document(uid).collection("videos").document(videoId)
            docPath = ref.path
            val updates = mapOf<String, Any?>(
                "status" to status,
                "thumbnailPrompt" to thumbnailPrompt?.take(1000)?.takeIf { it.isNotBlank() },
                "localThumbnailPath" to localThumbnailPath?.take(500)?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVideoMetadata(
        videoId: String,
        title: String,
        description: String,
        hashtags: List<String>,
        keywords: List<String>,
        tags: List<String>,
        privacyStatus: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            require(videoId.isNotBlank()) { "Video ID is required." }
            val ref = db.collection("users").document(uid).collection("videos").document(videoId)
            docPath = ref.path
            val safePrivacy = privacyStatus.takeIf { it in listOf("unlisted", "private", "public") } ?: "unlisted"
            val updates = mapOf<String, Any>(
                "youtubeTitle" to title.trim().take(120),
                "youtubeDescription" to description.trim().take(5000),
                "hashtags" to hashtags.map { it.trim() }.filter { it.isNotEmpty() }.take(30),
                "keywords" to keywords.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
                "tags" to tags.map { it.trim() }.filter { it.isNotEmpty() }.take(40),
                "privacyStatus" to safePrivacy,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markVideoUploaded(
        videoId: String,
        youtubeVideoId: String,
        youtubeUrl: String,
        privacyStatus: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            require(videoId.isNotBlank()) { "Video ID is required." }
            val ref = db.collection("users").document(uid).collection("videos").document(videoId)
            docPath = ref.path
            val safePrivacy = privacyStatus.takeIf { it in listOf("unlisted", "private", "public") } ?: "unlisted"
            val updates = mapOf<String, Any>(
                "status" to "UPLOADED",
                "youtubeVideoId" to youtubeVideoId.take(80),
                "youtubeUrl" to youtubeUrl.take(300),
                "privacyStatus" to safePrivacy,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVideoRecord(videoId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            require(videoId.isNotBlank()) { "Video ID is required." }
            val ref = db.collection("users").document(uid).collection("videos").document(videoId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
