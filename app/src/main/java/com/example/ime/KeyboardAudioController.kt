package com.example.ime

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import com.example.R
import com.example.keyboard.KeyAction
import com.example.keyboard.KeySoundStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * متحكم الصوت المستقل لكيبورد نُون (الجيل المحدّث):
 * يدير 6 قنوات متزامنة في SoundPool بدون قصّ قسري لذيول الصوت،
 * آمن تماماً للخيوط (ConcurrentHashMap)، يحترم وضع الصامت والاهتزاز،
 * ويدعم مستوى صوت مخصص وطابع النبرة (عميق / متوازن / حاد) بنقرة فورية واحدة فقط عند الضغط.
 */
class KeyboardAudioController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    data class PlaybackParams(
        val shouldPlay: Boolean,
        val leftVolume: Float,
        val rightVolume: Float,
        val pitch: Float
    )

    companion object {
        fun pitchProfileMultiplier(profile: String): Float = when (profile) {
            "deep" -> 0.88f
            "crisp" -> 1.14f
            else -> 1.00f
        }

        fun computePlaybackParams(
            action: KeyAction,
            hasDedicatedSpecialSample: Boolean,
            volumePercent: Int,
            pitchProfile: String,
            dtMs: Long,
            isRepeat: Boolean,
            masked: Boolean,
            xRatio: Float,
            ringerMode: Int,
            respectSilentMode: Boolean,
            pitchJitter: Float = 1.0f,
            volJitter: Float = 1.0f
        ): PlaybackParams {
            if (respectSilentMode &&
                (ringerMode == AudioManager.RINGER_MODE_SILENT || ringerMode == AudioManager.RINGER_MODE_VIBRATE)
            ) {
                return PlaybackParams(false, 0f, 0f, 1f)
            }

            val userScale = (volumePercent.coerceIn(15, 100) / 100f)
            if (masked) {
                val v = (0.36f * userScale).coerceIn(0.08f, 0.45f)
                return PlaybackParams(true, v, v, 1.0f)
            }

            // تخفيف ذكي عند تراكب النقرات السريعة لمنع التشبّع على سماعات الهاتف
            val (velVol, velPitchOffset) = when {
                isRepeat -> 0.64f to 0.00f
                dtMs < 85L -> 0.68f to 0.025f
                dtMs < 180L -> 0.84f to 0.01f
                else -> 1.00f to 0.00f
            }

            // تشكيل صوت متناغم للمسافة والحذف والإدخال بنفس خامة الحزمة إذا لم تتوفر ملفات منفصلة
            val (actionPitch, actionVol) = if (hasDedicatedSpecialSample) {
                when (action) {
                    KeyAction.SPACE -> 1.00f to 1.06f
                    KeyAction.BACKSPACE -> 1.00f to 1.02f
                    KeyAction.ENTER -> 1.00f to 1.05f
                    else -> 1.00f to 1.00f
                }
            } else {
                when (action) {
                    KeyAction.SPACE -> 0.84f to 1.06f
                    KeyAction.BACKSPACE -> 0.90f to 0.96f
                    KeyAction.ENTER -> 1.08f to 1.04f
                    else -> 1.00f to 1.00f
                }
            }

            val pan = (xRatio.coerceIn(0f, 1f) - 0.5f) * 0.50f
            val leftGain = (1f - pan).coerceIn(0.70f, 1.12f)
            val rightGain = (1f + pan).coerceIn(0.70f, 1.12f)

            val baseVol = (0.78f * userScale * velVol * actionVol * volJitter).coerceIn(0.10f, 0.96f)
            val profilePitch = pitchProfileMultiplier(pitchProfile)
            val finalPitch = ((actionPitch + velPitchOffset) * profilePitch * pitchJitter).coerceIn(0.65f, 1.50f)

            return PlaybackParams(
                shouldPlay = true,
                leftVolume = (baseVol * leftGain).coerceAtMost(1f),
                rightVolume = (baseVol * rightGain).coerceAtMost(1f),
                pitch = finalPitch
            )
        }
    }

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile
    private var soundPool: SoundPool? = null

    private val customSoundIds = ConcurrentHashMap<String, Int>()
    private val packSpaceSoundIds = ConcurrentHashMap<String, Int>()
    private val packBackspaceSoundIds = ConcurrentHashMap<String, Int>()
    private val packEnterSoundIds = ConcurrentHashMap<String, Int>()
    private val loadedSoundIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var activeLoadedSoundStyleId: String? = null

    @Volatile
    private var lastMaskedStreamId: Int = 0

    @Volatile
    private var lastKeySoundTimeMs: Long = 0L

    fun init(initialStyleId: String) {
        if (soundPool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        sp.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedSoundIds.add(sampleId)
        }
        soundPool = sp
        ensureSoundPackLoaded(initialStyleId)
    }

    private fun resolveSoundPackResources(styleId: String): IntArray = when (styleId) {
        KeySoundStyle.SAMSUNG.id -> intArrayOf(R.raw.click_samsung)
        KeySoundStyle.MECHANICAL.id -> intArrayOf(R.raw.click_mechanical)
        KeySoundStyle.LUBED_THOCK.id -> intArrayOf(R.raw.click_lubed_thock)
        KeySoundStyle.TYPEWRITER.id -> intArrayOf(R.raw.click_typewriter)
        KeySoundStyle.WATER.id -> intArrayOf(R.raw.click_water)
        KeySoundStyle.WOOD.id -> intArrayOf(R.raw.click_wood)
        KeySoundStyle.TASBIH.id -> intArrayOf(R.raw.click_tasbih)
        KeySoundStyle.REED_PEN.id -> intArrayOf(R.raw.click_reed_pen)
        KeySoundStyle.STONE_CHISEL.id -> intArrayOf(R.raw.click_stone_chisel)
        KeySoundStyle.MEDICAL.id -> intArrayOf(R.raw.click_medical)
        KeySoundStyle.FEMTO_LASER.id -> intArrayOf(R.raw.click_femto_laser, R.raw.space_femto_laser, R.raw.delete_femto_laser, R.raw.enter_femto_laser)
        KeySoundStyle.BIO_NANO_VALVE.id -> intArrayOf(R.raw.click_bio_nano_valve, R.raw.space_bio_nano_valve, R.raw.delete_bio_nano_valve, R.raw.enter_bio_nano_valve)
        KeySoundStyle.CRYO_MRI.id -> intArrayOf(R.raw.click_cryo_mri, R.raw.space_cryo_mri, R.raw.delete_cryo_mri, R.raw.enter_cryo_mri)
        KeySoundStyle.BIOSENSOR_TELEMETRY.id -> intArrayOf(R.raw.click_biosensor_telemetry, R.raw.space_biosensor_telemetry, R.raw.delete_biosensor_telemetry, R.raw.enter_biosensor_telemetry)
        KeySoundStyle.ULTRASOUND_GEL.id -> intArrayOf(R.raw.click_ultrasound_gel, R.raw.space_ultrasound_gel, R.raw.delete_ultrasound_gel, R.raw.enter_ultrasound_gel)
        KeySoundStyle.OBSIDIAN_PULSE.id -> intArrayOf(R.raw.click_obsidian_pulse, R.raw.space_obsidian_pulse, R.raw.delete_obsidian_pulse, R.raw.enter_obsidian_pulse)
        KeySoundStyle.LIQUID_QUARTZ.id -> intArrayOf(R.raw.click_liquid_quartz, R.raw.space_liquid_quartz, R.raw.delete_liquid_quartz, R.raw.enter_liquid_quartz)
        KeySoundStyle.ALABASTER_BASALT.id -> intArrayOf(R.raw.click_alabaster_basalt, R.raw.space_alabaster_basalt, R.raw.delete_alabaster_basalt, R.raw.enter_alabaster_basalt)
        KeySoundStyle.VELVET_PLASMA.id -> intArrayOf(R.raw.click_velvet_plasma, R.raw.space_velvet_plasma, R.raw.delete_velvet_plasma, R.raw.enter_velvet_plasma)
        KeySoundStyle.OUD_PEARL.id -> intArrayOf(R.raw.click_oud_pearl, R.raw.space_oud_pearl, R.raw.delete_oud_pearl, R.raw.enter_oud_pearl)
        else -> intArrayOf(R.raw.click_mechanical)
    }

    fun ensureSoundPackLoaded(styleId: String, onReady: (() -> Unit)? = null) {
        val sp = soundPool ?: return
        val existingSid = customSoundIds[styleId]
        if (existingSid != null && existingSid in loadedSoundIds) {
            activeLoadedSoundStyleId = styleId
            onReady?.invoke()
            return
        }
        val prevId = activeLoadedSoundStyleId
        activeLoadedSoundStyleId = styleId
        scope.launch(Dispatchers.IO) {
            runCatching {
                // إبقاء آخر 3 حزم محمّلة لتبديل فوري سلس في الاستوديو وتفريغ الأقدم
                if (customSoundIds.size >= 4 && prevId != null && prevId != styleId) {
                    val victim = customSoundIds.keys.firstOrNull { it != styleId && it != prevId }
                    if (victim != null) {
                        customSoundIds.remove(victim)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                        packSpaceSoundIds.remove(victim)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                        packBackspaceSoundIds.remove(victim)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                        packEnterSoundIds.remove(victim)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    }
                }
                val resIds = resolveSoundPackResources(styleId)
                val mainId = sp.load(context, resIds[0], 1)
                customSoundIds[styleId] = mainId
                if (resIds.size >= 4) {
                    packSpaceSoundIds[styleId] = sp.load(context, resIds[1], 1)
                    packBackspaceSoundIds[styleId] = sp.load(context, resIds[2], 1)
                    packEnterSoundIds[styleId] = sp.load(context, resIds[3], 1)
                }
                if (onReady != null) {
                    var waited = 0
                    while (mainId !in loadedSoundIds && waited < 400) {
                        Thread.sleep(20)
                        waited += 20
                    }
                    if (mainId in loadedSoundIds) onReady.invoke()
                }
            }
        }
    }

    fun playKeyClickSound(
        action: KeyAction,
        soundStyleId: String,
        soundEnabled: Boolean,
        masked: Boolean,
        xRatio: Float = 0.5f,
        volumePercent: Int = 75,
        pitchProfile: String = "balanced",
        respectSilentMode: Boolean = true,
        isRepeat: Boolean = false
    ) {
        if (!soundEnabled) return
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val baseSid = customSoundIds[soundStyleId]
        val dedicatedSpecialSid = if (!masked) {
            when (action) {
                KeyAction.SPACE -> packSpaceSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.BACKSPACE -> packBackspaceSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.ENTER -> packEnterSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                else -> null
            }
        } else null

        val now = SystemClock.elapsedRealtime()
        val dtMs = if (lastKeySoundTimeMs > 0L) (now - lastKeySoundTimeMs).coerceAtLeast(0L) else 500L
        lastKeySoundTimeMs = now

        val params = computePlaybackParams(
            action = action,
            hasDedicatedSpecialSample = dedicatedSpecialSid != null,
            volumePercent = volumePercent,
            pitchProfile = pitchProfile,
            dtMs = dtMs,
            isRepeat = isRepeat,
            masked = masked,
            xRatio = xRatio,
            ringerMode = ringerMode,
            respectSilentMode = respectSilentMode,
            pitchJitter = 0.97f + Random.nextFloat() * 0.06f,
            volJitter = 0.95f + Random.nextFloat() * 0.10f
        )
        if (!params.shouldPlay) return

        val sid = dedicatedSpecialSid ?: baseSid
        val sp = soundPool
        if (sp != null && sid != null && sid in loadedSoundIds) {
            if (masked) {
                if (lastMaskedStreamId != 0) runCatching { sp.stop(lastMaskedStreamId) }
                lastMaskedStreamId = runCatching {
                    sp.play(sid, params.leftVolume, params.rightVolume, 1, 0, params.pitch)
                }.getOrDefault(0)
                return
            }
            // تشغيل متعدد القنوات بدون قصّ قسري لذيول الصوت لمنع الطقطقة الرقمية
            runCatching {
                sp.play(sid, params.leftVolume, params.rightVolume, 1, 0, params.pitch)
            }
            return
        }

        // إذا لم تكن الحزمة جاهزة بعد نبدأ تحميلها فوراً دون حجب
        ensureSoundPackLoaded(soundStyleId)
        val effect = when {
            masked -> AudioManager.FX_KEYPRESS_STANDARD
            action == KeyAction.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            action == KeyAction.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            action == KeyAction.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        runCatching { audioManager?.playSoundEffect(effect, -1f) }
    }

    fun release() {
        runCatching { soundPool?.release() }
        soundPool = null
        customSoundIds.clear()
        packSpaceSoundIds.clear()
        packBackspaceSoundIds.clear()
        packEnterSoundIds.clear()
        loadedSoundIds.clear()
        activeLoadedSoundStyleId = null
        lastMaskedStreamId = 0
    }
}
