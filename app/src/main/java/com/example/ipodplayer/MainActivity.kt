package com.example.ipodplayer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Service : sa seule présence donne accès aux lecteurs actifs du téléphone
// ---------------------------------------------------------------------------

class MusicListenerService : NotificationListenerService()

// ---------------------------------------------------------------------------
// Connexion à la musique en cours
// ---------------------------------------------------------------------------

class MusicRemote(private val context: Context) {

    private val sessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val component = ComponentName(context, MusicListenerService::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var listening = false
    private var chosenPackage: String? = null
    private var seekTarget = 0L
    private var seekTime = 0L

    var hasAccess by mutableStateOf(false)
        private set
    var sources by mutableStateOf<List<MediaController>>(emptyList())
        private set
    var controller by mutableStateOf<MediaController?>(null)
        private set
    var metadata by mutableStateOf<MediaMetadata?>(null)
        private set
    var playback by mutableStateOf<PlaybackState?>(null)
        private set

    val isPlaying: Boolean
        get() = playback?.state == PlaybackState.STATE_PLAYING ||
                playback?.state == PlaybackState.STATE_BUFFERING

    val duration: Long
        get() = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(data: MediaMetadata?) {
            metadata = data
            seekTime = 0L
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            playback = state
        }

        override fun onSessionDestroyed() {
            chosenPackage = null
            refresh()
        }
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { update(it.orEmpty()) }

    fun start() {
        val enabled = Settings.Secure.getString(
            context.contentResolver, "enabled_notification_listeners"
        ).orEmpty()
        hasAccess = enabled.split(":").any {
            ComponentName.unflattenFromString(it)?.packageName == context.packageName
        }
        if (!hasAccess) return
        try {
            if (!listening) {
                sessionManager.addOnActiveSessionsChangedListener(
                    sessionsListener, component, handler
                )
                listening = true
            }
            refresh()
        } catch (_: SecurityException) {
            hasAccess = false
        }
    }

    fun stop() {
        if (listening) sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        listening = false
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun refresh() {
        try {
            update(sessionManager.getActiveSessions(component))
        } catch (_: SecurityException) {
            hasAccess = false
        }
    }

    private fun update(list: List<MediaController>) {
        sources = list.distinctBy { it.packageName }
        val next = sources.firstOrNull { it.packageName == chosenPackage }
            ?: sources.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sources.firstOrNull()
        attach(next)
    }

    private fun attach(next: MediaController?) {
        controller?.unregisterCallback(callback)
        controller = next
        next?.registerCallback(callback, handler)
        metadata = next?.metadata
        playback = next?.playbackState
        seekTime = 0L
    }

    fun choose(item: MediaController) {
        chosenPackage = item.packageName
        attach(item)
    }

    fun position(): Long {
        val now = SystemClock.elapsedRealtime()
        // Juste après un déplacement, on affiche tout de suite la position demandée.
        val raw = if (seekTime > 0L && now - seekTime < 1200L) {
            seekTarget + if (isPlaying) now - seekTime else 0L
        } else {
            val state = playback ?: return 0L
            val moving = state.state == PlaybackState.STATE_PLAYING &&
                    state.lastPositionUpdateTime > 0L
            state.position + if (moving) {
                ((now - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
            } else 0L
        }
        return if (duration > 0L) raw.coerceIn(0L, duration) else raw.coerceAtLeast(0L)
    }

    fun seekTo(value: Long) {
        val active = controller ?: return
        seekTarget = value
        seekTime = SystemClock.elapsedRealtime()
        active.transportControls.seekTo(value)
    }

    fun toggle() {
        val controls = controller?.transportControls ?: return
        if (isPlaying) controls.pause() else controls.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    fun changeVolume(step: Int): Float {
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (step > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            0
        )
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun appName(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Exception) {
        packageName
    }

    fun openApp() {
        val name = controller?.packageName ?: return
        val intent = context.packageManager.getLaunchIntentForPackage(name) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ---------------------------------------------------------------------------
// Activité
// ---------------------------------------------------------------------------

class MainActivity : ComponentActivity() {

    private lateinit var remote: MusicRemote

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        remote = MusicRemote(applicationContext)
        val prefs = getSharedPreferences("ipod_glass", Context.MODE_PRIVATE)

        setContent {
            var light by remember { mutableStateOf(prefs.getBoolean("light", false)) }
            var wave by remember { mutableStateOf(prefs.getBoolean("wave", true)) }

            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = if (light) SystemBarStyle.light(clear, clear)
                else SystemBarStyle.dark(clear)
                enableEdgeToEdge(style, style)
            }

            GlassPlayer(
                remote = remote,
                light = light,
                wave = wave,
                onToggleTheme = {
                    light = !light
                    prefs.edit().putBoolean("light", light).apply()
                },
                onToggleWave = {
                    wave = !wave
                    prefs.edit().putBoolean("wave", wave).apply()
                }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        remote.start()
    }

    override fun onResume() {
        super.onResume()
        remote.start()
    }

    override fun onStop() {
        remote.stop()
        super.onStop()
    }
}

// ---------------------------------------------------------------------------
// Liquid Glass : réfraction, dispersion des couleurs et reflets sur les bords
// ---------------------------------------------------------------------------

private const val GLASS_SHADER = """
uniform shader content;
uniform float4 cardRect;
uniform float cardRadius;
uniform float4 wheelRect;
uniform float wheelRadius;
uniform float edge;
uniform float tint;
uniform float tintAmount;

float shapeDistance(float2 p, float4 r, float radius) {
    float2 center = (r.xy + r.zw) * 0.5;
    float2 halfSize = (r.zw - r.xy) * 0.5;
    float2 q = abs(p - center) - halfSize + float2(radius, radius);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

float3 frost(float2 p) {
    float s = edge * 0.28;
    float3 c = float3(content.eval(p).rgb) * 2.0;
    c += float3(content.eval(p + float2(s, 0.0)).rgb);
    c += float3(content.eval(p - float2(s, 0.0)).rgb);
    c += float3(content.eval(p + float2(0.0, s)).rgb);
    c += float3(content.eval(p - float2(0.0, s)).rgb);
    c += float3(content.eval(p + float2(s, s) * 0.7).rgb);
    c += float3(content.eval(p - float2(s, s) * 0.7).rgb);
    c += float3(content.eval(p + float2(s, -s) * 0.7).rgb);
    c += float3(content.eval(p + float2(-s, s) * 0.7).rgb);
    return c / 10.0;
}

float3 glass(float2 p, float4 r, float radius, float3 original) {
    if (r.z <= r.x) { return original; }
    float d = shapeDistance(p, r, radius);
    if (d > 0.0) { return original; }

    float dx = shapeDistance(p + float2(1.0, 0.0), r, radius)
             - shapeDistance(p - float2(1.0, 0.0), r, radius);
    float dy = shapeDistance(p + float2(0.0, 1.0), r, radius)
             - shapeDistance(p - float2(0.0, 1.0), r, radius);
    float2 normal = float2(dx, dy) / max(length(float2(dx, dy)), 0.001);

    float t = clamp(1.0 + d / edge, 0.0, 1.0);
    float bend = t * t * edge * 2.2;
    float3 c;
    c.r = frost(p - normal * bend * 0.86).r;
    c.g = frost(p - normal * bend).g;
    c.b = frost(p - normal * bend * 1.14).b;

    c = mix(c, float3(tint, tint, tint), tintAmount);
    float shine = abs(dot(normal, normalize(float2(-0.6, -0.8))));
    c += float3(0.24, 0.24, 0.24) * t * t * t * shine;
    return clamp(c, float3(0.0, 0.0, 0.0), float3(1.0, 1.0, 1.0));
}

half4 main(float2 p) {
    float3 c = float3(content.eval(p).rgb);
    c = glass(p, cardRect, cardRadius, c);
    c = glass(p, wheelRect, wheelRadius, c);
    return half4(half3(c), 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun liquidEffect(
    card: Rect, cardRadius: Float, wheel: Rect, edge: Float, light: Boolean
): androidx.compose.ui.graphics.RenderEffect {
    val shader = RuntimeShader(GLASS_SHADER)
    shader.setFloatUniform("cardRect", card.left, card.top, card.right, card.bottom)
    shader.setFloatUniform("cardRadius", cardRadius)
    shader.setFloatUniform("wheelRect", wheel.left, wheel.top, wheel.right, wheel.bottom)
    // Molette ronde en portrait, capsule en paysage
    shader.setFloatUniform("wheelRadius", min(wheel.width, wheel.height) / 2f)
    shader.setFloatUniform("edge", edge)
    shader.setFloatUniform("tint", if (light) 1f else 0.04f)
    shader.setFloatUniform("tintAmount", if (light) 0.42f else 0.26f)
    return RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
}

/** Reflets posés au-dessus du verre. */
private fun Modifier.glass(shape: Shape, light: Boolean, strength: Float = 1f): Modifier {
    val fill = if (light) 0.30f else 0.12f
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = (fill * 1.4f * strength).coerceAtMost(1f)),
                    Color.White.copy(alpha = (fill * 0.45f * strength).coerceAtMost(1f))
                )
            )
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.75f),
                    Color.White.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.50f)
                )
            ),
            shape
        )
}

// ---------------------------------------------------------------------------
// Écran principal
// ---------------------------------------------------------------------------

private data class Artwork(val full: ImageBitmap, val tiny: ImageBitmap)

private suspend fun loadArtwork(context: Context, data: MediaMetadata?): Artwork? =
    withContext(Dispatchers.IO) {
        if (data == null) return@withContext null
        try {
            val source: Bitmap = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: data.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: data.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                ?: listOf(
                    MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
                    MediaMetadata.METADATA_KEY_ART_URI,
                    MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
                ).firstNotNullOfOrNull { key ->
                    data.getString(key)?.takeIf { it.startsWith("content://") }?.let { uri ->
                        runCatching {
                            context.contentResolver.openInputStream(Uri.parse(uri))
                                ?.use { BitmapFactory.decodeStream(it) }
                        }.getOrNull()
                    }
                }
                ?: return@withContext null
            val copy = source.copy(Bitmap.Config.ARGB_8888, false)
                ?: return@withContext null
            val tiny = Bitmap.createScaledBitmap(copy, 20, 20, true)
            Artwork(copy.asImageBitmap(), tiny.asImageBitmap())
        } catch (_: Exception) {
            null
        }
    }

@Composable
fun GlassPlayer(
    remote: MusicRemote,
    light: Boolean,
    wave: Boolean,
    onToggleTheme: () -> Unit,
    onToggleWave: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ink = if (light) Color(0xFF111116) else Color.White

    var artwork by remember { mutableStateOf<Artwork?>(null) }
    var artRect by remember { mutableStateOf(Rect.Zero) }
    var cardRect by remember { mutableStateOf(Rect.Zero) }
    var wheelRect by remember { mutableStateOf(Rect.Zero) }
    var menuOpen by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var preview by remember { mutableStateOf<Long?>(null) }
    var precise by remember { mutableStateOf(false) }
    var preciseTick by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0f) }
    var volumeTick by remember { mutableIntStateOf(0) }
    var volumeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(remote.metadata) {
        preview = null
        precise = false
        artwork = loadArtwork(context, remote.metadata)
    }
    LaunchedEffect(remote.controller, remote.playback, remote.metadata) {
        while (true) {
            position = remote.position()
            delay(250)
        }
    }
    LaunchedEffect(volumeTick) {
        if (volumeTick > 0) {
            volumeVisible = true
            delay(1400)
            volumeVisible = false
        }
    }
    // Le réglage précis est appliqué peu après l'arrêt de la molette.
    LaunchedEffect(preciseTick) {
        if (preciseTick > 0) {
            delay(450)
            if (precise) {
                preview?.let { remote.seekTo(it) }
                position = remote.position()
                preview = null
            }
        }
    }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    val artScale by animateFloatAsState(
        if (remote.isPlaying) 1f else 0.94f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "pochette"
    )
    val menuBlur by animateDpAsState(if (menuOpen) 14.dp else 0.dp, label = "flou")
    val edge = with(density) { 24.dp.toPx() }
    val cardRadius = with(density) { 32.dp.toPx() }
    val ready = remote.hasAccess && remote.controller != null

    val effect = remember(cardRect, wheelRect, light, ready, edge) {
        if (ready && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Si un téléphone refuse le shader, le verre simple reste affiché.
            runCatching {
                liquidEffect(cardRect, cardRadius, wheelRect, edge, light)
            }.getOrNull()
        } else null
    }

    val seek: (Long) -> Unit = {
        remote.seekTo(it)
        position = it
        preview = null
    }
    val adjustVolume: (Int) -> Unit = { step ->
        volume = remote.changeVolume(step)
        volumeTick++
    }
    val sourceName = remote.controller?.let { remote.appName(it.packageName) }.orEmpty()

    Box(Modifier.fillMaxSize().background(if (light) Color(0xFFE9ECF5) else Color.Black)) {
        Box(Modifier.fillMaxSize().blur(menuBlur)) {

            // Tout ce qui se trouve derrière le verre
            Box(Modifier.fillMaxSize().graphicsLayer { renderEffect = effect }) {
                Backdrop(artwork, light, moving = ready && remote.isPlaying)
                if (ready) {
                    Crossfade(artwork, animationSpec = tween(500), label = "image") { art ->
                        Canvas(Modifier.fillMaxSize()) {
                            drawCover(art, artRect, artScale)
                        }
                    }
                }
            }

            if (!ready) {
                Welcome(remote.hasAccess, light, ink)
            } else {
                BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                    val landscape = maxWidth > maxHeight
                    val wheelSize = minOf(maxWidth * 0.62f, maxHeight * 0.30f, 300.dp)
                    val landscapeArt = minOf(maxHeight - 16.dp, maxWidth * 0.52f)

                    // Le réglage précis utilise la molette, absente en paysage.
                    LaunchedEffect(landscape) {
                        precise = false
                        preview = null
                    }

                    if (landscape) {
                        // Paysage : grande pochette à gauche, tout le reste à droite
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(
                                Modifier
                                    .size(landscapeArt)
                                    .onGloballyPositioned { artRect = it.boundsInRoot() }
                            )
                            Spacer(Modifier.width(20.dp))
                            Column(
                                Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                TopBar(sourceName, light, ink, onMenu = { menuOpen = true })
                                InfoCard(
                                    remote = remote,
                                    position = preview ?: position,
                                    precise = false,
                                    wave = wave,
                                    light = light,
                                    ink = ink,
                                    onPreview = { preview = it },
                                    onSeek = seek,
                                    modifier = Modifier
                                        .onGloballyPositioned { cardRect = it.boundsInRoot() }
                                )
                                ControlBar(
                                    playing = remote.isPlaying,
                                    light = light,
                                    ink = ink,
                                    onPrevious = remote::previous,
                                    onPlay = remote::toggle,
                                    onNext = remote::next,
                                    onVolume = adjustVolume,
                                    modifier = Modifier
                                        .onGloballyPositioned { wheelRect = it.boundsInRoot() }
                                )
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TopBar(
                                sourceName, light, ink,
                                onMenu = { menuOpen = true },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            // La pochette prend toute la place restante.
                            Box(
                                Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Spacer(
                                    Modifier
                                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                        .onGloballyPositioned { artRect = it.boundsInRoot() }
                                )
                            }
                            InfoCard(
                                remote = remote,
                                position = preview ?: position,
                                precise = precise,
                                wave = wave,
                                light = light,
                                ink = ink,
                                onPreview = { preview = it },
                                onSeek = seek,
                                modifier = Modifier
                                    .onGloballyPositioned { cardRect = it.boundsInRoot() }
                            )
                            Spacer(Modifier.height(14.dp))
                            GlassWheel(
                                size = wheelSize,
                                playing = remote.isPlaying,
                                precise = precise,
                                light = light,
                                ink = ink,
                                onMenu = { menuOpen = true },
                                onPrevious = remote::previous,
                                onNext = remote::next,
                                onPlay = remote::toggle,
                                onCenter = {
                                    if (precise) {
                                        preview?.let { remote.seekTo(it) }
                                        position = remote.position()
                                        preview = null
                                        precise = false
                                    } else if (remote.duration > 0L) {
                                        precise = true
                                    }
                                },
                                onStep = { step ->
                                    if (precise) {
                                        preview = ((preview ?: position) + step * 2000L)
                                            .coerceIn(0L, remote.duration)
                                        preciseTick++
                                    } else {
                                        adjustVolume(step)
                                    }
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { wheelRect = it.boundsInRoot() }
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = volumeVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding()
        ) {
            VolumePill(volume)
        }

        AnimatedVisibility(menuOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { menuOpen = false }
            )
        }
        AnimatedVisibility(
            visible = menuOpen,
            enter = slideInVertically(
                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
            ) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MenuSheet(remote, light, wave, ink, onToggleTheme, onToggleWave) {
                menuOpen = false
            }
        }
    }
}

@Composable
private fun Backdrop(artwork: Artwork?, light: Boolean, moving: Boolean) {
    // Dérive très lente du fond pendant la lecture
    val drift = remember { Animatable(0f) }
    LaunchedEffect(moving) {
        while (moving) {
            drift.animateTo(1f, tween(16000))
            drift.animateTo(-1f, tween(16000))
        }
    }

    Crossfade(artwork, animationSpec = tween(900), label = "fond") { art ->
        Box(Modifier.fillMaxSize()) {
            if (art != null) {
                Image(
                    bitmap = art.tiny,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.4f
                            scaleY = 1.4f
                            translationX = drift.value * size.width * 0.06f
                            translationY = drift.value * size.height * 0.04f
                        }
                        .blur(50.dp)
                )
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color(0xFF3558E8), Color(0xFF8A3FD1), Color(0xFFF0607A))
                        )
                    )
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFF59D8F5), Color.Transparent),
                            center = Offset(size.width * 0.9f, size.height * 0.25f),
                            radius = size.width * 0.8f
                        ),
                        radius = size.width * 0.8f,
                        center = Offset(size.width * 0.9f, size.height * 0.25f)
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        if (light) listOf(
                            Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.60f)
                        ) else listOf(
                            Color.Black.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.50f)
                        )
                    )
                )
            )
        }
    }
}

private fun DrawScope.drawCover(art: Artwork?, area: Rect, scale: Float) {
    if (area.width <= 0f) return
    val side = area.width * scale
    val left = area.center.x - side / 2f
    val top = area.center.y - side / 2f
    val corner = CornerRadius(28.dp.toPx())

    for (i in 1..8) {
        val grow = i * 2.dp.toPx()
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.035f),
            topLeft = Offset(left - grow, top - grow + 8.dp.toPx()),
            size = Size(side + grow * 2, side + grow * 2),
            cornerRadius = CornerRadius(corner.x + grow)
        )
    }
    val shape = Path().apply {
        addRoundRect(RoundRect(Rect(left, top, left + side, top + side), corner))
    }
    clipPath(shape) {
        if (art != null) {
            val crop = min(art.full.width, art.full.height)
            drawImage(
                image = art.full,
                srcOffset = IntOffset(
                    (art.full.width - crop) / 2, (art.full.height - crop) / 2
                ),
                srcSize = IntSize(crop, crop),
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(side.roundToInt() + 1, side.roundToInt() + 1),
                filterQuality = FilterQuality.High
            )
        } else {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFFFF7A95), Color(0xFFE0315F)),
                    start = Offset(left, top),
                    end = Offset(left + side, top + side)
                )
            )
            val c = area.center
            val u = side * 0.10f
            drawCircle(Color.White, u * 0.62f, Offset(c.x - u, c.y + u * 1.4f))
            drawCircle(Color.White, u * 0.62f, Offset(c.x + u * 1.4f, c.y + u))
            val note = Path().apply {
                moveTo(c.x - u * 0.72f, c.y + u * 1.4f)
                lineTo(c.x - u * 0.72f, c.y - u * 1.4f)
                lineTo(c.x + u * 1.68f, c.y - u * 1.8f)
                lineTo(c.x + u * 1.68f, c.y + u)
            }
            drawPath(note, Color.White, style = Stroke(u * 0.36f))
        }
    }
    drawPath(shape, Color.White.copy(alpha = 0.25f), style = Stroke(1.dp.toPx()))
}

@Composable
private fun TopBar(
    name: String,
    light: Boolean,
    ink: Color,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .glass(CircleShape, light)
                .clickable(onClickLabel = "Changer de source", onClick = onMenu)
                .heightIn(min = 48.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(8.dp).background(Color(0xFF34C759), CircleShape))
            Spacer(Modifier.width(9.dp))
            Text(
                name, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(48.dp)
                .glass(CircleShape, light)
                .clickable(onClick = onMenu)
                .semantics { contentDescription = "Menu" },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(20.dp)) {
                for (i in 0..2) {
                    drawCircle(
                        ink, 2.dp.toPx(),
                        Offset(size.width * (0.15f + i * 0.35f), size.height / 2)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InfoCard(
    remote: MusicRemote,
    position: Long,
    precise: Boolean,
    wave: Boolean,
    light: Boolean,
    ink: Color,
    onPreview: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val data = remote.metadata
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
        ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        ?: "Titre inconnu"
    val artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        ?: data?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        ?: data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
    val album = data?.getString(MediaMetadata.METADATA_KEY_ALBUM)
    val subtitle = listOfNotNull(artist, album).filter { it.isNotBlank() }
        .distinct().joinToString(" · ").ifEmpty { "Artiste inconnu" }
    val duration = remote.duration

    Column(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(32.dp), light, 0.5f)
            .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 12.dp)
    ) {
        // Fondu du texte à chaque changement de musique
        Crossfade(
            targetState = title to subtitle,
            animationSpec = tween(450),
            label = "texte"
        ) { (shownTitle, shownSubtitle) ->
            Column(Modifier.fillMaxWidth()) {
                Text(
                    shownTitle, color = ink, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, modifier = Modifier.basicMarquee()
                )
                Text(
                    shownSubtitle, color = ink.copy(alpha = 0.76f), fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Scrubber(
            position = position,
            duration = duration,
            highlighted = precise,
            waving = wave && remote.isPlaying,
            ink = ink,
            onPreview = onPreview,
            onSeek = onSeek
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = ink.copy(alpha = 0.78f)
            Text(formatTime(position), color = style, fontSize = 12.sp)
            if (precise) {
                Text(
                    "Tourne la molette", color = ink, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                if (duration > 0L) "-" + formatTime(duration - position) else "--:--",
                color = style, fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun Scrubber(
    position: Long,
    duration: Long,
    highlighted: Boolean,
    waving: Boolean,
    ink: Color,
    onPreview: (Long) -> Unit,
    onSeek: (Long) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    val preview by rememberUpdatedState(onPreview)
    val seek by rememberUpdatedState(onSeek)
    val thickness by animateDpAsState(
        if (dragging || highlighted) 14.dp else 6.dp,
        spring(dampingRatio = 0.55f), label = "barre"
    )
    val fraction = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    // La vague s'aplatit en pause, pendant un réglage ou si l'option est désactivée.
    val active = waving && !dragging && !highlighted
    val amplitude by animateDpAsState(
        if (active) 3.5.dp else 0.dp, tween(500), label = "vague"
    )
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        val turn = 2f * PI.toFloat()
        var last = 0L
        while (active) {
            withFrameNanos { now ->
                if (last != 0L) {
                    phase = (phase + (now - last) / 1_000_000_000f * 3.2f) % turn
                }
                last = now
            }
        }
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                contentDescription = "Position dans la musique"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { value ->
                    if (duration > 0L) {
                        seek((value.coerceIn(0f, 1f) * duration).toLong())
                        true
                    } else false
                }
            }
            .pointerInput(duration) {
                if (duration <= 0L) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun valueAt(x: Float) =
                        ((x / size.width).coerceIn(0f, 1f) * duration).toLong()

                    var target = valueAt(down.position.x)
                    dragging = true
                    preview(target)
                    down.consume()
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes
                                .firstOrNull { it.id == down.id } ?: break
                            target = valueAt(change.position.x)
                            change.consume()
                            if (!change.pressed) break
                            preview(target)
                        }
                    } finally {
                        dragging = false
                        seek(target)
                    }
                }
            }
    ) {
        val stroke = thickness.toPx()
        val middle = size.height / 2f
        val start = stroke / 2f
        val end = size.width - stroke / 2f
        val head = start + (end - start) * fraction

        // Partie restante
        drawLine(
            ink.copy(alpha = 0.24f), Offset(head, middle), Offset(end, middle),
            strokeWidth = stroke, cap = StrokeCap.Round
        )

        // Partie écoulée
        val height = amplitude.toPx()
        if (height < 0.1f) {
            drawLine(
                ink, Offset(start, middle), Offset(head, middle),
                strokeWidth = stroke, cap = StrokeCap.Round
            )
        } else {
            val length = 34.dp.toPx()
            val fade = 18.dp.toPx()
            val increment = 2.dp.toPx()
            val line = Path().apply {
                moveTo(start, middle)
                var x = start
                while (x < head) {
                    // La vague s'adoucit aux deux extrémités.
                    val soft = (min(x - start, head - x) / fade).coerceIn(0f, 1f)
                    val angle = x / length * 2f * PI.toFloat() - phase
                    lineTo(x, middle + sin(angle) * height * soft)
                    x += increment
                }
                lineTo(head, middle)
            }
            drawPath(
                line, ink,
                style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        drawCircle(ink, stroke * 0.95f, Offset(head.coerceIn(stroke, size.width - stroke), middle))
    }
}

// ---------------------------------------------------------------------------
// Commandes du mode paysage
// ---------------------------------------------------------------------------

@Composable
private fun ControlBar(
    playing: Boolean,
    light: Boolean,
    ink: Color,
    onPrevious: () -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onVolume: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(76.dp)
            .glass(CircleShape, light, 0.55f)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlButton("Baisser le volume", 48.dp, { onVolume(-1) }) {
            Text("−", color = ink, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        }
        ControlButton("Musique précédente", 52.dp, onPrevious) {
            SkipIcon(false, ink, Modifier)
        }
        ControlButton(
            if (playing) "Pause" else "Lecture", 60.dp, onPlay,
            Modifier.glass(CircleShape, light, 1.4f)
        ) {
            PlayIcon(playing, ink, Modifier)
        }
        ControlButton("Musique suivante", 52.dp, onNext) {
            SkipIcon(true, ink, Modifier)
        }
        ControlButton("Augmenter le volume", 48.dp, { onVolume(1) }) {
            Text("+", color = ink, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ControlButton(
    description: String,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .size(size)
            .pressScale(pressed)
            .then(modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------
// Molette en verre
// ---------------------------------------------------------------------------

private enum class Zone { NONE, CENTER, MENU, PREVIOUS, NEXT, PLAY }

@Composable
private fun GlassWheel(
    size: Dp,
    playing: Boolean,
    precise: Boolean,
    light: Boolean,
    ink: Color,
    onMenu: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
    onCenter: () -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(Zone.NONE) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    val step by rememberUpdatedState(onStep)
    val click by rememberUpdatedState { zone: Zone ->
        when (zone) {
            Zone.CENTER -> onCenter()
            Zone.MENU -> onMenu()
            Zone.PREVIOUS -> onPrevious()
            Zone.NEXT -> onNext()
            Zone.PLAY -> onPlay()
            Zone.NONE -> Unit
        }
    }
    val centerScale by animateFloatAsState(
        if (pressed == Zone.CENTER) 0.90f else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), label = "centre"
    )

    Box(
        modifier
            .size(size)
            .glass(CircleShape, light, 0.55f)
            .semantics {
                contentDescription = "Molette de contrôle"
                customActions = listOf(
                    CustomAccessibilityAction(if (playing) "Pause" else "Lecture") {
                        onPlay(); true
                    },
                    CustomAccessibilityAction("Musique suivante") { onNext(); true },
                    CustomAccessibilityAction("Musique précédente") { onPrevious(); true },
                    CustomAccessibilityAction("Ouvrir le menu") { onMenu(); true },
                    CustomAccessibilityAction("Augmenter") { onStep(1); true },
                    CustomAccessibilityAction("Diminuer") { onStep(-1); true }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    fun angle(p: Offset) =
                        atan2(p.y - cy, p.x - cx) * 180f / PI.toFloat()

                    val x = down.position.x - cx
                    val y = down.position.y - cy
                    val distance = hypot(x, y)
                    if (distance > cx) return@awaitEachGesture
                    val zone = when {
                        distance < cx * 0.40f -> Zone.CENTER
                        abs(x) > abs(y) -> if (x < 0) Zone.PREVIOUS else Zone.NEXT
                        else -> if (y < 0) Zone.MENU else Zone.PLAY
                    }
                    pressed = zone
                    touch = down.position
                    var last = angle(down.position)
                    var turned = 0f
                    var rotating = false
                    down.consume()
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                if (!rotating) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    click(zone)
                                }
                                break
                            }
                            touch = change.position
                            if (zone != Zone.CENTER) {
                                val now = angle(change.position)
                                var delta = now - last
                                if (delta > 180f) delta -= 360f
                                if (delta < -180f) delta += 360f
                                last = now
                                turned += delta
                                if (!rotating && abs(turned) > 10f) {
                                    rotating = true
                                    pressed = Zone.NONE
                                }
                                while (rotating && abs(turned) >= 16f) {
                                    val direction = if (turned > 0f) 1 else -1
                                    turned -= direction * 16f
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                    step(direction)
                                }
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = Zone.NONE
                        touch = null
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Lueur qui suit le doigt
        Canvas(Modifier.fillMaxSize()) {
            touch?.let {
                val radius = this.size.width * 0.32f
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                        center = it, radius = radius
                    ),
                    radius = radius, center = it
                )
            }
        }

        val inset = size * 0.075f
        Text(
            "MENU", color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = inset)
                .pressScale(pressed == Zone.MENU)
        )
        SkipIcon(
            false, ink,
            Modifier.align(Alignment.CenterStart).padding(start = inset)
                .pressScale(pressed == Zone.PREVIOUS)
        )
        SkipIcon(
            true, ink,
            Modifier.align(Alignment.CenterEnd).padding(end = inset)
                .pressScale(pressed == Zone.NEXT)
        )
        PlayIcon(
            playing, ink,
            Modifier.align(Alignment.BottomCenter).padding(bottom = inset)
                .pressScale(pressed == Zone.PLAY)
        )

        Box(
            Modifier
                .size(size * 0.39f)
                .graphicsLayer {
                    scaleX = centerScale
                    scaleY = centerScale
                }
                .glass(CircleShape, light, if (precise) 2.6f else 1.3f),
            contentAlignment = Alignment.Center
        ) {
            if (precise) {
                Text("OK", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Modifier.pressScale(pressed: Boolean): Modifier {
    val scale by animateFloatAsState(
        if (pressed) 1.25f else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), label = "appui"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private fun DrawScope.triangle(left: Float, right: Float, color: Color) {
    val path = Path().apply {
        moveTo(left, size.height * 0.12f)
        lineTo(right, size.height * 0.5f)
        lineTo(left, size.height * 0.88f)
        close()
    }
    drawPath(path, color)
}

@Composable
private fun SkipIcon(forward: Boolean, color: Color, modifier: Modifier) {
    Canvas(modifier.size(30.dp, 22.dp).graphicsLayer { scaleX = if (forward) 1f else -1f }) {
        triangle(0f, size.width * 0.46f, color)
        triangle(size.width * 0.44f, size.width * 0.90f, color)
        drawLine(
            color,
            Offset(size.width * 0.94f, size.height * 0.16f),
            Offset(size.width * 0.94f, size.height * 0.84f),
            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
        )
    }
}

@Composable
private fun PlayIcon(playing: Boolean, color: Color, modifier: Modifier) {
    Crossfade(playing, modifier = modifier, label = "lecture") { active ->
        Canvas(Modifier.size(26.dp)) {
            if (active) {
                val w = size.width * 0.25f
                for (x in listOf(0.18f, 0.57f)) {
                    drawRoundRect(
                        color,
                        topLeft = Offset(size.width * x, size.height * 0.12f),
                        size = Size(w, size.height * 0.76f),
                        cornerRadius = CornerRadius(w * 0.35f)
                    )
                }
            } else {
                triangle(size.width * 0.20f, size.width * 0.92f, color)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Volume, menu et accueil
// ---------------------------------------------------------------------------

@Composable
private fun VolumePill(value: Float) {
    val level by animateFloatAsState(value, label = "volume")
    Row(
        Modifier
            .padding(top = 12.dp)
            .clip(CircleShape)
            .background(Color(0xE6101014))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Volume", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier.size(130.dp, 7.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.25f))
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f))
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun MenuSheet(
    remote: MusicRemote,
    light: Boolean,
    wave: Boolean,
    ink: Color,
    onToggleTheme: () -> Unit,
    onToggleWave: () -> Unit,
    onClose: () -> Unit
) {
    val shape = RoundedCornerShape(36.dp)
    // Tout le panneau défile si l'écran est trop bas, notamment en paysage.
    Column(
        Modifier
            .safeDrawingPadding()
            .padding(12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(if (light) Color(0xD9F4F5FA) else Color(0xCC1B1B22))
            .glass(shape, light, 0.6f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Source", color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (remote.sources.isEmpty()) {
            Text("Aucune musique détectée", color = ink.copy(alpha = 0.75f))
        }
        remote.sources.forEach { source ->
            val selected = source.packageName == remote.controller?.packageName
            MenuRow(
                remote.appName(source.packageName),
                if (selected) "✓" else "", light, ink
            ) {
                remote.choose(source)
                onClose()
            }
        }
        MenuRow("Ouvrir l'app de musique", "↗", light, ink) {
            remote.openApp()
            onClose()
        }
        Spacer(Modifier.height(6.dp))
        Text("Paramètres", color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        MenuRow(
            "Animation de la barre", if (wave) "Activée" else "Désactivée",
            light, ink, onToggleWave
        )
        MenuRow("Apparence", if (light) "Claire" else "Sombre", light, ink, onToggleTheme)
    }
}

@Composable
private fun MenuRow(
    title: String, value: String, light: Boolean, ink: Color, onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (light) Color(0x14000000) else Color(0x1FFFFFFF))
            .clickable(onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        Text(value, color = ink.copy(alpha = 0.75f), fontSize = 16.sp)
    }
}

@Composable
private fun Welcome(hasAccess: Boolean, light: Boolean, ink: Color) {
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .glass(RoundedCornerShape(36.dp), light)
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (hasAccess) "Aucune musique" else "Connecte ta musique",
                color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (hasAccess) "Lance un titre dans ton app de musique, puis reviens ici."
                else "Autorise l'accès aux notifications pour contrôler la musique " +
                        "et afficher sa pochette.",
                color = ink.copy(alpha = 0.85f), fontSize = 16.sp, lineHeight = 23.sp,
                textAlign = TextAlign.Center
            )
            if (!hasAccess) {
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(ink)
                        .clickable {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            )
                        }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Ouvrir les réglages",
                        color = if (light) Color.White else Color.Black,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val total = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = (total % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds"
    else "$minutes:$seconds"
}