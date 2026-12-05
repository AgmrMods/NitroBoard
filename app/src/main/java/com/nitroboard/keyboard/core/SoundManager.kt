package com.nitroboard.keyboard.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.nitroboard.keyboard.R
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * Mekanik klavye sesleri. SoundPool kullanır: örnekler önceden belleğe çözülür,
 * [play] çağrısı bloklamaz ve ana iş parçacığını geciktirmez.
 *
 * Ses kapalıyken [release] çağrılır; böylece havuz ve örnekler bellekte tutulmaz.
 */
class SoundManager(context: Context) {

    private val appContext = context.applicationContext
    private val kinds = SoundKind.values()

    private var pool: SoundPool? = null
    private val sampleIds = IntArray(kinds.size)
    private val loaded = AtomicIntegerArray(kinds.size)
    private var rateIndex = 0

    /** Havuzu kurar ve örnekleri yükler. Tekrar çağrılması zararsızdır. */
    fun prepare() {
        if (pool != null) return
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(attrs)
                .build()
            sp.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    for (i in sampleIds.indices) {
                        if (sampleIds[i] == sampleId) loaded.set(i, 1)
                    }
                }
            }
            for (kind in kinds) {
                sampleIds[kind.ordinal] = sp.load(appContext, rawFor(kind), 1)
            }
            pool = sp
        } catch (e: Exception) {
            // Ses alt sistemi kullanılamıyorsa klavye sessiz çalışmaya devam eder.
            releaseQuietly()
        }
    }

    /** Ses çalar. Havuz hazır değilse veya örnek yüklenmediyse sessizce atlar. */
    fun play(kind: SoundKind, gain: Float) {
        val sp = pool ?: return
        val idx = kind.ordinal
        if (loaded.get(idx) == 0 || gain <= 0f) return
        // Küçük hız farkları tekrar eden "makine gibi" sesi önler; ek tahsis yapmaz.
        val rate = RATES[rateIndex]
        rateIndex = if (rateIndex + 1 == RATES.size) 0 else rateIndex + 1
        try {
            sp.play(sampleIds[idx], gain, gain, 1, 0, rate)
        } catch (e: Exception) {
            // yoksay
        }
    }

    /** Havuzu ve örnekleri serbest bırakır. */
    fun release() {
        releaseQuietly()
    }

    private fun releaseQuietly() {
        val sp = pool
        pool = null
        for (i in sampleIds.indices) {
            sampleIds[i] = 0
            loaded.set(i, 0)
        }
        try {
            sp?.release()
        } catch (e: Exception) {
            // yoksay
        }
    }

    private fun rawFor(kind: SoundKind): Int = when (kind) {
        SoundKind.CLICK -> R.raw.key_click
        SoundKind.SPACE -> R.raw.key_space
        SoundKind.SPECIAL -> R.raw.key_special
    }

    private companion object {
        const val MAX_STREAMS = 6
        val RATES = floatArrayOf(1.0f, 0.97f, 1.03f, 0.99f, 1.02f)
    }
}
