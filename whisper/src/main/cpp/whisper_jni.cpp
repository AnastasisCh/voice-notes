#include <jni.h>
#include <string>
#include "whisper.h"

// Text crosses the border as UTF-8 bytes, not as a jstring: a segment can end in the
// middle of a character, and NewStringUTF aborts the app on such input.

extern "C" JNIEXPORT jlong JNICALL
Java_gr_voicenotes_jni_WhisperNative_load(JNIEnv *env, jobject, jstring path) {
    whisper_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (!p) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(p, params);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_gr_voicenotes_jni_WhisperNative_transcribe(JNIEnv *env, jobject, jlong handle, jfloatArray samples,
                                                   jstring language, jbyteArray prompt, jint threads) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    if (!ctx) return nullptr;

    std::string hint(env->GetArrayLength(prompt), '\0');
    env->GetByteArrayRegion(prompt, 0, (jsize) hint.size(), reinterpret_cast<jbyte *>(&hint[0]));
    const char *lang = env->GetStringUTFChars(language, nullptr);
    if (!lang) return nullptr;
    const jsize count = env->GetArrayLength(samples);
    jfloat *pcm = env->GetFloatArrayElements(samples, nullptr);
    if (!pcm) { env->ReleaseStringUTFChars(language, lang); return nullptr; }

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = lang;
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.suppress_nst = true;
    params.print_progress = params.print_realtime = params.print_timestamps = params.print_special = false;
    if (!hint.empty()) params.initial_prompt = hint.c_str();

    const int status = whisper_full(ctx, params, pcm, count);
    env->ReleaseFloatArrayElements(samples, pcm, JNI_ABORT);
    env->ReleaseStringUTFChars(language, lang);
    if (status != 0) return nullptr;

    std::string text;
    for (int i = 0; i < whisper_full_n_segments(ctx); i++) text += whisper_full_get_segment_text(ctx, i);
    jbyteArray out = env->NewByteArray((jsize) text.size());
    if (out) env->SetByteArrayRegion(out, 0, (jsize) text.size(), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}

extern "C" JNIEXPORT void JNICALL
Java_gr_voicenotes_jni_WhisperNative_free(JNIEnv *, jobject, jlong handle) {
    if (handle) whisper_free(reinterpret_cast<whisper_context *>(handle));
}
