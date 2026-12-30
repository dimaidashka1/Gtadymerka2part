package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DymerkaWorld
import com.example.game.ALL_HEROES
import com.example.game.ColorGradePreset
import com.example.game.DialogueLine
import com.example.game.GameHudState
import com.example.game.GraphicsSettings
import com.example.game.HeroId
import com.example.game.HeroSpec
import com.example.game.TimeOfDayPreset
import com.example.ui.theme.DeepTwilight
import com.example.ui.theme.MidnightGlass
import com.example.ui.theme.SoftSlate
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.SunsetGold
import com.example.ui.theme.WarmCream
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Gorgeous Widescreen / Landscape Start Menu floating above the live 3D village orbit.
 */
@Composable
fun TitleOverlay(
    selectedHero: HeroId,
    isSceneReady: Boolean,
    musicMuted: Boolean,
    onToggleMute: () -> Unit,
    onSelectHero: (HeroId) -> Unit,
    onStartGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xBB0A1526),
                        Color(0x440A1526),
                        Color(0x990A1526)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        // Sound toggle in top-right corner
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(CircleShape)
                .background(MidnightGlass)
                .border(1.dp, SubtleBorder, CircleShape)
        ) {
            Icon(
                imageVector = if (musicMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Музика",
                tint = WarmCream
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left side: Game Title + Route tagline + Big Golden PLAY Button
            Column(
                modifier = Modifier
                    .weight(1.05f)
                    .verticalScroll(rememberScrollState())
                    .padding(end = 20.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = MidnightGlass,
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SunsetGold.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = "БОГДАНІВКА → ВЕЛИКА ДИМЕРКА",
                        style = MaterialTheme.typography.labelSmall,
                        color = SunsetGold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "ДИМЕРКА 3D",
                    style = MaterialTheme.typography.displayLarge,
                    color = WarmCream,
                    fontSize = 42.sp,
                    lineHeight = 44.sp
                )
                Text(
                    text = "ЧАСТИНА 2",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SunsetGold,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Обери героя і поїхали додому в справжню Велику Димерку!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmCream.copy(alpha = 0.85f),
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onStartGame,
                        modifier = Modifier
                            .widthIn(min = 210.dp)
                            .height(54.dp)
                            .testTag("play_button"),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunsetGold,
                            contentColor = DeepTwilight
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Грати",
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ГРАТИ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        )
                    }
                    if (!isSceneReady) {
                        Text(
                            text = "Підготовка 3D...",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmCream.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // Right side: Compact 2x2 grid of our 4 real hero portrait cards
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ALL_HEROES.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { hero ->
                            HeroSelectCard(
                                hero = hero,
                                selected = hero.id == selectedHero,
                                onClick = { onSelectHero(hero.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSelectCard(
    hero: HeroSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 0.97f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "heroScale"
    )
    Surface(
        onClick = onClick,
        modifier = modifier
            .scale(scale)
            .testTag("hero_card_${hero.id.name.lowercase()}"),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) Color(0xEE182E4A) else Color(0xBB0D1A2C),
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) hero.accentColor else SubtleBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (selected) hero.accentColor else SubtleBorder, CircleShape)
            ) {
                Image(
                    painter = painterResource(id = hero.portraitRes),
                    contentDescription = hero.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = hero.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = WarmCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hero.roleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) hero.accentColor else SoftSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Driving Cutscene & Loading Overlay: Богданівка -> Велика Димерка!
 */
@Composable
fun DrivingIntroOverlay(
    progress: Float,
    subtitle: String,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        // Subtle top cinematic letterbox badge
        Surface(
            modifier = Modifier.align(Alignment.TopStart),
            color = Color(0xCC0D1A2C),
            shape = RoundedCornerShape(999.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SunsetGold.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.DirectionsCar,
                    contentDescription = null,
                    tint = SunsetGold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ДОРОГА ДОДОМУ • БОГДАНІВКА → ВЕЛИКА ДИМЕРКА",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmCream,
                    letterSpacing = 0.8.sp
                )
            }
        }

        Surface(
            onClick = onSkip,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .heightIn(min = 48.dp)
                .testTag("skip_intro_button"),
            color = Color(0xBB0D1A2C),
            shape = RoundedCornerShape(999.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Пропустити", style = MaterialTheme.typography.labelSmall, color = WarmCream)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = "Пропустити",
                    tint = SunsetGold,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Bottom sleek loading progress bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            color = Color(0xCC0D1A2C),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = WarmCream
                    )
                    Text(
                        text = "${(progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetGold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = SunsetGold,
                    trackColor = Color(0x44FFFFFF)
                )
            }
        }
    }
}

/**
 * Home Arrival Speech Bubble Overlay with real hero portrait!
 */
@Composable
fun ArrivalDialogueOverlay(
    dialogue: DialogueLine,
    onAdvance: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hero = ALL_HEROES.firstOrNull { it.id == dialogue.heroId } ?: ALL_HEROES.first()
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onAdvance
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        AnimatedVisibility(
            visible = true,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
        ) {
            Surface(
                color = Color(0xEE102036),
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, hero.accentColor)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, hero.accentColor, CircleShape)
                    ) {
                        Image(
                            painter = painterResource(id = hero.portraitRes),
                            contentDescription = hero.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dialogue.speakerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = hero.accentColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "«${dialogue.text}»",
                            style = MaterialTheme.typography.bodyLarge,
                            color = WarmCream,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        color = SunsetGold,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Далі ▸",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepTwilight,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GameplayHudOverlay(
    hud: GameHudState,
    drawerOpen: Boolean,
    musicMuted: Boolean,
    onToggleMute: () -> Unit,
    onSelectHero: (HeroId) -> Unit,
    onJoystickChange: (Float, Float, Boolean) -> Unit,
    onJump: () -> Unit,
    onDash: () -> Unit,
    onCycleCamera: () -> Unit,
    onToggleDrawer: () -> Unit,
    onUpdateGraphics: (GraphicsSettings) -> Unit,
    onResetStars: () -> Unit,
    onBackToTitle: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val compactHeight = maxHeight < 420.dp

        // Top Bar: Hero switcher chips on left, Stats + Mini-Radar + Controls on right
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ALL_HEROES.forEach { hero ->
                    val active = hero.id == hud.activeHero
                    Box(
                        modifier = Modifier
                            .size(if (compactHeight) 48.dp else 52.dp)
                            .clip(CircleShape)
                            .background(MidnightGlass)
                            .border(
                                width = if (active) 2.5.dp else 1.dp,
                                color = if (active) hero.accentColor else SubtleBorder,
                                shape = CircleShape
                            )
                            .clickable { onSelectHero(hero.id) }
                            .testTag("hud_hero_${hero.id.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(hero.portraitRes),
                            contentDescription = hero.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(if (compactHeight) 42.dp else 46.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    color = MidnightGlass,
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.widthIn(max = 148.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = "Локація",
                            tint = SunsetGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = hud.landmarkName,
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmCream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = MidnightGlass,
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SunsetGold.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Зірки",
                            tint = SunsetGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${hud.starsCollected}/${hud.totalStars}",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmCream
                        )
                    }
                }

                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MidnightGlass)
                        .border(1.dp, SubtleBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = if (musicMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Музика",
                        tint = WarmCream
                    )
                }

                IconButton(
                    onClick = onCycleCamera,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MidnightGlass)
                        .border(1.dp, SubtleBorder, CircleShape)
                        .testTag("camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Змінити камеру",
                        tint = WarmCream
                    )
                }

                IconButton(
                    onClick = onToggleDrawer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (drawerOpen) SunsetGold else MidnightGlass)
                        .border(1.dp, if (drawerOpen) SunsetGold else SubtleBorder, CircleShape)
                        .testTag("graphics_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Графіка та ефекти",
                        tint = if (drawerOpen) DeepTwilight else WarmCream
                    )
                }

                VillageMiniRadar(
                    hud = hud,
                    modifier = Modifier.size(if (compactHeight) 74.dp else 88.dp)
                )
            }
        }

        // Bottom Controls: Virtual Analog Joystick + Jump/Dash Buttons
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            VirtualJoystick(
                onMove = { x, y, sprint -> onJoystickChange(x, y, sprint) },
                modifier = Modifier.size(if (compactHeight) 114.dp else 128.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                ActionCircleButton(
                    label = "РИВОК",
                    icon = Icons.Rounded.Bolt,
                    accent = ALL_HEROES[hud.activeHero.index].accentColor,
                    cooldownRatio = hud.dashCooldownRatio,
                    onClick = onDash,
                    modifier = Modifier
                        .size(62.dp)
                        .testTag("dash_button")
                )
                ActionCircleButton(
                    label = "СТРИБ",
                    icon = Icons.Rounded.ArrowUpward,
                    accent = SunsetGold,
                    cooldownRatio = 0f,
                    onClick = onJump,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("jump_button")
                )
            }
        }

        // Victory Banner when all 12 stars are collected
        AnimatedVisibility(
            visible = hud.allStarsCollected && !drawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                color = Color(0xEE14263D),
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, SunsetGold)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = "Перемога", tint = SunsetGold, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Всі 12 зірок зібрано!", style = MaterialTheme.typography.headlineMedium, color = WarmCream, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Діма, Артём, Каріна і Марко — герої Великої Димерки!", style = MaterialTheme.typography.bodyMedium, color = SoftSlate, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onResetStars,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = DeepTwilight)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Зібрати ще раз", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            GraphicsDrawer(
                settings = hud.graphics,
                fps = hud.fpsEstimate,
                onUpdate = onUpdateGraphics,
                onResetStars = onResetStars,
                onBackToTitle = onBackToTitle,
                onClose = onToggleDrawer
            )
        }
    }
}

