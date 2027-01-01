#include "terminal_core.hpp"
#include "pty_native.h"

#include <android/log.h>
#include <jni.h>

#include <cstdint>
#include <string>
#include <vector>

#define TP_LOG_TAG "TerminalProNative"
#define TP_LOGI(...) __android_log_print(ANDROID_LOG_INFO, TP_LOG_TAG, __VA_ARGS__)

namespace terminalpro {

namespace {
#if defined(__aarch64__)
constexpr const char* kAbiLabel = "arm64-v8a";
#elif defined(__arm__)
constexpr const char* kAbiLabel = "armeabi-v7a";
#elif defined(__x86_64__)
constexpr const char* kAbiLabel = "x86_64";
#elif defined(__i386__)
constexpr const char* kAbiLabel = "x86";
#else
constexpr const char* kAbiLabel = "generic";
#endif

constexpr std::string_view kLegacyPrefixData = "/data/data/com.termux/files/";
constexpr std::string_view kLegacyPrefixUser0 = "/data/user/0/com.termux/files/";
} // namespace

std::string engine_version_string() {
    return std::string("libterminalpro.so · C11 PTY + C++17 Core (") + kAbiLabel + ")";
}

std::string strip_ansi_sequences(std::string_view input) {
    std::string out;
    out.reserve(input.size());

    const size_t n = input.size();
    size_t i = 0;
    while (i < n) {
        if (input[i] == '\x1B' && i + 1 < n) {
            const char next = input[i + 1];
            if (next == '[') {
                // CSI sequence: ESC [ ... final byte 0x40..0x7E
                i += 2;
                while (i < n) {
                    unsigned char ch = static_cast<unsigned char>(input[i]);
                    ++i;
                    if (ch >= 0x40 && ch <= 0x7E) break;
                }
                continue;
            } else if (next == ']') {
                // OSC sequence: ESC ] ... BEL or ST (ESC \)
                i += 2;
                while (i < n) {
                    if (input[i] == '\x07') {
                        ++i;
                        break;
                    }
                    if (input[i] == '\x1B' && i + 1 < n && input[i + 1] == '\\') {
                        i += 2;
                        break;
                    }
                    ++i;
                }
                continue;
            }
        }
        out.push_back(input[i]);
        ++i;
    }
    return out;
}

bool contains_legacy_termux_prefix(std::string_view input) {
    return input.find(kLegacyPrefixData) != std::string_view::npos ||
           input.find(kLegacyPrefixUser0) != std::string_view::npos;
}

} // namespace terminalpro

namespace {

std::vector<std::string> jstring_array_to_vec(JNIEnv* env, jobjectArray array) {
    std::vector<std::string> result;
    if (array == nullptr) return result;
    const jsize count = env->GetArrayLength(array);
    result.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        auto jstr = static_cast<jstring>(env->GetObjectArrayElement(array, i));
        if (jstr == nullptr) continue;
        const char* chars = env->GetStringUTFChars(jstr, nullptr);
        if (chars != nullptr) {
            result.emplace_back(chars);
            env->ReleaseStringUTFChars(jstr, chars);
        }
        env->DeleteLocalRef(jstr);
    }
    return result;
}

std::vector<char*> build_cstr_ptrs(std::vector<std::string>& strings) {
    std::vector<char*> ptrs;
    ptrs.reserve(strings.size() + 1);
    for (auto& s : strings) {
        ptrs.push_back(s.data());
    }
    ptrs.push_back(nullptr);
    return ptrs;
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    TP_LOGI("Loaded %s", terminalpro::engine_version_string().c_str());
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_NativeTerminalBridge_nativeEngineVersion(
    JNIEnv* env,
    jobject /*thiz*/
) {
    const std::string ver = terminalpro::engine_version_string();
    return env->NewStringUTF(ver.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_NativeTerminalBridge_nativeStripAnsi(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring input
) {
    if (input == nullptr) {
        return env->NewStringUTF("");
    }
    const char* chars = env->GetStringUTFChars(input, nullptr);
    const jsize len = env->GetStringUTFLength(input);
    std::string stripped;
    if (chars != nullptr) {
        stripped = terminalpro::strip_ansi_sequences(
            std::string_view(chars, static_cast<size_t>(len))
        );
        env->ReleaseStringUTFChars(input, chars);
    }
    return env->NewStringUTF(stripped.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_core_NativeTerminalBridge_nativeHasLegacyTermuxPrefix(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring input
) {
    if (input == nullptr) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(input, nullptr);
    const jsize len = env->GetStringUTFLength(input);
    bool found = false;
    if (chars != nullptr) {
        found = terminalpro::contains_legacy_termux_prefix(
            std::string_view(chars, static_cast<size_t>(len))
        );
        env->ReleaseStringUTFChars(input, chars);
    }
    return found ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_example_core_NativeTerminalBridge_nativeSpawnPty(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring cmd_j,
    jstring cwd_j,
    jobjectArray argv_j,
    jobjectArray envp_j,
    jint rows,
    jint cols
) {
    const char* cmd = env->GetStringUTFChars(cmd_j, nullptr);
    const char* cwd = cwd_j != nullptr ? env->GetStringUTFChars(cwd_j, nullptr) : nullptr;

    std::vector<std::string> argv_strs = jstring_array_to_vec(env, argv_j);
    std::vector<std::string> envp_strs = jstring_array_to_vec(env, envp_j);
    std::vector<char*> argv_ptrs = build_cstr_ptrs(argv_strs);
    std::vector<char*> envp_ptrs = build_cstr_ptrs(envp_strs);

    pid_t pid = -1;
    int master_fd = tp_pty_spawn(cmd, cwd, argv_ptrs.data(), envp_ptrs.data(), rows, cols, &pid);

    if (cwd_j != nullptr && cwd != nullptr) {
        env->ReleaseStringUTFChars(cwd_j, cwd);
    }
    env->ReleaseStringUTFChars(cmd_j, cmd);

    jintArray out = env->NewIntArray(2);
    if (out != nullptr) {
        jint pair[2] = { static_cast<jint>(master_fd), static_cast<jint>(pid) };
        env->SetIntArrayRegion(out, 0, 2, pair);
    }
    return out;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeResizePty(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint master_fd,
    jint rows,
    jint cols
) {
    return tp_pty_resize(master_fd, rows, cols);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeSendSignal(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint child_pid,
    jint sig
) {
    return tp_pty_signal(static_cast<pid_t>(child_pid), sig);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeWaitForExit(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint child_pid,
    jboolean no_hang
) {
    return tp_pty_wait(static_cast<pid_t>(child_pid), no_hang ? 1 : 0);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeClosePty(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint master_fd
) {
    return tp_pty_close(master_fd);
}
