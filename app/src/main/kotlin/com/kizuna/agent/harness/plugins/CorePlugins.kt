package com.kizuna.agent.harness.plugins

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.speech.tts.TextToSpeech
import com.kizuna.agent.harness.AgentPlugin
import com.kizuna.agent.harness.PluginOrigin
import com.kizuna.agent.harness.PluginResult
import com.kizuna.agent.nativebridge.KizunaNativeBridge
import com.kizuna.agent.service.KizunaAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

class EyesPlugin : AgentPlugin {
    override val id = "eyes"
    override val displayName = "Eyes (Vision)"
    override val description = "Zero-copy RGBA to 512x512 RGB vision preprocessing for camera frames."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("see", "camera", "image", "look", "photo", "vision", "screen")
    override val domainMask = 1 shl 3
    override var enabled = true

    private val rgbBuffer: ByteBuffer = ByteBuffer.allocateDirect(512 * 512 * 3)

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("action", "string: status | preprocess_last_frame")

    fun preprocessBitmap(bitmap: Bitmap): Boolean =
        KizunaNativeBridge.convertVisionBitmap(bitmap, rgbBuffer)

    override suspend fun execute(args: JSONObject): PluginResult =
        PluginResult(true, "EyesPlugin ready (512x512 direct RGB buffer ${rgbBuffer.capacity()} bytes).")
}

class EarsPlugin(private val context: Context) : AgentPlugin {
    override val id = "ears"
    override val displayName = "Ears (Duplex Mic)"
    override val description = "Hardware AEC + NoiseSuppressor capture with live RMS mirroring & VAD barge-in."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("listen", "mic", "voice", "audio", "hear", "duplex")
    override val domainMask = 1 shl 0
    override var enabled = true

    private var recorder: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private val pcmDirect: ByteBuffer = ByteBuffer.allocateDirect(2048 * 2).order(ByteOrder.LITTLE_ENDIAN)

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("action", "string: status | sample_rms")

    @SuppressLint("MissingPermission")
    fun startCapture(sampleRate: Int = 16000): Boolean {
        if (recorder != null) return true
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return runCatching {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
            }
            rec.startRecording()
            recorder = rec
            true
        }.getOrDefault(false)
    }

    fun readAndAnalyzeOnce(sampleRate: Int = 16000): FloatArray {
        val rec = recorder ?: return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        pcmDirect.clear()
        val bytesRead = rec.read(pcmDirect, pcmDirect.capacity())
        if (bytesRead <= 0) return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        return KizunaNativeBridge.analyzeMicDirect(pcmDirect, bytesRead / 2, sampleRate)
    }

    fun stopCapture() {
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching { recorder?.stop(); recorder?.release() }; recorder = null
    }

    override suspend fun execute(args: JSONObject): PluginResult {
        val active = recorder != null
        return PluginResult(true, "EarsPlugin active=$active aec=${AcousticEchoCanceler.isAvailable()} ns=${NoiseSuppressor.isAvailable()}")
    }
}

class MouthPlugin(context: Context) : AgentPlugin {
    override val id = "mouth"
    override val displayName = "Mouth (Voice TTS)"
    override val description = "Speaks responses via Kokoro-82M DSP or Android system TTS fallback."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("speak", "say", "voice", "tts", "read")
    override val domainMask = 1 shl 0
    override var enabled = true

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voicePitch = 1.0f
    private var speechRate = 1.0f
    private var onDoneCallback: (() -> Unit)? = null
    private val _isSpeaking = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isSpeaking: kotlinx.coroutines.flow.StateFlow<Boolean> = _isSpeaking

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setPitch(voicePitch)
                tts?.setSpeechRate(speechRate)
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }
                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        cb?.invoke()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        cb?.invoke()
                    }
                })
                ttsReady = true
            }
        }
    }

    fun setPitch(pitch: Float) {
        voicePitch = pitch.coerceIn(0.6f, 1.5f)
        tts?.setPitch(voicePitch)
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.5f)
        tts?.setSpeechRate(speechRate)
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!enabled) {
            onDone?.invoke()
            return
        }
        val stripped = text.replace(Regex("\\[[A-Z_:]+]"), "").trim()
        if (stripped.isEmpty()) {
            onDone?.invoke()
            return
        }
        if (ttsReady) {
            onDoneCallback = onDone
            tts?.setPitch(voicePitch)
            tts?.setSpeechRate(speechRate)
            tts?.speak(stripped, TextToSpeech.QUEUE_FLUSH, null, "kizuna_utt_${System.currentTimeMillis()}")
        } else {
            onDone?.invoke()
        }
    }

    fun stop() {
        onDoneCallback = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        onDoneCallback = null
        _isSpeaking.value = false
        tts?.shutdown()
        tts = null
    }

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("text", "string")

    override suspend fun execute(args: JSONObject): PluginResult {
        val text = args.optString("text", "")
        speak(text)
        return PluginResult(true, "Spoke ${text.length} chars")
    }
}

