package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStudioService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiStudioService {

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "titleIdea" to Schema.string(description = "Short compelling working title for the video"),
            "summary" to Schema.string(description = "Brief 2-sentence visual summary of the video"),
            "mood" to Schema.string(description = "Cinematic mood and lighting style"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(description = "1-indexed scene number"),
                        "visualPrompt" to Schema.string(
                            description = "Rich photorealistic visual prompt in English for AI frame generation with NO text overlay"
                        ),
                        "cameraMovement" to Schema.string(
                            description = "Camera motion hint: zoom_in, zoom_out, pan_left, or pan_right"
                        ),
                        "captionText" to Schema.string(
                            description = "Short dramatic on-screen caption matching user language (Hindi or English)"
                        )
                    )
                ),
                description = "Ordered list of cinematic scenes for the video"
            )
        )
    )

    private val seoSchema = Schema.obj(
        properties = mapOf(
            "youtubeTitle" to Schema.string(
                description = "High-CTR YouTube video title under 90 characters matching the prompt language"
            ),
            "seoDescription" to Schema.string(
                description = "Rich YouTube SEO description with hook, summary, key highlights, and CTA"
            ),
            "hashtags" to Schema.array(
                items = Schema.string(),
                description = "5 to 8 relevant hashtags starting with #"
            ),
            "keywords" to Schema.array(
                items = Schema.string(),
                description = "6 to 10 high-intent SEO search keywords"
            ),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "8 to 15 YouTube Studio video tags"
            )
        )
    )

    private fun storyboardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun seoConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = seoSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyboardConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyboardConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primarySeoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = seoConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackSeoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = seoConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun imageModelFor(ratio: AspectRatio): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStoryboard(
        userPrompt: String,
        language: PromptLanguage,
        aspectRatio: VideoAspectRatio,
        durationSeconds: Int
    ): GeneratedStoryboard {
        val sceneCount = when {
            durationSeconds <= 6 -> 2
            durationSeconds <= 15 -> 3
            else -> 4
        }
        val langInstruction = when (language) {
            PromptLanguage.HINDI -> "Write titleIdea, summary, and captionText in natural Hindi (Devanagari). Keep visualPrompt in rich cinematic English."
            PromptLanguage.ENGLISH -> "Write all fields in crisp English."
            PromptLanguage.AUTO -> "Match the language of the user prompt (Hindi or English) for titleIdea, summary, and captionText. Keep visualPrompt in rich cinematic English."
        }
        val instruction = """
            You are an expert cinematic AI film director.
            Create a $sceneCount-scene storyboard for a $durationSeconds-second ${aspectRatio.label} video based on this user prompt:
            "$userPrompt"
            
            Rules:
            - $langInstruction
            - Every visualPrompt must describe photorealistic lighting, camera lens, subject motion, environment, and atmosphere.
            - Do NOT include words like "text", "logo", "subtitle", or "watermark" inside visualPrompt.
            - cameraMovement must be one of: zoom_in, zoom_out, pan_left, pan_right.
        """.trimIndent()

        val jsonText = runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (jsonText.isBlank()) throw IllegalStateException("AI returned an empty storyboard.")
        val obj = JSONObject(jsonText)
        val scenesJson = obj.getJSONArray("scenes")
        val scenes = (0 until scenesJson.length()).map { idx ->
            val s = scenesJson.getJSONObject(idx)
            StoryboardScene(
                sceneNumber = s.optInt("sceneNumber", idx + 1),
                visualPrompt = s.getString("visualPrompt"),
                cameraMovement = s.optString("cameraMovement", "zoom_in"),
                captionText = s.optString("captionText", "")
            )
        }
        return GeneratedStoryboard(
            titleIdea = obj.optString("titleIdea", userPrompt.take(60)),
            summary = obj.optString("summary", ""),
            mood = obj.optString("mood", "Cinematic"),
            scenes = scenes
        )
    }

    suspend fun generateFrameImage(
        visualPrompt: String,
        aspectRatio: VideoAspectRatio
    ): Bitmap {
        val ratio = when (aspectRatio) {
            VideoAspectRatio.VERTICAL -> AspectRatio.PORTRAIT_9x16
            VideoAspectRatio.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            VideoAspectRatio.SQUARE -> AspectRatio.SQUARE_1x1
        }
        val model = imageModelFor(ratio)
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(visualPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException("Image model returned no image bytes.")
    }

    suspend fun craftThumbnailPrompt(
        originalPrompt: String,
        scriptSummary: String?
    ): String {
        val prompt = """
            You are a YouTube thumbnail art director.
            Read this original video prompt and summary, then output ONE vivid English image generation prompt (under 80 words) for a high-CTR 16:9 YouTube thumbnail.
            Focus on dramatic lighting, bold subject close-up, vivid contrast, depth of field, and emotional energy. No text or letters on the image.
            
            Original Prompt: "$originalPrompt"
            Video Summary: "${scriptSummary.orEmpty()}"
            
            Output ONLY the thumbnail image prompt sentence, no preamble.
        """.trimIndent()

        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
        if (result.isBlank()) {
            throw IllegalStateException("AI returned an empty thumbnail prompt.")
        }
        return result
    }

    suspend fun generateThumbnailImage(thumbnailPrompt: String): Bitmap {
        val model = imageModelFor(AspectRatio.LANDSCAPE_16x9)
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(thumbnailPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException("Thumbnail model returned no image.")
    }

    suspend fun generateSeoMetadata(
        originalPrompt: String,
        scriptSummary: String?,
        thumbnailBitmap: Bitmap?,
        language: PromptLanguage
    ): GeneratedSeoMetadata {
        val langNote = when (language) {
            PromptLanguage.HINDI -> "Write youtubeTitle and seoDescription in engaging Hindi (with English SEO terms where helpful)."
            PromptLanguage.ENGLISH -> "Write all metadata in crisp English."
            PromptLanguage.AUTO -> "Match the original prompt's language (Hindi or English) for youtubeTitle and seoDescription."
        }
        val promptText = """
            Generate complete high-CTR YouTube SEO metadata for this AI-generated video.
            Original prompt: "$originalPrompt"
            Video summary: "${scriptSummary.orEmpty()}"
            $langNote
            
            Provide:
            - youtubeTitle (compelling, clickable, under 90 chars, no clickbait lies)
            - seoDescription (3 short paragraphs: hook, value/story summary, subscribe call-to-action)
            - hashtags (5 to 8 hashtags each starting with #)
            - keywords (6 to 10 search keywords)
            - tags (8 to 15 YouTube tags)
        """.trimIndent()

        val inputContent = content {
            if (thumbnailBitmap != null) {
                image(thumbnailBitmap)
            }
            text(promptText)
        }

        val jsonText = runWithFallback(primarySeoModel, fallbackSeoModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (jsonText.isBlank()) throw IllegalStateException("AI returned empty SEO metadata.")
        val obj = JSONObject(jsonText)
        val hashtags = obj.getJSONArray("hashtags").let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        }
        val keywords = obj.getJSONArray("keywords").let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        }
        val tags = obj.getJSONArray("tags").let { arr ->
            (0 until arr.length()).map { arr.getString(it) }
        }
        return GeneratedSeoMetadata(
            title = obj.getString("youtubeTitle"),
            description = obj.getString("seoDescription"),
            hashtags = hashtags,
            keywords = keywords,
            tags = tags
        )
    }

    fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.message.orEmpty()
        return when {
            "app check" in raw.lowercase() || "403" in raw ->
                "AI attestation failed (HTTP 403 / App Check). Please reopen from AI Studio preview or check App Check configuration."
            "quota" in raw.lowercase() || "429" in raw || e is QuotaExceededException ->
                "Provider quota limit reached (HTTP 429). Note: Nano Banana image generation requires a Firebase Blaze billing plan. Error: $raw"
            "billing" in raw.lowercase() || "blaze" in raw.lowercase() ->
                "Image generation requires the Firebase Blaze plan. ($raw)"
            e is TimeoutCancellationException ->
                "AI request timed out. Please retry."
            raw.isNotBlank() -> raw
            else -> "AI generation failed."
        }
    }
}
