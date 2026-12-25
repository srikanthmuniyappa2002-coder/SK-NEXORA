// JNI adapter for the llama.cpp b7150 text and mtmd CPU backends.
// The Java executor serializes generations. Only cancellation is concurrent.
#include <jni.h>
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"
#include <algorithm>
#include <atomic>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
std::atomic<bool> interrupted(false);
std::once_flag backend;
constexpr int capacity = 4096;
constexpr int batch_size = 256;
void quiet(enum ggml_log_level, const char *, void *) {}
bool stopping(void *) { return interrupted.load(); }
bool progress(float, void *) { return !interrupted.load(); }

std::string bytes(JNIEnv *env, jbyteArray value) {
    if (!value) return {};
    const auto size = env->GetArrayLength(value);
    std::string result(size, '\0');
    if (size) env->GetByteArrayRegion(value, 0, size, reinterpret_cast<jbyte *>(result.data()));
    return result;
}

// Java receives bytes since a Unicode code point can cross token boundaries.
bool emit(JNIEnv *env, jobject target, jmethodID method, const char *piece, int length) {
    jbyteArray result = env->NewByteArray(length);
    if (!result) return false;
    env->SetByteArrayRegion(result, 0, length, reinterpret_cast<const jbyte *>(piece));
    env->CallVoidMethod(target, method, result);
    env->DeleteLocalRef(result);
    return !env->ExceptionCheck();
}
} // namespace

extern "C" JNIEXPORT void JNICALL Java_com_sk_nexora_Engine_cancel(JNIEnv *, jclass) {
    interrupted.store(true);
}

// Return values match the error table in Engine.java. 6 means stopped and 7 means token limit.
extern "C" JNIEXPORT jint JNICALL Java_com_sk_nexora_Engine_infer(
        JNIEnv *env, jobject target, jbyteArray modelPath, jbyteArray projectorPath,
        jbyteArray rawPrompt, jbyteArray rawImage, jint maxTokens, jfloat temperature, jint threads) {
    try {
        interrupted.store(false);
        std::call_once(backend, [] {
            llama_log_set(quiet, nullptr);
            mtmd_helper_log_set(quiet, nullptr);
            llama_backend_init();
        });
        auto file = bytes(env, modelPath);
        auto prompt = bytes(env, rawPrompt);
        auto callback = env->GetMethodID(env->GetObjectClass(target), "piece", "([B)V");
        if (env->ExceptionCheck() || !callback) return 5;
        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        mp.use_mmap = true;
        mp.progress_callback = progress;
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
            llama_model_load_from_file(file.c_str(), mp), llama_model_free);
        if (!model) return interrupted ? 6 : 1;
        auto cp = llama_context_default_params();
        cp.n_ctx = capacity;
        cp.n_batch = cp.n_ubatch = batch_size;
        cp.n_threads = cp.n_threads_batch = std::clamp<int>(threads,1,6);
        cp.abort_callback = stopping;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
            llama_init_from_model(model.get(), cp), llama_free);
        if (!ctx) return interrupted ? 6 : 2;
        auto vocab = llama_model_get_vocab(model.get());
        int used = 0;
        if (rawImage && projectorPath) {
            auto projector = bytes(env, projectorPath);
            auto image = bytes(env, rawImage);
            auto params = mtmd_context_params_default();
            params.use_gpu = false;
            params.n_threads = cp.n_threads;
            params.print_timings = false;
            params.image_min_tokens = 64;
            params.image_max_tokens = 768;
            mtmd::context_ptr vision(mtmd_init_from_file(projector.c_str(), model.get(), params));
            if (!vision) return 3;
            mtmd::bitmap bitmap(mtmd_helper_bitmap_init_from_buf(
                vision.get(), reinterpret_cast<const unsigned char *>(image.data()), image.size()));
            if (!bitmap.ptr) return 3;
            mtmd::input_chunks chunks(mtmd_input_chunks_init());
            const mtmd_bitmap *pixels = bitmap.ptr.get();
            mtmd_input_text text = { prompt.c_str(), true, true };
            if (mtmd_tokenize(vision.get(), chunks.ptr.get(), &text, &pixels, 1)) return 3;
            used = static_cast<int>(mtmd_helper_get_n_tokens(chunks.ptr.get()));
            if (used > 3940) return 4;
            llama_pos pos = 0;
            if (mtmd_helper_eval_chunks(vision.get(), ctx.get(), chunks.ptr.get(), 0, 0, batch_size, true, &pos))
                return interrupted ? 6 : 3;
        } else {
            const int needed = -llama_tokenize(vocab, prompt.data(), prompt.size(), nullptr, 0, true, true);
            if (needed <= 0) return 4;
            std::vector<llama_token> tokens(needed);
            if (llama_tokenize(vocab, prompt.data(), prompt.size(), tokens.data(), needed, true, true) != needed)
                return 4;
            // Preserve the start of the system instruction and the most recent request.
            if (tokens.size() > 3370) tokens.erase(tokens.begin() + 210, tokens.end() - 3160);
            while (used < static_cast<int>(tokens.size())) {
                if (interrupted) return 6;
                int n = std::min(batch_size, static_cast<int>(tokens.size()) - used);
                if (llama_decode(ctx.get(), llama_batch_get_one(tokens.data() + used, n)))
                    return interrupted ? 6 : 5;
                used += n;
            }
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
            llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_penalties(64, 1.07f, 0, 0));
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_k(30));
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_p(.91f, 1));
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
        for (int i = 0; i < std::min<int>(maxTokens, capacity-1-used); ++i) {
            if (interrupted) return 6;
            auto token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab,token)) return 0;
            char piece[1024];
            int length = llama_token_to_piece(vocab, token, piece, sizeof piece, 0, false);
            if (length < 0 || (length && !emit(env,target,callback,piece,length))) return 5;
            if (llama_decode(ctx.get(), llama_batch_get_one(&token,1))) return interrupted ? 6 : 5;
        }
        return 7;
    } catch (const std::bad_alloc &) { return 2; }
      catch (...) { return interrupted ? 6 : 5; }
}
