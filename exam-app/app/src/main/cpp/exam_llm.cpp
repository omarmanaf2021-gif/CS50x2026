// JNI bridge: runs a vision-language model (llama.cpp + mtmd) fully on the phone.
#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <cmath>
#include <string>
#include <vector>
#include "ggml-backend.h"
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "examllm", __VA_ARGS__)

namespace {
struct Engine {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    mtmd_context * vision = nullptr;
    int n_batch = 512;
    std::atomic<bool> cancel{false};
    ~Engine() {
        if (vision) mtmd_free(vision);
        if (ctx) llama_free(ctx);
        if (model) llama_model_free(model);
    }
};

std::string str(JNIEnv * env, jbyteArray a) {
    std::string s(env->GetArrayLength(a), '\0');
    env->GetByteArrayRegion(a, 0, (jsize) s.size(), (jbyte *) s.data());
    return s;
}
std::string path(JNIEnv * env, jstring j) {
    const char * c = env->GetStringUTFChars(j, nullptr);
    std::string s(c);
    env->ReleaseStringUTFChars(j, c);
    return s;
}
void fail(JNIEnv * env, const char * msg) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), msg);
}
/** Probability the model gave to the token it chose; low values point at words the teacher should check. */
float probability(const float * logits, int n, llama_token tok) {
    double sum = 0;
    for (int i = 0; i < n; i++) sum += std::exp((double) logits[i] - logits[tok]);
    return (float) (1 / sum);
}
void quiet(ggml_log_level level, const char * text, void *) {
    if (level >= GGML_LOG_LEVEL_WARN && level != GGML_LOG_LEVEL_CONT) LOG("%s", text);
}
} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_waraqati_app_offline_LlmNative_init(JNIEnv * env, jclass, jstring libDir) {
    llama_log_set(quiet, nullptr);
    mtmd_helper_log_set(quiet, nullptr);
    ggml_backend_load_all_from_path(path(env, libDir).c_str());
    llama_backend_init();
    LOG("backends: %zu, %s", ggml_backend_dev_count(), llama_print_system_info());
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_waraqati_app_offline_LlmNative_load(JNIEnv * env, jclass, jstring jmodel, jstring jmmproj, jint threads, jint nCtx, jint maxImageTokens, jboolean fast) {
    auto * e = new Engine();
    auto mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    mp.use_extra_bufts = fast; // a copy of the weights laid out for this CPU: quicker, but not shared with the file cache
    e->model = llama_model_load_from_file(path(env, jmodel).c_str(), mp);
    if (!e->model) { delete e; fail(env, "model"); return 0; }

    auto cp = llama_context_default_params();
    cp.n_ctx = nCtx;
    cp.n_batch = cp.n_ubatch = e->n_batch;
    cp.n_threads = cp.n_threads_batch = threads;
    cp.abort_callback = [](void * d) { return ((Engine *) d)->cancel.load(); };
    cp.abort_callback_data = e;
    e->ctx = llama_init_from_model(e->model, cp);
    if (!e->ctx) { delete e; fail(env, "context"); return 0; }

    auto vp = mtmd_context_params_default();
    vp.use_gpu = false;
    vp.n_threads = threads;
    vp.warmup = false;
    vp.print_timings = false;
    vp.image_max_tokens = maxImageTokens;
    e->vision = mtmd_init_from_file(path(env, jmmproj).c_str(), e->model, vp);
    if (!e->vision) { delete e; fail(env, "vision"); return 0; }
    return (jlong) e;
}

extern "C" JNIEXPORT void JNICALL
Java_com_waraqati_app_offline_LlmNative_free(JNIEnv *, jclass, jlong h) { delete (Engine *) h; }

extern "C" JNIEXPORT void JNICALL
Java_com_waraqati_app_offline_LlmNative_cancel(JNIEnv *, jclass, jlong h) { ((Engine *) h)->cancel = true; }

extern "C" JNIEXPORT void JNICALL
Java_com_waraqati_app_offline_LlmNative_resetCancel(JNIEnv *, jclass, jlong h) { ((Engine *) h)->cancel = false; }

/** prompt is UTF-8 and contains one media marker "<__media__>"; rgb is w*h*3. The sink returns false to stop. */
extern "C" JNIEXPORT void JNICALL
Java_com_waraqati_app_offline_LlmNative_generate(JNIEnv * env, jclass, jlong h, jbyteArray jprompt, jbyteArray jrgb, jint w, jint height, jint maxTokens, jobject sink) {
    auto * e = (Engine *) h;
    const llama_vocab * vocab = llama_model_get_vocab(e->model);
    llama_memory_clear(llama_get_memory(e->ctx), true);

    std::string prompt = str(env, jprompt), rgb = str(env, jrgb);
    if (rgb.size() != (size_t) w * height * 3) { fail(env, "image size"); return; }
    mtmd_bitmap * bmp = mtmd_bitmap_init(w, height, (const unsigned char *) rgb.data());
    const mtmd_bitmap * bmps[1] = { bmp };
    mtmd_input_chunks * chunks = mtmd_input_chunks_init();
    mtmd_input_text text{};
    text.text = prompt.c_str();
    text.text_len = prompt.size();
    text.add_special = true;
    text.parse_special = true;
    int rc = mtmd_tokenize(e->vision, chunks, &text, bmps, 1);
    llama_pos past = 0;
    if (rc == 0) rc = mtmd_helper_eval_chunks(e->vision, e->ctx, chunks, 0, 0, e->n_batch, true, &past);
    mtmd_input_chunks_free(chunks);
    mtmd_bitmap_free(bmp);
    if (e->cancel) return;
    if (rc != 0) { fail(env, "image evaluation"); return; }

    llama_sampler * smpl = llama_sampler_init_greedy();
    jmethodID onPiece = env->GetMethodID(env->GetObjectClass(sink), "onPiece", "([BF)Z");
    llama_batch batch = llama_batch_init(1, 0, 1);
    const int nCtx = (int) llama_n_ctx(e->ctx);
    for (int i = 0; i < maxTokens && !e->cancel && past < nCtx - 1; i++) {
        llama_token tok = llama_sampler_sample(smpl, e->ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;
        float p = probability(llama_get_logits_ith(e->ctx, -1), llama_vocab_n_tokens(vocab), tok);
        char buf[256];
        int n = llama_token_to_piece(vocab, tok, buf, sizeof buf, 0, false);
        if (n > 0) {
            jbyteArray piece = env->NewByteArray(n);
            env->SetByteArrayRegion(piece, 0, n, (const jbyte *) buf);
            bool go = env->CallBooleanMethod(sink, onPiece, piece, (jdouble) p);
            env->DeleteLocalRef(piece);
            if (env->ExceptionCheck() || !go) break;
        }
        batch.n_tokens = 1;
        batch.token[0] = tok;
        batch.pos[0] = past++;
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = true;
        if (llama_decode(e->ctx, batch) != 0) break;
    }
    llama_batch_free(batch);
    llama_sampler_free(smpl);
}
