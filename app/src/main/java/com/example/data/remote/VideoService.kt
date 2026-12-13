package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.video.AiVideoEncoder
import com.example.domain.GeneratedVideoResult
import com.example.domain.GenerationStage
import com.example.domain.VideoAspectRatio
import com.example.domain.VideoDuration
import com.example.domain.VideoStyle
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

private const val TAG = "VideoService"
private const val PRIMARY_TEXT_TIMEOUT_MS = 25_000L
private const val FALLBACK_TEXT_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

/**
 * خدمة مستقلة تفصل واجهة المستخدم عن استدعاءات الذكاء الاصطناعي عبر Firebase AI Logic
 * بدون أي مفاتيح API مكشوفة أو مطلوبة من المستخدم.
 */
class VideoService(context: Context) {

    private val videoEncoder by lazy { AiVideoEncoder(context) }

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            maxOutputTokens = 1024
        }
    )

    private val primaryEnhancerModel by lazy {
        createTextModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            systemPrompt = "You are an expert AI video prompt director. Rewrite the user's short video prompt into a vivid, rich, single-paragraph video generation prompt. " +
                "Preserve the exact language of the user's input (if Arabic, reply strictly in natural, fluent Arabic; if English, reply in English). " +
                "Add concrete details about lighting, camera movement, framing, textures, and visual atmosphere tailored to the requested visual style. " +
                "Output ONLY the enhanced prompt text without quotation marks, bullet points, or intro phrases."
        )
    }

    private val fallbackEnhancerModel by lazy {
        createTextModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemPrompt = "You are an expert AI video prompt director. Rewrite the user's short video prompt into a vivid, rich, single-paragraph video generation prompt. " +
                "Preserve the exact language of the user's input (if Arabic, reply strictly in natural, fluent Arabic; if English, reply in English). " +
                "Add concrete details about lighting, camera movement, framing, textures, and visual atmosphere tailored to the requested visual style. " +
                "Output ONLY the enhanced prompt text without quotation marks, bullet points, or intro phrases."
        )
    }

    private val primaryDirectorModel by lazy {
        createTextModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            systemPrompt = "Convert the user's video scene prompt (which may be in Arabic or English) into a single, ultra-vivid English visual composition description for cinematic frame synthesis. " +
                "Describe lighting, composition, textures, colors, and atmosphere clearly. Do not include any text overlays, captions, or watermarks. Output only the English visual prompt."
        )
    }

    private val fallbackDirectorModel by lazy {
        createTextModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemPrompt = "Convert the user's video scene prompt (which may be in Arabic or English) into a single, ultra-vivid English visual composition description for cinematic frame synthesis. " +
                "Describe lighting, composition, textures, colors, and atmosphere clearly. Do not include any text overlays, captions, or watermarks. Output only the English visual prompt."
        )
    }

    private fun createSceneImageModel(
        modelName: String,
        aspectRatio: VideoAspectRatio
    ): GenerativeModel {
        val sdkAspect = when (aspectRatio) {
            VideoAspectRatio.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            VideoAspectRatio.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(sdkAspect)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runTextWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TEXT_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary text model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary text model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TEXT_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun enhancePrompt(rawPrompt: String, style: VideoStyle): String {
        val cleaned = rawPrompt.trim()
        require(cleaned.isNotBlank()) { "يرجى كتابة وصف قصير أولاً لتحسينه" }

        val instruction = "Visual style: ${style.englishTag} (${style.arabicLabel}).\nOriginal prompt: $cleaned"

        val enhanced = runTextWithFallback(primaryEnhancerModel, fallbackEnhancerModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }

        if (enhanced.isBlank()) {
            error("لم يتمكن النموذج من تحسين الوصف. يرجى المحاولة مرة أخرى.")
        }
        return enhanced
    }

    suspend fun generateVideo(
        prompt: String,
        style: VideoStyle,
        aspectRatio: VideoAspectRatio,
        duration: VideoDuration,
        onProgress: (GenerationStage, Float) -> Unit
    ): GeneratedVideoResult {
        val cleaned = prompt.trim()
        require(cleaned.isNotBlank()) { "يرجى كتابة وصف للفيديو أولاً" }

        // 1. تجهيز الوصف البصري عبر Gemini
        onProgress(GenerationStage.PREPARING_PROMPT, 0.14f)
        val visualPrompt = runTextWithFallback(primaryDirectorModel, fallbackDirectorModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(
                "Style: ${style.visualPromptStyle}.\nUser prompt: $cleaned"
            ).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }.ifBlank {
            "$cleaned, ${style.visualPromptStyle}"
        }
        onProgress(GenerationStage.PREPARING_PROMPT, 0.28f)

        // 2. توليد المشهد بالذكاء الاصطناعي عبر Firebase AI Logic (gemini-nano-banana-2.1)
        onProgress(GenerationStage.GENERATING_SCENE, 0.42f)
        val sceneBitmap = generateAiSceneBitmap(
            visualPrompt = visualPrompt,
            aspectRatio = aspectRatio
        )
        onProgress(GenerationStage.GENERATING_SCENE, 0.72f)

        // 3. معالجة الفيديو النهائي (تحريك الكاميرا والترميز إلى MP4)
        onProgress(GenerationStage.PROCESSING_VIDEO, 0.80f)
        val videoFile = try {
            videoEncoder.encodeSceneToMp4(
                sceneBitmap = sceneBitmap,
                aspectRatio = aspectRatio,
                duration = duration
            ) { fraction ->
                onProgress(GenerationStage.PROCESSING_VIDEO, 0.80f + fraction * 0.18f)
            }
        } finally {
            if (!sceneBitmap.isRecycled) {
                sceneBitmap.recycle()
            }
        }

        onProgress(GenerationStage.PROCESSING_VIDEO, 1.0f)

        return GeneratedVideoResult(
            prompt = cleaned,
            style = style,
            aspectRatio = aspectRatio,
            duration = duration,
            videoFilePath = videoFile.absolutePath,
            modelUsed = "Firebase AI"
        )
    }

    private suspend fun generateAiSceneBitmap(
        visualPrompt: String,
        aspectRatio: VideoAspectRatio
    ): Bitmap {
        val primaryImageModel = createSceneImageModel("gemini-nano-banana-2.1", aspectRatio)
        val fallbackImageModel = createSceneImageModel("gemini-3.1-flash-lite-image", aspectRatio)

        val response = try {
            withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                primaryImageModel.generateContent(visualPrompt)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model timed out; trying flash-lite image", e)
            withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                fallbackImageModel.generateContent(visualPrompt)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary image model hit transient error; trying flash-lite image", e)
            withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                fallbackImageModel.generateContent(visualPrompt)
            }
        }

        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: error("لم يُرجع نموذج الذكاء الاصطناعي صورة صالحة للمشهد. يرجى تعديل الوصف والمحاولة مرة أخرى.")
    }
}
