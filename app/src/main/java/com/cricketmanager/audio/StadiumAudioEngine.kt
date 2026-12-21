package com.cricketmanager.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class StadiumAudioEngine(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "StadiumAudioThread").apply { isDaemon = true }
    }
    private val sampleRate = 22050

    fun playBallOutcome(
        runs: Int,
        isWicket: Boolean,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ) {
        if (hapticsEnabled) {
            when {
                isWicket -> vibratePattern(longArrayOf(0, 60, 40, 120), intArrayOf(0, 220, 0, 255))
                runs == 6 -> vibratePattern(longArrayOf(0, 45, 35, 95), intArrayOf(0, 210, 0, 240))
                runs == 4 -> vibrateOneShot(48L, 190)
                runs > 0 -> vibrateOneShot(22L, 110)
                else -> vibrateOneShot(14L, 70)
            }
        }
        if (!soundEnabled) return

        executor.execute {
            runCatching {
                val samples = when {
                    isWicket -> synthesizeWicketShatter()
                    runs == 6 -> synthesizeSixBlast()
                    runs == 4 -> synthesizeFourCrack()
                    runs > 0 -> synthesizeBatKnock(0.75)
                    else -> synthesizeSoftThud()
                }
                playPcm(samples)
            }
        }
    }

    fun playGavelSlam(soundEnabled: Boolean, hapticsEnabled: Boolean, isSold: Boolean) {
        if (hapticsEnabled) {
            if (isSold) {
                vibratePattern(longArrayOf(0, 50, 50, 90), intArrayOf(0, 200, 0, 255))
            } else {
                vibrateOneShot(24L, 130)
            }
        }
        if (!soundEnabled) return
        executor.execute {
            runCatching {
                playPcm(if (isSold) synthesizeAuctionSold() else synthesizeBatKnock(0.65))
            }
        }
    }

    fun playTrophyFanfare(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (hapticsEnabled) {
            vibratePattern(longArrayOf(0, 60, 40, 60, 40, 160), intArrayOf(0, 180, 0, 220, 0, 255))
        }
        if (!soundEnabled) return
        executor.execute {
            runCatching { playPcm(synthesizeFanfare()) }
        }
    }

    private fun synthesizeBatKnock(gain: Double): ShortArray {
        val count = (sampleRate * 0.14).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 36.0)
            val willow = sin(2.0 * PI * 680.0 * t) * 0.55 + sin(2.0 * PI * 1420.0 * t) * 0.30
            val click = (Random.nextDouble() * 2.0 - 1.0) * exp(-t * 140.0) * 0.65
            out[i] = ((willow + click) * env * gain * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeSoftThud(): ShortArray {
        val count = (sampleRate * 0.09).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 48.0)
            val tone = sin(2.0 * PI * 220.0 * t) * 0.6 + (Random.nextDouble() * 2.0 - 1.0) * 0.25
            out[i] = (tone * env * 12000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeFourCrack(): ShortArray {
        val count = (sampleRate * 0.42).toInt()
        val out = ShortArray(count)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val crack = (sin(2.0 * PI * 860.0 * t) * 0.65 + sin(2.0 * PI * 1950.0 * t) * 0.35) * exp(-t * 42.0)
            val rawNoise = Random.nextDouble() * 2.0 - 1.0
            lp += (rawNoise - lp) * 0.16
            val crowdEnv = if (t < 0.06) t / 0.06 else exp(-(t - 0.06) * 4.5)
            val chime = if (t > 0.08) sin(2.0 * PI * 880.0 * t) * exp(-(t - 0.08) * 9.0) * 0.22 else 0.0
            val mixed = crack * 0.95 + lp * crowdEnv * 0.45 + chime
            out[i] = (mixed * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeSixBlast(): ShortArray {
        val count = (sampleRate * 0.68).toInt()
        val out = ShortArray(count)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val crack = (sin(2.0 * PI * 920.0 * t) * 0.7 + sin(2.0 * PI * 2250.0 * t) * 0.35) * exp(-t * 36.0)
            val rawNoise = Random.nextDouble() * 2.0 - 1.0
            lp += (rawNoise - lp) * 0.19
            val crowdEnv = if (t < 0.12) t / 0.12 else exp(-(t - 0.12) * 2.6)
            val chord = if (t > 0.10) {
                val cEnv = exp(-(t - 0.10) * 5.0)
                (sin(2.0 * PI * 523.25 * t) + sin(2.0 * PI * 659.25 * t) + sin(2.0 * PI * 783.99 * t)) * 0.13 * cEnv
            } else 0.0
            val mixed = crack * 1.0 + lp * crowdEnv * 0.68 + chord
            out[i] = (mixed * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeWicketShatter(): ShortArray {
        val count = (sampleRate * 0.56).toInt()
        val out = ShortArray(count)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val clatter1 = sin(2.0 * PI * 1450.0 * t) * exp(-t * 28.0) * 0.65
            val clatter2 = if (t > 0.055) sin(2.0 * PI * 1880.0 * (t - 0.055)) * exp(-(t - 0.055) * 32.0) * 0.55 else 0.0
            val dropTone = sin(2.0 * PI * (340.0 - t * 220.0).coerceAtLeast(110.0) * t) * exp(-t * 5.2) * 0.38
            val rawNoise = Random.nextDouble() * 2.0 - 1.0
            lp += (rawNoise - lp) * 0.22
            val roar = lp * exp(-t * 3.5) * 0.45
            val mixed = clatter1 + clatter2 + dropTone + roar
            out[i] = (mixed * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeAuctionSold(): ShortArray {
        val count = (sampleRate * 0.48).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val gavel = sin(2.0 * PI * 360.0 * t) * exp(-t * 38.0) * 0.85
            val bell = if (t > 0.09) {
                (sin(2.0 * PI * 784.0 * t) + sin(2.0 * PI * 1046.5 * t) * 0.6) * exp(-(t - 0.09) * 6.5) * 0.45
            } else 0.0
            out[i] = ((gavel + bell) * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthesizeFanfare(): ShortArray {
        val notes = listOf(523.25, 659.25, 783.99, 1046.50)
        val noteLen = (sampleRate * 0.16).toInt()
        val out = ShortArray(noteLen * notes.size)
        notes.forEachIndexed { idx, freq ->
            for (j in 0 until noteLen) {
                val t = j.toDouble() / sampleRate
                val env = exp(-t * 5.0)
                val sig = (sin(2.0 * PI * freq * t) * 0.7 + sin(2.0 * PI * freq * 1.5 * t) * 0.25) * env
                out[idx * noteLen + j] = (sig * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return out
    }

    private fun playPcm(samples: ShortArray) {
        val byteLen = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteLen.coerceAtLeast(1024))
            .build()

        track.write(samples, 0, samples.size)
        track.play()
        val durationMs = ((samples.size * 1000L) / sampleRate) + 45L
        Thread.sleep(durationMs)
        track.stop()
        track.release()
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        runCatching {
            val vibrator = resolveVibrator() ?: return
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
        }
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        runCatching {
            val vibrator = resolveVibrator() ?: return
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
