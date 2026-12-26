package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class VideoRenderer(private val context: Context) {

    fun saveThumbnailBitmap(bitmap: Bitmap, namePrefix: String = "thumb"): File {
        val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
        val file = File(dir, "${namePrefix}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return file
    }

    fun loadBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val f = File(path)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    fun extractKeyFrame(videoPath: String): Bitmap? {
        val file = File(videoPath)
        if (!file.exists()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Encodes real AI-generated scene Bitmaps into a playable H.264 MP4 file on device
     * with smooth Ken Burns camera motion, cross-fade scene transitions, and cinematic captions.
     */
    suspend fun renderMp4FromScenes(
        sceneBitmaps: List<Bitmap>,
        scenes: List<StoryboardScene>,
        aspectRatio: VideoAspectRatio,
        quality: VideoQuality,
        durationSeconds: Int,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.Default) {
        require(sceneBitmaps.isNotEmpty()) { "At least one AI-generated scene image is required." }

        val (width, height) = resolveDimensions(aspectRatio, quality)
        val fps = 15
        val totalFrames = (durationSeconds.coerceIn(4, 60) * fps).coerceAtLeast(fps * 4)
        val framesPerScene = max(1, totalFrames / sceneBitmaps.size)
        val crossFadeFrames = (fps * 0.6f).roundToInt().coerceAtMost(framesPerScene / 3)

        val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
        val outputFile = File(videosDir, "studio13_${System.currentTimeMillis()}.mp4")

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            setInteger(MediaFormat.KEY_BIT_RATE, if (quality == VideoQuality.FHD_1080P) 6_000_000 else 3_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBitmap)
        val pixelBuffer = IntArray(width * height)
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = (minOf(width, height) * 0.048f)
            setShadowLayer(12f, 0f, 3f, Color.argb(210, 0, 0, 0))
        }
        val scrimPaint = Paint()
        scrimPaint.shader = LinearGradient(
            0f,
            height * 0.72f,
            0f,
            height.toFloat(),
            Color.TRANSPARENT,
            Color.argb(175, 5, 8, 14),
            Shader.TileMode.CLAMP
        )

        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = 10_000L

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            fun drainEncoder(endOfStream: Boolean) {
                while (true) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Muxer format changed twice")
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIndex >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (frameIdx in 0 until totalFrames) {
                val sceneIdx = (frameIdx / framesPerScene).coerceAtMost(sceneBitmaps.lastIndex)
                val localIdx = frameIdx - sceneIdx * framesPerScene
                val localProgress = (localIdx.toFloat() / max(1, framesPerScene - 1)).coerceIn(0f, 1f)
                val movement = scenes.getOrNull(sceneIdx)?.cameraMovement ?: "zoom_in"

                canvas.drawColor(Color.BLACK)
                bitmapPaint.alpha = 255
                drawKenBurns(canvas, sceneBitmaps[sceneIdx], width, height, localProgress, movement, bitmapPaint)

                // Smooth crossfade to next scene
                if (sceneIdx < sceneBitmaps.lastIndex && localIdx >= framesPerScene - crossFadeFrames && crossFadeFrames > 0) {
                    val fadeAlpha = ((localIdx - (framesPerScene - crossFadeFrames)).toFloat() / crossFadeFrames)
                        .coerceIn(0f, 1f)
                    bitmapPaint.alpha = (fadeAlpha * 255f).roundToInt()
                    val nextMovement = scenes.getOrNull(sceneIdx + 1)?.cameraMovement ?: "zoom_out"
                    drawKenBurns(canvas, sceneBitmaps[sceneIdx + 1], width, height, 0f, nextMovement, bitmapPaint)
                    bitmapPaint.alpha = 255
                }

                // Subtle bottom cinematic scrim + optional short caption
                val caption = scenes.getOrNull(sceneIdx)?.captionText.orEmpty().trim()
                if (caption.isNotEmpty()) {
                    canvas.drawRect(RectF(0f, height * 0.72f, width.toFloat(), height.toFloat()), scrimPaint)
                    drawWrappedCaption(canvas, caption, width, height, captionPaint)
                }

                frameBitmap.getPixels(pixelBuffer, 0, width, 0, 0, width, height)

                val inputIndex = codec.dequeueInputBuffer(timeoutUs)
                if (inputIndex >= 0) {
                    val inputImage = codec.getInputImage(inputIndex)
                    val ptsUs = (frameIdx * 1_000_000L) / fps
                    if (inputImage != null) {
                        fillYuvImageFromArgb(pixelBuffer, width, height, inputImage)
                        val bytesWritten = (width * height * 3) / 2
                        codec.queueInputBuffer(inputIndex, 0, bytesWritten, ptsUs, 0)
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, 0, ptsUs, 0)
                    }
                }

                drainEncoder(false)
                if (frameIdx % 3 == 0 || frameIdx == totalFrames - 1) {
                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }
            }

            // Signal end of stream
            var eosSent = false
            while (!eosSent) {
                val inputIndex = codec.dequeueInputBuffer(timeoutUs)
                if (inputIndex >= 0) {
                    val ptsUs = (totalFrames * 1_000_000L) / fps
                    codec.queueInputBuffer(inputIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    eosSent = true
                }
            }
            drainEncoder(true)
        } finally {
            frameBitmap.recycle()
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {}
        }

        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("MP4 encoding produced an empty file.")
        }
        outputFile
    }

    private fun resolveDimensions(aspectRatio: VideoAspectRatio, quality: VideoQuality): Pair<Int, Int> {
        // Dimensions kept divisible by 16 for universal hardware/software H.264 encoder compatibility
        return when (aspectRatio) {
            VideoAspectRatio.VERTICAL ->
                if (quality == VideoQuality.FHD_1080P) 1072 to 1920 else 720 to 1280
            VideoAspectRatio.LANDSCAPE ->
                if (quality == VideoQuality.FHD_1080P) 1920 to 1072 else 1280 to 720
            VideoAspectRatio.SQUARE ->
                if (quality == VideoQuality.FHD_1080P) 1072 to 1072 else 720 to 720
        }
    }

    private fun drawKenBurns(
        canvas: Canvas,
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        progress: Float,
        movement: String,
        paint: Paint
    ) {
        val baseScale = max(
            targetW.toFloat() / source.width.toFloat(),
            targetH.toFloat() / source.height.toFloat()
        )
        val zoom = when (movement) {
            "zoom_out" -> 1.14f - 0.12f * progress
            "pan_left", "pan_right" -> 1.12f
            else -> 1.02f + 0.12f * progress
        }
        val scale = baseScale * zoom
        val scaledW = source.width * scale
        val scaledH = source.height * scale
        val slackX = (scaledW - targetW).coerceAtLeast(0f)
        val slackY = (scaledH - targetH).coerceAtLeast(0f)

        val dx = when (movement) {
            "pan_left" -> -slackX * progress
            "pan_right" -> -slackX * (1f - progress)
            else -> -slackX / 2f
        }
        val dy = -slackY / 2f

        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(source, matrix, paint)
    }

    private fun drawWrappedCaption(
        canvas: Canvas,
        text: String,
        width: Int,
        height: Int,
        paint: Paint
    ) {
        val maxWidth = width * 0.84f
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = w
            }
        }
        if (current.isNotEmpty()) lines.add(current)

        val lineHeight = paint.textSize * 1.28f
        val startY = height * 0.90f - (lines.size - 1) * lineHeight
        lines.take(3).forEachIndexed { i, line ->
            canvas.drawText(line, width / 2f, startY + i * lineHeight, paint)
        }
    }

    private fun fillYuvImageFromArgb(argb: IntArray, width: Int, height: Int, image: Image) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (y in 0 until height) {
            val rowOffset = y * width
            val yOutRow = y * yRowStride
            val uvRow = (y shr 1)
            val uOutRow = uvRow * uRowStride
            val vOutRow = uvRow * vRowStride

            for (x in 0 until width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val yVal = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yBuf.put(yOutRow + x * yPixelStride, yVal.toByte())

                if ((y and 1) == 0 && (x and 1) == 0) {
                    val uVal = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val vVal = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uvCol = x shr 1
                    uBuf.put(uOutRow + uvCol * uPixelStride, uVal.toByte())
                    vBuf.put(vOutRow + uvCol * vPixelStride, vVal.toByte())
                }
            }
        }
    }
}
