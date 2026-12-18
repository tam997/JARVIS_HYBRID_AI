#include <jni.h>
#include "llama.h"
#include <memory>
#include <vector>
#include <string>
#include <mutex>
#include <algorithm>

namespace {
struct Sink {
    JNIEnv *env;
    jobject obj;
    jmethodID active, piece;
    bool stopped() const {
        return env->ExceptionCheck() || !env->CallBooleanMethod(obj, active);
    }
    bool send(const char *data, int n) const {
        auto bytes = env->NewByteArray(n);
        if (!bytes) return false;
        env->SetByteArrayRegion(bytes, 0, n, reinterpret_cast<const jbyte *>(data));
        env->CallVoidMethod(obj, piece, bytes);
        env->DeleteLocalRef(bytes);
        return !stopped();
    }
};
bool abortWork(void *s) { return static_cast<Sink *>(s)->stopped(); }
bool loading(float, void *s) { return !abortWork(s); }
std::once_flag init;
}
extern "C" JNIEXPORT jint JNICALL
Java_vn_jarvis_offlineengine_Local_run(JNIEnv *env, jobject, jstring path, jbyteArray prompt,
                                      jint window, jint threads, jfloat temp, jfloat topP, jobject callback) {
    auto cls = env->GetObjectClass(callback);
    Sink sink{env, callback, env->GetMethodID(cls,"active","()Z"), env->GetMethodID(cls,"piece","([B)V")};
    if (env->ExceptionCheck()) return -1;
    try {
        std::call_once(init, [] { llama_backend_init(); });
        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        mp.progress_callback = loading;
        mp.progress_callback_user_data = &sink;
        const char *filename = env->GetStringUTFChars(path, nullptr);
        if (!filename) return -1;
        std::string file(filename);
        env->ReleaseStringUTFChars(path, filename);
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
            llama_model_load_from_file(file.c_str(), mp), llama_model_free);
        if (!model) return -1;
        auto vocab = llama_model_get_vocab(model.get());
        std::string raw(env->GetArrayLength(prompt), '\0');
        env->GetByteArrayRegion(prompt, 0, raw.size(), reinterpret_cast<jbyte *>(raw.data()));
        llama_chat_message msg{"user", raw.c_str()};
        std::vector<char> buffer(raw.size()*2+8192);
        auto tmpl = llama_model_chat_template(model.get(), nullptr);
        int size = llama_chat_apply_template(tmpl, &msg, 1, true, buffer.data(), buffer.size());
        if (size <= 0 || size > (int)buffer.size()) return -2;
        std::vector<llama_token> tokens(window);
        int n = llama_tokenize(vocab, buffer.data(), size, tokens.data(), window, true, true);
        if (n <= 0 || n + 8 >= window) return -3;
        auto cp = llama_context_default_params();
        cp.n_ctx = window;
        cp.n_batch = 256;
        cp.n_ubatch = 256;
        cp.n_threads = cp.n_threads_batch = threads;
        cp.abort_callback = abortWork;
        cp.abort_callback_data = &sink;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model.get(), cp), llama_free);
        if (!ctx) return -4;
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> chain(
            llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
        if (temp > 0) {
            llama_sampler_chain_add(chain.get(), llama_sampler_init_top_p(topP, 1));
            llama_sampler_chain_add(chain.get(), llama_sampler_init_temp(temp));
            llama_sampler_chain_add(chain.get(), llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
        } else llama_sampler_chain_add(chain.get(), llama_sampler_init_greedy());
        for (int i = 0; i < n; i += 256) {
            if (sink.stopped() || llama_decode(ctx.get(), llama_batch_get_one(tokens.data()+i, std::min(256, n-i)))) return -5;
        }
        int count = 0;
        while (n+count < window && count < 1024 && !sink.stopped()) {
            auto id = llama_sampler_sample(chain.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, id)) break;
            int len = llama_token_to_piece(vocab, id, buffer.data(), buffer.size(), 0, false);
            if (len < 0) return -5;
            if (!sink.send(buffer.data(), len)) break;
            ++count;
            if (llama_decode(ctx.get(), llama_batch_get_one(&id, 1))) return -5;
        }
        return count;
    } catch (...) { return -4; }
}
