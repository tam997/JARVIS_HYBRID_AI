#include <jni.h>
#include <cstdlib>
#include <vector>
#include <string>
#include <memory>
#include "stable-diffusion.h"

namespace {
std::string path(JNIEnv *env, jobjectArray paths, int i) {
    auto s = static_cast<jstring>(env->GetObjectArrayElement(paths, i));
    const char *data = env->GetStringUTFChars(s, nullptr);
    if (!data) throw std::bad_alloc();
    std::string value(data);
    env->ReleaseStringUTFChars(s, data);
    env->DeleteLocalRef(s);
    return value;
}
struct Images {
    void operator()(sd_image_t *img) const {
        free(img->data);
        free(img);
    }
};
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_vn_jarvis_app_ArtService_render(JNIEnv *env, jobject, jobjectArray files,
    jbyteArray prompt, jbyteArray input, jint side, jint steps, jfloat strength, jint threads) {
    try {
#ifndef __ANDROID__
        sd_set_log_callback([](sd_log_level_t, const char *msg, void*) {fprintf(stderr,"%s",msg);}, nullptr);
#endif
        if (side < 128 || side > 512 || side % 64 || steps < 1 || steps > 30 ||
            strength < 0 || strength > 1 || threads < 1 || threads > 8) return nullptr;
        const int count = env->GetArrayLength(files);
        if (count != 1 && count != 4) return nullptr;
        const bool flux = count == 4;
        std::vector<std::string> paths;
        for (int i=0; i<count; i++) paths.push_back(path(env, files, i));
        std::string text(env->GetArrayLength(prompt), '\0');
        env->GetByteArrayRegion(prompt, 0, text.size(), reinterpret_cast<jbyte*>(text.data()));
        sd_ctx_params_t c;
        sd_ctx_params_init(&c);
        if (flux) {
            c.diffusion_model_path = paths[0].c_str();
            c.clip_l_path = paths[1].c_str();
            c.t5xxl_path = paths[2].c_str();
            c.vae_path = paths[3].c_str();
        } else c.model_path = paths[0].c_str();
        c.vae_decode_only = !input;
        c.vae_tiling = side > 384;
        c.n_threads = threads;
        std::unique_ptr<sd_ctx_t, decltype(&free_sd_ctx)> ctx(new_sd_ctx(&c),free_sd_ctx);
        if (!ctx) return nullptr;
        sd_img_gen_params_t p;
        sd_img_gen_params_init(&p);
        p.prompt = text.c_str();
        p.negative_prompt = "";
        p.input_id_images_path = "";
        p.width = p.height = side;
        p.sample_steps = steps;
        p.strength = strength;
        p.sample_method = EULER;
        p.guidance.txt_cfg = flux ? 1.f : 6.f;
        const uint32_t n = side;
        std::vector<uint8_t> rgb, mask;
        if (input) {
            if (env->GetArrayLength(input) != side*side*3) return nullptr;
            rgb.resize(n*n*3);
            mask.assign(n*n,255);
            env->GetByteArrayRegion(input,0,rgb.size(),reinterpret_cast<jbyte*>(rgb.data()));
            p.init_image = {n,n,3,rgb.data()};
            p.mask_image = {n,n,1,mask.data()};
        }
        std::unique_ptr<sd_image_t, Images> img(generate_image(ctx.get(), &p));
        if (!img || !img->data || img->width != n || img->height != n || img->channel != 3) return nullptr;
        auto bytes = env->NewByteArray(n*n*3);
        if (bytes) env->SetByteArrayRegion(bytes,0,n*n*3,reinterpret_cast<jbyte*>(img->data));
        return bytes;
    } catch (const std::exception& e) {
#ifndef __ANDROID__
        fprintf(stderr, "%s", e.what());
#endif
        return nullptr;
    } catch (...) { return nullptr; }
}
