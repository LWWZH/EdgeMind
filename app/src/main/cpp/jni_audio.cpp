#include <android/log.h>
#include <jni.h>

#include <atomic>
#include <cstdio>
#include <string>
#include <vector>

#include "audiocpp.h"

// Thin JNI wrapper around the audio.cpp C API (ABI 0.8), linked against the
// separately built libaudiocpp.so whose export list is restricted to
// audiocpp_* symbols by upstream's version script — so its bundled ggml copy
// can never collide with libedgemind_llama's.
//
// The Kotlin side owns the PCM buffers (decoded attachments for ASR, playback
// buffers for TTS). All entry points must be called from a single thread
// (audio contexts are not thread-safe); JniAudioEngine enforces that.
// nativeRequestStop is the one exception: audiocpp_cancel_session is
// documented thread-safe while a run is active.

#define LOG_TAG "edgemind_audio"
#define LOGi(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGe(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

audiocpp_registry *g_registry = nullptr;
audiocpp_model *g_model = nullptr;
std::atomic<audiocpp_session *> g_active_session{nullptr};
std::atomic<bool> g_stop{false};
int g_threads = 4;
int g_last_synthesize_rate = 0;
std::string g_last_error;

void forward_log(audiocpp_log_level level, const char *text, void *) {
    if (!text) {
        return;
    }
    int prio = ANDROID_LOG_INFO;
    switch (level) {
        case AUDIOCPP_LOG_LEVEL_DEBUG: prio = ANDROID_LOG_DEBUG; break;
        case AUDIOCPP_LOG_LEVEL_WARN: prio = ANDROID_LOG_WARN; break;
        case AUDIOCPP_LOG_LEVEL_ERROR: prio = ANDROID_LOG_ERROR; break;
        default: break;
    }
    __android_log_print(prio, LOG_TAG, "%s", text);
}

void capture_error() {
    const char *detail = audiocpp_last_error();
    g_last_error = detail ? detail : "";
}

void free_resources() {
    g_active_session.store(nullptr);
    if (g_model) {
        audiocpp_model_free(g_model);
        g_model = nullptr;
    }
    if (g_registry) {
        audiocpp_registry_free(g_registry);
        g_registry = nullptr;
    }
    g_last_synthesize_rate = 0;
}

std::string join_languages(const audiocpp_model *model) {
    std::string out;
    const size_t count = audiocpp_model_language_count(model);
    for (size_t i = 0; i < count; ++i) {
        const char *lang = nullptr;
        if (audiocpp_model_language(model, i, &lang) == AUDIOCPP_OK && lang && lang[0]) {
            if (!out.empty()) {
                out += ',';
            }
            out += lang;
        }
    }
    return out;
}

