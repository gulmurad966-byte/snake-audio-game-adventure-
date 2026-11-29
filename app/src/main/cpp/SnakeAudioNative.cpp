#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <mutex>
#include <vector>

#include <AL/al.h>
#include <AL/alc.h>
#include <AL/alext.h>
#include <AL/efx.h>

#define TAG "SnakeAudioHRTF"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {
ALCdevice* g_device = nullptr;
ALCcontext* g_context = nullptr;
std::mutex g_mutex;
int g_sample_rate = 48000;
bool g_hrtf = false;

// Optional EFX low-pass filter, used to make far sounds duller. Resolved at runtime; absent = no dullness.
LPALGENFILTERS pGenFilters = nullptr;
LPALDELETEFILTERS pDeleteFilters = nullptr;
LPALFILTERI pFilteri = nullptr;
LPALFILTERF pFilterf = nullptr;
bool g_efx = false;

// Sources that are still playing, with their buffers. Cleaned up on each call and on stopAll/shutdown.
std::vector<std::pair<ALuint, ALuint>> g_active;

void releaseAllLocked() {
    for (auto& p : g_active) {
        alSourceStop(p.first);
        alDeleteSources(1, &p.first);
        alDeleteBuffers(1, &p.second);
    }
    g_active.clear();
}

void destroyLocked() {
    if (g_context) {
        releaseAllLocked();
        alcMakeContextCurrent(nullptr);
        alcDestroyContext(g_context);
        g_context = nullptr;
    }
    if (g_device) {
        alcCloseDevice(g_device);
        g_device = nullptr;
    }
    g_hrtf = false;
    g_efx = false;
}

jshort toPcm16(float x) {
    x = std::max(-1.0f, std::min(1.0f, x));
    return static_cast<jshort>(std::lrintf(x * 32767.0f));
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_snakeaudio_adventure_audio_RealHrtf_nativeInit(JNIEnv*, jobject, jint sampleRate) {
    std::lock_guard<std::mutex> lock(g_mutex);
    destroyLocked();
    g_sample_rate = sampleRate > 0 ? sampleRate : 48000;

    g_device = alcOpenDevice(nullptr);
    if (!g_device) {
        LOGE("alcOpenDevice failed");
        return JNI_FALSE;
    }
    if (!alcIsExtensionPresent(g_device, "ALC_SOFT_HRTF")) {
        LOGE("ALC_SOFT_HRTF is not available");
        destroyLocked();
        return JNI_FALSE;
    }

    const ALCint attrs[] = { ALC_FREQUENCY, g_sample_rate, ALC_HRTF_SOFT, ALC_TRUE, 0 };
    g_context = alcCreateContext(g_device, attrs);
    if (!g_context) {
        LOGE("alcCreateContext with HRTF failed: %s", alcGetString(g_device, alcGetError(g_device)));
        destroyLocked();
        return JNI_FALSE;
    }
    if (!alcMakeContextCurrent(g_context)) {
        LOGE("alcMakeContextCurrent failed");
        destroyLocked();
        return JNI_FALSE;
    }
    ALCint state = ALC_FALSE;
    alcGetIntegerv(g_device, ALC_HRTF_SOFT, 1, &state);
    g_hrtf = state == ALC_TRUE;
    if (g_hrtf) {
        // The game applies its own distance level, so switch OpenAL's distance attenuation off.
        alDistanceModel(AL_NONE);
        if (alcIsExtensionPresent(g_device, "ALC_EXT_EFX")) {
            pGenFilters = reinterpret_cast<LPALGENFILTERS>(alGetProcAddress("alGenFilters"));
            pDeleteFilters = reinterpret_cast<LPALDELETEFILTERS>(alGetProcAddress("alDeleteFilters"));
            pFilteri = reinterpret_cast<LPALFILTERI>(alGetProcAddress("alFilteri"));
            pFilterf = reinterpret_cast<LPALFILTERF>(alGetProcAddress("alFilterf"));
            g_efx = pGenFilters && pDeleteFilters && pFilteri && pFilterf;
        }
    }
    if (!g_hrtf) {
        LOGE("OpenAL context created without HRTF");
        destroyLocked();
    }
    return g_hrtf ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_snakeaudio_adventure_audio_RealHrtf_nativeIsActive(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_hrtf ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_snakeaudio_adventure_audio_RealHrtf_nativePlay(JNIEnv* env, jobject, jfloatArray input,
                                                        jint ahead, jint right, jfloat gain,
                                                        jfloat pitch, jfloat lowpassHf) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_hrtf || !g_context || !input) return JNI_FALSE;
    const jsize count = env->GetArrayLength(input);
    if (count <= 0) return JNI_FALSE;

    jfloat* samples = env->GetFloatArrayElements(input, nullptr);
    if (!samples) return JNI_FALSE;
    std::vector<jshort> pcm(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) pcm[static_cast<size_t>(i)] = toPcm16(samples[i]);
    env->ReleaseFloatArrayElements(input, samples, JNI_ABORT);

    ALuint buffer = 0, source = 0;
    alGenBuffers(1, &buffer);
    alBufferData(buffer, AL_FORMAT_MONO16, pcm.data(),
                 static_cast<ALsizei>(pcm.size() * sizeof(jshort)), g_sample_rate);
    alGenSources(1, &source);
    alSourcei(source, AL_SOURCE_RELATIVE, AL_TRUE);
    // OpenAL listener looks down -Z; the game uses +ahead and +right.
    alSource3f(source, AL_POSITION, static_cast<ALfloat>(right), 0.0f,
               static_cast<ALfloat>(-ahead));
    alSourcef(source, AL_GAIN, std::max(0.0f, gain));
    alSourcef(source, AL_PITCH, std::max(0.5f, std::min(2.0f, pitch)));
    if (g_efx && lowpassHf < 0.99f) {
        ALuint filter = 0;
        pGenFilters(1, &filter);
        if (filter != 0) {
            pFilteri(filter, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
            pFilterf(filter, AL_LOWPASS_GAIN, 1.0f);
            pFilterf(filter, AL_LOWPASS_GAINHF, std::max(0.05f, std::min(1.0f, lowpassHf)));
            alSourcei(source, AL_DIRECT_FILTER, static_cast<ALint>(filter));
            pDeleteFilters(1, &filter); // the source keeps its own copy of the filter settings
        }
    }
    alSourcei(source, AL_BUFFER, static_cast<ALint>(buffer));
    alSourcePlay(source);
    if (alGetError() != AL_NO_ERROR) {
        alDeleteSources(1, &source);
        alDeleteBuffers(1, &buffer);
        return JNI_FALSE;
    }

    // The source owns the buffer while playing. OpenAL will finish it; this small
    // renderer intentionally keeps one-shot voices short and lets the device mix them.
    // Cleanup is performed opportunistically on the next call.
    for (auto it = g_active.begin(); it != g_active.end();) {
        ALint state = AL_STOPPED;
        alGetSourcei(it->first, AL_SOURCE_STATE, &state);
        if (state != AL_PLAYING) {
            alDeleteSources(1, &it->first);
            alDeleteBuffers(1, &it->second);
            it = g_active.erase(it);
        } else ++it;
    }
    g_active.emplace_back(source, buffer);
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_snakeaudio_adventure_audio_RealHrtf_nativeStopAll(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_hrtf && g_context) releaseAllLocked();
}

extern "C" JNIEXPORT void JNICALL
Java_com_snakeaudio_adventure_audio_RealHrtf_nativeShutdown(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    destroyLocked();
}
