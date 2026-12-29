// Copyright (C) 2026 The LineageOS Project
// SPDX-License-Identifier: Apache-2.0
#define LOG_TAG "SonyAudioPolicy"

#include <AudioPolicyManager.h>
#include <log/log.h>
#include <media/AudioParameter.h>
#include <utils/String8.h>

namespace android::sony {

class PolicyManager final : public AudioPolicyManager {
   public:
    PolicyManager(const sp<const AudioPolicyConfig>& config, EngineInstance&& engine,
                  AudioPolicyClientInterface* client)
        : AudioPolicyManager(config, std::move(engine), client) {}

    audio_offload_mode_t getOffloadSupport(const audio_offload_info_t& offloadInfo) override {
        if (offloadInfo.stream_type == AUDIO_STREAM_MUSIC) {
            AudioParameter params;
            params.addInt(String8("dsee_codec"), static_cast<int>(offloadInfo.format));
            params.addInt(String8("dsee_avg_bitrate"), static_cast<int>(offloadInfo.bit_rate));
            params.addInt(String8("dsee_has_video"), offloadInfo.has_video ? 1 : 0);
            mpClientInterface->setParameters(AUDIO_IO_HANDLE_NONE, params.toString());

            if (!offloadInfo.has_video && isDseeEnabled()) {
                ALOGV("getOffloadSupport: DSEE Ultimate enabled, returning "
                      "AUDIO_OFFLOAD_NOT_SUPPORTED");
                return AUDIO_OFFLOAD_NOT_SUPPORTED;
            }
        }
        return AudioPolicyManager::getOffloadSupport(offloadInfo);
    }

    status_t getOutputForAttr(const audio_attributes_t* attr, audio_io_handle_t* output,
                              audio_session_t session, audio_stream_type_t* stream,
                              const AttributionSourceState& attribution, audio_config_t* config,
                              audio_output_flags_t* flags, DeviceIdVector* selectedDevices,
                              audio_port_handle_t* port,
                              std::vector<audio_io_handle_t>* secondaryOutputs,
                              output_type_t* outputType, bool* spatialized,
                              bool* bitPerfect) override {
        if (shouldPromoteToDirectPcm(attr, stream, config, flags) && isDseeEnabled()) {
            mpClientInterface->setParameters(AUDIO_IO_HANDLE_NONE, String8("dsee_has_video=0"));

            const audio_output_flags_t origFlags = *flags;
            const audio_config_t origConfig = *config;
            const audio_stream_type_t origStream =
                stream != nullptr ? *stream : AUDIO_STREAM_DEFAULT;

            *flags = AUDIO_OUTPUT_FLAG_DIRECT;
            const status_t result = AudioPolicyManager::getOutputForAttr(
                attr, output, session, stream, attribution, config, flags, selectedDevices, port,
                secondaryOutputs, outputType, spatialized, bitPerfect);
            if (result == OK) {
                ALOGV("getOutputForAttr: promoted music track to direct_pcm for DSEE Ultimate");
                return OK;
            }

            *flags = origFlags;
            *config = origConfig;
            if (stream != nullptr) {
                *stream = origStream;
            }
        }

        return AudioPolicyManager::getOutputForAttr(
            attr, output, session, stream, attribution, config, flags, selectedDevices, port,
            secondaryOutputs, outputType, spatialized, bitPerfect);
    }

   private:
    bool isDseeEnabled() const {
        const String8 key("dsee_hx_state");
        const String8 reply = mpClientInterface->getParameters(AUDIO_IO_HANDLE_NONE, key);
        AudioParameter params(reply);
        int state = 0;
        return params.getInt(key, state) == NO_ERROR && state == 1;
    }

    static bool shouldPromoteToDirectPcm(const audio_attributes_t* attr,
                                         const audio_stream_type_t* stream,
                                         const audio_config_t* config,
                                         const audio_output_flags_t* flags) {
        if (config == nullptr || flags == nullptr) {
            return false;
        }

        const bool isMusicStream =
            (stream != nullptr && *stream == AUDIO_STREAM_MUSIC) ||
            (attr != nullptr && attr->usage == AUDIO_USAGE_MEDIA &&
             attr->content_type != AUDIO_CONTENT_TYPE_SPEECH &&
             attr->content_type != AUDIO_CONTENT_TYPE_SONIFICATION &&
             attr->content_type != AUDIO_CONTENT_TYPE_MOVIE);
        if (!isMusicStream || config->offload_info.has_video) {
            return false;
        }

        if (((*flags) & ~AUDIO_OUTPUT_FLAG_DEEP_BUFFER) != 0) {
            return false;
        }

        if (config->format != AUDIO_FORMAT_PCM_16_BIT ||
            config->channel_mask != AUDIO_CHANNEL_OUT_STEREO ||
            config->sample_rate == 0 || config->sample_rate > 48000) {
            return false;
        }

        return true;
    }
};

}  // namespace android::sony

extern "C" android::AudioPolicyInterface* createAudioPolicyManager(
    android::AudioPolicyClientInterface* client) {
    using namespace android;
    sony::PolicyManager* manager;
    media::AudioPolicyConfig halConfig;
    if (client->getAudioPolicyConfig(&halConfig) == OK) {
        auto config = AudioPolicyConfig::loadFromApmAidlConfigWithFallback(halConfig);
        manager = new sony::PolicyManager(
            config,
            loadApmEngineLibraryAndCreateEngine(config->getEngineLibraryNameSuffix(),
                                                halConfig.engineConfig),
            client);
    } else {
        auto config = AudioPolicyConfig::loadFromApmXmlConfigWithFallback();
        manager = new sony::PolicyManager(
            config, loadApmEngineLibraryAndCreateEngine(config->getEngineLibraryNameSuffix()),
            client);
    }
    if (manager->initialize() != NO_ERROR) {
        delete manager;
        return nullptr;
    }
    return manager;
}

extern "C" void destroyAudioPolicyManager(android::AudioPolicyInterface* manager) {
    delete manager;
}
