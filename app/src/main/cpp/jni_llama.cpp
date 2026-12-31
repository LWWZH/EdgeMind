#include <android/log.h>
#include <jni.h>

#include <atomic>
#include <chrono>
#include <cmath>
#include <string>
#include <vector>

#include "chat.h"
#include "common.h"
#include "llama.h"
#include "logging.h"
#include "mtmd-helper.h"
#include "mtmd.h"
#include "sampling.h"

// Thin JNI wrapper around llama.cpp.
//
// The Kotlin side owns conversation history (chat sessions, regenerate, editing).
// Each turn is therefore stateless here: nativePrepare() re-formats the whole
// conversation with the model's chat template, clears the KV cache, prefills,
// and nativeNextToken() then streams one sampled token at a time until EOG,
// the token budget, or a stop request. All entry points must be called from a
// single thread (llama contexts are not thread-safe); JniLlamaEngine enforces that.

static llama_model *g_model = nullptr;
static llama_context *g_context = nullptr;
static mtmd_context *g_mtmd = nullptr;  // vision/audio projector, if loaded
static common_chat_templates_ptr g_chat_templates;
static common_sampler *g_sampler = nullptr;
static common_batch g_batch;
static llama_pos g_pos = 0;        // next position to decode at
static int32_t g_n_predict = 0;    // max generated tokens for the current turn
static int32_t g_n_generated = 0;
static std::string g_cached_token_chars;
static std::atomic<bool> g_stop{false};
static bool g_backend_ready = false;

static void free_resources() {
    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    g_chat_templates.reset();
    g_batch = common_batch();
    if (g_mtmd) {
        mtmd_free(g_mtmd);
        g_mtmd = nullptr;
    }
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
    g_pos = 0;
    g_n_predict = 0;
    g_n_generated = 0;
    g_cached_token_chars.clear();
}

