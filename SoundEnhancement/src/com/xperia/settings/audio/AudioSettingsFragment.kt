/*
 * Copyright (C) 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xperia.settings.audio

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.preference.ListPreference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreference

class AudioSettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.audio_settings_preferences, rootKey)

        val context = requireContext()
        val resolver = context.contentResolver
        context.startService(Intent(context, SonyAudioEffectService::class.java))

        findPreference<SwitchPreference>("pref_clearaudio")?.apply {
            isChecked = Settings.Secure.getInt(resolver, SonyAudioEffectService.KEY_CLEARAUDIO, 0) == 1
            setOnPreferenceChangeListener { _, newValue ->
                Settings.Secure.putInt(
                    resolver,
                    SonyAudioEffectService.KEY_CLEARAUDIO,
                    if (newValue as Boolean) 1 else 0
                )
                true
            }
        }

        findPreference<SwitchPreference>("pref_sforce")?.apply {
            isChecked = Settings.Secure.getInt(resolver, SonyAudioEffectService.KEY_SFORCE, 0) == 1
            setOnPreferenceChangeListener { _, newValue ->
                Settings.Secure.putInt(
                    resolver,
                    SonyAudioEffectService.KEY_SFORCE,
                    if (newValue as Boolean) 1 else 0
                )
                true
            }
        }

        findPreference<SwitchPreference>("pref_xloud")?.apply {
            isChecked = Settings.Secure.getInt(resolver, SonyAudioEffectService.KEY_XLOUD, 0) == 1
            setOnPreferenceChangeListener { _, newValue ->
                Settings.Secure.putInt(
                    resolver,
                    SonyAudioEffectService.KEY_XLOUD,
                    if (newValue as Boolean) 1 else 0
                )
                true
            }
        }

        findPreference<SwitchPreference>("pref_dsee_hx")?.apply {
            val stored = Settings.Secure.getInt(resolver, SonyAudioEffectService.KEY_DSEE_HX, -1)
            isChecked = if (stored >= 0) {
                stored == 1
            } else {
                val audioManager = context.getSystemService(AudioManager::class.java)
                val param = audioManager?.getParameters(SonyAudioEffectService.PARAM_DSEE_HX_STATE)
                param?.substringAfter("${SonyAudioEffectService.PARAM_DSEE_HX_STATE}=", "")
                    ?.substringBefore(";") == "1"
            }
            setOnPreferenceChangeListener { _, newValue ->
                Settings.Secure.putInt(
                    resolver,
                    SonyAudioEffectService.KEY_DSEE_HX,
                    if (newValue as Boolean) 1 else 0
                )
                true
            }
        }

        findPreference<SwitchPreference>("pref_media_vib")?.apply {
            isChecked = Settings.Secure.getInt(resolver, SonyAudioEffectService.KEY_MEDIA_VIB, 0) == 1
            setOnPreferenceChangeListener { _, newValue ->
                Settings.Secure.putInt(
                    resolver,
                    SonyAudioEffectService.KEY_MEDIA_VIB,
                    if (newValue as Boolean) 1 else 0
                )
                true
            }
        }

        findPreference<ListPreference>("pref_media_vib_level")?.apply {
            val storedLevel = Settings.Secure.getInt(
                resolver,
                SonyAudioEffectService.KEY_MEDIA_VIB_LEVEL,
                2
            ).coerceIn(1, 3)
            value = storedLevel.toString()
            setOnPreferenceChangeListener { _, newValue ->
                val level = (newValue as String).toIntOrNull()?.coerceIn(1, 3) ?: 2
                Settings.Secure.putInt(resolver, SonyAudioEffectService.KEY_MEDIA_VIB_LEVEL, level)
                true
            }
        }
    }
}
