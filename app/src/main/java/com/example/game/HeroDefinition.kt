package com.example.game

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R

enum class HeroId(val index: Int) {
    DIMA(0),
    ARTEM(1),
    KARINA(2),
    MARKO(3)
}

enum class HairStyle {
    BANGS_BROWN,
    SHORT_DARK,
    CURLY_BLONDE_TAILS,
    SWEPT_LIGHT_BROWN
}

data class HeroSpec(
    val id: HeroId,
    val name: String,
    @StringRes val nameRes: Int,
    @DrawableRes val portraitRes: Int,
    val roleLabel: String,
    val accentColor: Color,
    val shirtRgb: FloatArray,
    val pantsRgb: FloatArray,
    val shoesRgb: FloatArray,
    val hairRgb: FloatArray,
    val skinRgb: FloatArray,
    val accentRgb: FloatArray,
    val hairStyle: HairStyle,
    val heightScale: Float,
    val walkSpeed: Float,
    val sprintSpeed: Float,
    val jumpVelocity: Float
)

val ALL_HEROES: List<HeroSpec> = listOf(
    HeroSpec(
        id = HeroId.DIMA,
        name = "Діма",
        nameRes = R.string.hero_dima,
        portraitRes = R.drawable.hero_dima,
        roleLabel = "Слідопит",
        accentColor = Color(0xFF6BD4A2),
        shirtRgb = floatArrayOf(0.58f, 0.62f, 0.56f),   // sage/light grey shirt from photo
        pantsRgb = floatArrayOf(0.16f, 0.20f, 0.26f),
        shoesRgb = floatArrayOf(0.22f, 0.28f, 0.26f),
        hairRgb = floatArrayOf(0.22f, 0.14f, 0.09f),
        skinRgb = floatArrayOf(0.92f, 0.76f, 0.66f),
        accentRgb = floatArrayOf(0.42f, 0.83f, 0.64f),
        hairStyle = HairStyle.BANGS_BROWN,
        heightScale = 1.00f,
        walkSpeed = 6.2f,
        sprintSpeed = 10.6f,
        jumpVelocity = 8.4f
    ),
    HeroSpec(
        id = HeroId.ARTEM,
        name = "Артём",
        nameRes = R.string.hero_artem,
        portraitRes = R.drawable.hero_artem,
        roleLabel = "Чемпіон",
        accentColor = Color(0xFFFF6B5E),
        shirtRgb = floatArrayOf(0.78f, 0.18f, 0.18f),   // red shirt from photo
        pantsRgb = floatArrayOf(0.14f, 0.16f, 0.22f),
        shoesRgb = floatArrayOf(0.82f, 0.24f, 0.20f),
        hairRgb = floatArrayOf(0.24f, 0.16f, 0.10f),
        skinRgb = floatArrayOf(0.93f, 0.77f, 0.69f),
        accentRgb = floatArrayOf(1.00f, 0.42f, 0.37f),
        hairStyle = HairStyle.SHORT_DARK,
        heightScale = 1.06f,
        walkSpeed = 5.9f,
        sprintSpeed = 10.0f,
        jumpVelocity = 9.4f
    ),
    HeroSpec(
        id = HeroId.KARINA,
        name = "Каріна",
        nameRes = R.string.hero_karina,
        portraitRes = R.drawable.hero_karina,
        roleLabel = "Зірочка",
        accentColor = Color(0xFFFFA8D6),
        shirtRgb = floatArrayOf(0.95f, 0.78f, 0.82f),   // light pink sweater from photo
        pantsRgb = floatArrayOf(0.24f, 0.20f, 0.34f),
        shoesRgb = floatArrayOf(0.94f, 0.62f, 0.78f),
        hairRgb = floatArrayOf(0.86f, 0.72f, 0.44f),    // curly blonde hair
        skinRgb = floatArrayOf(0.96f, 0.81f, 0.74f),
        accentRgb = floatArrayOf(1.00f, 0.66f, 0.84f),
        hairStyle = HairStyle.CURLY_BLONDE_TAILS,
        heightScale = 0.94f,
        walkSpeed = 6.5f,
        sprintSpeed = 11.2f,
        jumpVelocity = 9.0f
    ),
    HeroSpec(
        id = HeroId.MARKO,
        name = "Марко",
        nameRes = R.string.hero_marko,
        portraitRes = R.drawable.hero_marko,
        roleLabel = "Мандрівник",
        accentColor = Color(0xFF5EC8FF),
        shirtRgb = floatArrayOf(0.11f, 0.16f, 0.28f),   // dark navy jacket from photo
        pantsRgb = floatArrayOf(0.18f, 0.22f, 0.30f),
        shoesRgb = floatArrayOf(0.20f, 0.56f, 0.86f),
        hairRgb = floatArrayOf(0.42f, 0.30f, 0.20f),    // light brown hair
        skinRgb = floatArrayOf(0.94f, 0.79f, 0.69f),
        accentRgb = floatArrayOf(0.37f, 0.78f, 1.00f),
        hairStyle = HairStyle.SWEPT_LIGHT_BROWN,
        heightScale = 0.98f,
        walkSpeed = 6.3f,
        sprintSpeed = 10.9f,
        jumpVelocity = 8.7f
    )
)

enum class TimeOfDayPreset(val label: String) {
    MORNING("Ранок"),
    DAY("День"),
    GOLDEN_HOUR("Захід"),
    NIGHT("Ніч")
}

enum class ColorGradePreset(val label: String) {
    GOLDEN("Золото"),
    CINEMA("Кіно"),
    NATURE("Природа"),
    NEON("Неон")
}

enum class CameraMode(val label: String) {
    THIRD_PERSON("Герой"),
    CINEMATIC("Кіно"),
    DRONE("Дрон")
}

data class GraphicsSettings(
    val timeOfDay: TimeOfDayPreset = TimeOfDayPreset.GOLDEN_HOUR,
    val colorGrade: ColorGradePreset = ColorGradePreset.GOLDEN,
    val bloomIntensity: Float = 0.68f,
    val volumetricLights: Boolean = true,
    val gpuParticles: Boolean = true,
    val vignetteEnabled: Boolean = true,
    val cameraMode: CameraMode = CameraMode.THIRD_PERSON
)

data class RadarDot(
    val x: Float,
    val z: Float,
    val color: Color,
    val isHero: Boolean = false,
    val isActive: Boolean = false
)

enum class GamePhase {
    MENU,
    DRIVING_INTRO,
    ARRIVAL_DIALOGUE,
    PLAYING
}

data class DialogueLine(
    val heroId: HeroId,
    val speakerName: String,
    val text: String
)

data class GameHudState(
    val phase: GamePhase = GamePhase.MENU,
    val started: Boolean = false,
    val activeHero: HeroId = HeroId.DIMA,
    val starsCollected: Int = 0,
    val totalStars: Int = 12,
    val allStarsCollected: Boolean = false,
    val playerX: Float = 0f,
    val playerZ: Float = 8f,
    val playerYawDeg: Float = 0f,
    val landmarkName: String = "Центральна площа",
    val introProgress: Float = 0f,
    val introSubtitle: String = "Їдемо з Богданівки до Великої Димерки...",
    val activeDialogue: DialogueLine? = null,
    val graphics: GraphicsSettings = GraphicsSettings(),
    val dashCooldownRatio: Float = 0f,
    val radarHeroes: List<RadarDot> = emptyList(),
    val radarStars: List<RadarDot> = emptyList(),
    val fpsEstimate: Int = 60,
    val isSceneReady: Boolean = false,
    val glError: String? = null
)
