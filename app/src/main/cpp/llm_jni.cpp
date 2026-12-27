// Pont JNI vers llama.cpp : génération de texte avec un modèle GGUF local.
#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define TAG "OrhunLlm"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

constexpr int32_t kChunk = 512;

struct Session {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    int32_t n_ctx = 0;
};

std::mutex g_gen_mutex;
// Identifiant de la génération à annuler : 0 = aucune. Une annulation ne touche
// que la génération portant cet identifiant.
std::atomic<jlong> g_cancel_id{0};
std::atomic<bool> g_backend{false};

std::string jstr(JNIEnv * env, jstring s) {
    if (!s) return {};
    const char * c = env->GetStringUTFChars(s, nullptr);
    std::string out = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

// Longueur du plus long préfixe qui ne coupe pas un caractère UTF-8.
size_t utf8_valid_prefix(const std::string & s) {
    const size_t n = s.size();
    if (n == 0) return 0;
    size_t i = n;
    int back = 0;
    while (i > 0 && back < 4 && ((unsigned char) s[i - 1] & 0xC0) == 0x80) {
        --i;
        ++back;
    }
    if (i == 0) return n;
    const unsigned char lead = (unsigned char) s[i - 1];
    size_t need = 1;
    if ((lead & 0x80) == 0) need = 1;
    else if ((lead & 0xE0) == 0xC0) need = 2;
    else if ((lead & 0xF0) == 0xE0) need = 3;
    else if ((lead & 0xF8) == 0xF0) need = 4;
    else return n;
    const size_t have = n - (i - 1);
    return (have >= need) ? n : (i - 1);
}

jbyteArray to_bytes(JNIEnv * env, const std::string & s) {
    jbyteArray arr = env->NewByteArray((jsize) s.size());
    if (arr && !s.empty()) {
        env->SetByteArrayRegion(arr, 0, (jsize) s.size(), reinterpret_cast<const jbyte *>(s.data()));
    }
    return arr;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeInit(
        JNIEnv * env, jobject, jstring jpath, jint n_ctx, jint n_threads) {
    const std::string path = jstr(env, jpath);
    if (!g_backend.exchange(true)) {
        llama_backend_init();
    }
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model * model = llama_model_load_from_file(path.c_str(), mp);
    if (!model) {
        LOGE("model load failed: %s", path.c_str());
        return 0;
    }
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = (uint32_t) n_ctx;
    cp.n_batch = kChunk;
    cp.n_ubatch = kChunk;
    cp.n_threads = n_threads;
    cp.n_threads_batch = n_threads;
    llama_context * ctx = llama_init_from_model(model, cp);
    if (!ctx) {
        LOGE("context init failed");
        llama_model_free(model);
        return 0;
    }
    auto * s = new Session();
    s->model = model;
    s->ctx = ctx;
    s->vocab = llama_model_get_vocab(model);
    s->n_ctx = n_ctx;
    return (jlong) s;
}

extern "C" JNIEXPORT void JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeFree(JNIEnv *, jobject, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s) return;
    std::lock_guard<std::mutex> lock(g_gen_mutex);
    if (s->ctx) llama_free(s->ctx);
    if (s->model) llama_model_free(s->model);
    delete s;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeModelDesc(JNIEnv * env, jobject, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s || !s->model) return env->NewStringUTF("");
    char buf[256];
    buf[0] = '\0';
    llama_model_desc(s->model, buf, sizeof(buf));
    return env->NewStringUTF(buf);
}

// Applique le modèle de conversation du modèle (chat template) à une liste de messages.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeChatPrompt(
        JNIEnv * env, jobject, jlong handle, jobjectArray jroles, jobjectArray jcontents, jboolean add_assistant) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s || !s->model) return to_bytes(env, "");
    const char * tmpl = llama_model_chat_template(s->model, nullptr);
    if (!tmpl) tmpl = "chatml";

    const jsize n = env->GetArrayLength(jroles);
    std::vector<std::string> roles((size_t) n);
    std::vector<std::string> contents((size_t) n);
    std::vector<llama_chat_message> msgs((size_t) n);
    for (jsize i = 0; i < n; ++i) {
        auto jr = (jstring) env->GetObjectArrayElement(jroles, i);
        auto jc = (jstring) env->GetObjectArrayElement(jcontents, i);
        roles[(size_t) i] = jstr(env, jr);
        contents[(size_t) i] = jstr(env, jc);
        env->DeleteLocalRef(jr);
        env->DeleteLocalRef(jc);
        msgs[(size_t) i].role = roles[(size_t) i].c_str();
        msgs[(size_t) i].content = contents[(size_t) i].c_str();
    }

    const bool add_ass = add_assistant == JNI_TRUE;
    int32_t len = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), add_ass, nullptr, 0);
    if (len < 0) {
        tmpl = "chatml";
        len = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), add_ass, nullptr, 0);
    }
    if (len <= 0) return to_bytes(env, "");
    std::string out((size_t) len, '\0');
    const int32_t written = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), add_ass, out.data(), len);
    if (written < 0) return to_bytes(env, "");
    out.resize((size_t) written);
    return to_bytes(env, out);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeGenerate(
        JNIEnv * env, jobject, jlong handle, jstring jprompt, jint max_tokens,
        jfloat temperature, jfloat top_p, jint top_k, jlong generation_id, jobject callback) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s || !s->ctx) return -10;

    std::lock_guard<std::mutex> lock(g_gen_mutex);

    jclass cb_cls = env->GetObjectClass(callback);
    jmethodID on_token = env->GetMethodID(cb_cls, "onToken", "([B)V");
    if (!on_token) return -11;

    const std::string prompt = jstr(env, jprompt);
    const llama_vocab * vocab = s->vocab;

    int32_t n_tokens = llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), nullptr, 0, true, true);
    if (n_tokens < 0) n_tokens = -n_tokens;
    std::vector<llama_token> tokens((size_t) n_tokens);
    const int32_t got = llama_tokenize(
            vocab, prompt.c_str(), (int32_t) prompt.size(), tokens.data(), n_tokens, true, true);
    if (got < 0) {
        LOGE("tokenize failed: %d", got);
        return -1;
    }
    tokens.resize((size_t) got);
    if ((int32_t) tokens.size() + 8 >= s->n_ctx) {
        LOGE("prompt too long: %d tokens for ctx %d", got, s->n_ctx);
        return -2;
    }

    llama_memory_clear(llama_get_memory(s->ctx), true);

    llama_sampler_chain_params sp = llama_sampler_chain_default_params();
    llama_sampler * chain = llama_sampler_chain_init(sp);
    if (temperature <= 0.0f) {
        llama_sampler_chain_add(chain, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(chain, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0.0f, 0.0f));
        if (top_k > 0) llama_sampler_chain_add(chain, llama_sampler_init_top_k(top_k));
        if (top_p > 0.0f && top_p < 1.0f) llama_sampler_chain_add(chain, llama_sampler_init_top_p(top_p, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(chain, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    auto decode = [&](const llama_token * toks, int32_t count, int32_t start_pos, bool logits_last) -> bool {
        llama_batch_ext * b = llama_batch_ext_init(s->ctx);
        if (!b) return false;
        for (int32_t i = 0; i < count; ++i) {
            const int32_t idx = llama_batch_ext_add_token(b, 0, toks[i]);
            if (idx < 0) {
                llama_batch_ext_free(b);
                return false;
            }
            llama_pos pos = start_pos + i;
            llama_batch_ext_set_pos(b, idx, &pos);
            llama_batch_ext_set_output_logits(b, idx, logits_last && (i == count - 1));
        }
        const int32_t r = llama_process(s->ctx, LLAMA_PROCESS_TYPE_DECODE, b);
        llama_batch_ext_free(b);
        return r == 0;
    };

    // Découpage du prompt en morceaux de kChunk jetons.
    bool ok = true;
    for (size_t start = 0; start < tokens.size(); start += (size_t) kChunk) {
        const int32_t count = (int32_t) std::min<size_t>((size_t) kChunk, tokens.size() - start);
        const bool last = (start + (size_t) count) >= tokens.size();
        if (!decode(tokens.data() + start, count, (int32_t) start, last)) {
            ok = false;
            break;
        }
    }
    if (!ok) {
        llama_sampler_free(chain);
        return -3;
    }

    auto emit = [&](const std::string & piece) {
        jbyteArray arr = to_bytes(env, piece);
        if (arr) {
            env->CallVoidMethod(callback, on_token, arr);
            env->DeleteLocalRef(arr);
        }
    };

    int32_t n_cur = (int32_t) tokens.size();
    int32_t generated = 0;
    std::string pending;
    std::string full;
    while (ok && generated < max_tokens && n_cur < s->n_ctx) {
        if (g_cancel_id.load() == generation_id) break;
        const llama_token tok = llama_sampler_sample(chain, s->ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;
        llama_sampler_accept(chain, tok);

        char buf[256];
        int32_t np = llama_token_to_piece(vocab, tok, buf, (int32_t) sizeof(buf), 0, false);
        if (np < 0) {
            std::string big((size_t) (-np) + 8, '\0');
            np = llama_token_to_piece(vocab, tok, big.data(), (int32_t) big.size(), 0, false);
            if (np > 0) pending.append(big.data(), (size_t) np);
        } else if (np > 0) {
            pending.append(buf, (size_t) np);
        }

        const size_t valid = utf8_valid_prefix(pending);
        if (valid > 0) {
            emit(pending.substr(0, valid));
            pending.erase(0, valid);
        }

        ++generated;
        ++n_cur;
        if (n_cur >= s->n_ctx) break;
        const llama_token one = tok;
        if (!decode(&one, 1, n_cur - 1, true)) {
            ok = false;
            break;
        }
    }

    if (ok && !pending.empty()) emit(pending);
    llama_sampler_free(chain);

    if (!ok) return -3;
    if (g_cancel_id.load() == generation_id) return -4;
    return generated;
}

extern "C" JNIEXPORT void JNICALL
Java_com_harputoglu_orhun_ai_LlmNative_nativeCancel(JNIEnv *, jobject, jlong generation_id) {
    g_cancel_id.store(generation_id);
}
