package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.domain.VideoAspectRatio
import com.example.domain.VideoDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * يحوّل المشهد المولّد بالذكاء الاصطناعي إلى ملف فيديو MP4 حقيقي
 * مع حركة كاميرا سينمائية سلسة (تكبير وتحريك تدريجي وإضاءة محيطية)
 * مطابقة للأبعاد والمدة المختارة.
 */
class AiVideoEncoder(private val context: Context) {

    suspend fun encodeSceneToMp4(
        sceneBitmap: Bitmap,
        aspectRatio: VideoAspectRatio,
        duration: VideoDuration,
        onEncodeProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.Default) {
        val outputDir = File(context.filesDir, "generated_videos").apply { mkdirs() }
        val outputFile = File(outputDir, "text2vid_${System.currentTimeMillis()}.mp4")

        val width = aspectRatio.widthPx
        val height = aspectRatio.heightPx
        val fps = 24
        val totalFrames = duration.seconds * fps
        val mimeType = MediaFormat.MIMETYPE_VIDEO_AVC

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var muxedFrameIndex = 0L

        try {
            val format = MediaFormat.createVideoFormat(mimeType, width, height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(mimeType)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            val matrix = Matrix()
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            for (frame in 0 until totalFrames) {
                val t = frame.toFloat() / (totalFrames - 1).coerceAtLeast(1).toFloat()
                // Smooth ease-in-out curve for camera motion
                val easedT = (0.5f - 0.5f * cos(t * PI)).toFloat()

                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawCinematicMotionFrame(
                        canvas = canvas,
                        sceneBitmap = sceneBitmap,
                        targetWidth = width,
                        targetHeight = height,
                        progress = easedT,
                        rawTime = t,
                        matrix = matrix,
                        bitmapPaint = bitmapPaint
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                muxedFrameIndex = drainEncoder(
                    encoder = encoder,
                    muxer = muxer,
                    bufferInfo = bufferInfo,
                    endOfStream = false,
                    fps = fps,
                    muxedFrameIndex = muxedFrameIndex,
                    onTrackIndex = { trackIndex = it },
                    getTrackIndex = { trackIndex },
                    isMuxerStarted = { muxerStarted },
                    setMuxerStarted = { muxerStarted = it }
                )

                if (frame % 4 == 0) {
                    onEncodeProgress((frame + 1).toFloat() / totalFrames.toFloat())
                }
            }

            encoder.signalEndOfInputStream()
            drainEncoder(
                encoder = encoder,
                muxer = muxer,
                bufferInfo = bufferInfo,
                endOfStream = true,
                fps = fps,
                muxedFrameIndex = muxedFrameIndex,
                onTrackIndex = { trackIndex = it },
                getTrackIndex = { trackIndex },
                isMuxerStarted = { muxerStarted },
                setMuxerStarted = { muxerStarted = it }
            )

            if (!muxerStarted || !outputFile.exists() || outputFile.length() < 1024L) {
                error("تعذر إتمام ترميز ملف الفيديو.")
            }

            onEncodeProgress(1f)
            outputFile
        } finally {
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
            try {
                if (muxerStarted) {
                    muxer?.stop()
                }
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun drawCinematicMotionFrame(
        canvas: Canvas,
        sceneBitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        progress: Float,
        rawTime: Float,
        matrix: Matrix,
        bitmapPaint: Paint
    ) {
        val srcW = sceneBitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = sceneBitmap.height.toFloat().coerceAtLeast(1f)
        val dstW = targetWidth.toFloat()
        val dstH = targetHeight.toFloat()

        // Base cover scale + gentle Ken Burns zoom (1.04x -> 1.18x)
        val coverScale = max(dstW / srcW, dstH / srcH)
        val zoom = 1.04f + (0.14f * progress)
        val scale = coverScale * zoom

        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val slackX = (scaledW - dstW).coerceAtLeast(0f)
        val slackY = (scaledH - dstH).coerceAtLeast(0f)

        // Subtle pan across the generated scene
        val offsetX = -slackX * (0.25f + 0.5f * progress)
        val offsetY = -slackY * (0.5f - 0.2f * sin(rawTime * PI).toFloat())

        matrix.reset()
        matrix.postScale(scale, scale)
        matrix.postTranslate(offsetX, offsetY)

        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(sceneBitmap, matrix, bitmapPaint)

        // Subtle atmospheric light flare sweep
        val flareX = dstW * (0.2f + 0.6f * progress)
        val flareY = dstH * 0.28f
        val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                flareX, flareY, dstW * 0.55f,
                Color.argb(38, 255, 250, 235),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(flareX, flareY, dstW * 0.55f, flarePaint)

        // Gentle cinematic edge vignette
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                dstW / 2f, dstH / 2f, max(dstW, dstH) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.argb(72, 0, 0, 0)),
                floatArrayOf(0.62f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, dstW, dstH, vignettePaint)
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        fps: Int,
        muxedFrameIndex: Long,
        onTrackIndex: (Int) -> Unit,
        getTrackIndex: () -> Int,
        isMuxerStarted: () -> Boolean,
        setMuxerStarted: (Boolean) -> Unit
    ): Long {
        var currentFrameIndex = muxedFrameIndex
        val timeoutUs = if (endOfStream) 10_000L else 0L

        while (true) {
            val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }

                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!isMuxerStarted()) {
                        val idx = muxer.addTrack(encoder.outputFormat)
                        onTrackIndex(idx)
                        muxer.start()
                        setMuxerStarted(true)
                    }
                }

                outputIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outputIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    if (encodedData != null && !isConfig && bufferInfo.size > 0 && isMuxerStarted()) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        bufferInfo.presentationTimeUs = (currentFrameIndex * 1_000_000L) / fps
                        muxer.writeSampleData(getTrackIndex(), encodedData, bufferInfo)
                        currentFrameIndex++
                    }
                    encoder.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
        return currentFrameIndex
    }
}
