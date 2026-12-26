package com.poweriptv.app.player

import androidx.compose.foundation.shape.CircleShape
import com.poweriptv.app.ui.components.tvFocus
import android.app.PictureInPictureParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import com.poweriptv.app.data.PlayerEngine
import com.poweriptv.app.ui.components.CastButton
import com.poweriptv.app.ui.components.CastingBar
import com.poweriptv.app.ui.components.vlcCategoryKey
import android.content.res.Configuration
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.lifecycle.Lifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.common.Tracks
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.ConnectedTv
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.FormatListBulleted
import com.poweriptv.app.data.VideoScale
import com.poweriptv.app.util.DeviceInfo
import com.poweriptv.app.PlayEntry
import com.poweriptv.app.PowerIptvApp
import com.poweriptv.app.data.EpgEntry
import com.poweriptv.app.record.StreamCapture
import com.poweriptv.app.ui.theme.BrandCyan
import com.poweriptv.app.ui.theme.Danger
import com.poweriptv.app.ui.theme.PowerTheme
import com.poweriptv.app.vpn.VpnRequiredException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val container get() = (application as PowerIptvApp).container
    private lateinit var player: ExoPlayer
    private var playerView: PlayerView? = null

    private var title by mutableStateOf("")
    private var error by mutableStateOf<String?>(null)
    private var epg by mutableStateOf<List<EpgEntry>>(emptyList())
    private var showOverlay by mutableStateOf(true)
    /** Letzte Bedienung (Taste/Tipp) – 5 s danach blendet sich die Leiste automatisch aus. */
    private var lastInteraction by mutableLongStateOf(System.currentTimeMillis())
    private var showRecordDialog by mutableStateOf(false)
    private var showFormatDialog by mutableStateOf(false)
    private var showSendDialog by mutableStateOf(false)
    /** Welcher Teil der Einstellungen offen ist (Zahnrad = MAIN, Knoepfe unten = Bildformat/Tempo/Untertitel). */
    private var dialogSection by mutableStateOf(PlayerSection.MAIN)
    /** Neu zeichnen der Einstellungsleiste nach einer Auswahl. */
    private var panelTick by mutableStateOf(0)
    /** Uebertragen-Dialog offen -> Leiste nicht ausblenden (sonst schliesst sich der Dialog mitten in der Suche). */
    private var castDialogOpen by mutableStateOf(false)
    /** Live: Senderliste im Bild und zuletzt gesehener Sender (Zurueck-Zappen). */
    private var showChannels by mutableStateOf(false)
    private var lastChannel = -1
    /** Serien: Countdown "Naechste Folge" (Sekunden) bzw. vom Nutzer abgebrochen. */
    private var nextCountdown by mutableStateOf<Int?>(null)
    private var nextCancelled = false
    /** Serien: "Intro ueberspringen" anbieten. */
    private var showSkipIntro by mutableStateOf(false)
    private var introSkipped = false
    /** Zahnrad oben rechts – per Fernbedienung (Hoch) erreichbar. */
    private val gearFocus = androidx.compose.ui.focus.FocusRequester()
    /** Fokus liegt auf einem Knopf der oberen Leiste -> nicht automatisch ausblenden. */
    private var gearHasFocus = false
    /** Kurz eingeblendetes aktives Bildformat. */
    private var formatBadge by mutableStateOf<String?>(null)
    /** Vorschaubilder beim Spulen (pro Titel) und aktuelle Spulposition. */
    private var scrubPreview by mutableStateOf<ScrubPreview?>(null)
    private var scrubPos by mutableStateOf<Long?>(null)
    /** Live-Bild kommt aus der laufenden Aufnahme (spart eine Verbindung zum Anbieter). */
    private var watchingRecording = false
    /** Sender kann nicht geoeffnet werden, weil die Aufnahme die einzige Verbindung belegt. */
    private var blockedRec by mutableStateOf<com.poweriptv.app.record.Recording?>(null)
    private var toast by mutableStateOf<String?>(null)
    private var numberInput by mutableStateOf("")

    // Timeshift
    private var timeshiftJob: Job? = null
    private var timeshiftFile: File? = null
    private var timeshiftActive by mutableStateOf(false)
    private var playingBuffer = false
    private var pausedAt = 0L
    private var timeshiftDelay by mutableLongStateOf(0L)
    private var switchingSource = false
    private val isTv by lazy { DeviceInfo.isTv(this) }
    private var videoScale by mutableStateOf(VideoScale.FIT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Zurueck: sind die Leisten eingeblendet, erst diese ausblenden – erst danach den Player schliessen
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (showChannels) showChannels = false
                else if (nextCountdown != null) cancelNext()
                else if (showOverlay || playerView?.isControllerFullyVisible == true) hideOverlay() else closePlayer()
            }
        })
        // Immer nur EIN Player: ein evtl. noch laufender (z.B. im Mini-Fenster) wird beendet
        active?.get()?.takeIf { it !== this }?.let { old ->
            old.stopPlayback()
            old.finish()
        }
        active = java.lang.ref.WeakReference(this)
        VlcPlayerActivity.closeActive()
        if (Build.VERSION.SDK_INT >= 26) pipReceiver = Pip.register(this) { onPipCommand(it) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Vollbild inkl. Kamera-Aussparung: Video sitzt mittig, kein schwarzer Rand auf der Kameraseite
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // Online: ueber OkHttp (VPN-Kill-Switch + User-Agent). Lokale Dateien: direkt.
        // Eigene, kuerzere Wartezeiten fuer die Wiedergabe: eine nach laengerer Pause eingeschlafene Verbindung
        // (Router/Anbieter haben sie still beendet) wird nach 20 s statt 60 s erkannt und neu aufgebaut
        // (nicht kuerzer: manche Live-Sender liefern bei Last kurz keine Daten).
        val playerHttp = container.http.newBuilder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            // Datenrate mitzaehlen (Stoerungs-Analyse: liefert der Anbieter genug?)
            .addNetworkInterceptor(com.poweriptv.app.diag.StreamMeter.interceptor())
            .build()
        val dataSourceFactory = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(playerHttp))
        // Decoder-Fallback: schlaegt der Hardware-Decoder fehl, wird ein anderer versucht
        // Eigener Audio-Pfad: hoert fuer die automatische Vorspann-Erkennung mit (Ton bleibt unveraendert)
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink {
                val sink = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(introFp))
                    .build()
                // Dolby-Ton (AC3/E-AC3) mit nur 1-2 Kanaelen NICHT unveraendert an Fernseher/HDMI weiterreichen, sondern
                // selbst umwandeln: viele Fernseher bleiben bei Mono-AC3 stumm (z.B. "Zwei wie Pech und Schwefel" am
                // Fire TV Stick, am Handy lief es). Bei Stereo klingt das gleich; echter 5.1-Ton geht weiter durch.
                return object : androidx.media3.exoplayer.audio.ForwardingAudioSink(sink) {
                    private fun lowChannelDolby(f: androidx.media3.common.Format) =
                        (f.sampleMimeType == MimeTypes.AUDIO_AC3 || f.sampleMimeType == MimeTypes.AUDIO_E_AC3 ||
                            f.sampleMimeType == MimeTypes.AUDIO_E_AC3_JOC) && f.channelCount in 1..2
                    override fun supportsFormat(format: androidx.media3.common.Format) =
                        if (lowChannelDolby(format)) false else super.supportsFormat(format)
                    override fun getFormatSupport(format: androidx.media3.common.Format) =
                        if (lowChannelDolby(format)) androidx.media3.exoplayer.audio.AudioSink.SINK_FORMAT_UNSUPPORTED else super.getFormatSupport(format)
                }
            }
        }.setEnableDecoderFallback(true)
            // FFmpeg-Erweiterung als Reserve: Formate, die das Geraet nicht selbst kann (AC3/DTS-Ton, MPEG-2-Bild),
            // spielt der Standard-Player damit trotzdem – statt in den langsameren VLC-Player zu wechseln
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            // Puffer: bis 60 s vorladen, Start nach 2,5 s, nach einem Aussetzer mit 6 s Vorrat weiter – aber nie mehr
            // Speicher als das Geraet verkraftet: bei FHD-Sendern (10-25 Mbit/s) waeren 60 s bis zu 190 MB, das liess
            // den Fire TV Stick abstuerzen (OutOfMemory). Obergrenze: 1/5 des App-Speichers, 24-96 MB.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 60_000, 2_500, 6_000)
                    .setTargetBufferBytes((Runtime.getRuntime().maxMemory() / 5).coerceIn(24L shl 20, 96L shl 20).toInt())
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build(),
            )
            // Spulen zum naechsten Schluesselbild: viel schneller ueber das Internet (kein Nachladen bis zur exakten Stelle)
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        // Bildschaerfe (Einstellungen → Bild): dezenter GPU-Filter, v.a. fuer SD-Sender
        PlaybackTuning.sharpenAmount(container).takeIf { it > 0f }?.let { amount ->
            runCatching { player.setVideoEffects(listOf(SharpenEffect(amount))); sharpenOn = true }
        }
        player.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                com.poweriptv.app.util.DiagLog.log("Player", "Fehler ${e.errorCodeName}: ${e.message}${e.cause?.let { c -> " / ${c.javaClass.simpleName}: ${c.message}" } ?: ""}")
                // Stoerungs-Analyse: woran lag der Abbruch? (Decoder/Speicher = App/Geraet, sonst Netz/Anbieter pruefen)
                val appSide = e.errorCode in listOf(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES) ||
                    e.cause is OutOfMemoryError || e.cause?.cause is OutOfMemoryError || (e.message ?: "").contains("OutOfMemory")
                reportStoerung("Abbruch", "${e.errorCodeName}: ${e.message ?: ""}${e.cause?.let { c -> " / ${c.javaClass.simpleName}: ${c.message}" } ?: ""}", appSide)
                // Schaerfe-Filter laeuft auf diesem Geraet nicht -> ohne Filter weiter
                if (sharpenOn && (e.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                        e.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED)) {
                    sharpenOn = false
                    runCatching { player.setVideoEffects(emptyList()) }
                    toast = "Bildschärfe ist auf diesem Gerät nicht möglich – Wiedergabe ohne Filter"
                    lifecycleScope.launch { delay(300); play(container.playIndex) }
                    return
                }
                // Film bricht ab, waehrend die Spul-Vorschau lief -> Anbieter erlaubt keine 2. Verbindung
                if (scrubPreview?.recentlyUsed() == true && scrubPreview?.exclusive == false && container.settings.scrubPreviewEnum() == ScrubPreviewMode.AUTO) {
                    // Ab jetzt Ein-Verbindungs-Modus: Vorschau bleibt, der Film haelt beim Spulen nur kurz an
                    container.settings.setScrubBlocked(true)
                    scrubPreview?.release(); scrubPreview = ScrubPreview.create(container, current())
                    toast = "Dein Anbieter erlaubt nur 1 Verbindung – Vorschau beim Spulen pausiert den Film jetzt kurz"
                    lifecycleScope.launch { delay(1500); play(container.playIndex) }
                    return
                }
                if (e.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    e.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    e.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                ) {
                    if (switchToVlc(reason = "Decoder-Fehler ${e.errorCodeName}")) return
                }
                val cause = generateSequence(e as Throwable) { it.cause }.firstOrNull { it is VpnRequiredException }
                // Netzwerk-Aussetzer: automatisch neu verbinden (Live: an den aktuellen Live-Punkt, Filme: gleiche Stelle)
                val behindLive = e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
                val network = e.errorCode in 2000..2999 || behindLive
                // Live-Stream kaputt geliefert (Format/Parser) -> anderes Format/Ausweich-Sender lohnen sich auch hier
                val liveBroken = current()?.live == true && e.errorCode in 3000..3999
                // Interner Haenger des Standard-Players (Decoder/Bildausgabe reagiert nicht mehr) -> frischer Player;
                // passiert es beim selben Sender erneut, uebernimmt VLC (laeuft bei wackeligen Live-Streams robuster)
                // Live-Sender haengt sich intern auf -> zuerst auf einen Ausweich-Sender gleichen Namens
                if (e.errorCode == PlaybackException.ERROR_CODE_TIMEOUT && cause == null && current()?.live == true &&
                    !watchingRecording && !timeshiftActive && !timeoutBackupTried) {
                    timeoutBackupTried = true
                    tryBackup("brach ab (Player hing)") { lifecycleScope.launch { delay(300); play(container.playIndex) } }
                    return
                }
                if (e.errorCode == PlaybackException.ERROR_CODE_TIMEOUT && cause == null) {
                    val url = current()?.url
                    val now = System.currentTimeMillis()
                    if (url != null && lastTimeoutUrl == url && now - lastTimeoutAt < 10 * 60_000L) {
                        lastTimeoutUrl = null
                        if (switchToVlc(force = true, reason = "Standard-Player hing zweimal")) return
                    }
                    lastTimeoutUrl = url; lastTimeoutAt = now
                    toast = "Player hing – wird neu gestartet …"
                    lifecycleScope.launch { delay(600); recreate() }
                    return
                }
                if (cause == null && (network || liveBroken)) {
                    if (liveBroken) while (rescue.attempts < 2) rescue.next()  // gleich zu Format/Ausweich-Sender
                    if (applyRescue(rescue.next(), behindLive)) return
                }
                if (cause == null && (network || liveBroken)) {
                    // Alle Verbindungen belegt? Dann klarer Hinweis statt allgemeinem Fehler
                    lifecycleScope.launch { StreamRescue.connectionsFullMessage(container)?.let { error = it } }
                }
                error = cause?.message ?: "Wiedergabe fehlgeschlagen: ${e.errorCodeName}"
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    error = null; rescue.recovered(); timeoutBackupTried = false
                    if (!exoReadyLogged) { exoReadyLogged = true; com.poweriptv.app.util.DiagLog.log("Player", "Bereit nach ${System.currentTimeMillis() - exoStartedAt} ms") }
                    // Ende eines Nachladens: wie lange stand das Bild?
                    if (rebufSince > 0) {
                        val ms = System.currentTimeMillis() - rebufSince
                        rebufSince = 0L
                        if (ms >= 1000) com.poweriptv.app.util.DiagLog.log("Player", "Läuft weiter nach ${ms / 1000} s Nachladen (Nr. $rebufCount)")
                        current()?.takeIf { it.live && ms >= 2000 }?.let { if (rescue.noteHiccup(it.url, ms)) tryBackup("hakt immer wieder") }
                    }
                }
                // Nachladen waehrend der Wiedergabe = Daten kommen nicht schnell genug (Netz/Anbieter)
                if (state == Player.STATE_BUFFERING && exoReadyLogged && rebufSince == 0L) {
                    rebufSince = System.currentTimeMillis(); rebufCount++
                }
                // Aufnahme ist zu Ende -> wieder normal live schauen
                if (state == Player.STATE_ENDED && current()?.live == true && watchingRecording) { play(container.playIndex); return }
                if (state == Player.STATE_ENDED && current()?.live != true) {
                    current()?.let { container.resume.markWatched(it.url, true) } // zu Ende gesehen
                    if (hasNext() && !nextCancelled) next()
                }
            }

            override fun onRenderedFirstFrame() { firstFrameAt = System.currentTimeMillis(); applyAspect() }
            override fun onIsPlayingChanged(isPlaying: Boolean) = updatePip()
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                updatePip()
                // Bildformat-Wechsel mitten im Stream merken (fuer die Stoerungs-Analyse)
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val now = "${videoSize.width}x${videoSize.height}"
                    if (lastVideoSize != null && lastVideoSize != now) {
                        sizeChange = "$lastVideoSize → $now"; sizeChangeAt = System.currentTimeMillis()
                        com.poweriptv.app.util.DiagLog.log("Player", "Bildformat des Senders gewechselt: $sizeChange")
                    }
                    lastVideoSize = now
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!tracksLogged && !tracks.isEmpty) {
                    tracksLogged = true
                    val desc = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }.flatMap { g ->
                        (0 until g.length).map { i ->
                            val f = g.getTrackFormat(i)
                            val kind = if (g.type == C.TRACK_TYPE_VIDEO) "Bild" else "Ton"
                            val res = if (f.width > 0) " ${f.width}x${f.height}" else ""
                            "$kind ${f.sampleMimeType?.substringAfter('/') ?: f.codecs ?: "?"}$res${if (g.isTrackSupported(i)) "" else " (nicht unterstützt)"}"
                        }
                    }
                    com.poweriptv.app.util.DiagLog.log("Player", "Spuren: ${desc.joinToString(", ")}")
                }
                panelTick++ // Einstellungsleiste/Untertitel-Knopf zeigen die neue Auswahl
                matchFrameRate()
                // Videospur vorhanden, aber kein Decoder dafuer (z.B. MPEG-2) -> nur Ton, kein Bild
                val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                val unsupported = video.isNotEmpty() && video.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }
                // Bild ohne Ton/Ton ohne Bild will niemand -> auch bei fest eingestelltem Standard-Player auf VLC
                if (unsupported && !switchToVlc(force = true, reason = "Videoformat nicht unterstützt")) {
                    toast = "Videoformat wird von diesem Geraet nicht unterstuetzt – in den Einstellungen \"VLC\" waehlen"
                    return
                }
                // Tonspuren vorhanden, aber keine abspielbar (z.B. DTS/TrueHD auf vielen Handys/Tablets) -> Bild ohne Ton.
                // VLC dekodiert diese Formate selbst -> automatisch dorthin wechseln (Tonspur bleibt waehlbar).
                val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                val noAudio = audio.isNotEmpty() && audio.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }
                // Bild ohne Ton will niemand -> auch bei fest eingestelltem Standard-Player auf VLC wechseln
                if (noAudio && !switchToVlc(force = true, reason = "Tonformat nicht abspielbar (${audioCodecs(audio)})")) {
                    toast = "Tonformat (${audioCodecs(audio)}) kann der Standard-Player hier nicht abspielen"
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (switchingSource || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
                if (watchingRecording) return // Pause = Aufnahmedatei pausieren, kein extra Puffer noetig
                if (current()?.live != true) return
                if (!playWhenReady && !timeshiftActive) startTimeshift()
                else if (playWhenReady && timeshiftActive && !playingBuffer) playTimeshiftBuffer()
            }
        })

        videoScale = container.settings.videoScaleEnum()
        play(container.playIndex)
        lifecycleScope.launch { while (true) { delay(1000); runCatching { liveWatchdog() } } }

        setContent {
            PowerTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                // Steuerung ueber die App-Warteschlange: ⏮/⏭ = Sender bzw. Folge wechseln
                                player = controlPlayer
                                keepScreenOn = true
                                setShowSubtitleButton(false) // Untertitel jetzt unten in der Knopfleiste
                                // Eigenes Zahnrad von media3 (Tempo/Audio) ausblenden – ersetzt durch die Knopfleiste unten
                                findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = View.GONE
                                resizeMode = resizeModeFor(videoScale)
                                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                                    showOverlay = v == View.VISIBLE
                                    if (v != View.VISIBLE) zapInfo = false
                                    findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = View.GONE
                                    applyLiveChrome()
                                })
                                controllerShowTimeoutMs = 0 // Ausblenden steuert die App selbst (s. hideOverlay)
                                // 10-s-Pfeile nur bei Filmen/Serien (Live-TV ist nicht spulbar)
                                setShowRewindButton(current()?.live != true)
                                setShowFastForwardButton(current()?.live != true)
                                isFocusable = true
                                // Doppeltipp rechts/links = 10 s vor/zurueck, einfacher Tipp = Steuerung ein/aus.
                                // Tipps auf die Steuerungsknoepfe gehen weiterhin an die Knoepfe.
                                val detector = android.view.GestureDetector(ctx, object : android.view.GestureDetector.SimpleOnGestureListener() {
                                    override fun onDown(e: android.view.MotionEvent): Boolean {
                                        lastInteraction = System.currentTimeMillis()
                                        return true
                                    }
                                    override fun onSingleTapConfirmed(e: android.view.MotionEvent): Boolean {
                                        if (isControllerFullyVisible) hideController() else showController()
                                        return true
                                    }
                                    override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                                        if (current()?.live == true) return false
                                        if (e.x > width / 2f) seekBy(10_000) else seekBy(-10_000)
                                        return true
                                    }
                                })
                                // Zwei Finger auseinander = Vollbild (Bildschirm fuellen), zusammen = Original – wie bei Netflix/YouTube
                                var pinch = 1f
                                val scaler = android.view.ScaleGestureDetector(ctx, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                                    override fun onScaleBegin(d: android.view.ScaleGestureDetector): Boolean { pinch = 1f; return true }
                                    override fun onScale(d: android.view.ScaleGestureDetector): Boolean { pinch *= d.scaleFactor; return true }
                                    override fun onScaleEnd(d: android.view.ScaleGestureDetector) {
                                        val full = videoScale == VideoScale.ZOOM || videoScale == VideoScale.FILL
                                        if (pinch > 1.12f && !full) toggleFullscreen(true)
                                        else if (pinch < 0.89f && full) toggleFullscreen(false)
                                    }
                                })
                                // Kein performClick(): PlayerView wuerde die Leiste dabei zusaetzlich ein/aus schalten
                                controllerHideOnTouch = false
                                @Suppress("ClickableViewAccessibility")
                                setOnTouchListener { _, e ->
                                    scaler.onTouchEvent(e)
                                    if (!scaler.isInProgress && e.pointerCount < 2) detector.onTouchEvent(e)
                                    true
                                }
                                // Thumbnail-Scrubbing: beim Ziehen auf dem Zeitstrahl Vorschaubild zeigen
                                findViewById<androidx.media3.ui.DefaultTimeBar>(androidx.media3.ui.R.id.exo_progress)
                                    ?.addListener(object : androidx.media3.ui.TimeBar.OnScrubListener {
                                        override fun onScrubStart(timeBar: androidx.media3.ui.TimeBar, position: Long) = onScrub(position)
                                        override fun onScrubMove(timeBar: androidx.media3.ui.TimeBar, position: Long) = onScrub(position)
                                        override fun onScrubStop(timeBar: androidx.media3.ui.TimeBar, position: Long, canceled: Boolean) {
                                            scrubPos = null
                                            endScrub(if (canceled) null else position)
                                        }
                                    })
                                playerView = this
                                // ⏮/⏭ direkt an die App-Warteschlange (Sender bzw. Folge wechseln) – unabhaengig vom Player-Zustand
                                findViewById<View>(androidx.media3.ui.R.id.exo_prev)?.setOnClickListener { lastInteraction = System.currentTimeMillis(); if (container.playQueue.size > 1) previous() }
                                findViewById<View>(androidx.media3.ui.R.id.exo_next)?.setOnClickListener { lastInteraction = System.currentTimeMillis(); if (container.playQueue.size > 1) next() }
                                // Nach PlayerView registriert -> setzt feste Formate nach jeder Videogroessen-Aenderung erneut
                                this@PlayerActivity.player.addListener(object : Player.Listener {
                                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) = applyAspect()
                                })
                                applyAspect()
                                applySubtitleStyle()
                            }
                        },
                        update = { it.resizeMode = resizeModeFor(videoScale) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Leiste 5 s nach der letzten Bedienung ausblenden (ausser bei Pause/Fehler/Dialog)
                    // Leiste 5 s nach der letzten Bedienung ausblenden – einzige Stelle, die das steuert.
                    // Laeuft als Schleife, damit sie auch nach Puffern/Haengern sicher verschwindet.
                    LaunchedEffect(showOverlay) {
                        while (showOverlay) {
                            delay(500)
                            val idle = System.currentTimeMillis() - lastInteraction > 5000
                            val busy = !player.playWhenReady || error != null || showRecordDialog || showFormatDialog || scrubPos != null || castDialogOpen || showSendDialog
                            if (idle && !busy) hideOverlay()
                        }
                    }
                    if (showOverlay && !inPip) TopOverlay()
                    val liveBar = liveInfoMode()
                    LaunchedEffect(liveBar) { applyLiveChrome() }
                    if (showOverlay && liveBar && !inPip) {
                        // Live-TV: links Helligkeit, rechts Lautstaerke (nicht bei offener Senderliste),
                        // unten Sender-Infos + Mehrfachbildschirm/Format/Senderliste
                        if (!container.isTvDevice && !showChannels) PlayerSideLevels(this@PlayerActivity, Modifier.padding(top = 72.dp, bottom = 16.dp))
                        LiveInfoBar(
                            logo = current()?.item?.logo,
                            epg = epg,
                            formatLabel = videoScale.short,
                            onChannels = { showChannels = true },
                            onFormat = { dialogSection = PlayerSection.FORMAT; showFormatDialog = true; lastInteraction = System.currentTimeMillis() },
                            onMultiScreen = { startActivity(android.content.Intent(this@PlayerActivity, MultiViewActivity::class.java)) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            sideInset = if (container.isTvDevice) 0.dp else 80.dp,
                        )
                    } else if (showOverlay && !inPip) {
                        // Wie gewuenscht: links Helligkeit, rechts Lautstaerke (Handy/Tablet) ...
                        if (!container.isTvDevice && !showChannels) PlayerSideLevels(this@PlayerActivity, Modifier.padding(top = 72.dp, bottom = 120.dp))
                        // ... und unten Seitenverhaeltnis – Geschwindigkeit – Untertitel
                        val live = current()?.live == true || timeshiftActive
                        PlayerQuickBar(
                            formatLabel = videoScale.short,
                            speedLabel = if (live) null else player.playbackParameters.speed.let { if (it == 1f) "1×" else "${it.toString().removeSuffix(".0")}×" },
                            subtitleLabel = trackOptions(C.TRACK_TYPE_TEXT).firstOrNull { it.selected && it.key != OFF_KEY }?.label ?: "Aus",
                            onSection = { dialogSection = it; showFormatDialog = true; lastInteraction = System.currentTimeMillis() },
                            onSubtitleToggle = { toggleSubtitles(); panelTick++; lastInteraction = System.currentTimeMillis() },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                        )
                    }
                    scrubPos?.let { pos ->
                        val dur = player.duration.takeIf { it > 0 } ?: return@let
                        val p = scrubPreview
                        val frame = p?.frame?.collectAsState()?.value
                        ScrubPreviewBubble(frame, formatTime(pos), pos.toFloat() / dur, 110.dp, showImage = p != null)
                    }
                    CastingBar(
                        container,
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
                        onStop = { withSwitch { player.play() } }, // zurueck aufs Handy
                    )
                    if (numberInput.isNotEmpty()) {
                        Text(
                            numberInput, color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopEnd).padding(32.dp)
                                .clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(16.dp),
                        )
                    }
                    toast?.let { msg ->
                        LaunchedEffect(msg) { delay(2500); toast = null }
                        Text(
                            msg, color = Color.White,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp)
                                .clip(RoundedCornerShape(10.dp)).background(Color(0xCC000000)).padding(12.dp),
                        )
                    }
                    error?.let { msg ->
                        Column(
                            Modifier.align(Alignment.Center).padding(24.dp)
                                .clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000)).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(msg, color = Color.White)
                            blockedRec?.let { rec ->
                                Button(
                                    modifier = Modifier.tvFocus(RoundedCornerShape(50), 1.06f),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Danger),
                                    onClick = {
                                        container.recordings.stop(rec.id)
                                        blockedRec = null
                                        error = null
                                        toast = "Aufnahme gestoppt und gespeichert"
                                        // Verbindung der Aufnahme freigeben lassen, dann diesen Sender starten
                                        lifecycleScope.launch { delay(1500); play(container.playIndex) }
                                    },
                                ) { Text("■ Aufnahme stoppen & diesen Sender schauen") }
                                val idx = container.playQueue.indexOfFirst { it.url == rec.url }
                                if (idx >= 0) OutlinedButton(modifier = Modifier.tvFocus(RoundedCornerShape(50), 1.06f), onClick = { play(idx) }) {
                                    Text("Zurueck zu ${rec.channelName}", color = Color.White)
                                }
                            }
                            if (blockedRec == null) Button(modifier = Modifier.tvFocus(RoundedCornerShape(50), 1.06f), onClick = { play(container.playIndex) }) { Text("Erneut versuchen") }
                        }
                    }
                    if (showChannels) ChannelListPanel(
                        container, container.playQueue, container.playIndex,
                        onSelect = { showChannels = false; if (it != container.playIndex) play(it) },
                        onDismiss = { showChannels = false },
                        onRefreshEpg = { refreshEpg(force = true) },
                        epgLoading = epgLoading,
                    )
                    FormatBadge(formatBadge) { formatBadge = null }
                    nextCountdown?.let { sec -> NextEpisodeCard(nextTitle(), sec, onPlay = { next() }, onCancel = { cancelNext() }) }
                    if (showSkipIntro && nextCountdown == null) SkipIntroButton { skipIntro() }
                    LaunchedEffect(Unit) {
                        while (true) {
                            delay(500)
                            checkNoPicture()
                            checkNoAudio()
                            if (introDetector.active) {
                                val p = player.currentPosition
                                val d = player.duration
                                // Abspann-Erkennung startet, sobald die Laenge der Folge bekannt ist (letzte 8 Minuten)
                                if (!creditsStarted && d > 0) startCreditsLearning(d)
                                val inCredits = creditsDetector.active && p >= creditsDetector.baseMs - 5_000
                                introFp.enabled = p < com.poweriptv.app.intro.IntroDetector.WINDOW_MS + 5_000 || inCredits
                                val values = ArrayList<Long>()
                                while (true) values += introFp.output.poll() ?: break
                                introDetector.feed(values, introFp, p)
                                if (creditsDetector.active) creditsDetector.feed(values, introFp, p)
                            }
                            if (!watchingRecording && !timeshiftActive) updateEpisodeFlow(player.currentPosition, player.duration, player.isPlaying)
                            trackResume()
                            watchStoerung()
                            checkSleep()
                        }
                    }
                    if (showSendDialog) current()?.let { e ->
                        SendToDeviceDialog(
                            container, e,
                            position = { player.currentPosition }, duration = { player.duration },
                            onSent = { name -> showSendDialog = false; sentToDevice(name) },
                            onDismiss = { showSendDialog = false },
                        )
                    }
                    // Zahnrad: Einstellungsleiste rechts (Video, Audio, Untertitel, Untertitel-Stil, Sleep-Timer)
                    @Suppress("UNUSED_VARIABLE") val tick = panelTick // nach jeder Auswahl neu zeichnen
                    if (showFormatDialog && dialogSection == PlayerSection.MAIN) PlayerSettingsPanel(
                        video = trackOptions(C.TRACK_TYPE_VIDEO),
                        audio = trackOptions(C.TRACK_TYPE_AUDIO),
                        subtitles = trackOptions(C.TRACK_TYPE_TEXT),
                        onVideo = { selectTrack(C.TRACK_TYPE_VIDEO, it); panelTick++ },
                        onAudio = { selectTrack(C.TRACK_TYPE_AUDIO, it); panelTick++ },
                        onSubtitle = { selectTrack(C.TRACK_TYPE_TEXT, it); panelTick++ },
                        subtitleSize = container.settings.subtitleSize.value,
                        onSubtitleSize = { container.settings.setSubtitleSize(it); applySubtitleStyle(); panelTick++ },
                        subtitleBackground = container.settings.subtitleBackground.value,
                        onSubtitleBackground = { container.settings.setSubtitleBackground(it); applySubtitleStyle(); panelTick++ },
                        sleepMinutes = sleepMinutesLeft(),
                        onSleep = { setSleep(it); panelTick++ },
                        onDismiss = { showFormatDialog = false; lastInteraction = System.currentTimeMillis() },
                    )
                    else if (showFormatDialog) PlayerSettingsDialog(
                        audio = trackOptions(C.TRACK_TYPE_AUDIO),
                        subtitles = trackOptions(C.TRACK_TYPE_TEXT),
                        format = videoScale,
                        onAudio = { selectTrack(C.TRACK_TYPE_AUDIO, it) },
                        onSubtitle = { selectTrack(C.TRACK_TYPE_TEXT, it) },
                        onFormat = { changeVideoScale(it) },
                        onDismiss = { showFormatDialog = false; lastInteraction = System.currentTimeMillis() },
                        speed = if (current()?.live == true || timeshiftActive) null else player.playbackParameters.speed,
                        onSpeed = { player.setPlaybackSpeed(it); toast = "Geschwindigkeit: ${it.toString().removeSuffix(".0")}×" },
                        sleepMinutes = sleepMinutesLeft(),
                        onSleep = { setSleep(it) },
                        subtitleSize = container.settings.subtitleSize.value,
                        onSubtitleSize = { container.settings.setSubtitleSize(it); applySubtitleStyle() },
                        subtitleBackground = container.settings.subtitleBackground.value,
                        onSubtitleBackground = { container.settings.setSubtitleBackground(it); applySubtitleStyle() },
                        section = dialogSection,
                    )
                    if (showRecordDialog) RecordDialog(
                        container, current(),
                        onMessage = { toast = it },
                        onStarted = { switchToRecordingSoon() },
                        onDismiss = { showRecordDialog = false },
                    )
                }
            }
        }
    }

    @Composable
    private fun TopOverlay() {
        val entry = current()
        LaunchedEffect(title) {
            epg = emptyList()
            val item = entry?.item
            if (entry?.live == true && item != null) {
                // Erst den vollen XMLTV-EPG, sonst Kurz-EPG vom Server; danach im Hintergrund auffrischen
                epg = LiveEpg.quick(container, item)
                refreshEpg(force = false)
            }
        }
        Column(Modifier.fillMaxWidth().onFocusChanged { gearHasFocus = it.hasFocus }.background(Color(0x99000000)).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Zurueck zur Uebersicht
                IconButton(modifier = Modifier.tvFocus(CircleShape, 1.15f), onClick = { closePlayer() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurueck zur Uebersicht", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Welcher Player laeuft (klein, fuer Rueckmeldungen)
                    Text("Player: Standard (ExoPlayer)", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
                }
                if (timeshiftActive) {
                    Text(
                        if (playingBuffer) "⏱ -${formatDelay(timeshiftDelay)}" else "⏸ Pausiert (Puffer laeuft)",
                        color = BrandCyan, style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(modifier = Modifier.tvFocus(RoundedCornerShape(50), 1.06f), onClick = { goLive() }) { Text("LIVE", color = Danger, fontWeight = FontWeight.Bold) }
                }
                if (entry?.live == true) {
                    if (!liveInfoMode()) IconButton(modifier = Modifier.tvFocus(CircleShape), onClick = { showChannels = true }) {
                        Icon(Icons.Filled.FormatListBulleted, "Senderliste", tint = Color.White)
                    }
                    IconButton(modifier = Modifier.tvFocus(CircleShape), onClick = { zapBack() }) {
                        Icon(Icons.Filled.SwapHoriz, "Letzter Sender", tint = Color.White)
                    }
                }
                if (entry?.item != null) {
                    val favs by container.favorites.favorites.collectAsState()
                    val isFav = favs.any { it.key == entry?.item!!.key }
                    IconButton(modifier = Modifier.tvFocus(CircleShape), onClick = { com.poweriptv.app.ui.components.toggleFavorite(this@PlayerActivity, container, entry?.item!!) }) {
                        Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorit", tint = if (isFav) Color(0xFFFF5370) else Color.White)
                    }
                }
                CastButton(
                    container, entry, entry?.item?.logo, tint = Color.White,
                    onCasting = { withSwitch { player.pause() } }, // lokal pausieren, laeuft jetzt auf dem TV
                    onOpenChange = { castDialogOpen = it; if (it) lastInteraction = System.currentTimeMillis() },
                    // Portiva Link: auch hier die Portiva-Geraete (TV-Stick, Tablet, PC) anbieten
                    link = if (canSendToDevice(entry) && !watchingRecording) com.poweriptv.app.ui.components.PortivaLinkTarget(
                        position = { player.currentPosition }, duration = { player.duration },
                        onSent = { name -> sentToDevice(name) },
                    ) else null,
                )
                // Portiva Link: auf einem anderen Portiva-Geraet (TV-Stick, Tablet, PC) weiterschauen
                if (canSendToDevice(entry) && !watchingRecording) {
                    IconButton(modifier = Modifier.tvFocus(CircleShape, 1.15f), onClick = { showSendDialog = true }) {
                        Icon(com.poweriptv.app.ui.components.PortivaLinkIcon.vector, "PowerIPTV Link – an Gerät senden", tint = Color.Unspecified, modifier = Modifier.size(32.dp))
                    }
                }
                // Vollbild: Bild fuellt den ganzen Bildschirm (Raender werden abgeschnitten) <-> Original
                if (!container.isTvDevice) {
                    val full = videoScale == VideoScale.ZOOM || videoScale == VideoScale.FILL
                    IconButton(modifier = Modifier.tvFocus(CircleShape, 1.15f), onClick = { toggleFullscreen() }) {
                        Icon(if (full) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            if (full) "Vollbild aus (Original)" else "Vollbild (Bildschirm füllen)", tint = Color.White)
                    }
                }
                IconButton(modifier = Modifier.focusRequester(gearFocus).tvFocus(CircleShape, 1.15f), onClick = { dialogSection = PlayerSection.MAIN; showFormatDialog = true }) {
                    Icon(Icons.Filled.Settings, "Einstellungen (Tonspur, Sleep-Timer)", tint = Color.White)
                }
                if (entry?.live == true) {
                    IconButton(modifier = Modifier.tvFocus(CircleShape, 1.15f), onClick = { showRecordDialog = true }) {
                        Icon(Icons.Filled.FiberManualRecord, "Aufnehmen", tint = Danger)
                    }
                }
            }
            val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY)
            if (!liveInfoMode()) epg.take(2).forEachIndexed { i, e ->
                Text(
                    (if (i == 0) "Jetzt: " else "Danach: ") + "${fmt.format(Date(e.start))} ${e.title}",
                    color = Color.White.copy(alpha = if (i == 0) 0.95f else 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
    }

    /** Live-Sender (ohne Zeitversatz/Aufnahme): unten Sender-Infoleiste statt Zeitleiste. */
    private fun liveInfoMode() = current()?.live == true && !timeshiftActive && !watchingRecording

    /** Zeitleiste von media3 bei Live-TV ausblenden – dort sitzt jetzt die Sender-Infoleiste. */
    private fun applyLiveChrome() {
        val v = if (liveInfoMode()) View.GONE else View.VISIBLE
        playerView?.findViewById<View>(androidx.media3.ui.R.id.exo_bottom_bar)?.visibility = v
        playerView?.findViewById<View>(androidx.media3.ui.R.id.exo_progress)?.visibility = v
        // Nach dem Umschalten nur Sender-Infos zeigen (keine Pause/Vor/Zurueck-Knoepfe) – Hoch/Runter schaltet weiter,
        // erst OK holt die Bedienknoepfe
        playerView?.findViewById<View>(androidx.media3.ui.R.id.exo_center_controls)?.visibility =
            if (zapInfo && current()?.live == true) View.INVISIBLE else View.VISIBLE
    }

    private var epgLoading by mutableStateOf(false)

    /** Jetzt/Weiter auffrischen; force = Programmfuehrer neu vom Anbieter laden ("EPG aktualisieren"). */
    private fun refreshEpg(force: Boolean) {
        val entry = current() ?: return
        val item = entry.item ?: return
        if (!entry.live || epgLoading) return
        lastInteraction = System.currentTimeMillis()
        if (force) { epgLoading = true; toast = "EPG wird aktualisiert …" }
        lifecycleScope.launch {
            val list = LiveEpg.refresh(container, item, force)
            if (current()?.url == entry.url && (force || list.isNotEmpty())) epg = list
            if (force) { epgLoading = false; toast = if (list.isEmpty()) "Für diesen Sender liefert der Anbieter kein Programm" else "EPG aktualisiert" }
        }
    }

    private fun formatDelay(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    /**
     * Wechsel auf den VLC-Player (nur im Modus "Automatisch"). Der Stream wird gemerkt,
     * damit er beim naechsten Mal direkt mit VLC startet.
     */
    private var switchedToVlc = false
    /** Automatische Neuverbindungen bei Netzwerk-Aussetzern (wird bei laufendem Bild zurueckgesetzt). */
    private val rescue by lazy { StreamRescue(container) }
    private var rescuing = false

    // ---------- Mobile Daten / Schaerfe ----------
    private var sharpenOn = false
    /** Leiste wurde nur durch das Umschalten eingeblendet (noch nicht bedient). */
    private var zapInfo = false
        set(value) { field = value; applyLiveChrome() }

    /**
     * Naechster Schritt der Rettungsleiter (neu verbinden, anderes Format, Ausweich-Sender).
     * false = aufgeben (Fehler anzeigen).
     */
    private fun applyRescue(step: StreamRescue.Step, behindLive: Boolean = false): Boolean = when (step) {
        is StreamRescue.Step.Reconnect -> {
            toast = StreamRescue.message(step)
            lifecycleScope.launch {
                // Haengt der Player ohne Fehler (Zustand "laeuft"), wirkt prepare() nicht -> erst anhalten, dann neu laden
                if (player.playbackState != Player.STATE_IDLE) withSwitch { player.stop() }
                delay(1500)
                if (behindLive || current()?.live == true) player.seekToDefaultPosition()
                player.prepare(); player.play()
            }
            true
        }
        is StreamRescue.Step.Format, is StreamRescue.Step.Backup -> {
            toast = StreamRescue.message(step)
            val idx = if (step is StreamRescue.Step.Backup) step.index else container.playIndex
            lifecycleScope.launch { delay(800); rescuing = true; try { play(idx) } finally { rescuing = false } }
            true
        }
        StreamRescue.Step.GiveUp -> false
    }

    /**
     * Haenger-Waechter fuer Live TV (alle 2 s): Kommt die Wiedergabe 12 s nicht voran – Position steht, oder der Ton
     * laeuft weiter, aber es kommen keine neuen Bilder –, wird automatisch neu verbunden (Rettungsleiter).
     * Erkennt auch Haenger, bei denen der Player weder puffert noch einen Fehler meldet.
     */
    private var backupTriedThisStall = false
    private var wdBuffered = false
    private var backupBusy = false
    private fun now0() = System.currentTimeMillis()

    /** Auf einen Ausweich-Sender gleichen Namens wechseln (z.B. "Sport 1 HD" -> "Sport 1 FHD"), falls es einen gibt. */
    private var timeoutBackupTried = false
    private fun tryBackup(why: String, onNone: (() -> Unit)? = null) {
        if (backupBusy || current()?.live != true || watchingRecording || timeshiftActive) { onNone?.invoke(); return }
        backupBusy = true
        lifecycleScope.launch {
            try {
                val from = current()?.title.orEmpty()
                val idx = rescue.findBackup()
                if (idx == null) { com.poweriptv.app.util.DiagLog.log("Player", "„$from“ $why – kein Ausweich-Sender gleichen Namens gefunden"); onNone?.invoke(); return@launch }
                val to = container.playQueue.getOrNull(idx)?.title.orEmpty()
                com.poweriptv.app.util.DiagLog.log("Player", "„$from“ $why – wechsle auf Ausweich-Sender „$to“")
                toast = StreamRules.msgBackup(to)
                rescuing = true
                try { play(idx) } finally { rescuing = false }
            } finally { backupBusy = false }
        }
    }

    private var wdPos = -1L
    private var wdFrames = -1
    private var wdStuckSince = 0L

    private fun liveWatchdog() {
        val e = current()
        val active = e?.live == true && player.playWhenReady && error == null && !watchingRecording &&
            !playingBuffer && !timeshiftActive && !switchingSource &&
            player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
        if (!active) { wdStuckSince = 0L; wdPos = -1L; wdFrames = -1; return }
        val pos = player.currentPosition
        val counters = player.videoDecoderCounters
        counters?.ensureUpdated()
        val frames = counters?.renderedOutputBufferCount ?: -1
        val video = player.videoFormat != null && frames >= 0
        // "Laeuft" nur bei echtem Fortschritt: ein eingefrorenes Bild, das alle paar Sekunden mal ein Einzelbild
        // zeigt, oder nur weiterlaufender Ton zaehlt als Stillstand (sonst setzt jedes Einzelbild die Uhr zurueck)
        val moving = wdPos >= 0 && pos - wdPos >= 400L && (!video || frames - wdFrames >= 6)
        val first = wdPos < 0
        wdPos = pos; wdFrames = frames
        val now = System.currentTimeMillis()
        if (moving || first) {
            // Lief nach einem Stillstand von selbst wieder an: Haenger zaehlen (haeufig -> Ausweich-Sender)
            if (wdStuckSince > 0L && now0() - wdStuckSince >= 4_000L && !wdBuffered) e?.let { if (rescue.noteHiccup(it.url, now0() - wdStuckSince)) tryBackup("hakt immer wieder") }
            wdStuckSince = 0L; wdBuffered = false; backupTriedThisStall = false; if (rebufSince == 0L) stallReported = false; return
        }
        // Stillstand mit "Nachladen" zaehlt schon beim Wiederanlaufen (onPlaybackStateChanged) – nicht doppelt
        if (player.playbackState == Player.STATE_BUFFERING) wdBuffered = true
        // Der Stillstand begann irgendwann seit der letzten Pruefung (vor 1 s)
        if (wdStuckSince == 0L) { wdStuckSince = now - 1_000L; return }
        // Stoerungs-Analyse: Bild/Zeit steht schon 4 s (auch ohne "Nachladen" – z.B. Bild eingefroren, Ton laeuft)
        if (!stallReported && now - wdStuckSince >= 4_000L) {
            stallReported = true
            val soundRuns = pos != wdPos || player.isPlaying
            com.poweriptv.app.util.DiagLog.log("Player", "Hänger erkannt: ${if (player.playbackState == Player.STATE_BUFFERING) "lädt nach" else if (soundRuns) "Bild steht, Ton läuft" else "Bild und Ton stehen"} (seit ${(now - wdStuckSince) / 1000} s)")
            reportStoerung(if (player.playbackState == Player.STATE_BUFFERING) "Hänger (Bild steht, lädt nach)" else "Hänger (Bild eingefroren)", null, false)
        }
        // Steht 5 s: gleich auf den Ausweich-Sender (falls es einen gibt), statt erst mehrfach neu zu verbinden
        if (!backupTriedThisStall && now - wdStuckSince >= 5_000L) { backupTriedThisStall = true; tryBackup("steht seit 5 s") }
        if (now - wdStuckSince < 12_000L) return
        backupTriedThisStall = false
        com.poweriptv.app.util.DiagLog.log("Player", "Bild stand 12 s – verbinde neu")
        wdStuckSince = 0L; wdPos = -1L; wdFrames = -1
        if (!applyRescue(rescue.next(), behindLive = true)) {
            error = "Der Sender liefert gerade kein Bild – bitte später erneut versuchen"
            lifecycleScope.launch { StreamRescue.connectionsFullMessage(container)?.let { error = it } }
        }
    }

    /** Wann das erste Bild kam (0 = noch keins) und seit wann der Ton laeuft – fuer "nur Ton, kein Bild". */
    private var firstFrameAt = 0L
    private var playingSince = 0L

    /**
     * Manche Sender (oft SD, MPEG-2) liefern im Standard-Player nur Ton: der Decoder meldet sich als
     * passend, zeigt aber nie ein Bild. Laeuft der Ton 6 s ohne ein einziges Bild -> automatisch VLC.
     */
    private fun checkNoPicture() {
        if (switchedToVlc || watchingRecording || playingBuffer) return
        val hasVideo = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        if (!player.isPlaying || !hasVideo || firstFrameAt > 0) { if (!player.isPlaying) playingSince = 0L; return }
        val now = System.currentTimeMillis()
        if (playingSince == 0L) { playingSince = now; return }
        if (now - playingSince > 6_000) {
            if (switchToVlc(force = true, reason = "kein Bild nach 6 s")) toast = "Kein Bild im Standard-Player – wechsle zu VLC …"
            else { playingSince = Long.MAX_VALUE / 2; toast = "Kein Bild – dieses Format kann der Standard-Player hier evtl. nicht (Einstellungen → Wiedergabe → Automatisch)" }
        }
    }

    /**
     * Bild laeuft, aber der Standard-Player hat GAR KEINE Tonspur gefunden (Audio-Auswahl leer) – z.B. weil die Datei
     * den Ton in einer Form enthaelt, die sein Datei-Leser nicht erkennt. Nicht abspielbare, aber erkannte Tonspuren
     * faengt onTracksChanged ab. Laeuft das Bild 4 s ohne jede Tonspur -> automatisch VLC (erkennt mehr Formate).
     */
    private var noAudioSince = 0L
    private fun checkNoAudio() {
        if (switchedToVlc || watchingRecording || playingBuffer || timeshiftActive) return
        val tracks = player.currentTracks
        val hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        val anyAudio = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }
        if (!player.isPlaying || firstFrameAt == 0L || !hasVideo || anyAudio) { noAudioSince = 0L; return }
        val now = System.currentTimeMillis()
        if (noAudioSince == 0L) { noAudioSince = now; return }
        if (now - noAudioSince > 4_000) {
            noAudioSince = Long.MAX_VALUE / 2
            if (switchToVlc(force = true, reason = "keine Tonspur gefunden")) toast = "Kein Ton im Standard-Player – wechsle zu VLC …"
            else toast = "Kein Ton – diese Datei kann der Standard-Player hier nicht (Einstellungen → Wiedergabe → VLC)"
        }
    }

    private var exoStartedAt = 0L
    private var exoReadyLogged = false
    private var rebufSince = 0L
    private var rebufCount = 0
    private var tracksLogged = false

    private fun switchToVlc(force: Boolean = false, reason: String = "", userChoice: Boolean = false): Boolean {
        if (switchedToVlc) return true
        val engine = container.settings.playerEngineEnum()
        // "Immer Standard-Player": nie selbststaendig zu VLC wechseln – nur wenn der Nutzer es selbst ausloest
        // (z.B. eine Tonspur waehlt, die nur VLC kann)
        if (engine == PlayerEngine.EXO && !userChoice) {
            com.poweriptv.app.util.DiagLog.log("Player", "Kein Wechsel zu VLC (Einstellung: immer Standard-Player): $reason")
            return false
        }
        if (!force && engine != PlayerEngine.AUTO) return false
        com.poweriptv.app.util.DiagLog.log("Player", "Wechsel zu VLC: $reason")
        switchedToVlc = true
        val entry = current() ?: return false
        // Nur diesen Stream merken (nicht die ganze Kategorie) – andere Titel bleiben im Standard-Player
        container.settings.markNeedsVlc(entry.url)
        stopPlayback()
        startActivity(Intent(this, VlcPlayerActivity::class.java).putExtra(VlcPlayerActivity.EXTRA_INFO, "Kompatibilitaetsmodus (VLC)"))
        finish()
        return true
    }

    // ---------- Spulen ----------

    /** Immer 10 s pro Tastendruck / Doppeltipp. Groessere Spruenge: Zeitleiste nutzen. */
    private val seekStep = 10_000L

    /** Position des laufenden Films/der Episode merken (Weiterschauen). */
    private fun saveResume() {
        val e = current() ?: return
        if (e.live || playingBuffer || timeshiftActive) return
        // Nach einem Haenger/Fehler meldet der Player oft keine Laenge bzw. Position 0 -> zuletzt bekannte Werte nehmen
        // (sonst wurde nichts gespeichert und der Film begann nach dem Neuverbinden wieder von vorne)
        val broken = player.playbackState == Player.STATE_IDLE || player.playerError != null
        val dur = player.duration.takeIf { it > 0 && !broken } ?: lastDur
        val pos = if (broken) lastPos else player.currentPosition
        if (dur > 0) container.resume.save(e.url, pos, dur)
    }

    // ---------- Stoerungs-Analyse (Einstellungen → Störungen) ----------
    private var normalKbps = 0
    private var normalAt = 0L
    private var lastVideoSize: String? = null
    private var sizeChange: String? = null
    private var sizeChangeAt = 0L
    private val droppedHist = ArrayDeque<Pair<Long, Int>>()
    private var stallReported = false

    /** Alle 0,5 s: normale Datenrate merken; haengt das Bild 3 s (Nachladen), pruefen lassen, woran es liegt. */
    private fun watchStoerung() {
        val now = System.currentTimeMillis()
        if (player.isPlaying && now - normalAt > 5_000) { normalAt = now; com.poweriptv.app.diag.StreamMeter.kbps(20).takeIf { it > 0 }?.let { normalKbps = it } }
        // Verworfene Bilder mitschreiben (alle ~2 s, 30 s Verlauf)
        if (droppedHist.isEmpty() || now - droppedHist.last().first >= 2_000L) {
            player.videoDecoderCounters?.let { c -> c.ensureUpdated(); droppedHist.addLast(now to c.droppedBufferCount) }
            while (droppedHist.size > 16) droppedHist.removeFirst()
        }
        if (rebufSince == 0L) { if (wdStuckSince == 0L) stallReported = false; return }
        if (!stallReported && now - rebufSince >= 3_000 && !timeshiftActive && !watchingRecording && !playingBuffer) {
            stallReported = true
            reportStoerung("Hänger (Bild steht, lädt nach)", null, false)
        }
    }

    private fun reportStoerung(kind: String, detail: String?, appSide: Boolean) {
        val e = current() ?: return
        if (e.url.startsWith("/") || watchingRecording) return // eigene Aufnahme/Download: kein Netz im Spiel
        val stall = com.poweriptv.app.diag.StreamMeter.kbps(3)
        val normal = normalKbps
        val pf = runCatching { playerFacts() }.getOrDefault(com.poweriptv.app.diag.PlayerFacts())
        container.scope.launch {
            com.poweriptv.app.diag.Stoerungen.analyse(container, e.title, e.live, kind, "Standard-Player", normal, stall, detail, appSide, pf)
        }
    }

    /** Was der Player im Moment der Stoerung sieht: Datenfluss, Puffer, verworfene Bilder, Formatwechsel. */
    private fun playerFacts(): com.poweriptv.app.diag.PlayerFacts {
        val now = System.currentTimeMillis()
        val dropped = player.videoDecoderCounters?.let { c ->
            c.ensureUpdated()
            val old = droppedHist.firstOrNull { now - it.first <= 22_000L }?.second
            old?.let { (c.droppedBufferCount - it).coerceAtLeast(0) }
        } ?: -1
        val vf = player.videoFormat
        val af = player.audioFormat
        val br = listOfNotNull(vf?.bitrate?.takeIf { it > 0 }, af?.bitrate?.takeIf { it > 0 }).sum() / 1000
        val state = when {
            player.playbackState == Player.STATE_BUFFERING -> "lädt nach"
            player.isPlaying -> "Bild steht, Ton läuft"
            else -> "Bild und Ton stehen"
        }
        return com.poweriptv.app.diag.PlayerFacts(
            gapMs = com.poweriptv.app.diag.StreamMeter.gapMs(),
            bufferedMs = player.totalBufferedDuration,
            droppedFrames = dropped,
            formatChange = sizeChange?.takeIf { now - sizeChangeAt <= 60_000L }?.let { "$it (vor ${(now - sizeChangeAt) / 1000} s)" },
            streamKbps = br,
            state = state,
        )
    }

    /** Letzte sichere Position/Laenge des laufenden Titels (fuer Haenger/Abstuerze). */
    private var lastPos = 0L
    private var lastDur = 0L
    private var lastAutoSave = 0L

    /** Alle 0,5 s: Stand mitschreiben, alle 15 s sichern – auch wenn die App haengt oder abstuerzt, bleibt er erhalten. */
    private fun trackResume() {
        val e = current() ?: return
        if (e.live || playingBuffer || timeshiftActive || !player.isPlaying) return
        val pos = player.currentPosition
        val dur = player.duration
        if (dur <= 0 || pos < 30_000L) return
        lastPos = pos; lastDur = dur
        val now = System.currentTimeMillis()
        if (now - lastAutoSave >= 15_000L) { lastAutoSave = now; container.resume.save(e.url, pos, dur) }
    }

    /** Gesammeltes Spulen: mehrere Tastendruecke = EIN Sprung (jeder Sprung kostet eine neue Verbindung zum Anbieter). */
    private var seekTarget = -1L
    private var seekOrigin = 0L
    private var seekJob: kotlinx.coroutines.Job? = null

    private fun seekBy(deltaMs: Long) {
        val duration = player.duration.takeIf { it > 0 } ?: return
        val pending = seekJob?.isActive == true && seekTarget >= 0
        if (!pending) seekOrigin = player.currentPosition
        val base = if (pending) seekTarget else player.currentPosition
        val target = (base + deltaMs).coerceIn(0, duration - 1000)
        seekTarget = target
        val total = target - seekOrigin
        val sign = if (total >= 0) "⏩ +" else "⏪ −"
        toast = "$sign${formatTime(kotlin.math.abs(total))}  ·  ${formatTime(target)} / ${formatTime(duration)}"
        seekJob?.cancel()
        seekJob = lifecycleScope.launch {
            delay(450)
            withSwitch { player.seekTo(seekTarget) }
            seekTarget = -1L
        }
    }

    private fun formatTime(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    // ---------- Bildformat & Bildwiederholrate ----------

    private fun resizeModeFor(v: VideoScale) = when (v) {
        VideoScale.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoScale.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT // Original + feste Formate (16:9, 4:3 …)
    }

    /**
     * Feste Formate (16:9, 4:3, 21:9 …): Bildflaeche auf dieses Seitenverhaeltnis setzen.
     * Sonst das echte Seitenverhaeltnis des Videos (PlayerView setzt es bei jeder Videogroesse neu).
     */
    private fun applyAspect() {
        val frame = playerView?.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame) ?: return
        val forced = videoScale.ratio
        val v = player.videoSize
        val natural = if (v.width > 0 && v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 0f
        frame.post {
            frame.setAspectRatio(forced ?: natural)
            // Gespeichertes Format (z.B. Zoom) auch beim Start sicher anwenden: manche Geraete messen das Bild beim
            // ersten Mal nur im Originalformat aus – erst ein erneutes Setzen loeste das Zoomen aus.
            val mode = resizeModeFor(videoScale)
            if (mode != AspectRatioFrameLayout.RESIZE_MODE_FIT && natural > 0f) {
                playerView?.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                playerView?.resizeMode = mode
                frame.requestLayout()
            }
        }
    }

    // ---------- Audio & Untertitel ----------

    /** Tonformate der Spuren fuer Hinweise, z.B. "DTS". */
    private fun audioCodecs(groups: List<Tracks.Group>): String =
        groups.flatMap { g -> (0 until g.length).mapNotNull { g.getTrackFormat(it).sampleMimeType?.substringAfter('/')?.removePrefix("vnd.")?.uppercase() } }
            .distinct().joinToString(", ").ifBlank { "unbekannt" }

    private fun trackOptions(type: Int): List<TrackOption> {
        val list = mutableListOf<TrackOption>()
        var anySelected = false
        player.currentTracks.groups.forEachIndexed { g, group ->
            if (group.type != type) return@forEachIndexed
            for (t in 0 until group.length) {
                val f = group.getTrackFormat(t)
                if (!group.isTrackSupported(t)) {
                    // Nicht abspielbare Tonspur trotzdem zeigen: Auswahl wechselt auf VLC, der sie abspielen kann
                    if (type == C.TRACK_TYPE_AUDIO) {
                        val name = listOfNotNull(f.label?.takeIf { it.isNotBlank() } ?: languageName(f.language),
                            f.sampleMimeType?.substringAfter('/')?.removePrefix("vnd.")?.uppercase()).joinToString(" · ")
                        list += TrackOption("$VLC_KEY$g:$t", "${name.ifBlank { "Spur ${list.size + 1}" }} (mit VLC)", false)
                    }
                    continue
                }
                // Ausfuehrliche Angaben wie im Vorbild: Sprache · Codec · Kanaele · kb/s · Hz bzw. Aufloesung
                val codec = (f.codecs?.substringBefore('.')?.takeIf { it.isNotBlank() } ?: f.sampleMimeType?.substringAfter('/')?.removePrefix("vnd."))?.uppercase()
                val kbps = f.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kb/s" }
                val parts = when (type) {
                    C.TRACK_TYPE_VIDEO -> listOfNotNull(
                        codec, kbps,
                        if (f.width > 0 && f.height > 0) "${f.width} × ${f.height}" else null,
                        f.frameRate.takeIf { it > 0 }?.let { "${"%.0f".format(it)} fps" },
                    )
                    C.TRACK_TYPE_AUDIO -> listOfNotNull(
                        f.label?.takeIf { it.isNotBlank() } ?: languageName(f.language),
                        codec,
                        f.channelCount.takeIf { it > 0 }?.let { if (it >= 6) "5.1" else if (it == 2) "Stereo" else "$it Kanäle" },
                        kbps,
                        f.sampleRate.takeIf { it > 0 }?.let { "$it Hz" },
                    )
                    else -> listOfNotNull(f.label?.takeIf { it.isNotBlank() }, languageName(f.language).takeIf { f.label.isNullOrBlank() })
                }
                val sel = group.isTrackSelected(t)
                anySelected = anySelected || sel
                list += TrackOption("$g:$t", parts.joinToString(" · ").ifBlank { "Spur ${list.size + 1}" }, sel)
            }
        }
        // "Aus" wie "Disable" im Vorbild (Video aus = nur Ton, Ton aus = stumm)
        if (type == C.TRACK_TYPE_TEXT || list.isNotEmpty()) list.add(0, TrackOption(OFF_KEY, "Aus", !anySelected))
        return list
    }

    /** Untertitel-Knopf unten: nur ein/aus (letzte bzw. deutsche bzw. erste Spur). */
    private var lastSubtitleKey: String? = null
    private fun toggleSubtitles() {
        val opts = trackOptions(C.TRACK_TYPE_TEXT)
        val on = opts.firstOrNull { it.selected && it.key != OFF_KEY }
        if (on != null) { lastSubtitleKey = on.key; selectTrack(C.TRACK_TYPE_TEXT, opts.first { it.key == OFF_KEY }); return }
        val tracks = opts.filter { it.key != OFF_KEY }
        if (tracks.isEmpty()) { toast = "Dieser Stream hat keine Untertitel"; return }
        val pick = tracks.firstOrNull { it.key == lastSubtitleKey } ?: tracks.firstOrNull { it.label.contains("Deutsch", true) } ?: tracks.first()
        selectTrack(C.TRACK_TYPE_TEXT, pick)
    }

    private fun selectTrack(type: Int, option: TrackOption) {
        if (option.key.startsWith(VLC_KEY)) {
            if (!switchToVlc(force = true, reason = "Tonspur gewählt, die nur VLC kann", userChoice = true)) toast = "Diese Tonspur kann nur der VLC-Player abspielen"
            return
        }
        val params = player.trackSelectionParameters.buildUpon()
        if (option.key == OFF_KEY) {
            params.setTrackTypeDisabled(type, true)
            toast = when (type) { C.TRACK_TYPE_VIDEO -> "Video aus (nur Ton)"; C.TRACK_TYPE_AUDIO -> "Ton aus"; else -> "Untertitel aus" }
        } else {
            val (g, t) = option.key.split(":").map { it.toInt() }
            val group = player.currentTracks.groups.getOrNull(g) ?: return
            params.setTrackTypeDisabled(type, false)
                .setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, t))
            toast = (when (type) { C.TRACK_TYPE_VIDEO -> "Video: "; C.TRACK_TYPE_AUDIO -> "Audio: "; else -> "Untertitel: " }) + option.label
        }
        player.trackSelectionParameters = params.build()
    }

    /** Zum zuletzt gesehenen Sender springen. */
    private fun zapBack() {
        if (lastChannel in container.playQueue.indices) play(lastChannel) else toast = "Noch kein vorheriger Sender"
    }

    private var sleepWarned = false

    private fun setSleep(minutes: Int) {
        sleepWarned = false
        container.sleepUntil = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        toast = if (minutes <= 0) "Sleep-Timer aus" else "Sleep-Timer: Wiedergabe endet in $minutes Minuten"
    }

    private fun sleepMinutesLeft(): Int? =
        container.sleepUntil.takeIf { it > 0 }?.let { ((it - System.currentTimeMillis()) / 60_000L + 1).toInt().coerceAtLeast(1) }

    /** Sleep-Timer pruefen: 1 Minute vorher warnen, dann Player schliessen. */
    private fun checkSleep() {
        val until = container.sleepUntil.takeIf { it > 0 } ?: return
        val rem = until - System.currentTimeMillis()
        if (rem <= 0) { container.sleepUntil = 0L; closePlayer(); return }
        if (rem <= 60_000L && !sleepWarned) { sleepWarned = true; toast = "Sleep-Timer: Wiedergabe endet in 1 Minute" }
    }

    /** Untertitel-Groesse und -Hintergrund aus den Einstellungen anwenden. */
    private fun applySubtitleStyle() {
        val sv = playerView?.subtitleView ?: return
        val bg = container.settings.subtitleBackground.value
        sv.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * container.settings.subtitleScale())
        sv.setStyle(
            androidx.media3.ui.CaptionStyleCompat(
                android.graphics.Color.WHITE,
                if (bg) 0xB0000000.toInt() else android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
                if (bg) androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE else androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                android.graphics.Color.BLACK,
                null,
            ),
        )
    }

    /**
     * Player-Huelle fuer die Steuerleiste: Die aeusseren Pfeile (⏮/⏭) wechseln Sender bzw. Folge
     * aus der App-Warteschlange (der Player selbst kennt immer nur einen Titel).
     */
    private val controlPlayer by lazy {
        object : androidx.media3.common.ForwardingPlayer(player) {
            private fun multi() = container.playQueue.size > 1
            private val queueCommands = intArrayOf(
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            )
            override fun isCommandAvailable(command: Int): Boolean =
                if (multi() && command in queueCommands) true else super.isCommandAvailable(command)
            override fun getAvailableCommands(): Player.Commands =
                if (multi()) super.getAvailableCommands().buildUpon().addAll(*queueCommands).build() else super.getAvailableCommands()
            override fun hasPreviousMediaItem() = multi() || super.hasPreviousMediaItem()
            override fun hasNextMediaItem() = multi() || super.hasNextMediaItem()
            override fun seekToPrevious() { if (multi()) previous() else super.seekToPrevious() }
            override fun seekToNext() { if (multi()) next() else super.seekToNext() }
            override fun seekToPreviousMediaItem() { if (multi()) previous() else super.seekToPreviousMediaItem() }
            override fun seekToNextMediaItem() { if (multi()) next() else super.seekToNextMediaItem() }
            // ⏪10 / 10⏩ der Leiste: mehrere Tipps sammeln -> nur EIN Sprung (schneller, eine Verbindung)
            override fun seekBack() { if (current()?.live == true) super.seekBack() else seekBy(-10_000) }
            override fun seekForward() { if (current()?.live == true) super.seekForward() else seekBy(10_000) }
        }
    }

    // ---------- Automatische Vorspann-Erkennung (Ton-Fingerabdruck) ----------
    private val introFp = com.poweriptv.app.intro.IntroFingerprinter()
    private val introDetector by lazy { com.poweriptv.app.intro.IntroDetector(File(filesDir, "intro")) }
    private var autoShowFrom = -1L

    private fun autoIntro() = introDetector.detected

    // Abspann per Ton-Vergleich: die letzten 8 Minuten zweier Folgen einer Serie vergleichen (gleiche Abspann-Musik),
    // danach in jeder Folge live erkennen. Alles nur auf dem Geraet – nichts wird verschickt.
    private val creditsDetector by lazy {
        com.poweriptv.app.intro.IntroDetector(File(filesDir, "credits"), com.poweriptv.app.intro.IntroDetector.CREDITS_WINDOW_MS, "credits.tpl", allowLongCommon = true)
    }
    private var creditsStarted = false
    private var creditsLogged = false

    private fun startCreditsLearning(dur: Long) {
        creditsStarted = true
        val e = current() ?: return
        if (!EpisodeFlow.isEpisode(e) || dur < 10 * 60_000L) return
        creditsDetector.startEpisode(e.item!!, e.url)
        creditsDetector.baseMs = (dur - com.poweriptv.app.intro.IntroDetector.CREDITS_WINDOW_MS).coerceAtLeast(0)
    }

    private fun finishCreditsLearning() {
        val work = runCatching { creditsDetector.finishEpisode() }.getOrNull()
        if (work != null) container.scope.launch(Dispatchers.Default) { runCatching { work() } }
        creditsDetector.stop()
        creditsStarted = false; creditsLogged = false
    }

    /** Folge beendet/gewechselt: Fingerabdruck speichern und im Hintergrund lernen. */
    private fun finishIntroLearning() {
        val work = runCatching { introDetector.finishEpisode() }.getOrNull() ?: return
        container.scope.launch(Dispatchers.Default) { runCatching { work() } }
    }

    private fun startIntroLearning(entry: PlayEntry) {
        autoShowFrom = -1L
        if (EpisodeFlow.isEpisode(entry)) introDetector.startEpisode(entry.item!!, entry.url) else introDetector.stop()
        introFp.enabled = introDetector.active
    }

    private fun skipIntro() {
        introSkipped = true
        showSkipIntro = false
        autoIntro()?.let { seekBy(it.endMs - player.currentPosition); return }
        // Gelerntes Intro-Ende anspringen, sonst Standardsprung
        val learned = current()?.item?.let { container.resume.intro(it) }
        if (learned != null) seekBy(learned.second - lastFlowPos) else seekBy(EpisodeFlow.INTRO_SKIP)
    }

    // Intro lernen: zusammenhaengendes Vorspulen (mehrere Spruenge kurz hintereinander) erkennen
    private var lastFlowPos = 0L
    private var streakStart = -1L
    private var streakEnd = -1L
    private var lastJumpAt = 0L

    private fun learnIntro(pos: Long) {
        val e = current()
        val now = System.currentTimeMillis()
        val delta = pos - lastFlowPos
        if (EpisodeFlow.isEpisode(e) && delta > 3_000L && lastFlowPos > 0) {
            if (streakStart >= 0 && now - lastJumpAt < 4_000L) streakEnd = pos
            else { streakStart = lastFlowPos; streakEnd = pos }
            lastJumpAt = now
        } else if (delta < -3_000L) {
            // Zurueckgespult: Ende der Spulfolge korrigieren
            if (streakStart >= 0 && now - lastJumpAt < 4_000L) { streakEnd = pos; lastJumpAt = now }
        }
        if (streakStart >= 0 && now - lastJumpAt >= 4_000L) {
            val len = streakEnd - streakStart
            if (EpisodeFlow.isEpisode(e) && streakStart < EpisodeFlow.LEARN_WITHIN && len in EpisodeFlow.LEARN_MIN..EpisodeFlow.LEARN_MAX) {
                container.resume.setIntro(e!!.item!!, streakStart, streakEnd)
            }
            streakStart = -1L
        }
        lastFlowPos = pos
    }

    private fun cancelNext() {
        nextCancelled = true
        nextCountdown = null
    }

    /** Naechster Titel der Warteschlange (fuer die Countdown-Karte). */
    private fun nextTitle(): String {
        val next = container.playQueue.getOrNull(container.playIndex + 1)?.title ?: return ""
        val label = EpisodeFlow.episodeLabel(next)
        // Staffelwechsel deutlich machen: "Staffel 2 · S2E1 …"
        val season = Regex("S(\\d+)E\\d+").find(next)?.groupValues?.get(1)
        val curSeason = current()?.title?.let { Regex("S(\\d+)E\\d+").find(it)?.groupValues?.get(1) }
        return if (season != null && curSeason != null && season != curSeason) "Staffel $season · $label" else label
    }

    /** Countdown und Intro-Knopf anhand der aktuellen Position aktualisieren (alle 0,5 s). */
    private fun updateEpisodeFlow(pos: Long, dur: Long, isPlaying: Boolean) {
        val e = current()
        val (countdown, switchNow) = if (e != null && !e.live && hasNext() && dur > 0 && !nextCancelled) {
            val credits = creditsDetector.detected?.startMs
            if (credits != null && !creditsLogged) {
                creditsLogged = true
                com.poweriptv.app.util.DiagLog.log("Player", "Abspann per Ton erkannt bei ${credits / 1000} s (${(dur - credits) / 1000} s vor Schluss)")
            }
            EpisodeFlow.countdown(pos, dur, if (EpisodeFlow.isEpisode(e)) e.item?.let { container.resume.outro(it) } else null, credits)
        } else null to false
        nextCountdown = countdown
        // Gelernter Abspann: nach dem Countdown gleich die naechste Folge (Rest vom Abspann ueberspringen)
        if (switchNow && !autoNextFired) { autoNextFired = true; next() }
        learnIntro(pos)
        // Automatisch erkannter Vorspann (Ton-Vergleich) hat Vorrang: Knopf ab Erkennung 7 s sichtbar
        autoIntro()?.let { auto ->
            if (autoShowFrom < 0) {
                autoShowFrom = maxOf(auto.startMs, pos)
                // Per Ton erkanntes Intro auch als Position merken -> nutzt der VLC-Player bei dieser Serie
                e?.item?.let { container.resume.setIntro(it, auto.startMs, auto.endMs) }
            }
            showSkipIntro = EpisodeFlow.isEpisode(e) && !introSkipped && isPlaying &&
                pos in autoShowFrom..minOf(autoShowFrom + EpisodeFlow.INTRO_SHOW_MS, auto.endMs - 1_500)
            return
        }
        // Gelerntes Intro: Knopf genau zum Intro-Beginn, 7 s sichtbar. Ist das Intro noch nicht bekannt, KEIN Knopf
        // (wie Netflix) – der fruehere Standardsprung (85 s ab Start) uebersprang bei Serien mit Anfangsszene
        // (z.B. Breaking Bad) die Handlung statt des Intros.
        val showFrom = e?.item?.takeIf { EpisodeFlow.isEpisode(e) }?.let { container.resume.intro(it)?.first }
        showSkipIntro = showFrom != null && EpisodeFlow.isEpisode(e) && !introSkipped && isPlaying &&
            pos in showFrom..(showFrom + EpisodeFlow.INTRO_SHOW_MS)
    }

    private fun changeVideoScale(v: VideoScale) {
        videoScale = v
        playerView?.resizeMode = resizeModeFor(v)
        applyAspect()
        container.settings.setVideoScale(v)
        formatBadge = v.short
    }

    /** Vollbild-Knopf / Zwei-Finger-Zoom: Bildschirm fuellen (wie Netflix/YouTube) bzw. zurueck zum Original. */
    private fun toggleFullscreen(full: Boolean = !(videoScale == VideoScale.ZOOM || videoScale == VideoScale.FILL)) {
        lastInteraction = System.currentTimeMillis()
        changeVideoScale(if (full) VideoScale.ZOOM else VideoScale.FIT)
        toast = if (full) "Vollbild – Bild füllt den Bildschirm" else "Original-Seitenverhältnis"
    }

    /** Statusleiste/Navigationsleiste wieder ausblenden (z.B. nach einem Dialog). */
    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun cycleVideoScale() {
        val all = VideoScale.entries
        changeVideoScale(all[(all.indexOf(videoScale) + 1) % all.size])
    }

    /**
     * AFR: Display-Modus mit passender Bildwiederholrate waehlen
     * (gleiche Aufloesung, Rate = ganzzahliges Vielfaches der Video-FPS, z.B. 25 fps -> 50 Hz).
     */
    private fun matchFrameRate() {
        if (!container.settings.autoFrameRate.value || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val fps = player.videoFormat?.frameRate ?: return
        if (fps <= 0f) return
        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .mapNotNull { m ->
                val ratio = m.refreshRate / fps
                val n = kotlin.math.round(ratio)
                if (n < 1f) null else m to kotlin.math.abs(ratio - n)
            }
            .filter { it.second < 0.01f }
            .minByOrNull { it.first.refreshRate }
            ?.first ?: return
        if (best.modeId != current.modeId && window.attributes.preferredDisplayModeId != best.modeId) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            toast = "Bildwiederholrate: %.0f Hz (Video %.2f fps)".format(best.refreshRate, fps)
        }
    }

    private fun resetDisplayMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && window.attributes.preferredDisplayModeId != 0) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
        }
    }

    private fun current(): PlayEntry? = container.playQueue.getOrNull(container.playIndex)
    private fun hasNext() = container.playIndex < container.playQueue.lastIndex

    private fun play(index: Int) {
        saveResume()
        lastPos = 0L; lastDur = 0L; lastAutoSave = System.currentTimeMillis()
        normalKbps = 0; stallReported = false; com.poweriptv.app.diag.StreamMeter.reset()
        lastVideoSize = null; sizeChange = null; droppedHist.clear()
        stopTimeshift()
        val queue = container.playQueue
        if (queue.isEmpty()) { finish(); return }
        val prev = container.playIndex
        container.playIndex = (index + queue.size) % queue.size
        if (prev != container.playIndex && queue.getOrNull(prev)?.live == true) lastChannel = prev
        val entry = queue[container.playIndex]
        if (!rescuing) rescue.reset()
        title = entry.title
        firstFrameAt = 0L; playingSince = 0L; noAudioSince = 0L
        // Live-TV: beim Umschalten immer kurz die Sender-Infos zeigen
        // zapInfo: Leiste zeigt nur die Infos – Hoch/Runter schaltet weiter, erst OK holt die Bedienknoepfe
        if (entry.live) { lastInteraction = System.currentTimeMillis(); zapInfo = true; playerView?.showController() }
        error = null
        finishIntroLearning()
        finishCreditsLearning()
        startIntroLearning(entry)
        // Serien-Komfort zuruecksetzen und Folge als "zuletzt gesehen" merken
        nextCancelled = false; nextCountdown = null; autoNextFired = false; introSkipped = false; showSkipIntro = false
        lastFlowPos = 0L; streakStart = -1L
        if (EpisodeFlow.isEpisode(entry)) container.resume.setLastEpisode(entry.item!!.key, entry.url, EpisodeFlow.episodeLabel(entry.title))
        entry.item?.let { container.history.add(it) }

        if (container.settings.vpnRequired.value && !container.vpn.isProtected() && !isLocal(entry.url)) {
            error = VpnRequiredException().message
            player.stop()
            return
        }
        scrubPreview?.release()
        scrubPreview = ScrubPreview.create(container, entry)
        scrubSuspended = false
        blockedRec = null
        watchingRecording = false
        playerView?.setShowRewindButton(!entry.live)
        playerView?.setShowFastForwardButton(!entry.live)
        if (entry.live) {
            // Laeuft fuer diesen Sender eine Aufnahme? -> aus der Aufnahme schauen (keine 2. Verbindung)
            container.recordings.activeFor(entry.url)?.let { rec -> playFromRecording(rec); return }
            // Verbindungen des Accounts durch Aufnahmen belegt? -> Hinweis statt Haenger
            RecordingLive.blockedBy(container, entry)?.let { rec ->
                withSwitch { player.stop() }
                blockedRec = rec
                error = RecordingLive.blockedMessage(container, rec)
                return
            }
        }
        // Mobile Daten (automatisch im Mobilfunknetz): SD-Version des Senders, falls vorhanden; mehrstufige
        // Streams (HLS) in kleinerer Stufe. Im WLAN unveraendert volle Qualitaet.
        val saver = !isLocal(entry.url) && PlaybackTuning.dataSaverActive(container, this)
        val sd = if (saver) PlaybackTuning.sdVariant(entry, container.playQueue) else null
        if (sd != null) toast = "Mobile Daten: SD-Version von ${entry.title}"
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
            if (saver) setMaxVideoSizeSd() else clearVideoSizeConstraints()
        }.build()
        val playUrl = sd?.url ?: entry.url
        val uri = if (isLocal(entry.url)) Uri.fromFile(File(entry.url)) else Uri.parse(playUrl)
        val builder = MediaItem.Builder().setUri(uri)
        if (entry.url.contains(".m3u8", ignoreCase = true)) builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        // Filme/Serien: an der zuletzt gesehenen Stelle weitermachen
        val resumeAt = if (entry.live) 0L else container.resume.get(entry.url)
        if (resumeAt > 0) toast = "▶ Weiter ab ${formatTime(resumeAt)}"
        exoStartedAt = System.currentTimeMillis(); exoReadyLogged = false; tracksLogged = false; rebufSince = 0L; rebufCount = 0
        com.poweriptv.app.util.DiagLog.log("Player", "Start „${entry.title}“ ${if (entry.live) "Live" else "Film/Folge"}${if (resumeAt > 0) " ab ${formatTime(resumeAt)}" else ""} – $playUrl")
        withSwitch {
            if (resumeAt > 0) player.setMediaItem(builder.build(), resumeAt) else player.setMediaItem(builder.build())
            player.prepare()
            player.playWhenReady = true
        }
    }

    private inline fun withSwitch(block: () -> Unit) {
        switchingSource = true
        try { block() } finally { switchingSource = false }
    }

    private fun onScrub(position: Long) {
        lastInteraction = System.currentTimeMillis()
        // Leiste waehrend des Spulens sicher eingeblendet lassen
        if (playerView?.isControllerFullyVisible == false) playerView?.showController()
        showOverlay = true
        if (current()?.live == true || timeshiftActive || watchingRecording) return
        scrubPos = position
        val p = scrubPreview ?: return
        // Ein-Verbindungs-Modus: Film-Verbindung freigeben, solange die Vorschau laeuft
        if (p.exclusive && !scrubSuspended) {
            scrubSuspended = true
            scrubResumePlay = player.playWhenReady
            withSwitch { player.stop() } // Position und Tonspur-Auswahl bleiben erhalten
        }
        p.request(position)
    }

    /** Wurde der Film fuer die Vorschau angehalten (Ein-Verbindungs-Modus)? */
    private var scrubSuspended = false
    private var scrubResumePlay = true

    /** Spulen beendet: Vorschau-Verbindung schliessen, dann (falls angehalten) an der Zielstelle weiter. */
    private fun endScrub(target: Long?) {
        val p = scrubPreview
        if (!scrubSuspended) { p?.pause(); return }
        val resume = {
            runOnUiThread {
                lifecycleScope.launch {
                    delay(250) // Anbieter kurz Zeit geben, die Vorschau-Verbindung abzumelden
                    scrubSuspended = false
                    withSwitch {
                        target?.let { player.seekTo(it) }
                        player.prepare(); player.playWhenReady = scrubResumePlay
                    }
                }
            }
        }
        if (p != null) p.pause { resume() } else resume()
    }

    // ---------- Aufnahme + Schauen mit einer Verbindung ----------

    private fun playFromRecording(rec: com.poweriptv.app.record.Recording) {
        val file = File(rec.filePath)
        if (!file.exists()) { lifecycleScope.launch { RecordingLive.awaitData(container, rec.url); play(container.playIndex) }; return }
        watchingRecording = true
        val offset = RecordingLive.liveOffset(file)
        val factory = DataSource.Factory { GrowingFileDataSource(file, { RecordingLive.isGrowing(container, rec.id) }, offset) }
        val source = ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.fromFile(file)))
        withSwitch {
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        }
        toast = "● Aufnahme laeuft – Bild kommt aus der Aufnahme"
    }

    /** Nach Start einer Aufnahme: Live-Verbindung freigeben und aus der Aufnahme weiterschauen. */
    private fun switchToRecordingSoon() {
        val entry = current() ?: return
        stopTimeshift()
        withSwitch { player.stop() }
        lifecycleScope.launch {
            RecordingLive.awaitData(container, entry.url)
            if (current()?.url == entry.url) play(container.playIndex)
        }
    }

    // ---------- Timeshift (Live pausieren) ----------

    private fun startTimeshift() {
        val entry = current() ?: return
        val file = File(cacheDir, "timeshift.ts").apply { delete() }
        timeshiftFile = file
        pausedAt = System.currentTimeMillis()
        timeshiftActive = true
        playingBuffer = false
        // Live-Verbindung beenden, Mitschnitt in den Puffer starten
        withSwitch { player.stop() }
        timeshiftJob = lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                FileOutputStream(file).use { out ->
                    StreamCapture(container.http).capture(entry.url, out, keepGoing = { isActive }, onBytes = { })
                }
            }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast = "Timeshift-Puffer: ${it.message}" }
        }
        toast = "Live pausiert – Sendung wird gepuffert"
    }

    private fun playTimeshiftBuffer() {
        val file = timeshiftFile ?: return
        timeshiftDelay = System.currentTimeMillis() - pausedAt
        playingBuffer = true
        val factory = DataSource.Factory { GrowingFileDataSource(file, isGrowing = { timeshiftJob?.isActive == true }) }
        val source = ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.fromFile(file)))
        withSwitch {
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        }
    }

    private fun goLive() = play(container.playIndex)

    private fun stopTimeshift() {
        timeshiftJob?.cancel()
        timeshiftJob = null
        timeshiftFile?.delete()
        timeshiftFile = null
        timeshiftActive = false
        playingBuffer = false
    }

    private fun isLocal(url: String) = url.startsWith("/")
    private fun next() {
        learnOutro()
        play(container.playIndex + 1)
    }

    /** Ein Wechsel ist schon ausgeloest (verhindert doppeltes Weiterschalten). */
    private var autoNextFired = false

    /**
     * Abspann lernen: Springt man waehrend des Abspanns (15 s bis 6 Min. vor Schluss) zur naechsten Folge, ohne dass
     * schon ein Countdown lief, beginnt dort der Abspann dieser Serie. Ab dann kommt die Karte "Naechste Folge" mit
     * 30-s-Countdown genau zum Abspann-Beginn.
     */
    private fun learnOutro() {
        val e = current() ?: return
        // Karte nur aus den letzten 30 s (oder Abspann per Ton erkannt) -> nichts lernen; zeigt sie wegen eines zu frueh
        // gelernten Abspanns, darf der Druck auf "Naechste Folge" den Wert korrigieren
        if (!EpisodeFlow.isEpisode(e) || autoNextFired || creditsDetector.detected != null) return
        val dur = runCatching { player.duration }.getOrDefault(0L)
        val pos = runCatching { player.currentPosition }.getOrDefault(0L)
        val rem = dur - pos
        if (nextCountdown != null && rem <= EpisodeFlow.NEXT_BEFORE_END) return
        if (dur > 600_000 && rem in EpisodeFlow.OUTRO_MIN..EpisodeFlow.OUTRO_MAX) {
            e.item?.let { container.resume.setOutro(it, rem) }
            com.poweriptv.app.util.DiagLog.log("Player", "Abspann gelernt: beginnt ${rem / 1000} s vor Schluss")
        }
    }
    private fun previous() = play(container.playIndex - 1)

    // ---------- Fernbedienung ----------

    private var numberJob: Job? = null

    private fun jumpToChannelNumber(number: Int) {
        val queue = container.playQueue
        val idx = queue.indexOfFirst { it.item?.number == number }.takeIf { it >= 0 }
            ?: (number - 1).takeIf { it in queue.indices }
        if (idx != null) play(idx) else toast = "Kanal $number nicht gefunden"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) lastInteraction = System.currentTimeMillis()
        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        val live = current()?.live == true
        // Nach dem Umschalten (zapInfo) zaehlt die Leiste als "nicht bedient": Pfeile schalten weiter
        val controllerVisible = playerView?.isControllerFullyVisible == true && !zapInfo
        if (showChannels) return super.dispatchKeyEvent(event) // Senderliste bedient sich selbst
        // Offene Einstellungen/Dialoge bedienen sich selbst – OK darf dort nicht Pause ausloesen, Links/Rechts nicht spulen
        if (showFormatDialog || showRecordDialog || showSendDialog) return super.dispatchKeyEvent(event)
        if (zapInfo && playerView?.isControllerFullyVisible == true &&
            (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_BUTTON_A)
        ) {
            zapInfo = false
            playerView?.requestFocus()
            return true
        }
        // Serien: OK startet die naechste Folge bzw. ueberspringt das Intro
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) {
            if (nextCountdown != null) { next(); return true }
            if (showSkipIntro && !controllerVisible) { skipIntro(); return true }
        }
        // Filme/Serien: Spulen direkt per Fernbedienung (unabhaengig vom Fokus)
        if (!live) {
            val step = seekStep
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (!controllerVisible) { seekBy(-step); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (!controllerVisible) { seekBy(step); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-step); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(step); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { player.playWhenReady = !player.playWhenReady; playerView?.showController(); return true }
            }
        }
        // Runter aus der oberen Leiste -> zurueck in die Player-Steuerung
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && gearHasFocus) {
            playerView?.showController(); playerView?.requestFocus(); gearHasFocus = false; return true
        }
        // Hoch aus der unteren Steuerung (nichts mehr darueber) -> Zahnrad/obere Leiste
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP && controllerVisible && playerView?.hasFocus() == true) {
            // Live-TV: ueber den Bedienknoepfen gibt es nichts mehr -> direkt in die obere Leiste (Einstellungen, Uebertragen …)
            if (live) { showOverlay = true; gearHasFocus = true; runCatching { gearFocus.requestFocus() }; return true }
            val next = currentFocus?.focusSearch(View.FOCUS_UP)
            val insidePlayer = next != null && generateSequence(next.parent) { it.parent }.any { it === playerView }
            if (!insidePlayer) { showOverlay = true; runCatching { gearFocus.requestFocus() }; return true }
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { next(); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { previous(); return true }
            // Live: Rechts = Senderliste (sitzt rechts), Links = letzter Sender
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (live && !controllerVisible) { showChannels = true; return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (live && !controllerVisible) { zapBack(); return true }
            KeyEvent.KEYCODE_LAST_CHANNEL -> if (live) { zapBack(); return true }
            KeyEvent.KEYCODE_DPAD_UP -> if (live && !controllerVisible) { next(); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (live && !controllerVisible) { previous(); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A ->
                if (!controllerVisible) { playerView?.showController(); return true }
            // Menue-Taste: Einstellungen (Audio, Untertitel, Bildformat)
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { dialogSection = PlayerSection.MAIN; showFormatDialog = true; return true }
            KeyEvent.KEYCODE_CAPTIONS -> { toggleSubtitles(); panelTick++; return true }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_BUTTON_Y -> {
                if (controllerVisible) playerView?.hideController() else playerView?.showController()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_PROG_RED -> if (live) { showRecordDialog = true; return true }
            KeyEvent.KEYCODE_PROG_GREEN -> if (timeshiftActive) { goLive(); return true }
            KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_TV_ZOOM_MODE, KeyEvent.KEYCODE_ZOOM_IN -> { cycleVideoScale(); return true }
            KeyEvent.KEYCODE_BUTTON_B -> { closePlayer(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (live && !timeshiftActive) { startTimeshift(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (timeshiftActive && !playingBuffer) { playTimeshiftBuffer(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (live) {
                if (!timeshiftActive) startTimeshift() else if (!playingBuffer) playTimeshiftBuffer() else player.playWhenReady = !player.playWhenReady
                return true
            }
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> if (live) {
                val digit = if (event.keyCode >= KeyEvent.KEYCODE_NUMPAD_0) event.keyCode - KeyEvent.KEYCODE_NUMPAD_0 else event.keyCode - KeyEvent.KEYCODE_0
                numberInput = (numberInput + digit).takeLast(4)
                numberJob?.cancel()
                numberJob = lifecycleScope.launch {
                    delay(1500)
                    numberInput.toIntOrNull()?.let { jumpToChannelNumber(it) }
                    numberInput = ""
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Laeuft gerade das Mini-Fenster (Bild-in-Bild)? Dann keine Bedienelemente zeigen. */
    private var inPip by mutableStateOf(false)

    /** Bild-in-Bild-Einstellungen aktualisieren (Seitenverhaeltnis, automatisch beim Verlassen nur waehrend der Wiedergabe). */
    private fun updatePip() {
        val v = player.videoSize
        Pip.update(this, isTv, v.width, v.height, autoEnter = player.playWhenReady && error == null,
            playing = player.playWhenReady, live = current()?.live == true && !timeshiftActive)
    }

    /** Knoepfe im Mini-Fenster (Bild-in-Bild). */
    private var pipReceiver: android.content.BroadcastReceiver? = null

    private fun onPipCommand(cmd: Int) {
        when (cmd) {
            Pip.CMD_TOGGLE -> withSwitch { player.playWhenReady = !player.playWhenReady }
            Pip.CMD_BACK -> seekBy(-10_000)
            Pip.CMD_FORWARD -> seekBy(10_000)
        }
        updatePip()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home-Taste/-Geste ("Kreis"): Video im Mini-Fenster weiter (Handy/Tablet; Fire TV kann das fuer Fremd-Apps nicht).
        // Ab Android 12 macht das autoEnter selbst – sonst hier von Hand.
        if (player.playWhenReady && error == null) {
            val v = player.videoSize
            Pip.onLeave(this, isTv, v.width, v.height, current()?.live == true)
        }
    }

    override fun onResume() {
        super.onResume()
        updatePip() // Mini-Fenster-Einstellungen sicher hinterlegt (nicht erst nach einer Zustandsaenderung)
    }

    override fun onStop() {
        super.onStop()
        saveResume()
        if (!(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode)) {
            withSwitch { player.pause() }
            // Verbindung zum Anbieter beim Verlassen der App schliessen (pausiert blieb sie offen bzw. wurde gekappt ->
            // beim Weiterschauen staendiges Ruckeln). Beim Zurueckkommen frisch an der gemerkten Stelle starten.
            if (!isFinishing && !timeshiftActive && !watchingRecording) {
                withSwitch { player.stop() }
                stoppedInBackground = true
                com.poweriptv.app.util.DiagLog.log("Player", "App verlassen – Verbindung geschlossen (Stelle gemerkt)")
            }
        }
    }

    /** Beim Verlassen der App gestoppt -> beim Zurueckkommen an der gemerkten Stelle frisch verbinden. */
    private var stoppedInBackground = false

    override fun onStart() {
        super.onStart()
        if (stoppedInBackground) {
            stoppedInBackground = false
            com.poweriptv.app.util.DiagLog.log("Player", "Zurück in der App – neu verbinden an der gemerkten Stelle")
            play(container.playIndex)
        }
    }

    /**
     * Mini-Fenster (Bild-in-Bild) wurde verlassen. Ist die Activity danach nicht sichtbar,
     * hat der Nutzer das Fenster mit X geschlossen -> Wiedergabe komplett beenden.
     */
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            // Im Mini-Fenster nur das Bild zeigen
            showOverlay = false; showChannels = false; showFormatDialog = false
            playerView?.hideController()
            playerView?.useController = false
        } else {
            playerView?.useController = true
        }
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            closePlayer()
        }
    }

    /** Wiedergabe stoppen (Ton sofort aus). */
    /** Wiedergabe laeuft jetzt auf einem anderen Portiva-Geraet -> hier beenden. */
    private fun sentToDevice(name: String) {
        stopPlayback()
        android.widget.Toast.makeText(this, "Läuft jetzt auf „$name“", android.widget.Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun stopPlayback() {
        saveResume()
        finishIntroLearning()
        introDetector.stop()
        finishCreditsLearning()
        stopTimeshift()
        withSwitch {
            player.playWhenReady = false
            player.stop()
        }
    }

    /** Player schliessen und zur Uebersicht zurueck. */
    /** Beide Leisten (oben: eigene, unten: Player-Steuerung) gemeinsam ausblenden. */
    private fun hideOverlay() {
        showOverlay = false
        gearHasFocus = false
        playerView?.hideController()
        playerView?.requestFocus() // Auswahl zurueck aufs Bild -> Tasten wirken direkt
    }

    private fun closePlayer() {
        stopPlayback()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) finishAndRemoveTask() else finish()
    }

    override fun onDestroy() {
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }; pipReceiver = null
        if (active?.get() === this) active = null
        resetDisplayMode()
        stopTimeshift()
        scrubPreview?.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        /** Letzter interner Haenger (ERROR_CODE_TIMEOUT) – ueberlebt das Neustarten der Activity. */
        private var lastTimeoutUrl: String? = null
        private var lastTimeoutAt = 0L
        /** Aktuell laufender Player (es darf nur einen geben). */
        private var active: java.lang.ref.WeakReference<PlayerActivity>? = null

        /** Laufenden Player (auch im Mini-Fenster) beenden, z.B. vor dem Multi-Screen. */
        fun closeActive() {
            active?.get()?.let { it.stopPlayback(); it.finish() }
        }
    }
}