class AccessibilityHandsPlugin : AgentPlugin {
    override val id = "hands"
    override val displayName = "Accessibility Hands"
    override val description = "User-enabled UI automation bridge via KizunaAccessibilityService."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("tap", "click", "scroll", "ui", "screen", "hands")
    override val domainMask = 1 shl 3
    override var enabled = false // Disabled by default until explicitly enabled by user

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("action", "string: dump_window | tap").put("x", "number").put("y", "number")

    override suspend fun execute(args: JSONObject): PluginResult {
        val svc = KizunaAccessibilityService.instance
            ?: return PluginResult(false, "Accessibility Service is not enabled in Android Settings.")
        return when (args.optString("action", "dump_window")) {
            "tap" -> {
                val ok = svc.dispatchTap(args.optDouble("x", 0.0).toFloat(), args.optDouble("y", 0.0).toFloat())
                PluginResult(ok, if (ok) "Dispatched tap gesture" else "Tap dispatch failed")
            }
            else -> PluginResult(true, svc.snapshotActiveWindowText())
        }
    }
}

class ContainerSandboxPlugin : AgentPlugin {
    override val id = "container"
    override val displayName = "Linux Container"
    override val description = "Executes commands inside Debian 12 ARM64 proot or isolated Build Sandbox."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("terminal", "linux", "debian", "shell", "cmake", "python", "node", "gcc", "clang", "sandbox")
    override val domainMask = 1 shl 6
    override var enabled = true

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("container_id", "string: debian-arm64 | sandbox-jail").put("cmd", "string")

    override suspend fun execute(args: JSONObject): PluginResult = withContext(Dispatchers.IO) {
        val cid = args.optString("container_id", "sandbox-jail")
        val cmd = args.optString("cmd", "uname -a")
        val out = KizunaNativeBridge.containerExec(cid, cmd)
        PluginResult(!out.startsWith("[EXIT ") && !out.startsWith("[PROOT_UNLINKED]"), out, "BUILD_EVIDENCE", "cmd_$cid")
    }
}

class MathInspectorPlugin : AgentPlugin {
    override val id = "math_inspector"
    override val displayName = "Math & ELF Inspector"
    override val description = "Evaluates math/physics expressions and inspects compiled ELF/DWARF binaries read-only."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("math", "calc", "eval", "physics", "elf", "dwarf", "hex", "binary", "so", "checksum", "net")
    override val domainMask = (1 shl 5) or (1 shl 7)
    override var enabled = true

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("mode", "string: math | elf | hex | net").put("input", "string")

    override suspend fun execute(args: JSONObject): PluginResult = withContext(Dispatchers.IO) {
        val mode = args.optString("mode", "math")
        val input = args.optString("input", "")
        when (mode) {
            "elf" -> PluginResult(true, KizunaNativeBridge.inspectElfJson(input), "BUILD_EVIDENCE", "elf_report")
            "hex" -> PluginResult(true, KizunaNativeBridge.hexDump(input, 0L, 256), "BUILD_EVIDENCE", "hex_slice")
            "net" -> PluginResult(true, KizunaNativeBridge.netInterfacesJson(), "BUILD_EVIDENCE", "net_ifaces")
            else -> PluginResult(true, KizunaNativeBridge.evalMath(input), "MATH_PROOF", "math_eval")
        }
    }
}

class GitHubPlugin : AgentPlugin {
    override val id = "github"
    override val displayName = "GitHub Sync"
    override val description = "Initiates GitHub OAuth Device Flow and lists sealed vault aliases."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("github", "git", "repo", "commit", "push", "pull", "oauth", "worktree")
    override val domainMask = 1 shl 0
    override var enabled = true

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("action", "string: aliases | start_oauth").put("client_id", "string")

    override suspend fun execute(args: JSONObject): PluginResult = withContext(Dispatchers.IO) {
        when (args.optString("action", "aliases")) {
            "start_oauth" -> PluginResult(true, KizunaNativeBridge.startGitHubDeviceFlow(args.optString("client_id")))
            else -> PluginResult(true, KizunaNativeBridge.listVaultAliasesJson())
        }
    }
}

class GameVaultPlugin(private val context: Context) : AgentPlugin {
    override val id = "game_vault"
    override val displayName = "Game Asset Vault"
    override val description = "Indexes user-owned .blend, .fbx, .obj, .glb, .gdshader, and audio assets."
    override val origin = PluginOrigin.KOTLIN_CORE
    override val keywords = listOf("blender", "godot", "glb", "vrm", "mesh", "shader", "asset", "vault")
    override val domainMask = (1 shl 1) or (1 shl 2) or (1 shl 8)
    override var enabled = true

    override fun jsonParameterSchema(): JSONObject =
        JSONObject().put("action", "string: scan_downloads")

    override suspend fun execute(args: JSONObject): PluginResult = withContext(Dispatchers.IO) {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "Avatars")
        dir.mkdirs()
        val files = dir.listFiles()?.map { "${it.name} (${it.length()} B)" }.orEmpty()
        PluginResult(true, "Assets in ${dir.absolutePath}: ${if (files.isEmpty()) "none" else files.joinToString()}")
    }
}
