/*
 * Copyright (C) 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xperia.settings.audio

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemProperties
import android.provider.Settings
import android.util.Log
import java.lang.reflect.Method
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

class SonyAudioEffectService : Service() {

    companion object {
        private const val TAG = "SonyAudioEffectService"

        private val EFFECT_TYPE_NULL = UUID.fromString("ec7178ec-e5e1-4432-a3f4-4657e6795210")
        private val EFFECT_TYPE_AUDIOEFFECT = UUID.fromString("50786e95-da76-4557-976b-7981bdf6feb9")
        private val EFFECT_TYPE_AUDIOEFFECT_PROXY = UUID.fromString("af8da7e0-2ca1-11e3-b71d-0002a5d5c51b")

        private const val PARAM_SFORCE_ON = 1
        private const val PARAM_XLOUD_ON = 9
        private const val PARAM_CLEAR_AUDIO_PLUS_ON = 10

        const val KEY_CLEARAUDIO = "sony_audio_clearaudio"
        const val KEY_SFORCE = "sony_audio_sforce"
        const val KEY_XLOUD = "sony_audio_xloud"
        const val KEY_DSEE_HX = "sony_audio_dsee_hx"
        const val KEY_MEDIA_VIB = "sony_audio_media_vib"
        const val KEY_MEDIA_VIB_LEVEL = "sony_audio_media_vib_level"

        const val PARAM_DSEE_HX_STATE = "dsee_hx_state"
        private const val PARAM_MEDIA_VIB = "somc.media_vibration"
        private const val PARAM_MEDIA_VIB_VOL_IDX = "somc.media_vibration_vol_idx"
        private const val PARAM_MEDIA_VIB_AUD_VOL = "somc.media_vibration_audio_volume"
        private const val PARAM_SCREEN_STATE = "screen_state"

        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }

    private var sonyBundleEffect: AudioEffect? = null
    private var audioManager: AudioManager? = null
    private val handler = Handler(Looper.getMainLooper())

    private var setParameterShortMethod: Method? = null
    private var setParameterByteMethod: Method? = null

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            updateEffectsFromSettings()
        }
    }

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    audioManager?.setParameters("$PARAM_SCREEN_STATE=off")
                }
                Intent.ACTION_SCREEN_ON -> {
                    audioManager?.setParameters("$PARAM_SCREEN_STATE=on")
                    pushMediaVibrationVolume()
                }
                ACTION_VOLUME_CHANGED -> {
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    if (streamType == AudioManager.STREAM_MUSIC) {
                        pushMediaVibrationVolume()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        initReflection()
        initAudioEffect()

        contentResolver.apply {
            registerContentObserver(Settings.Secure.getUriFor(KEY_CLEARAUDIO), false, settingsObserver)
            registerContentObserver(Settings.Secure.getUriFor(KEY_SFORCE), false, settingsObserver)
            registerContentObserver(Settings.Secure.getUriFor(KEY_XLOUD), false, settingsObserver)
            registerContentObserver(Settings.Secure.getUriFor(KEY_DSEE_HX), false, settingsObserver)
            registerContentObserver(Settings.Secure.getUriFor(KEY_MEDIA_VIB), false, settingsObserver)
            registerContentObserver(Settings.Secure.getUriFor(KEY_MEDIA_VIB_LEVEL), false, settingsObserver)
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(ACTION_VOLUME_CHANGED)
        }
        registerReceiver(systemStateReceiver, filter, Context.RECEIVER_EXPORTED)

        val powerManager = getSystemService(PowerManager::class.java)
        val screenState = if (powerManager?.isInteractive != false) "on" else "off"
        audioManager?.setParameters("$PARAM_SCREEN_STATE=$screenState")

        updateEffectsFromSettings()
        Log.d(TAG, "Service started, Sony effects mapped to correct parameters.")
    }

    private fun initReflection() {
        try {
            setParameterShortMethod = AudioEffect::class.java.getMethod(
                "setParameter",
                Int::class.javaPrimitiveType,
                Short::class.javaPrimitiveType
            )
        } catch (e: NoSuchMethodException) {
            Log.w(TAG, "setParameter(int, short) unavailable, caching byte-array method fallback.")
            try {
                setParameterByteMethod = AudioEffect::class.java.getMethod(
                    "setParameter",
                    Int::class.javaPrimitiveType,
                    ByteArray::class.java
                )
            } catch (ex: Exception) {
                Log.e(TAG, "Fatal: Complete reflection failure on AudioEffect structure", ex)
            }
        }
    }

    private fun initAudioEffect() {
        if (sonyBundleEffect != null) return
        try {
            val useProxy = SystemProperties.getBoolean("audio.sony.effect.use.proxy", true)
            val effectUuid = if (useProxy) EFFECT_TYPE_AUDIOEFFECT_PROXY else EFFECT_TYPE_AUDIOEFFECT

            sonyBundleEffect = AudioEffect(EFFECT_TYPE_NULL, effectUuid, 0, 0).apply {
                enabled = true
            }
            Log.d(TAG, "AudioEffect successfully bound (proxy=$useProxy). Enabled state: ${sonyBundleEffect?.enabled}")
        } catch (e: Exception) {
            Log.e(TAG, "CRITICAL: Failed to instantiate Sony AudioEffect proxy!", e)
        }
    }

    private fun computeMediaVolumeLinear(): Float {
        val am = audioManager ?: return 1.0f
        val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (vol <= 0 || maxVol <= 0 || am.isStreamMute(AudioManager.STREAM_MUSIC)) {
            return 0.0f
        }

        val db = am.getStreamVolumeDb(
            AudioManager.STREAM_MUSIC,
            vol,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        )
        val linear = if (db.isFinite()) {
            10.0.pow(db / 20.0).toFloat()
        } else {
            vol.toFloat() / maxVol.toFloat()
        }
        return linear.coerceIn(0.05f, 1.0f)
    }

    private fun pushMediaVibrationVolume() {
        val volStr = String.format(Locale.US, "%.4f", computeMediaVolumeLinear())
        audioManager?.setParameters("$PARAM_MEDIA_VIB_AUD_VOL=$volStr")
    }

    private fun updateEffectsFromSettings() {
        val clearAudio = Settings.Secure.getInt(contentResolver, KEY_CLEARAUDIO, 0) == 1
        val sforce = Settings.Secure.getInt(contentResolver, KEY_SFORCE, 0) == 1
        val xloud = Settings.Secure.getInt(contentResolver, KEY_XLOUD, 0) == 1
        val dseeHx = Settings.Secure.getInt(contentResolver, KEY_DSEE_HX, -1)
        val mediaVib = Settings.Secure.getInt(contentResolver, KEY_MEDIA_VIB, 0).coerceIn(0, 1)
        val mediaVibLevel = Settings.Secure.getInt(contentResolver, KEY_MEDIA_VIB_LEVEL, 2).coerceIn(1, 3)
        val volStr = String.format(Locale.US, "%.4f", computeMediaVolumeLinear())

        Log.d(
            TAG,
            "Applying Sound Profiles -> ClearAudio+: $clearAudio, S-Force: $sforce, xLOUD: $xloud, DSEE HX: $dseeHx, MediaVib: $mediaVib (lvl=$mediaVibLevel, vol=$volStr)"
        )

        setSonyParameter(PARAM_CLEAR_AUDIO_PLUS_ON, clearAudio)
        setSonyParameter(PARAM_SFORCE_ON, sforce)
        setSonyParameter(PARAM_XLOUD_ON, xloud)

        if (dseeHx == 0 || dseeHx == 1) {
            audioManager?.setParameters("$PARAM_DSEE_HX_STATE=$dseeHx")
        }

        audioManager?.setParameters(
            "$PARAM_MEDIA_VIB=$mediaVib;$PARAM_MEDIA_VIB_VOL_IDX=$mediaVibLevel;$PARAM_MEDIA_VIB_AUD_VOL=$volStr"
        )
    }

    private fun setSonyParameter(paramId: Int, enabled: Boolean) {
        val effect = sonyBundleEffect ?: return
        val value = if (enabled) 1 else 0

        setParameterShortMethod?.let { method ->
            try {
                val status = method.invoke(effect, paramId, value.toShort()) as Int
                if (status == 0) {
                    Log.d(TAG, "Successfully pushed Param: $paramId -> Value: $value")
                } else {
                    Log.e(TAG, "Native AudioServer rejected paramId $paramId with status code: $status")
                }
                return
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking cached short method for param $paramId", e)
            }
        }

        setParameterByteMethod?.let { method ->
            try {
                val targetBytes = byteArrayOf(value.toByte())
                val status = method.invoke(effect, paramId, targetBytes) as Int
                Log.d(TAG, "Byte-array fallback result for param $paramId: $status")
            } catch (e: Exception) {
                Log.e(TAG, "Error invoking cached byte method for param $paramId", e)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(systemStateReceiver)
        contentResolver.unregisterContentObserver(settingsObserver)
        sonyBundleEffect?.apply {
            enabled = false
            release()
        }
        sonyBundleEffect = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
