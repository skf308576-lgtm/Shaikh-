package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.TimeUnit

class YouTubeApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    suspend fun fetchMyChannels(accessToken: String): Result<List<YouTubeChannel>> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val apiMsg = parseGoogleApiError(bodyStr, response.code)
                        return@withContext Result.failure(IllegalStateException(apiMsg))
                    }

                    val json = JSONObject(bodyStr)
                    val items = json.optJSONArray("items") ?: JSONArray()
                    val channels = (0 until items.length()).map { i ->
                        val item = items.getJSONObject(i)
                        val snippet = item.getJSONObject("snippet")
                        val stats = item.optJSONObject("statistics")
                        val thumbs = snippet.optJSONObject("thumbnails")
                        val avatar = thumbs?.optJSONObject("medium")?.optString("url")
                            ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
                        val rawSubs = stats?.optString("subscriberCount").orEmpty()
                        YouTubeChannel(
                            id = item.getString("id"),
                            title = snippet.optString("title", "YouTube Channel"),
                            handle = snippet.optString("customUrl", ""),
                            avatarUrl = avatar,
                            subscriberCount = formatSubCount(rawSubs)
                        )
                    }
                    Result.success(channels)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadVideoResumable(
        accessToken: String,
        videoFile: File,
        title: String,
        description: String,
        tags: List<String>,
        privacyStatus: String,
        onProgress: (Float) -> Unit
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        try {
            if (!videoFile.exists() || videoFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Local MP4 video file is missing or empty."))
            }

            val metadataJson = JSONObject().apply {
                put("snippet", JSONObject().apply {
                    put("title", title.take(100))
                    put("description", description.take(5000))
                    put("tags", JSONArray(tags.take(30)))
                    put("categoryId", "22") // People & Blogs
                })
                put("status", JSONObject().apply {
                    put("privacyStatus", privacyStatus)
                    put("selfDeclaredMadeForKids", false)
                })
            }.toString()

            val totalBytes = videoFile.length()

            // Step 1: Initiate resumable upload session
            val initRequest = Request.Builder()
                .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("X-Upload-Content-Length", totalBytes.toString())
                .addHeader("X-Upload-Content-Type", "video/mp4")
                .post(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            val sessionUrl = client.newCall(initRequest).execute().use { initResponse ->
                val initBody = initResponse.body?.string().orEmpty()
                if (!initResponse.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseGoogleApiError(initBody, initResponse.code))
                    )
                }
                initResponse.header("Location")
                    ?: return@withContext Result.failure(
                        IllegalStateException("YouTube did not return an upload session URL.")
                    )
            }

            // Step 2: Stream MP4 file bytes with real progress reporting
            val progressBody = object : RequestBody() {
                override fun contentType() = "video/mp4".toMediaType()
                override fun contentLength() = totalBytes

                override fun writeTo(sink: BufferedSink) {
                    val buffer = ByteArray(64 * 1024)
                    var uploaded = 0L
                    FileInputStream(videoFile).use { input ->
                        var read = input.read(buffer)
                        while (read != -1) {
                            sink.write(buffer, 0, read)
                            uploaded += read
                            onProgress((uploaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            read = input.read(buffer)
                        }
                    }
                }
            }

            val uploadRequest = Request.Builder()
                .url(sessionUrl)
                .addHeader("Authorization", "Bearer $accessToken")
                .put(progressBody)
                .build()

            client.newCall(uploadRequest).execute().use { uploadResponse ->
                val bodyStr = uploadResponse.body?.string().orEmpty()
                if (!uploadResponse.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseGoogleApiError(bodyStr, uploadResponse.code))
                    )
                }

                val json = JSONObject(bodyStr)
                val videoId = json.getString("id")
                val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                onProgress(1f)
                Result.success(
                    UploadResult(
                        videoId = videoId,
                        watchUrl = watchUrl,
                        title = title,
                        privacyStatus = privacyStatus,
                        thumbnailUploaded = false
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadThumbnail(
        accessToken: String,
        videoId: String,
        thumbnailFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!thumbnailFile.exists() || thumbnailFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Thumbnail file not found."))
            }
            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/youtube/v3/thumbnails/set?videoId=$videoId")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(thumbnailFile.asRequestBody("image/jpeg".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(parseGoogleApiError(bodyStr, response.code))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseGoogleApiError(body: String, httpCode: Int): String {
        return try {
            val errObj = JSONObject(body).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            if (msg.isNotBlank()) "YouTube API ($httpCode): $msg" else "YouTube API error ($httpCode)"
        } catch (_: Exception) {
            "YouTube API error ($httpCode)"
        }
    }

    private fun formatSubCount(raw: String): String {
        val count = raw.toLongOrNull() ?: return "Hidden"
        return when {
            count >= 1_000_000 -> String.format("%.1fM subs", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.1fK subs", count / 1_000.0)
            else -> "$count subs"
        }
    }
}