@Composable
private fun VillageMiniRadar(hud: GameHudState, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xBB0C1828),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, SunsetGold.copy(alpha = 0.55f))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val scale = (w * 0.48f) / 48f

            drawLine(Color(0x55FFFFFF), Offset(cx, 2f), Offset(cx, h - 2f), strokeWidth = 5f)
            drawLine(Color(0x55FFFFFF), Offset(2f, cy), Offset(w - 2f, cy), strokeWidth = 5f)
            drawOval(
                color = Color(0xAA29A8B8),
                topLeft = Offset(
                    cx + (DymerkaWorld.POND_CENTER_X - DymerkaWorld.POND_RADIUS_X) * scale,
                    cy + (DymerkaWorld.POND_CENTER_Z - DymerkaWorld.POND_RADIUS_Z) * scale
                ),
                size = Size(DymerkaWorld.POND_RADIUS_X * 2f * scale, DymerkaWorld.POND_RADIUS_Z * 2f * scale)
            )
            for (s in hud.radarStars) {
                drawCircle(s.color, radius = 3.2f, center = Offset((cx + s.x * scale).coerceIn(4f, w - 4f), (cy + s.z * scale).coerceIn(4f, h - 4f)))
            }
            for (dot in hud.radarHeroes) {
                val hx = (cx + dot.x * scale).coerceIn(5f, w - 5f)
                val hz = (cy + dot.z * scale).coerceIn(5f, h - 5f)
                if (dot.isActive) drawCircle(Color.White, radius = 6.2f, center = Offset(hx, hz))
                drawCircle(dot.color, radius = if (dot.isActive) 4.4f else 3.4f, center = Offset(hx, hz))
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 100f

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0x550C1828))
            .border(1.5.dp, Color(0x55FFFFFF), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { knobOffset = Offset.Zero; onMove(0f, 0f, false) },
                    onDragCancel = { knobOffset = Offset.Zero; onMove(0f, 0f, false) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val next = knobOffset + dragAmount
                        val dist = sqrt(next.x * next.x + next.y * next.y)
                        knobOffset = if (dist > maxRadiusPx) Offset(next.x / dist * maxRadiusPx, next.y / dist * maxRadiusPx) else next
                        onMove(
                            (knobOffset.x / maxRadiusPx).coerceIn(-1f, 1f),
                            (knobOffset.y / maxRadiusPx).coerceIn(-1f, 1f),
                            (dist / maxRadiusPx) > 0.78f
                        )
                    }
                )
            }
            .testTag("virtual_joystick"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
            drawCircle(Color(0x33FFFFFF), style = Stroke(width = 2f))
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(50.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(SunsetGold.copy(alpha = 0.92f), SunsetAmber.copy(alpha = 0.75f))))
                .border(2.dp, WarmCream.copy(alpha = 0.85f), CircleShape)
        )
    }
}

