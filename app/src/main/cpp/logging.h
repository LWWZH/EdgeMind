#pragma once

#include <android/log.h>
#include <cstdarg>
#include <cstdio>

#define LOG_TAG "EdgeMindLLM"

#define LOGi(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGw(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGe(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGd(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGv(...) __android_log_print(ANDROID_LOG_VERBOSE, LOG_TAG, __VA_ARGS__)

// llama_log_set callback: forwards llama.cpp's own log lines to logcat.
static void edgemind_android_log_callback(ggml_log_level level, const char *text, void *user_data) {
    (void) user_data;
    int prio = ANDROID_LOG_INFO;
    switch (level) {
        case GGML_LOG_LEVEL_ERROR: prio = ANDROID_LOG_ERROR; break;
        case GGML_LOG_LEVEL_WARN:  prio = ANDROID_LOG_WARN; break;
        case GGML_LOG_LEVEL_INFO:  prio = ANDROID_LOG_INFO; break;
        case GGML_LOG_LEVEL_DEBUG: prio = ANDROID_LOG_DEBUG; break;
        default:                   prio = ANDROID_LOG_VERBOSE; break;
    }
    // llama.cpp log lines already end with '\n'; __android_log_print adds its own.
    char buf[4096];
    std::snprintf(buf, sizeof(buf), "%s", text);
    size_t len = std::char_traits<char>::length(buf);
    while (len > 0 && (buf[len - 1] == '\n' || buf[len - 1] == '\r')) {
        buf[--len] = '\0';
    }
    __android_log_print(prio, LOG_TAG, "%s", buf);
}
