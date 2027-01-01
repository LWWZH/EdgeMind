#include <android/log.h>
#include <jni.h>

#include <atomic>
#include <cerrno>
#include <cstring>
#include <mutex>
#include <spawn.h>
#include <string>
#include <sys/types.h>
#include <vector>

#include "stable-diffusion.h"

// Thin JNI wrapper around the stable-diffusion.cpp C API at the pinned
// upstream commit (third_party/stable-diffusion.cpp, see .gitmodules).
// The upstream static libraries (stable-diffusion + ggml) are linked into
// this single .so and hidden by jni_sd.map / --exclude-libs,ALL, so the
// bundled ggml copy can never collide with libedgemind_llama's in-process.
//
// The Kotlin side owns the generated RGB buffers. All entry points except
// nativeRequestStop/nativeProgress must be called from a single thread
// (sd contexts are not thread-safe for concurrent generation); JniSdEngine
// enforces that. nativeRequestStop calls sd_cancel_generation, which is
// safe while a generation is running on another thread.

#define LOG_TAG "edgemind_sd"
#define LOGi(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGe(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

sd_ctx_t *g_ctx = nullptr;
std::atomic<bool> g_generating{false};
std::atomic<float> g_progress{-1.0f};
std::atomic<int> g_progress_step{0};
std::atomic<int> g_progress_total{0};
int g_generated_width = 0;
int g_generated_height = 0;
std::string g_last_error;

void capture_error() {
    const char *detail = sd_get_last_error();
    g_last_error = detail ? detail : "";
}

void forward_log(sd_log_level_t level, const char *text, void *) {
    if (!text) {
        return;
    }
    int prio = ANDROID_LOG_INFO;
    switch (level) {
        case SD_LOG_DEBUG: prio = ANDROID_LOG_DEBUG; break;
        case SD_LOG_WARN: prio = ANDROID_LOG_WARN; break;
        case SD_LOG_ERROR: prio = ANDROID_LOG_ERROR; break;
        default: break;
    }
    __android_log_print(prio, LOG_TAG, "%s", text);
}

void on_progress(const sd_generation_progress_t *progress, void *) {
    if (!progress || !progress->stage) {
        return;
    }
    // Each sampling pass starts at completed == 0 and reports totals per pass;
    // mirrored 1:1 into the atomics the Kotlin side polls.
    if (std::strcmp(progress->stage, "sampling") == 0 && progress->total > 0) {
        g_progress_step.store(static_cast<int>(progress->completed));
        g_progress_total.store(static_cast<int>(progress->total));
        g_progress.store(static_cast<float>(progress->completed) /
                         static_cast<float>(progress->total));
    }
}

void free_context() {
    g_generating.store(false);
    if (g_ctx) {
        sd_ctx_free(g_ctx);
        g_ctx = nullptr;
    }
    g_generated_width = 0;
    g_generated_height = 0;
    g_progress.store(-1.0f);
    g_progress_step.store(0);
    g_progress_total.store(0);
}

bool set_string_opt(sd_opt_t *opt, const char *key, const char *value) {
    if (!value || !value[0]) {
        return true;
    }
    if (sd_opt_set_string(opt, key, value) != SD_STATUS_OK) {
        capture_error();
        if (g_last_error.empty()) {
            g_last_error = std::string("rejected option ") + key;
        }
        return false;
    }
    return true;
}

