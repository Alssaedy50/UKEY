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
import kotlin.random.Random

/**
 * متحكم الصوت المستقل لكيبورد نُون:
 * يدير حزم الصوت المحلية (SoundPool) مع التوزيع المكاني والتفاعل مع سرعة الكتابة
 * ووضع التمويه الصوتي الأمني، بنقرة فورية واحدة فقط عند الضغط.
 */
class KeyboardAudioController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var soundPool: SoundPool? = null
    private val customSoundIds = HashMap<String, Int>()
    private val packSpaceSoundIds = HashMap<String, Int>()
    private val packBackspaceSoundIds = HashMap<String, Int>()
    private val packEnterSoundIds = HashMap<String, Int>()
    private val loadedSoundIds = HashSet<Int>()
    private var activeLoadedSoundStyleId: String? = null
    private var soundSpaceId: Int = 0
    private var soundBackspaceId: Int = 0
    private var soundEnterId: Int = 0
    private var lastSoundStreamId: Int = 0
    private var lastKeySoundTimeMs: Long = 0L

    fun init(initialStyleId: String) {
        if (soundPool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attrs)
            .build()
        sp.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loadedSoundIds.add(sampleId)
        }
        soundPool = sp
        scope.launch(Dispatchers.IO) {
            runCatching {
                soundSpaceId = sp.load(context, R.raw.click_key_space, 1)
                soundBackspaceId = sp.load(context, R.raw.click_key_backspace, 1)
                soundEnterId = sp.load(context, R.raw.click_key_enter, 1)
            }
            ensureSoundPackLoaded(initialStyleId)
        }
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

    fun ensureSoundPackLoaded(styleId: String) {
        val sp = soundPool ?: return
        if (activeLoadedSoundStyleId == styleId && customSoundIds.containsKey(styleId)) return
        val prevId = activeLoadedSoundStyleId
        activeLoadedSoundStyleId = styleId
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (prevId != null && prevId != styleId) {
                    customSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packSpaceSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packBackspaceSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                    packEnterSoundIds.remove(prevId)?.let { loadedSoundIds.remove(it); sp.unload(it) }
                }
                val resIds = resolveSoundPackResources(styleId)
                customSoundIds[styleId] = sp.load(context, resIds[0], 1)
                if (resIds.size >= 4) {
                    packSpaceSoundIds[styleId] = sp.load(context, resIds[1], 1)
                    packBackspaceSoundIds[styleId] = sp.load(context, resIds[2], 1)
                    packEnterSoundIds[styleId] = sp.load(context, resIds[3], 1)
                }
            }
        }
    }

    fun playKeyClickSound(
        action: KeyAction,
        soundStyleId: String,
        soundEnabled: Boolean,
        masked: Boolean,
        xRatio: Float = 0.5f
    ) {
        if (!soundEnabled) return
        val baseSid = customSoundIds[soundStyleId]
        val specialSid = if (!masked) {
            when (action) {
                KeyAction.SPACE -> packSpaceSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundSpaceId.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.BACKSPACE -> packBackspaceSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundBackspaceId.takeIf { it != 0 && it in loadedSoundIds }
                KeyAction.ENTER -> packEnterSoundIds[soundStyleId]?.takeIf { it != 0 && it in loadedSoundIds }
                    ?: soundEnterId.takeIf { it != 0 && it in loadedSoundIds }
                else -> null
            }
        } else null
        val sid = specialSid ?: baseSid
        val sp = soundPool
        if (sp != null && sid != null && sid in loadedSoundIds) {
            if (masked) {
                if (lastSoundStreamId != 0) runCatching { sp.stop(lastSoundStreamId) }
                lastSoundStreamId = runCatching { sp.play(sid, 0.30f, 0.30f, 1, 0, 1.0f) }.getOrDefault(0)
                return
            }

            val now = SystemClock.elapsedRealtime()
            val dtMs = if (lastKeySoundTimeMs > 0L) (now - lastKeySoundTimeMs).coerceAtLeast(0L) else 500L
            lastKeySoundTimeMs = now

            val (velVol, velPitchOffset) = when {
                dtMs < 110L -> 0.72f to 0.03f
                dtMs < 220L -> 0.86f to 0.01f
                else -> 1.00f to 0.00f
            }

            val (actionPitch, actionVol) = if (specialSid != null) {
                when (action) {
                    KeyAction.SPACE -> 1.00f to 1.12f
                    KeyAction.BACKSPACE -> 1.00f to 1.06f
                    KeyAction.ENTER -> 1.00f to 1.10f
                    else -> 1.00f to 1.00f
                }
            } else {
                when (action) {
                    KeyAction.SPACE -> 0.86f to 1.08f
                    KeyAction.BACKSPACE -> 0.90f to 0.96f
                    KeyAction.ENTER -> 1.08f to 1.06f
                    else -> 1.00f to 1.00f
                }
            }

            val pitchJitter = 0.965f + Random.nextFloat() * 0.07f
            val volJitter = 0.95f + Random.nextFloat() * 0.10f

            val pan = (xRatio.coerceIn(0f, 1f) - 0.5f) * 0.56f
            val leftGain = (1f - pan).coerceIn(0.65f, 1.15f)
            val rightGain = (1f + pan).coerceIn(0.65f, 1.15f)

            val baseVol = (0.56f * velVol * actionVol * volJitter).coerceIn(0.18f, 0.85f)
            val finalPitch = ((actionPitch + velPitchOffset) * pitchJitter).coerceIn(0.70f, 1.45f)
            if (lastSoundStreamId != 0) runCatching { sp.stop(lastSoundStreamId) }
            lastSoundStreamId = runCatching {
                sp.play(sid, (baseVol * leftGain).coerceAtMost(1f), (baseVol * rightGain).coerceAtMost(1f), 1, 0, finalPitch)
            }.getOrDefault(0)
            return
        }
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
        lastSoundStreamId = 0
    }
}