@Composable
private fun ActionCircleButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    cooldownRatio: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "btnScale"
    )
    Box(
        modifier = modifier
            .scale(scale)
            .clip(CircleShape)
            .background(Color(0xCC112238))
            .border(2.dp, accent.copy(alpha = if (cooldownRatio > 0.01f) 0.35f else 0.92f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (cooldownRatio > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                drawArc(
                    color = accent.copy(alpha = 0.65f),
                    startAngle = -90f,
                    sweepAngle = (1f - cooldownRatio) * 360f,
                    useCenter = false,
                    style = Stroke(width = 5f)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = if (cooldownRatio > 0.01f) SoftSlate else WarmCream, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (cooldownRatio > 0.01f) SoftSlate else WarmCream, fontSize = 9.sp)
        }
    }
}

@Composable
private fun GraphicsDrawer(
    settings: GraphicsSettings,
    fps: Int,
    onUpdate: (GraphicsSettings) -> Unit,
    onResetStars: () -> Unit,
    onBackToTitle: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(292.dp)
            .fillMaxHeight()
            .padding(vertical = 8.dp, horizontal = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xEC0E1C2E),
        border = androidx.compose.foundation.BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Графіка та шейдери", style = MaterialTheme.typography.titleMedium, color = WarmCream)
                    Text("OpenGL ES 3.0 • PBR • $fps FPS", style = MaterialTheme.typography.labelSmall, color = SunsetGold)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрити", tint = WarmCream)
                }
            }
            HorizontalDivider(color = SubtleBorder)
            Text("Час доби", style = MaterialTheme.typography.labelLarge, color = WarmCream)
            ChipGrid(TimeOfDayPreset.values().toList(), settings.timeOfDay, { it.label }) { onUpdate(settings.copy(timeOfDay = it)) }
            Text("Кольорокорекція", style = MaterialTheme.typography.labelLarge, color = WarmCream)
            ChipGrid(ColorGradePreset.values().toList(), settings.colorGrade, { it.label }) { onUpdate(settings.copy(colorGrade = it)) }
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bloom свічення", style = MaterialTheme.typography.bodyMedium, color = WarmCream)
                    Text("${(settings.bloomIntensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = SunsetGold)
                }
                Slider(
                    value = settings.bloomIntensity,
                    onValueChange = { onUpdate(settings.copy(bloomIntensity = it)) },
                    valueRange = 0f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = SunsetGold, activeTrackColor = SunsetGold, inactiveTrackColor = SubtleBorder)
                )
            }
            ToggleRow("Об'ємне освітлення", settings.volumetricLights) { onUpdate(settings.copy(volumetricLights = it)) }
            ToggleRow("GPU-частинки", settings.gpuParticles) { onUpdate(settings.copy(gpuParticles = it)) }
            ToggleRow("Віньєтка", settings.vignetteEnabled) { onUpdate(settings.copy(vignetteEnabled = it)) }
            HorizontalDivider(color = SubtleBorder)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onResetStars,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F3858), contentColor = WarmCream),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Зірки", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = onBackToTitle,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetGold, contentColor = DeepTwilight),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Меню", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun <T> ChipGrid(items: List<T>, selected: T, labelOf: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { item ->
                    val isSel = item == selected
                    Surface(
                        onClick = { onSelect(item) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) SunsetGold else Color(0xFF162A42),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) SunsetGold else SubtleBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(labelOf(item), style = MaterialTheme.typography.labelSmall, color = if (isSel) DeepTwilight else WarmCream, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium, color = WarmCream)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = DeepTwilight, checkedTrackColor = SunsetGold, uncheckedTrackColor = Color(0xFF162A42), uncheckedThumbColor = SoftSlate)
        )
    }
}
