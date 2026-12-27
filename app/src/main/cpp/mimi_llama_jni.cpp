#include <jni.h>
#include <string>
#include <atomic>
#include <mutex>
#include <vector>
#include <android/log.h>

#define LOG_TAG "MimiLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#ifdef MIMI_WITH_LLAMA_CPP
#include "llama.h"
#endif

namespace {
std::mutex g_mutex;
std::atomic<bool> g_stop_requested{false};
std::string g_loaded_model_path;
std::string g_loaded_mmproj_path;

#ifdef MIMI_WITH_LLAMA_CPP
llama_model* g_model = nullptr;
llama_context* g_ctx = nullptr;
#endif
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_mimi_localllm_engine_LlamaBridge_nativeIsEngineLinked(JNIEnv*, jobject) {
#ifdef MIMI_WITH_LLAMA_CPP
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_mimi_localllm_engine_LlamaBridge_nativeLoadModel(
    JNIEnv* env,
    jobject,
    jstring modelPath,
    jstring mmprojPath,
    jint nCtx,
    jint nThreads
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const char* cModel = env->GetStringUTFChars(modelPath, nullptr);
    std::string pathStr(cModel ? cModel : "");
    env->ReleaseStringUTFChars(modelPath, cModel);

    std::string mmprojStr;
    if (mmprojPath != nullptr) {
        const char* cMm = env->GetStringUTFChars(mmprojPath, nullptr);
        if (cMm) mmprojStr = cMm;
        env->ReleaseStringUTFChars(mmprojPath, cMm);
    }

    LOGI("Loading model: %s (mmproj=%s, nCtx=%d, nThreads=%d)",
         pathStr.c_str(), mmprojStr.c_str(), nCtx, nThreads);

#ifdef MIMI_WITH_LLAMA_CPP
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }

    llama_backend_init();

    llama_model_params mparams = llama_model_default_params();
    g_model = llama_model_load_from_file(pathStr.c_str(), mparams);
    if (!g_model) {
        LOGE("Failed to load model: %s", pathStr.c_str());
        return JNI_FALSE;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = nCtx > 0 ? static_cast<uint32_t>(nCtx) : 4096;
    cparams.n_threads = nThreads > 0 ? nThreads : 4;
    cparams.n_threads_batch = cparams.n_threads;

    g_ctx = llama_init_from_model(g_model, cparams);
    if (!g_ctx) {
        LOGE("Failed to create llama context");
        llama_model_free(g_model);
        g_model = nullptr;
        return JNI_FALSE;
    }
#endif

    g_loaded_model_path = pathStr;
    g_loaded_mmproj_path = mmprojStr;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_mimi_localllm_engine_LlamaBridge_nativeUnloadModel(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
#ifdef MIMI_WITH_LLAMA_CPP
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
#endif
    g_loaded_model_path.clear();
    g_loaded_mmproj_path.clear();
    LOGI("Model unloaded");
}

JNIEXPORT void JNICALL
Java_com_mimi_localllm_engine_LlamaBridge_nativeRequestStop(JNIEnv*, jobject) {
    g_stop_requested.store(true);
}

JNIEXPORT void JNICALL
Java_com_mimi_localllm_engine_LlamaBridge_nativeGenerate(
    JNIEnv* env,
    jobject,
    jstring prompt,
    jint maxTokens,
    jfloat temperature,
    jobject callback
) {
    g_stop_requested.store(false);
    jclass cbClass = env->GetObjectClass(callback);
    jmethodID onToken = env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V");

    const char* cPrompt = env->GetStringUTFChars(prompt, nullptr);
    std::string promptStr(cPrompt ? cPrompt : "");
    env->ReleaseStringUTFChars(prompt, cPrompt);

    auto emit = [&](const std::string& piece) {
        jstring jPiece = env->NewStringUTF(piece.c_str());
        env->CallVoidMethod(callback, onToken, jPiece);
        env->DeleteLocalRef(jPiece);
    };

#ifdef MIMI_WITH_LLAMA_CPP
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_ctx) {
        emit("モデルが読み込まれていません。モデルタブから Qwen3.5-4B (Q4_K_M) を準備してください。");
        return;
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> tokens(promptStr.size() + 32);
    int nTokens = llama_tokenize(vocab, promptStr.c_str(), static_cast<int>(promptStr.size()),
                                 tokens.data(), static_cast<int>(tokens.size()), true, true);
    if (nTokens < 0) {
        tokens.resize(static_cast<size_t>(-nTokens));
        nTokens = llama_tokenize(vocab, promptStr.c_str(), static_cast<int>(promptStr.size()),
                                 tokens.data(), static_cast<int>(tokens.size()), true, true);
    }
    tokens.resize(static_cast<size_t>(std::max(0, nTokens)));

    llama_memory_clear(llama_get_memory(g_ctx), true);

    if (tokens.empty()) {
        emit("[エラー] プロンプトが空です。");
        return;
    }

    const int32_t nCtx = static_cast<int32_t>(llama_n_ctx(g_ctx));
    const int32_t maxPromptTokens = std::max(64, nCtx - 64);
    if (static_cast<int32_t>(tokens.size()) > maxPromptTokens) {
        // Keep the most recent tail of the prompt if it exceeds context size
        const size_t drop = tokens.size() - static_cast<size_t>(maxPromptTokens);
        tokens.erase(tokens.begin(), tokens.begin() + static_cast<std::ptrdiff_t>(drop));
    }

    const int32_t nBatch = std::max<int32_t>(1, std::min<int32_t>(256, static_cast<int32_t>(llama_n_batch(g_ctx))));
    for (size_t offset = 0; offset < tokens.size(); offset += static_cast<size_t>(nBatch)) {
        const int32_t chunkSize = static_cast<int32_t>(std::min<size_t>(static_cast<size_t>(nBatch), tokens.size() - offset));
        llama_batch batch = llama_batch_get_one(tokens.data() + offset, chunkSize);
        if (llama_decode(g_ctx, batch) != 0) {
            emit("[エラー] プロンプトの評価に失敗しました。");
            return;
        }
    }

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    auto validUtf8PrefixLen = [](const std::string& s) -> size_t {
        size_t i = 0;
        const size_t n = s.size();
        while (i < n) {
            unsigned char c = static_cast<unsigned char>(s[i]);
            size_t len = 1;
            if ((c & 0x80) == 0x00) len = 1;
            else if ((c & 0xE0) == 0xC0) len = 2;
            else if ((c & 0xF0) == 0xE0) len = 3;
            else if ((c & 0xF8) == 0xF0) len = 4;
            else { i++; continue; }
            if (i + len > n) break; // Incomplete multibyte char at end
            i += len;
        }
        return i;
    };

    std::string utf8Buf;
    for (int i = 0; i < maxTokens && !g_stop_requested.load(); ++i) {
        llama_token newTok = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, newTok)) break;

        char buf[256];
        int n = llama_token_to_piece(vocab, newTok, buf, sizeof(buf), 0, true);
        if (n > 0) {
            utf8Buf.append(buf, static_cast<size_t>(n));
            size_t ready = validUtf8PrefixLen(utf8Buf);
            if (ready > 0) {
                emit(utf8Buf.substr(0, ready));
                utf8Buf.erase(0, ready);
            }
        }

        llama_batch nextBatch = llama_batch_get_one(&newTok, 1);
        if (llama_decode(g_ctx, nextBatch) != 0) break;
    }
    if (!utf8Buf.empty()) {
        emit(utf8Buf);
    }
    llama_sampler_free(smpl);
#else
    emit("<think>ネイティブ推論ライブラリ(llama.cpp)は未リンクのスタブモードです。</think>");
    emit("現在スタブモードで動作しています。GitHub Actions ビルド時に llama.cpp が組み込まれます。");
#endif
}

} // extern "C"
