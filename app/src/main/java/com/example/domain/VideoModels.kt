package com.example.domain

enum class VideoStyle(
    val id: String,
    val arabicLabel: String,
    val englishTag: String,
    val visualPromptStyle: String
) {
    REALISTIC(
        id = "realistic",
        arabicLabel = "واقعي",
        englishTag = "Realistic",
        visualPromptStyle = "Photorealistic live-action film still, natural lighting, sharp optical lens detail, rich textures"
    ),
    CINEMATIC(
        id = "cinematic",
        arabicLabel = "سينمائي",
        englishTag = "Cinematic",
        visualPromptStyle = "Cinematic movie still, dramatic volumetric lighting, anamorphic depth of field, rich color grading"
    ),
    ANIMATION_3D(
        id = "3d_animation",
        arabicLabel = "رسوم متحركة",
        englishTag = "3D Animation",
        visualPromptStyle = "Vibrant 3D animated feature film still, stylized global illumination, expressive whimsical detail"
    );

    companion object {
        fun fromId(id: String): VideoStyle = entries.firstOrNull { it.id == id } ?: CINEMATIC
    }
}

enum class VideoAspectRatio(
    val id: String,
    val displayLabel: String,
    val arabicSubtitle: String,
    val widthPx: Int,
    val heightPx: Int,
    val ratioFloat: Float
) {
    PORTRAIT_9_16(
        id = "9:16",
        displayLabel = "9:16",
        arabicSubtitle = "طولي للهاتف والمقاطع القصيرة",
        widthPx = 360,
        heightPx = 640,
        ratioFloat = 9f / 16f
    ),
    LANDSCAPE_16_9(
        id = "16:9",
        displayLabel = "16:9",
        arabicSubtitle = "عرضي للشاشات واليوتيوب",
        widthPx = 640,
        heightPx = 360,
        ratioFloat = 16f / 9f
    );

    companion object {
        fun fromId(id: String): VideoAspectRatio = entries.firstOrNull { it.id == id } ?: LANDSCAPE_16_9
    }
}

enum class VideoDuration(val seconds: Int, val arabicLabel: String) {
    FIVE_SEC(5, "5 ثوانٍ"),
    EIGHT_SEC(8, "8 ثوانٍ");

    companion object {
        fun fromSeconds(seconds: Int): VideoDuration =
            entries.firstOrNull { it.seconds == seconds } ?: FIVE_SEC
    }
}

enum class GenerationStage(val stepNumber: Int, val arabicTitle: String, val targetProgress: Float) {
    PREPARING_PROMPT(1, "1. تجهيز الوصف", 0.24f),
    GENERATING_SCENE(2, "2. توليد المشهد", 0.70f),
    PROCESSING_VIDEO(3, "3. معالجة الفيديو النهائي", 0.96f)
}

data class PromptExample(
    val id: String,
    val title: String,
    val promptText: String,
    val recommendedStyle: VideoStyle
)

object PromptExamples {
    val items: List<PromptExample> = listOf(
        PromptExample(
            id = "nature",
            title = "مشهد طبيعي",
            promptText = "لقطة جوية بطيئة لشلال مياه وسط غابة خضراء كثيفة وقت شروق الشمس، ضباب خفيف يتصاعد وإضاءة ذهبية دافئة، جودة سينمائية.",
            recommendedStyle = VideoStyle.REALISTIC
        ),
        PromptExample(
            id = "product",
            title = "إعلان منتج",
            promptText = "لقطة مقربة احترافية لزجاجة عطر فاخرة على سطح رخامي أسود مع انعكاسات ضوئية ناعمة وقطرات ماء تتطاير ببطء.",
            recommendedStyle = VideoStyle.CINEMATIC
        ),
        PromptExample(
            id = "cinematic",
            title = "لقطة سينمائية",
            promptText = "سيارة رياضية كلاسيكية تسير على طريق ساحلي ليلاً تحت المطر مع انعكاس أضواء المدينة على الأسفلت المبلل، حركة كاميرا متتبعة.",
            recommendedStyle = VideoStyle.CINEMATIC
        ),
        PromptExample(
            id = "animation",
            title = "رسوم متحركة",
            promptText = "رائد فضاء صغير لطيف يمشي على كوكب ملون مليء بالنباتات المضيئة، أسلوب رسوم متحركة ثلاثية الأبعاد، ألوان زاهية.",
            recommendedStyle = VideoStyle.ANIMATION_3D
        )
    )
}

data class GeneratedVideoResult(
    val id: Long = System.currentTimeMillis(),
    val prompt: String,
    val style: VideoStyle,
    val aspectRatio: VideoAspectRatio,
    val duration: VideoDuration,
    val videoFilePath: String,
    val modelUsed: String = "Text2Vid AI",
    val createdAtMillis: Long = System.currentTimeMillis()
)

sealed interface VideoGenerationState {
    data object Idle : VideoGenerationState
    data class Processing(
        val stage: GenerationStage,
        val progress: Float
    ) : VideoGenerationState
    data class Success(val result: GeneratedVideoResult) : VideoGenerationState
    data class Error(val message: String, val isTimeout: Boolean = false) : VideoGenerationState
}

sealed interface PromptEnhanceState {
    data object Idle : PromptEnhanceState
    data object Loading : PromptEnhanceState
    data class Error(val message: String) : PromptEnhanceState
}
