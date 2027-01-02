#include <jni.h>
#include <llama.h>
#include <algorithm>
#include <memory>
#include <string>
#include <vector>

// LocalTranslation serializes load, generation and release with the same mutex.
namespace {
std::unique_ptr<llama_model, decltype(&llama_model_free)> model(nullptr, llama_model_free);
std::unique_ptr<llama_context, decltype(&llama_free)> ctx(nullptr, llama_free);
std::string loaded;
constexpr int window = 2048;

bool load(const std::string &path) {
    if (ctx && path == loaded) return true;
    ctx.reset();
    model.reset();
    static const bool initialized = [] { llama_backend_init(); return true; }();
    auto params = llama_model_default_params();
    params.n_gpu_layers = 0;
    params.use_extra_bufts = false;
    model.reset(llama_model_load_from_file(path.c_str(), params));
    if (!model) return false;
    auto opts = llama_context_default_params();
    opts.n_ctx = window;
    opts.n_batch = 512;
    opts.n_threads = opts.n_threads_batch = 4;
    ctx.reset(llama_init_from_model(model.get(), opts));
    loaded = path;
    return ctx != nullptr;
}

std::string bytes(JNIEnv *env, jbyteArray value) {
    std::string result(env->GetArrayLength(value), '\0');
    env->GetByteArrayRegion(value, 0, result.size(), reinterpret_cast<jbyte *>(result.data()));
    return result;
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_nexio_pixiv_data_LocalTranslation_release(JNIEnv *, jobject) {
    ctx.reset();
    model.reset();
    loaded.clear();
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_nexio_pixiv_data_LocalTranslation_generate(JNIEnv *env, jobject, jbyteArray file,
                                                   jbyteArray input, jobject active) {
    try {
        if (!load(bytes(env, file))) return nullptr;
        auto isActive = env->GetMethodID(env->GetObjectClass(active), "getAsBoolean", "()Z");
        if (!isActive) return nullptr;
        const auto *vocab = llama_model_get_vocab(model.get());
        auto prompt = bytes(env, input);
        std::vector<llama_token> tokens(window);
        int count = llama_tokenize(vocab, prompt.data(), prompt.size(), tokens.data(), window, false, true);
        if (count <= 0 || count > window - 512) return nullptr;
        llama_memory_clear(llama_get_memory(ctx.get()), true);
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(), llama_sampler_free);
        std::string result;
        for (int pos = 0; pos < count;) {
            if (!env->CallBooleanMethod(active, isActive)) return nullptr;
            int size = std::min(512, count - pos);
            if (llama_decode(ctx.get(), llama_batch_get_one(tokens.data() + pos, size))) return nullptr;
            pos += size;
        }
        const int limit = std::clamp(count * 2, 96, 512);
        for (int i = 0; i < limit; i++) {
            if (!env->CallBooleanMethod(active, isActive)) return nullptr;
            auto token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) {
                auto out = env->NewByteArray(result.size());
                if (out) env->SetByteArrayRegion(out, 0, result.size(), reinterpret_cast<const jbyte *>(result.data()));
                return out;
            }
            char buf[1024];
            int len = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, false);
            if (len < 0) return nullptr;
            result.append(buf, len);
            if (llama_decode(ctx.get(), llama_batch_get_one(&token, 1))) return nullptr;
        }
    } catch (...) {
        return nullptr;
    }
    return nullptr; // Never cache a truncated translation.
}
