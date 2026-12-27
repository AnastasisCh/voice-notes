#include <jni.h>
#include <cmath>
#include <string>
#include <vector>
#include "llama.h"

namespace {
constexpr int kMaxTokens = 512;  // about two pages of Greek: longer notes are cut
struct Embedder {
    llama_model *model;
    llama_context *ctx;
};
}

extern "C" JNIEXPORT jlong JNICALL
Java_gr_voicenotes_jni_EmbedderNative_load(JNIEnv *env, jobject, jstring path, jint threads) {
    llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    llama_backend_init();
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (!p) return 0;
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model *model = llama_model_load_from_file(p, mp);
    env->ReleaseStringUTFChars(path, p);
    if (!model) return 0;

    llama_context_params cp = llama_context_default_params();
    // An encoder needs the whole text in one physical batch.
    cp.n_ctx = cp.n_batch = cp.n_ubatch = kMaxTokens;
    cp.n_threads = cp.n_threads_batch = threads;
    cp.embeddings = true;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx || llama_pooling_type(ctx) == LLAMA_POOLING_TYPE_NONE) {
        if (ctx) llama_free(ctx);
        llama_model_free(model);
        return 0;
    }
    return reinterpret_cast<jlong>(new Embedder{model, ctx});
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_gr_voicenotes_jni_EmbedderNative_embed(JNIEnv *env, jobject, jlong handle, jbyteArray text) {
    auto *e = reinterpret_cast<Embedder *>(handle);
    if (!e) return nullptr;
    std::string s(env->GetArrayLength(text), '\0');
    env->GetByteArrayRegion(text, 0, (jsize) s.size(), reinterpret_cast<jbyte *>(&s[0]));

    const llama_vocab *vocab = llama_model_get_vocab(e->model);
    std::vector<llama_token> tokens(s.size() + 8);
    const int n = llama_tokenize(vocab, s.data(), (int32_t) s.size(), tokens.data(), (int32_t) tokens.size(), true, false);
    if (n <= 0) return nullptr;
    tokens.resize(n);
    if (n > kMaxTokens) {
        const llama_token last = tokens.back();  // keep the closing token that the model expects
        tokens.resize(kMaxTokens);
        tokens.back() = last;
    }

    llama_memory_clear(llama_get_memory(e->ctx), true);
    llama_batch batch = llama_batch_init((int32_t) tokens.size(), 0, 1);
    for (size_t i = 0; i < tokens.size(); i++) {
        batch.token[i] = tokens[i];
        batch.pos[i] = (llama_pos) i;
        batch.n_seq_id[i] = 1;
        batch.seq_id[i][0] = 0;
        batch.logits[i] = 1;
    }
    batch.n_tokens = (int32_t) tokens.size();
    const int status = llama_decode(e->ctx, batch);
    llama_batch_free(batch);
    const float *v = status == 0 ? llama_get_embeddings_seq(e->ctx, 0) : nullptr;
    if (!v) return nullptr;

    const int dim = llama_model_n_embd(e->model);
    double norm = 0;
    for (int i = 0; i < dim; i++) norm += (double) v[i] * v[i];
    norm = std::sqrt(norm);
    if (!(norm > 0)) return nullptr;
    std::vector<float> unit(dim);
    for (int i = 0; i < dim; i++) unit[i] = (float) (v[i] / norm);
    jfloatArray out = env->NewFloatArray(dim);
    if (out) env->SetFloatArrayRegion(out, 0, dim, unit.data());
    return out;
}

extern "C" JNIEXPORT void JNICALL
Java_gr_voicenotes_jni_EmbedderNative_free(JNIEnv *, jobject, jlong handle) {
    auto *e = reinterpret_cast<Embedder *>(handle);
    if (!e) return;
    llama_free(e->ctx);
    llama_model_free(e->model);
    delete e;
}