static bool is_valid_utf8(const char *str) {
    if (!str) {
        return true;
    }
    const auto *bytes = reinterpret_cast<const unsigned char *>(str);
    while (*bytes != 0x00) {
        int num;
        if ((*bytes & 0x80) == 0x00) {
            num = 1;
        } else if ((*bytes & 0xE0) == 0xC0) {
            num = 2;
        } else if ((*bytes & 0xF0) == 0xE0) {
            num = 3;
        } else if ((*bytes & 0xF8) == 0xF0) {
            num = 4;
        } else {
            return false;
        }
        ++bytes;
        for (int i = 1; i < num; ++i) {
            if ((*bytes & 0xC0) != 0x80) {
                return false;
            }
            ++bytes;
        }
    }
    return true;
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeInit(JNIEnv *env, jobject thiz, jstring j_native_lib_dir) {
    (void) thiz;
    if (g_backend_ready) {
        return;
    }
    llama_log_set(edgemind_android_log_callback, nullptr);
    if (j_native_lib_dir) {
        const char *path = env->GetStringUTFChars(j_native_lib_dir, nullptr);
        if (path) {
            // No-op for the static (non-DL) backend build, but harmless and
            // required if we later switch to GGML_BACKEND_DL=ON.
            ggml_backend_load_all_from_path(path);
            env->ReleaseStringUTFChars(j_native_lib_dir, path);
        }
    }
    llama_backend_init();
    g_backend_ready = true;
    LOGi("llama.cpp backend initialised: %s", llama_print_system_info());
}

extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeLoad(
        JNIEnv *env, jobject thiz, jstring j_model_path, jint n_ctx, jint n_threads, jstring j_projector_path) {
    (void) thiz;
    free_resources();

    const char *model_path = env->GetStringUTFChars(j_model_path, nullptr);
    if (!model_path) {
        return 1;
    }
    LOGi("Loading model from: %s (n_ctx=%d, n_threads=%d)", model_path, n_ctx, n_threads);

    llama_model_params model_params = llama_model_default_params();
    g_model = llama_model_load_from_file(model_path, model_params);
    env->ReleaseStringUTFChars(j_model_path, model_path);
    if (!g_model) {
        LOGe("llama_model_load_from_file failed");
        return 1;
    }

    const int32_t n_ctx_train = llama_model_n_ctx_train(g_model);
    uint32_t want_ctx = n_ctx > 0 ? static_cast<uint32_t>(n_ctx) : static_cast<uint32_t>(n_ctx_train);
    if (n_ctx_train > 0 && want_ctx > static_cast<uint32_t>(n_ctx_train)) {
        LOGw("Requested n_ctx=%u exceeds trained context %d; clamping", want_ctx, n_ctx_train);
        want_ctx = static_cast<uint32_t>(n_ctx_train);
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = want_ctx;
    ctx_params.n_batch = 512;
    ctx_params.n_ubatch = 512;
    ctx_params.n_threads = n_threads > 0 ? n_threads : 4;
    ctx_params.n_threads_batch = ctx_params.n_threads;

    g_context = llama_init_from_model(g_model, ctx_params);
    if (!g_context) {
        LOGe("llama_init_from_model failed");
        llama_model_free(g_model);
        g_model = nullptr;
        return 2;
    }

    g_chat_templates = common_chat_templates_init(g_model, "");

    if (j_projector_path) {
        const char *projector_path = env->GetStringUTFChars(j_projector_path, nullptr);
        if (projector_path && projector_path[0] != '\0') {
            mtmd_context_params mtmd_params = mtmd_context_params_default();
            mtmd_params.use_gpu = false;
            mtmd_params.n_threads = ctx_params.n_threads;
            g_mtmd = mtmd_init_from_file(projector_path, g_model, mtmd_params);
            if (!g_mtmd) {
                LOGe("mtmd_init_from_file failed for %s", projector_path);
                env->ReleaseStringUTFChars(j_projector_path, projector_path);
                free_resources();
                return 3;
            }
            LOGi("Vision/audio projector ready (vision=%d, audio=%d, audio_rate=%d)",
                 mtmd_support_vision(g_mtmd) ? 1 : 0,
                 mtmd_support_audio(g_mtmd) ? 1 : 0,
                 mtmd_get_audio_sample_rate(g_mtmd));
        }
        if (projector_path) {
            env->ReleaseStringUTFChars(j_projector_path, projector_path);
        }
    }

    g_batch = common_batch(g_context);
    LOGi("Model ready (n_ctx=%u)", static_cast<unsigned>(llama_n_ctx(g_context)));
    return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeModelInfo(JNIEnv *env, jobject thiz) {
    (void) thiz;
    if (!g_model) {
        return nullptr;
    }
    char desc[256] = {0};
    llama_model_desc(g_model, desc, sizeof(desc));
    const auto *vocab = llama_model_get_vocab(g_model);
    const bool has_template = llama_model_chat_template(g_model, nullptr) != nullptr;

    // Fields are joined with a unit separator so descriptions may contain '|' etc.
    std::string out;
    out += desc;
    out += '\x1f';
    out += std::to_string(llama_model_n_params(g_model));
    out += '\x1f';
    out += std::to_string(llama_model_size(g_model));
    out += '\x1f';
    out += std::to_string(llama_model_n_ctx_train(g_model));
    out += '\x1f';
    out += std::to_string(vocab ? llama_vocab_n_tokens(vocab) : 0);
    out += '\x1f';
    out += has_template ? "1" : "0";
    out += '\x1f';
    out += std::to_string(g_context ? llama_n_ctx(g_context) : 0);
    out += '\x1f';
    out += g_mtmd ? "1" : "0";
    out += '\x1f';
    out += (g_mtmd && mtmd_support_vision(g_mtmd)) ? "1" : "0";
    out += '\x1f';
    out += (g_mtmd && mtmd_support_audio(g_mtmd)) ? "1" : "0";
    out += '\x1f';
    out += std::to_string(g_mtmd ? mtmd_get_audio_sample_rate(g_mtmd) : -1);
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeUnload(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    g_stop = true;
    free_resources();
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeRequestStop(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    g_stop = true;
}

// Returns [template, fps_milli, n_frames, frame_width, frame_height] for the
// loaded projector, or all zeros when none is loaded / no preference.
extern "C" JNIEXPORT jintArray JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeVideoConfig(
        JNIEnv *env, jobject thiz, jint src_w, jint src_h, jint src_n_frames, jfloat src_fps) {
    (void) thiz;
    jint values[5] = {0, 0, 0, 0, 0};
    if (g_mtmd) {
        auto cfg = mtmd_get_video_config(g_mtmd, src_w, src_h, src_n_frames, src_fps);
        values[0] = static_cast<jint>(cfg.tmpl);
        values[1] = static_cast<jint>(cfg.fps * 1000.0f);
        values[2] = cfg.n_frames;
        values[3] = cfg.frame_width;
        values[4] = cfg.frame_height;
    }
    jintArray out = env->NewIntArray(5);
    env->SetIntArrayRegion(out, 0, 5, values);
    return out;
}

// Media kinds: 0 image, 1 video frame, 2 audio. mediaImages holds RGB bytes
// per image/frame (dims in mediaDims as w,h pairs), mediaAudio holds PCM F32
// samples per audio unit, in the same flattened order as mediaKinds.
// Returns: 0 ok, 1 no model, 2 prompt longer than context, 3 decode failed,
//          4 media processing failed.
extern "C" JNIEXPORT jint JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativePrepare(
        JNIEnv *env, jobject thiz,
        jobjectArray j_roles, jobjectArray j_contents,
        jfloat temp, jfloat top_p, jint top_k, jfloat repeat_penalty, jint max_tokens,
        jintArray j_media_kinds, jobjectArray j_media_images, jintArray j_media_dims,
        jobjectArray j_media_audio) {
    (void) thiz;
    if (!g_model || !g_context) {
        return 1;
    }
    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    g_stop = false;
    g_cached_token_chars.clear();
    g_n_predict = max_tokens;
    g_n_generated = 0;

    const jsize count = j_roles ? env->GetArrayLength(j_roles) : 0;
    std::vector<common_chat_msg> messages;
    messages.reserve(count > 0 ? count : 0);
    for (jsize i = 0; i < count; ++i) {
        auto read_string = [&](jobjectArray arr) -> std::string {
            auto *js = static_cast<jstring>(env->GetObjectArrayElement(arr, i));
            if (!js) {
                return "";
            }
            const char *chars = env->GetStringUTFChars(js, nullptr);
            std::string value = chars ? chars : "";
            if (chars) {
                env->ReleaseStringUTFChars(js, chars);
            }
            env->DeleteLocalRef(js);
            return value;
        };
        common_chat_msg msg;
        msg.role = read_string(j_roles);
        msg.content = read_string(j_contents);
        messages.push_back(std::move(msg));
    }

    std::string prompt;
    const bool has_template = llama_model_chat_template(g_model, nullptr) != nullptr;
    if (has_template && g_chat_templates) {
        common_chat_templates_inputs inputs;
        inputs.messages = messages;
        inputs.add_generation_prompt = true;
        inputs.use_jinja = true;
        inputs.add_bos = false;
        try {
            auto chat_params = common_chat_templates_apply(g_chat_templates.get(), inputs);
            prompt = chat_params.prompt.str();
        } catch (const std::exception &e) {
            LOGe("common_chat_templates_apply failed: %s", e.what());
            return 3;
        }
    } else {
        // Base models without a chat template: plain "role: content" transcript.
        LOGw("Model has no chat template; falling back to plain transcript format");
        for (const auto &msg : messages) {
            prompt += msg.role;
            prompt += ": ";
            prompt += msg.content;
            prompt += "\n";
        }
        prompt += "assistant:";
    }

    // Multimodal path: split the formatted prompt on the media marker,
    // interleave text/media parts, tokenize, then encode+decode via mtmd.
    bool prefetched = false;
    const jsize n_media = (g_mtmd && j_media_kinds) ? env->GetArrayLength(j_media_kinds) : 0;
    if (n_media > 0) {
        std::vector<jint> kinds(static_cast<size_t>(n_media));
        env->GetIntArrayRegion(j_media_kinds, 0, n_media, kinds.data());
        const jsize n_dims = j_media_dims ? env->GetArrayLength(j_media_dims) : 0;
        std::vector<jint> dims(n_dims > 0 ? static_cast<size_t>(n_dims) : 0);
        if (n_dims > 0) {
            env->GetIntArrayRegion(j_media_dims, 0, n_dims, dims.data());
        }
        const jsize n_images = j_media_images ? env->GetArrayLength(j_media_images) : 0;
        const jsize n_audios = j_media_audio ? env->GetArrayLength(j_media_audio) : 0;

        std::vector<std::vector<unsigned char>> image_data;
        std::vector<std::vector<float>> audio_data;
        std::vector<mtmd_bitmap *> bitmaps;
        auto free_bitmaps = [&]() {
            for (auto *b : bitmaps) {
                mtmd_bitmap_free(b);
            }
        };
        bool media_ok = true;
        int img_idx = 0;
        int dim_idx = 0;
        int aud_idx = 0;
        for (jint kind : kinds) {
            if (kind == 0 || kind == 1) {
                if (img_idx >= n_images || dim_idx + 1 >= n_dims) {
                    media_ok = false;
                    break;
                }
                const uint32_t w = static_cast<uint32_t>(dims[dim_idx++]);
                const uint32_t h = static_cast<uint32_t>(dims[dim_idx++]);
                auto *arr = static_cast<jbyteArray>(env->GetObjectArrayElement(j_media_images, img_idx++));
                if (!arr) {
                    media_ok = false;
                    break;
                }
                const jsize len = env->GetArrayLength(arr);
                std::vector<unsigned char> buf(len > 0 ? static_cast<size_t>(len) : 0);
                if (len > 0) {
                    env->GetByteArrayRegion(arr, 0, len, reinterpret_cast<jbyte *>(buf.data()));
                }
                env->DeleteLocalRef(arr);
                image_data.push_back(std::move(buf));
                auto *bmp = mtmd_bitmap_init(w, h, image_data.back().data());
                if (!bmp) {
                    media_ok = false;
                    break;
                }
                if (kind == 1) {
                    mtmd_bitmap_set_mergeable(bmp, true);
                    mtmd_bitmap_set_is_video(bmp, true);
                }
                bitmaps.push_back(bmp);
            } else if (kind == 2) {
                if (aud_idx >= n_audios) {
                    media_ok = false;
                    break;
                }
                auto *arr = static_cast<jfloatArray>(env->GetObjectArrayElement(j_media_audio, aud_idx++));
                if (!arr) {
                    media_ok = false;
                    break;
                }
                const jsize len = env->GetArrayLength(arr);
                std::vector<float> buf(len > 0 ? static_cast<size_t>(len) : 0);
                if (len > 0) {
                    env->GetFloatArrayRegion(arr, 0, len, buf.data());
                }
                env->DeleteLocalRef(arr);
                audio_data.push_back(std::move(buf));
                auto *bmp = mtmd_bitmap_init_from_audio(audio_data.back().size(), audio_data.back().data());
                if (!bmp) {
                    media_ok = false;
                    break;
                }
                bitmaps.push_back(bmp);
            } else {
                media_ok = false;
                break;
            }
        }
        if (!media_ok) {
            LOGe("Failed to build media bitmaps");
            free_bitmaps();
            return 4;
        }

        const std::string marker = mtmd_default_marker();
        std::vector<std::string> segments;
        size_t seg_start = 0;
        size_t seg_pos;
        while ((seg_pos = prompt.find(marker, seg_start)) != std::string::npos) {
            segments.push_back(prompt.substr(seg_start, seg_pos - seg_start));
            seg_start = seg_pos + marker.size();
        }
        segments.push_back(prompt.substr(seg_start));
        if (segments.size() - 1 != bitmaps.size()) {
            LOGe("Media markers (%zu) != media units (%zu)", segments.size() - 1, bitmaps.size());
            free_bitmaps();
            return 4;
        }

        std::vector<mtmd_input_text> texts(segments.size());
        std::vector<mtmd_input_part> parts;
        for (size_t i = 0; i < segments.size(); i++) {
            texts[i] = {segments[i].data(), segments[i].size(), false, true};
            parts.push_back({&texts[i], nullptr});
            if (i < bitmaps.size()) {
                parts.push_back({nullptr, bitmaps[i]});
            }
        }
        std::vector<const mtmd_input_part *> parts_ptr;
        for (const auto &part : parts) {
            parts_ptr.push_back(&part);
        }

        mtmd_input_chunks *chunks = mtmd_input_chunks_init();
        int32_t res = mtmd_tokenize_from_parts(g_mtmd, chunks, parts_ptr.data(), parts_ptr.size(), false);
        if (res != 0) {
            LOGe("mtmd_tokenize_from_parts failed: %d", res);
            mtmd_input_chunks_free(chunks);
            free_bitmaps();
            return 4;
        }
        size_t total_tokens = 0;
        const size_t n_chunks = mtmd_input_chunks_size(chunks);
        for (size_t i = 0; i < n_chunks; i++) {
            total_tokens += mtmd_input_chunk_get_n_tokens(mtmd_input_chunks_get(chunks, i));
        }
        const uint32_t n_ctx_media = llama_n_ctx(g_context);
        if (total_tokens + static_cast<size_t>(max_tokens) > n_ctx_media) {
            LOGe("Multimodal prompt (%zu tokens) + max_tokens (%d) exceeds context (%u)",
                 total_tokens, max_tokens, n_ctx_media);
            mtmd_input_chunks_free(chunks);
            free_bitmaps();
            return 2;
        }

        llama_memory_clear(llama_get_memory(g_context), true);
        llama_pos new_past = 0;
        res = mtmd_helper_eval_chunks(g_mtmd, g_context, chunks, 0, 0, 512, true, &new_past);
        const size_t n_units = bitmaps.size();
        mtmd_input_chunks_free(chunks);
        free_bitmaps();
        if (res != 0) {
            LOGe("mtmd_helper_eval_chunks failed: %d", res);
            return 4;
        }
        g_pos = new_past;
        prefetched = true;
        LOGi("Media prefill done (%zu units, %zu tokens, n_past=%d)", n_units, total_tokens, new_past);
    }

    if (!prefetched) {
    const auto tokens = common_tokenize(g_context, prompt, false, true);
    const uint32_t n_ctx = llama_n_ctx(g_context);
    if (tokens.size() + static_cast<size_t>(max_tokens) > n_ctx) {
        LOGe("Prompt (%zu tokens) + max_tokens (%d) exceeds context (%u)", tokens.size(), max_tokens, n_ctx);
        return 2;
    }
    LOGd("Prefilling %zu prompt tokens", tokens.size());

    llama_memory_clear(llama_get_memory(g_context), true);
    g_pos = 0;
    const int32_t batch_size = 512;
    for (size_t i = 0; i < tokens.size(); i += batch_size) {
        const int32_t cur = static_cast<int32_t>(std::min(tokens.size() - i, static_cast<size_t>(batch_size)));
        g_batch.clear();
        for (int32_t j = 0; j < cur; ++j) {
            const bool want_logit = (i + static_cast<size_t>(j) == tokens.size() - 1);
            g_batch.add(tokens[i + j], g_pos + j, 0, want_logit);
        }
        if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
            LOGe("llama_process failed during prefill at offset %zu", i);
            return 3;
        }
        g_pos += cur;
    }

    }  // if (!prefetched)

    common_params_sampling sparams;
    sparams.temp = temp;
    sparams.top_p = top_p;
    sparams.top_k = top_k;
    sparams.penalty_repeat = repeat_penalty;
    sparams.penalty_last_n = 64;
    sparams.seed = static_cast<uint32_t>(
            std::chrono::steady_clock::now().time_since_epoch().count() & 0xffffffffULL);
    g_sampler = common_sampler_init(g_model, sparams);
    if (!g_sampler) {
        LOGe("common_sampler_init failed");
        return 3;
    }
    return 0;
}

// Returns the next token's text (possibly empty while a multi-byte UTF-8 sequence
// is being assembled), or nullptr when generation is finished.
extern "C" JNIEXPORT jstring JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeNextToken(JNIEnv *env, jobject thiz) {
    (void) thiz;
    if (!g_sampler || !g_context || !g_model) {
        return nullptr;
    }
    if (g_stop.load() || g_n_generated >= g_n_predict) {
        return nullptr;
    }
    if (g_pos >= static_cast<llama_pos>(llama_n_ctx(g_context))) {
        return nullptr;
    }

    const llama_token token_id = common_sampler_sample(g_sampler, g_context, -1);
    common_sampler_accept(g_sampler, token_id, true);

    g_batch.clear();
    g_batch.add(token_id, g_pos, 0, true);
    if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
        LOGe("llama_process failed during generation");
        return nullptr;
    }
    ++g_pos;
    ++g_n_generated;

    const auto *vocab = llama_model_get_vocab(g_model);
    if (vocab && llama_vocab_is_eog(vocab, token_id)) {
        return nullptr;
    }

    g_cached_token_chars += common_token_to_piece(g_context, token_id, false);
    if (!is_valid_utf8(g_cached_token_chars.c_str())) {
        return env->NewStringUTF("");
    }
    jstring result = env->NewStringUTF(g_cached_token_chars.c_str());
    g_cached_token_chars.clear();
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_lwwzh_edgemind_core_inference_JniLlamaEngine_nativeFinish(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    g_cached_token_chars.clear();
}
