#include "terminal_core.hpp"
#include "pty_native.h"

#include <android/log.h>
#include <jni.h>

#include <cerrno>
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
                // CSI sequence: ESC [ <params/intermediates> <final byte 0x40..0x7E>
                // Only strip when properly terminated so incomplete trailing CSI does not eat text.
                size_t j = i + 2;
                bool terminated = false;
                while (j < n) {
                    unsigned char ch = static_cast<unsigned char>(input[j]);
                    ++j;
                    if (ch >= 0x40 && ch <= 0x7E) {
                        terminated = true;
                        break;
                    }
                }
                if (terminated) {
                    i = j;
                    continue;
                }
            } else if (next == ']') {
                // OSC sequence: ESC ] ... BEL or ST (ESC \)
                // Only strip when properly terminated so incomplete trailing OSC does not eat text.
                size_t j = i + 2;
                bool terminated = false;
                while (j < n) {
                    if (input[j] == '\x07') {
                        ++j;
                        terminated = true;
                        break;
                    }
                    if (input[j] == '\x1B' && j + 1 < n && input[j + 1] == '\\') {
                        j += 2;
                        terminated = true;
                        break;
                    }
                    ++j;
                }
                if (terminated) {
                    i = j;
                    continue;
                }
            } else if (next == '(' || next == ')' || next == '*' || next == '+') {
                // Character-set designation: ESC ( B
                if (i + 2 < n) {
                    i += 3;
                    continue;
                }
            } else if (next == '=' || next == '>' || next == 'c' || next == '7' || next == '8' || next == 'M') {
                // Single-character terminal control escapes
                i += 2;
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
    if (count <= 0) return result;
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

jintArray make_int_pair(JNIEnv* env, jint first, jint second) {
    jintArray out = env->NewIntArray(2);
    if (out != nullptr) {
        jint pair[2] = { first, second };
        env->SetIntArrayRegion(out, 0, 2, pair);
    }
    return out;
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
    const jsize len = env->GetStringUTFLength(input);
    const char* chars = env->GetStringUTFChars(input, nullptr);
    if (chars == nullptr) {
        // Pending OutOfMemoryError from JNI; return nullptr so JVM propagates it cleanly.
        return nullptr;
    }
    const std::string stripped = terminalpro::strip_ansi_sequences(
        std::string_view(chars, static_cast<size_t>(len))
    );
    env->ReleaseStringUTFChars(input, chars);
    return env->NewStringUTF(stripped.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_core_NativeTerminalBridge_nativeHasLegacyTermuxPrefix(
    JNIEnv* env,
    jobject /*thiz*/,
    jstring input
) {
    if (input == nullptr) return JNI_FALSE;
    const jsize len = env->GetStringUTFLength(input);
    const char* chars = env->GetStringUTFChars(input, nullptr);
    if (chars == nullptr) {
        return JNI_FALSE;
    }
    const bool found = terminalpro::contains_legacy_termux_prefix(
        std::string_view(chars, static_cast<size_t>(len))
    );
    env->ReleaseStringUTFChars(input, chars);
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
    if (cmd_j == nullptr) {
        return make_int_pair(env, -EINVAL, -1);
    }
    const char* cmd = env->GetStringUTFChars(cmd_j, nullptr);
    if (cmd == nullptr) {
        return make_int_pair(env, -ENOMEM, -1);
    }
    const char* cwd = nullptr;
    if (cwd_j != nullptr) {
        cwd = env->GetStringUTFChars(cwd_j, nullptr);
        if (cwd == nullptr) {
            env->ReleaseStringUTFChars(cmd_j, cmd);
            return make_int_pair(env, -ENOMEM, -1);
        }
    }

    std::vector<std::string> argv_strs = jstring_array_to_vec(env, argv_j);
    if (argv_strs.empty()) {
        if (cwd_j != nullptr && cwd != nullptr) {
            env->ReleaseStringUTFChars(cwd_j, cwd);
        }
        env->ReleaseStringUTFChars(cmd_j, cmd);
        return make_int_pair(env, -EINVAL, -1);
    }
    std::vector<char*> argv_ptrs = build_cstr_ptrs(argv_strs);

    std::vector<std::string> envp_strs;
    std::vector<char*> envp_ptrs;
    char* const* envp_raw = nullptr;
    if (envp_j != nullptr) {
        envp_strs = jstring_array_to_vec(env, envp_j);
        envp_ptrs = build_cstr_ptrs(envp_strs);
        envp_raw = envp_ptrs.data();
    }

    pid_t pid = -1;
    int master_fd = tp_pty_spawn(cmd, cwd, argv_ptrs.data(), envp_raw, rows, cols, &pid);

    if (cwd_j != nullptr && cwd != nullptr) {
        env->ReleaseStringUTFChars(cwd_j, cwd);
    }
    env->ReleaseStringUTFChars(cmd_j, cmd);

    return make_int_pair(env, static_cast<jint>(master_fd), static_cast<jint>(pid));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeReadPty(
    JNIEnv* env,
    jobject /*thiz*/,
    jint master_fd,
    jbyteArray buffer_j,
    jint max_len
) {
    if (master_fd < 0 || buffer_j == nullptr || max_len <= 0) {
        return -EINVAL;
    }
    const jsize cap = env->GetArrayLength(buffer_j);
    const jint to_read = (max_len < cap) ? max_len : cap;
    if (to_read <= 0) return 0;

    constexpr size_t kStackReadBufSize = 4096;
    uint8_t stack_buf[kStackReadBufSize];
    std::vector<uint8_t> heap_buf;
    uint8_t* dst = stack_buf;
    if (static_cast<size_t>(to_read) > kStackReadBufSize) {
        heap_buf.resize(static_cast<size_t>(to_read));
        dst = heap_buf.data();
    }

    const ssize_t n = tp_pty_read(master_fd, dst, static_cast<size_t>(to_read));
    if (n > 0) {
        env->SetByteArrayRegion(
            buffer_j,
            0,
            static_cast<jsize>(n),
            reinterpret_cast<const jbyte*>(dst)
        );
    }
    return static_cast<jint>(n);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeTerminalBridge_nativeWritePty(
    JNIEnv* env,
    jobject /*thiz*/,
    jint master_fd,
    jbyteArray data_j,
    jint len
) {
    if (master_fd < 0 || data_j == nullptr || len < 0) {
        return -EINVAL;
    }
    if (len == 0) return 0;
    const jsize cap = env->GetArrayLength(data_j);
    const jint to_write = (len < cap) ? len : cap;

    jbyte* raw = env->GetByteArrayElements(data_j, nullptr);
    if (raw == nullptr) {
        return -ENOMEM;
    }
    const ssize_t written = tp_pty_write(
        master_fd,
        reinterpret_cast<const uint8_t*>(raw),
        static_cast<size_t>(to_write)
    );
    env->ReleaseByteArrayElements(data_j, raw, JNI_ABORT);
    return static_cast<jint>(written);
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
Java_com_example_core_NativeTerminalBridge_nativeSetPtyEcho(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jint master_fd,
    jboolean enabled
) {
    return tp_pty_set_echo(master_fd, enabled ? 1 : 0);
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