std::string utf_chars(JNIEnv *env, jstring value) {
    if (!value) {
        return "";
    }
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) {
        return "";
    }
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeInit(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    sd_set_log_callback(forward_log, nullptr, false);
    const char *version = sd_version();
    LOGi("stable-diffusion.cpp initialised: version=%s", version ? version : "?");
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeLoad(
        JNIEnv *env, jobject thiz, jstring j_model_path, jstring j_diffusion_model_path,
        jstring j_clip_l_path, jstring j_clip_g_path, jstring j_vae_path,
        jstring j_taesd_path, jint threads) {
    (void) thiz;
    free_context();
    g_last_error.clear();

    const std::string model_path = utf_chars(env, j_model_path);
    const std::string diffusion_path = utf_chars(env, j_diffusion_model_path);
    const std::string clip_l = utf_chars(env, j_clip_l_path);
    const std::string clip_g = utf_chars(env, j_clip_g_path);
    const std::string vae = utf_chars(env, j_vae_path);
    const std::string taesd = utf_chars(env, j_taesd_path);

    sd_ctx_opt_t *opt = sd_ctx_opt_create();
    if (!opt) {
        g_last_error = "failed to allocate stable-diffusion context options";
        return 1;
    }

    bool ok = true;
    // Split packages (diffusion model + encoders + VAE) set
    // diffusion_model_path; all-in-one checkpoints set model_path instead.
    if (!diffusion_path.empty()) {
        ok = set_string_opt(opt, "diffusion_model_path", diffusion_path.c_str());
    } else {
        ok = set_string_opt(opt, "model_path", model_path.c_str());
    }
    ok = ok && set_string_opt(opt, "clip_l_path", clip_l.c_str());
    ok = ok && set_string_opt(opt, "clip_g_path", clip_g.c_str());
    ok = ok && set_string_opt(opt, "vae_path", vae.c_str());
    ok = ok && set_string_opt(opt, "taesd_path", taesd.c_str());
    if (ok && sd_opt_set_int(opt, "n_threads", threads > 0 ? threads : 4) != SD_STATUS_OK) {
        capture_error();
        ok = false;
    }

    sd_status_t rc = SD_STATUS_LOAD_FAILED;
    if (ok) {
        rc = sd_ctx_create(opt, &g_ctx);
        if (rc != SD_STATUS_OK) {
            capture_error();
            g_ctx = nullptr;
        }
    }
    sd_opt_free(opt);
    if (!ok || !g_ctx) {
        LOGe("sd_ctx_create failed: %s", g_last_error.c_str());
        return 2;
    }

    // Register progress reporting, then preload component weights so a
    // corrupt/incomplete package fails here with a readable error instead of
    // half-way through the first generation.
    sd_progress_options_t progress_options{};
    progress_options.console_progress = false;
    progress_options.preview.mode = nullptr;
    progress_options.preview.interval = 0;
    progress_options.preview.denoised = false;
    progress_options.preview.noisy = false;
    sd_ctx_set_progress_callback(g_ctx, on_progress, nullptr, &progress_options);

    rc = sd_ctx_preload_models(g_ctx);
    if (rc != SD_STATUS_OK) {
        capture_error();
        LOGe("sd_ctx_preload_models failed: %s", g_last_error.c_str());
        free_context();
        return 3;
    }

    if (!sd_ctx_supports_image_generation(g_ctx)) {
        g_last_error = "the loaded checkpoint does not support image generation";
        free_context();
        return 4;
    }
    LOGi("stable-diffusion model loaded (preload ok)");
    return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeModelInfo(JNIEnv *env, jobject thiz) {
    (void) thiz;
    std::string out;
    const char *lib_version = sd_version();
    out += lib_version ? lib_version : "";
    out += '\x1f';
    if (g_ctx) {
        const char *model_version = sd_get_model_version_name(g_ctx);
        out += model_version ? model_version : "";
    }
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeUnload(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    free_context();
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeProgress(JNIEnv *env, jobject thiz) {
    (void) thiz;
    float values[3] = {g_progress.load(), static_cast<float>(g_progress_step.load()),
                       static_cast<float>(g_progress_total.load())};
    jfloatArray out = env->NewFloatArray(3);
    env->SetFloatArrayRegion(out, 0, 3, values);
    return out;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeGeneratedWidth(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return g_generated_width;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeGeneratedHeight(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return g_generated_height;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeGenerate(
        JNIEnv *env, jobject thiz, jstring j_prompt, jstring j_negative_prompt,
        jint width, jint height, jint steps, jfloat cfg, jlong seed, jstring j_method) {
    (void) thiz;
    if (!g_ctx) {
        g_last_error = "no image model loaded";
        return nullptr;
    }
    const std::string prompt = utf_chars(env, j_prompt);
    const std::string negative = utf_chars(env, j_negative_prompt);
    const std::string method = utf_chars(env, j_method);

    sd_img_gen_opt_t *opt = sd_img_gen_opt_create();
    if (!opt) {
        g_last_error = "failed to allocate generation options";
        return nullptr;
    }

    bool ok = true;
    ok = ok && set_string_opt(opt, "prompt", prompt.c_str());
    ok = ok && set_string_opt(opt, "negative_prompt", negative.c_str());
    ok = ok && sd_opt_set_int(opt, "width", width) == SD_STATUS_OK;
    ok = ok && sd_opt_set_int(opt, "height", height) == SD_STATUS_OK;
    ok = ok && sd_opt_set_int(opt, "seed", static_cast<int64_t>(seed)) == SD_STATUS_OK;
    ok = ok && sd_opt_set_int(opt, "sample.steps", steps) == SD_STATUS_OK;
    ok = ok && set_string_opt(opt, "sample.method", method.c_str());
    ok = ok && sd_opt_set_float(opt, "sample.guidance.txt_cfg", cfg) == SD_STATUS_OK;
    if (!ok) {
        capture_error();
        sd_opt_free(opt);
        LOGe("generation options rejected: %s", g_last_error.c_str());
        return nullptr;
    }

    g_progress.store(0.0f);
    g_progress_step.store(0);
    g_progress_total.store(steps);
    g_generated_width = 0;
    g_generated_height = 0;
    g_generating.store(true);

    sd_result_t *result = nullptr;
    sd_status_t rc = sd_generate_image(g_ctx, opt, &result);
    g_generating.store(false);
    sd_opt_free(opt);

    if (rc != SD_STATUS_OK || !result) {
        capture_error();
        if (rc == SD_STATUS_CANCELLED) {
            g_last_error = "generation cancelled";
        } else if (g_last_error.empty()) {
            g_last_error = "image generation failed (status " + std::to_string(rc) + ")";
        }
        LOGe("sd_generate_image failed (%d): %s", rc, g_last_error.c_str());
        if (result) {
            sd_result_free(result);
        }
        return nullptr;
    }

    jbyteArray out = nullptr;
    if (sd_result_get_kind(result) != SD_RESULT_IMAGE || sd_result_get_image_count(result) == 0) {
        g_last_error = "generation produced no image";
    } else {
        const sd_tensor_t *image = sd_result_get_image(result, 0);
        // Images are U8 [C, W, H] with the channel axis most contiguous.
        if (!image || sd_tensor_type(image) != SD_TENSOR_U8 || sd_tensor_rank(image) != 3) {
            g_last_error = "unexpected result tensor";
        } else {
            const int64_t channels = sd_tensor_dim(image, 0);
            const int64_t w = sd_tensor_dim(image, 1);
            const int64_t h = sd_tensor_dim(image, 2);
            const auto *data = static_cast<const uint8_t *>(sd_tensor_data(image));
            const size_t expected = static_cast<size_t>(channels * w * h);
            if (!data || channels != 3 || w <= 0 || h <= 0 ||
                sd_tensor_byte_size(image) < expected) {
                g_last_error = "unexpected result tensor shape";
            } else {
                // Planar CHW -> interleaved RGB, the layout Bitmap expects.
                std::vector<uint8_t> rgb(expected);
                for (int64_t y = 0; y < h; ++y) {
                    for (int64_t x = 0; x < w; ++x) {
                        const size_t pixel = static_cast<size_t>(y * w + x);
                        const size_t base = static_cast<size_t>(x + w * y);
                        rgb[pixel * 3 + 0] = data[0 + channels * base];
                        rgb[pixel * 3 + 1] = data[1 + channels * base];
                        rgb[pixel * 3 + 2] = data[2 + channels * base];
                    }
                }
                out = env->NewByteArray(static_cast<jsize>(rgb.size()));
                if (out) {
                    env->SetByteArrayRegion(
                            out, 0, static_cast<jsize>(rgb.size()),
                            reinterpret_cast<const jbyte *>(rgb.data()));
                    g_generated_width = static_cast<int>(w);
                    g_generated_height = static_cast<int>(h);
                } else {
                    g_last_error = "could not allocate the generated image buffer";
                }
            }
        }
    }
    if (!out) {
        LOGe("result extraction failed: %s", g_last_error.c_str());
    }
    sd_result_free(result);
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeLastError(JNIEnv *env, jobject thiz) {
    (void) thiz;
    return env->NewStringUTF(g_last_error.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniSdEngine_nativeRequestStop(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    if (g_generating.load() && g_ctx) {
        sd_cancel_generation(g_ctx, SD_CANCEL_ALL);
    }
}

// ---------------------------------------------------------------------------
// posix_spawn shims.
//
// Upstream's ffmpeg_process.cpp (DGL ffmpeg subprocess support, never used
// by text-to-image generation) calls the posix_spawn family, which Bionic
// only provides from API 28. The sd sub-build compiles at android-28, but
// this wrapper links at the app's minSdk (API 26), whose stub library has
// no such symbols — so the link fails and, without definitions, the .so
// would not load below API 28 either. These local stubs (hidden by
// jni_sd.map) satisfy the linker; if ffmpeg support is ever invoked it
// fails cleanly with ENOSYS instead of taking the process down.
// ---------------------------------------------------------------------------

extern "C" {

int posix_spawn_file_actions_init(posix_spawn_file_actions_t *) {
    return ENOSYS;
}

int posix_spawn_file_actions_destroy(posix_spawn_file_actions_t *) {
    return ENOSYS;
}

int posix_spawn_file_actions_adddup2(posix_spawn_file_actions_t *, int, int) {
    return ENOSYS;
}

int posix_spawn_file_actions_addclose(posix_spawn_file_actions_t *, int) {
    return ENOSYS;
}

int posix_spawn_file_actions_addopen(posix_spawn_file_actions_t *, int, const char *, int, ...) {
    return ENOSYS;
}

int posix_spawn(pid_t *, const char *, const posix_spawn_file_actions_t *,
                const posix_spawnattr_t *, char *const [], char *const []) {
    return ENOSYS;
}

int posix_spawnp(pid_t *, const char *, const posix_spawn_file_actions_t *,
                 const posix_spawnattr_t *, char *const [], char *const []) {
    return ENOSYS;
}

int posix_spawnattr_init(posix_spawnattr_t *) {
    return ENOSYS;
}

int posix_spawnattr_destroy(posix_spawnattr_t *) {
    return ENOSYS;
}

int posix_spawnattr_setflags(posix_spawnattr_t *, short) {
    return ENOSYS;
}

int posix_spawnattr_getflags(const posix_spawnattr_t *, short *flags) {
    if (flags) {
        *flags = 0;
    }
    return 0;
}

}  // extern "C"
