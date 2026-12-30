package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.DymerkaRenderer
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.MusicManager
import com.example.ui.ArrivalDialogueOverlay
import com.example.ui.DrivingIntroOverlay
import com.example.ui.DymerkaSurfaceView
import com.example.ui.GameplayHudOverlay
import com.example.ui.TitleOverlay
import com.example.ui.theme.DeepTwilight
import com.example.ui.theme.DymerkaTheme
import com.example.ui.theme.SunsetGold
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LaunchedEffect(Unit) {
                hideSystemBarsImmersive()
            }
            DymerkaTheme {
                val context = LocalContext.current
                val haptics = LocalHapticFeedback.current
                val lifecycleOwner = LocalLifecycleOwner.current

                val musicManager = remember { MusicManager() }
                var hudState by remember { mutableStateOf(GameHudState()) }
                var lastStarCount by remember { mutableIntStateOf(0) }
                var drawerOpen by remember { mutableStateOf(false) }
                var musicMuted by remember { mutableStateOf(false) }
                val latestHud = remember { AtomicReference<GameHudState?>(null) }
                val hudPostPending = remember { AtomicBoolean(false) }

                val surfaceView = remember {
                    val renderer = DymerkaRenderer(
                        context = context,
                        onArrivedHome = {
                            // Loading done! Fade music down loudly -> quietly with "тинь-тинь-тинь"!
                            musicManager.finishWithFadeOutChime()
                        },
                        onHudUpdate = { newState ->
                            latestHud.set(newState)
                            if (!isFinishing && !isDestroyed && hudPostPending.compareAndSet(false, true)) {
                                runOnUiThread {
                                    hudPostPending.set(false)
                                    if (!isFinishing && !isDestroyed) {
                                        val s = latestHud.getAndSet(null) ?: return@runOnUiThread
                                        if (s.starsCollected > lastStarCount) {
                                            lastStarCount = s.starsCollected
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } else if (s.starsCollected < lastStarCount) {
                                            lastStarCount = s.starsCollected
                                        }
                                        hudState = s
                                    }
                                }
                            }
                        }
                    )
                    DymerkaSurfaceView(context, renderer)
                }

                DisposableEffect(lifecycleOwner, surfaceView, musicManager) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                hideSystemBarsImmersive()
                                runCatching { surfaceView.onResume() }
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                runCatching { surfaceView.onPause() }
                                musicManager.stopAllImmediately()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        runCatching { surfaceView.onPause() }
                        musicManager.release()
                    }
                }

                BackHandler(enabled = drawerOpen || hudState.phase != GamePhase.MENU) {
                    when {
                        drawerOpen -> drawerOpen = false
                        hudState.phase == GamePhase.DRIVING_INTRO -> surfaceView.renderer.requestSkipIntro()
                        hudState.phase == GamePhase.ARRIVAL_DIALOGUE -> surfaceView.renderer.requestAdvanceDialogue()
                        else -> {
                            musicManager.stopAllImmediately()
                            surfaceView.renderer.requestReturnToMenu()
                            hudState = hudState.copy(phase = GamePhase.MENU, started = false)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF102036))
                ) {
                    AndroidView(
                        factory = { surfaceView },
                        modifier = Modifier.fillMaxSize()
                    )

                    when (hudState.phase) {
                        GamePhase.MENU -> TitleOverlay(
                            selectedHero = hudState.activeHero,
                            isSceneReady = hudState.isSceneReady,
                            musicMuted = musicMuted,
                            onToggleMute = {
                                musicManager.toggleMute()
                                musicMuted = musicManager.isMuted
                            },
                            onSelectHero = { id ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                surfaceView.renderer.requestSwitchHero(id)
                                hudState = hudState.copy(activeHero = id)
                            },
                            onStartGame = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                // Start upbeat loading music right when Play is tapped!
                                musicManager.startLoadingMusic()
                                surfaceView.renderer.requestStartIntro()
                                hudState = hudState.copy(
                                    phase = GamePhase.DRIVING_INTRO,
                                    introProgress = 0f,
                                    introSubtitle = "Виїжджаємо з Богданівки..."
                                )
                            }
                        )
                        GamePhase.DRIVING_INTRO -> DrivingIntroOverlay(
                            progress = hudState.introProgress,
                            subtitle = hudState.introSubtitle,
                            onSkip = {
                                surfaceView.renderer.requestSkipIntro()
                            }
                        )
                        GamePhase.ARRIVAL_DIALOGUE -> {
                            hudState.activeDialogue?.let { dlg ->
                                ArrivalDialogueOverlay(
                                    dialogue = dlg,
                                    onAdvance = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        surfaceView.renderer.requestAdvanceDialogue()
                                    }
                                )
                            }
                        }
                        GamePhase.PLAYING -> GameplayHudOverlay(
                            hud = hudState,
                            drawerOpen = drawerOpen,
                            musicMuted = musicMuted,
                            onToggleMute = {
                                musicManager.toggleMute()
                                musicMuted = musicManager.isMuted
                            },
                            onSelectHero = { id ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                surfaceView.renderer.requestSwitchHero(id)
                                hudState = hudState.copy(activeHero = id)
                            },
                            onJoystickChange = { x, y, sprint ->
                                surfaceView.renderer.joystickX = x
                                surfaceView.renderer.joystickY = y
                                surfaceView.renderer.isSprinting = sprint
                            },
                            onJump = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                surfaceView.renderer.requestJump()
                            },
                            onDash = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                surfaceView.renderer.requestDash()
                            },
                            onCycleCamera = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                surfaceView.renderer.cycleCameraMode()
                            },
                            onToggleDrawer = {
                                drawerOpen = !drawerOpen
                            },
                            onUpdateGraphics = { newSettings ->
                                surfaceView.renderer.graphics = newSettings
                                hudState = hudState.copy(graphics = newSettings)
                            },
                            onResetStars = {
                                surfaceView.renderer.requestResetStars()
                                lastStarCount = 0
                            },
                            onBackToTitle = {
                                drawerOpen = false
                                musicManager.stopAllImmediately()
                                surfaceView.renderer.requestReturnToMenu()
                                hudState = hudState.copy(phase = GamePhase.MENU, started = false)
                            }
                        )
                    }

                    hudState.glError?.let { err ->
                        Surface(
                            color = Color(0xEE2B1618),
                            shape = RoundedCornerShape(20.dp),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFF8A80)),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                                .widthIn(max = 460.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Помилка 3D-графіки",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFFFCDD2)
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            surfaceView.renderer.requestRetryInit()
                                            hudState = hudState.copy(glError = null, isSceneReady = false)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SunsetGold,
                                            contentColor = DeepTwilight
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("retry_gl_button")
                                    ) {
                                        Text("Спробувати ще раз")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            surfaceView.renderer.requestDismissError()
                                            hudState = hudState.copy(glError = null)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("dismiss_gl_button")
                                    ) {
                                        Text("Сховати", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun hideSystemBarsImmersive() {
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