// Result text/language joined with a unit separator, mirroring JniLlamaEngine.
std::string pack_text_result(const audiocpp_result *result) {
    const char *text = nullptr;
    const char *language = nullptr;
    std::string out;
    if (audiocpp_result_text(result, &text, &language) == AUDIOCPP_OK) {
        out += text ? text : "";
        out += '\x1f';
        out += language ? language : "";
    }
    return out;
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeInit(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    const uint32_t abi = audiocpp_abi_version();
    // Require ABI major 0, minor >= 8 (audiocpp_cancel_session).
    if ((abi >> 16) != AUDIOCPP_ABI_VERSION_MAJOR || (abi & 0xffff) < 0x0800) {
        g_last_error = "audio.cpp ABI " + std::to_string(abi) + " is older than the required 0.8.x";
        LOGe("%s", g_last_error.c_str());
        return 1;
    }
    audiocpp_log_set(forward_log, nullptr);
    LOGi("audio.cpp initialised: abi=0x%x build=%s",
         abi, audiocpp_build_version() ? audiocpp_build_version() : "?");
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeLoad(
        JNIEnv *env, jobject thiz, jstring j_model_path, jint threads, jstring j_family_hint) {
    (void) thiz;
    free_resources();
    g_threads = threads > 0 ? threads : 4;
    g_stop.store(false);

    const char *model_path = env->GetStringUTFChars(j_model_path, nullptr);
    if (!model_path) {
        g_last_error = "null model path";
        return 1;
    }
    const char *family_hint = j_family_hint ? env->GetStringUTFChars(j_family_hint, nullptr) : nullptr;

    audiocpp_status rc = audiocpp_registry_create(nullptr, &g_registry);
    if (rc == AUDIOCPP_OK) {
        audiocpp_model_config config = {family_hint, nullptr, nullptr, nullptr};
        rc = audiocpp_model_load(g_registry, model_path, &config, nullptr, &g_model);
        if (rc != AUDIOCPP_OK) {
            capture_error();
            if (g_last_error.empty()) {
                g_last_error = audiocpp_status_string(rc);
            }
        }
    } else {
        capture_error();
    }

    if (family_hint) {
        env->ReleaseStringUTFChars(j_family_hint, family_hint);
    }
    env->ReleaseStringUTFChars(j_model_path, model_path);

    if (rc != AUDIOCPP_OK || !g_model) {
        LOGe("audiocpp_model_load failed: %s", g_last_error.c_str());
        free_resources();
        return 2;
    }
    return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeModelInfo(JNIEnv *env, jobject thiz) {
    (void) thiz;
    if (!g_model) {
        return nullptr;
    }
    const char *description = audiocpp_model_description(g_model);
    const char *family = audiocpp_model_family(g_model);
    const uint32_t abi = audiocpp_abi_version();
    char abi_str[16];
    snprintf(abi_str, sizeof(abi_str), "%u.%u.%u",
             (abi >> 16) & 0xff, (abi >> 8) & 0xff, abi & 0xff);

    std::string out;
    out += description ? description : "";
    out += '\x1f';
    out += family ? family : "";
    out += '\x1f';
    out += audiocpp_model_supports(g_model, "asr", "offline") ? "1" : "0";
    out += '\x1f';
    out += audiocpp_model_supports(g_model, "tts", "offline") ? "1" : "0";
    out += '\x1f';
    out += audiocpp_model_supports_timestamps(g_model) ? "1" : "0";
    out += '\x1f';
    out += join_languages(g_model);
    out += '\x1f';
    out += abi_str;
    out += '\x1f';
    const char *build = audiocpp_build_version();
    out += build ? build : "";
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeUnload(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    g_stop.store(true);
    free_resources();
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeRequestStop(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    g_stop.store(true);
    audiocpp_session *session = g_active_session.load();
    if (session) {
        audiocpp_cancel_session(session);
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeLastError(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return env->NewStringUTF(g_last_error.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeTranscribe(
        JNIEnv *env, jobject thiz, jfloatArray j_samples, jint sample_rate, jstring j_language) {
    (void) thiz;
    if (!g_model) {
        g_last_error = "no audio model loaded";
        return nullptr;
    }
    const jsize len = j_samples ? env->GetArrayLength(j_samples) : 0;
    if (len <= 0 || sample_rate <= 0) {
        g_last_error = "empty audio";
        return nullptr;
    }
    std::vector<float> samples(static_cast<size_t>(len));
    env->GetFloatArrayRegion(j_samples, 0, len, samples.data());

    const char *language = j_language ? env->GetStringUTFChars(j_language, nullptr) : nullptr;

    g_stop.store(false);
    audiocpp_backend_config backend = {"cpu", 0, g_threads};
    audiocpp_session *session = nullptr;
    audiocpp_result *result = nullptr;
    audiocpp_request *request = nullptr;
    audiocpp_status rc = audiocpp_session_create(g_model, "asr", "offline", &backend, nullptr, &session);
    std::string packed;
    if (rc == AUDIOCPP_OK) {
        g_active_session.store(session);
        request = audiocpp_request_create();
        rc = audiocpp_request_set_audio(request, samples.data(), samples.size(),
                                         sample_rate, 1);
        if (rc == AUDIOCPP_OK) {
            // Fixed chunking avoids the families' default Silero VAD lookup,
            // which resolves assets/ relative to a working directory Android
            // does not provide. Every ASR family we ship declares this option.
            audiocpp_request_set_option(request, "audio_chunk_mode", "fixed");
            if (language && language[0]) {
                // Only families declaring a language option receive it; the UI
                // passes null (auto-detect) by default.
                audiocpp_request_set_option(request, "language", language);
            }
            rc = audiocpp_session_run(session, request, &result);
        }
        if (rc == AUDIOCPP_OK && result) {
            packed = pack_text_result(result);
        } else {
            capture_error();
            if (g_last_error.empty()) {
                g_last_error = audiocpp_status_string(rc);
            }
        }
        g_active_session.store(nullptr);
    } else {
        capture_error();
    }

    if (request) {
        audiocpp_request_free(request);
    }
    if (result) {
        audiocpp_result_free(result);
    }
    if (session) {
        audiocpp_session_free(session);
    }
    if (language) {
        env->ReleaseStringUTFChars(j_language, language);
    }

    if (rc != AUDIOCPP_OK) {
        LOGe("transcribe failed (%d): %s", rc, g_last_error.c_str());
        return nullptr;
    }
    return env->NewStringUTF(packed.c_str());
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeSynthesize(
        JNIEnv *env, jobject thiz, jstring j_text, jstring j_voice_id, jfloat speed) {
    (void) thiz;
    if (!g_model) {
        g_last_error = "no audio model loaded";
        return nullptr;
    }
    const char *text = env->GetStringUTFChars(j_text, nullptr);
    if (!text) {
        g_last_error = "null text";
        return nullptr;
    }
    const char *voice_id = j_voice_id ? env->GetStringUTFChars(j_voice_id, nullptr) : nullptr;

    g_stop.store(false);
    g_last_synthesize_rate = 0;
    audiocpp_backend_config backend = {"cpu", 0, g_threads};
    audiocpp_session *session = nullptr;
    audiocpp_result *result = nullptr;
    audiocpp_request *request = nullptr;
    audiocpp_status rc = audiocpp_session_create(g_model, "tts", "offline", &backend, nullptr, &session);
    std::vector<float> samples;
    if (rc == AUDIOCPP_OK) {
        g_active_session.store(session);
        request = audiocpp_request_create();
        rc = audiocpp_request_set_text(request, text, nullptr);
        if (rc == AUDIOCPP_OK && voice_id && voice_id[0]) {
            // Generic TaskRequest voice field: families map it to their own
            // voice conventions (e.g. PocketTTS' packaged "alba" voice).
            audiocpp_request_set_voice_id(request, voice_id);
        }
        if (rc == AUDIOCPP_OK && speed > 0.0f && (speed < 0.999f || speed > 1.001f)) {
            audiocpp_request_set_speaking_rate(request, speed);
        }
        if (rc == AUDIOCPP_OK) {
            rc = audiocpp_session_run(session, request, &result);
        }
        if (rc == AUDIOCPP_OK && result) {
            const float *pcm = nullptr;
            size_t frames = 0;
            int rate = 0;
            int channels = 0;
            rc = audiocpp_result_audio(result, &pcm, &frames, &rate, &channels);
            if (rc == AUDIOCPP_OK && pcm && frames > 0 && channels > 0) {
                g_last_synthesize_rate = rate;
                if (channels == 1) {
                    samples.assign(pcm, pcm + frames);
                } else {
                    samples.reserve(frames);
                    for (size_t i = 0; i < frames; ++i) {
                        float sum = 0.0f;
                        for (int ch = 0; ch < channels; ++ch) {
                            sum += pcm[i * static_cast<size_t>(channels) + static_cast<size_t>(ch)];
                        }
                        samples.push_back(sum / static_cast<float>(channels));
                    }
                }
            } else if (rc == AUDIOCPP_OK) {
                rc = AUDIOCPP_ERR_RUNTIME;
            }
        }
        if (rc != AUDIOCPP_OK) {
            capture_error();
            if (g_last_error.empty()) {
                g_last_error = audiocpp_status_string(rc);
            }
        }
        g_active_session.store(nullptr);
    } else {
        capture_error();
    }

    if (request) {
        audiocpp_request_free(request);
    }
    if (result) {
        audiocpp_result_free(result);
    }
    if (session) {
        audiocpp_session_free(session);
    }
    if (voice_id) {
        env->ReleaseStringUTFChars(j_voice_id, voice_id);
    }
    env->ReleaseStringUTFChars(j_text, text);

    if (rc != AUDIOCPP_OK) {
        LOGe("synthesize failed (%d): %s", rc, g_last_error.c_str());
        return nullptr;
    }
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(samples.size()));
    if (!samples.empty()) {
        env->SetFloatArrayRegion(out, 0, static_cast<jsize>(samples.size()), samples.data());
    }
    return out;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniAudioEngine_nativeSynthesizeRate(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return g_last_synthesize_rate;
}
