#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>

#include "llama.h"

namespace {
llama_model* g_model = nullptr;
llama_context* g_context = nullptr;
llama_sampler* g_sampler = nullptr;

void clear() {
    if (g_sampler) llama_sampler_free(g_sampler);
    if (g_context) llama_free(g_context);
    if (g_model) llama_model_free(g_model);
    g_sampler = nullptr;
    g_context = nullptr;
    g_model = nullptr;
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ethiostudy_engine_NativeOfflineEngine_loadModel(
    JNIEnv* env, jobject, jstring path
) {
    clear();
    llama_backend_init();
    const char* nativePath = env->GetStringUTFChars(path, nullptr);
    llama_model_params modelParams = llama_model_default_params();
    modelParams.n_gpu_layers = 0;
    g_model = llama_model_load_from_file(nativePath, modelParams);
    env->ReleaseStringUTFChars(path, nativePath);
    if (!g_model) return JNI_FALSE;

    llama_context_params contextParams = llama_context_default_params();
    contextParams.n_ctx = 1024;
    contextParams.n_batch = 256;
    contextParams.n_threads = 2;
    contextParams.n_threads_batch = 2;
    g_context = llama_init_from_model(g_model, contextParams);
    if (!g_context) {
        clear();
        return JNI_FALSE;
    }

    llama_sampler_chain_params samplerParams = llama_sampler_chain_default_params();
    g_sampler = llama_sampler_chain_init(samplerParams);
    llama_sampler_chain_add(g_sampler, llama_sampler_init_temp(0.3f));
    llama_sampler_chain_add(g_sampler, llama_sampler_init_dist(0));
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_ethiostudy_engine_NativeOfflineEngine_generate(
    JNIEnv* env, jobject, jstring prompt, jobject callback
) {
    if (!g_model || !g_context || !g_sampler) return;

    jclass callbackClass = env->GetObjectClass(callback);
    jmethodID onToken = env->GetMethodID(callbackClass, "onToken", "(Ljava/lang/String;)V");
    if (!onToken) return;

    const char* nativePrompt = env->GetStringUTFChars(prompt, nullptr);
    std::string input(nativePrompt);
    env->ReleaseStringUTFChars(prompt, nativePrompt);

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    int tokenCount = -llama_tokenize(vocab, input.c_str(), input.size(), nullptr, 0, true, true);
    if (tokenCount <= 0) return;
    std::vector<llama_token> tokens(tokenCount);
    if (llama_tokenize(vocab, input.c_str(), input.size(), tokens.data(), tokens.size(), true, true) < 0) {
        return;
    }

    llama_memory_clear(llama_get_memory(g_context), true);
    llama_batch batch = llama_batch_init(tokens.size(), 0, 1);
    for (int i = 0; i < tokenCount; ++i) {
        batch.token[i] = tokens[i];
        batch.pos[i] = i;
        batch.n_seq_id[i] = 1;
        batch.seq_id[i][0] = 0;
        batch.logits[i] = i == tokenCount - 1;
    }
    batch.n_tokens = tokenCount;

    llama_decode(g_context, batch);
    llama_batch_free(batch);

    for (int i = 0; i < 520; ++i) {
        llama_token token = llama_sampler_sample(g_sampler, g_context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        char buffer[256];
        int size = llama_token_to_piece(vocab, token, buffer, sizeof(buffer), 0, true);
        if (size < 0) break;
        jstring piece = env->NewStringUTF(std::string(buffer, size).c_str());
        env->CallVoidMethod(callback, onToken, piece);
        env->DeleteLocalRef(piece);

        llama_batch next = llama_batch_init(1, 0, 1);
        next.token[0] = token;
        next.pos[0] = tokenCount + i;
        next.n_seq_id[0] = 1;
        next.seq_id[0][0] = 0;
        next.logits[0] = true;
        next.n_tokens = 1;
        llama_decode(g_context, next);
        llama_batch_free(next);
    }
}
