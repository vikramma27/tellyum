// The bridge between the app and the two engines. No text of a person is ever written to the log.
#include <jni.h>
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstring>
#include <chrono>
#include <mutex>
#include <string>
#include <vector>
#include "llama.h"
#include <functional>
#include "mtmd.h"
#include "mtmd-helper.h"
#include "whisper.h"

#if defined(__GNUC__)
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
#endif

namespace {
double now() { return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now().time_since_epoch()).count(); }
void quiet(ggml_log_level, const char *, void *) {}

// Java's own "modified UTF-8" cannot carry every sign, so text crosses as bytes.
std::string text(JNIEnv * e, jbyteArray a) { if (!a) return {}; jsize n = e->GetArrayLength(a); std::string s((size_t) n, 0); e->GetByteArrayRegion(a, 0, n, (jbyte *) s.data()); return s; }
jbyteArray bytes(JNIEnv * e, const std::string & s) { jbyteArray a = e->NewByteArray((jsize) s.size()); if (a) e->SetByteArrayRegion(a, 0, (jsize) s.size(), (const jbyte *) s.data()); return a; }

// How many bytes at the end belong to a sign that is not complete yet.
size_t open_tail(const std::string & s) {
    for (size_t k = 1; k <= 3 && k <= s.size(); k++) { unsigned char c = (unsigned char) s[s.size() - k]; if ((c & 0xC0) == 0x80) continue; size_t need = c >= 0xF0 ? 4 : c >= 0xE0 ? 3 : c >= 0xC0 ? 2 : 1; return need > k ? k : 0; }
    return 0;
}

struct Brain {
    llama_model * model = nullptr; llama_context * ctx = nullptr; mtmd_context * eyes = nullptr; std::atomic<bool> stop{false}; int batch = 256;
    // The picture that is still in memory, so that a second question about it need not look at it again. pic_end: where its last part ends.
    size_t pic = 0; std::string pic_head; llama_pos pic_end = -1;
    void wipe() { llama_memory_clear(llama_get_memory(ctx), true); past.clear(); pic_end = -1; }
    std::vector<llama_token> past; // what the engine still remembers from the last call
    double first = 0, prompt_ms = 0, write_ms = 0; int prompt_n = 0, write_n = 0;
    ~Brain() { if (eyes) mtmd_free(eyes); if (ctx) llama_free(ctx); if (model) llama_model_free(model); }
};
// TinyASR, written in Rust: ../rust/tellyum.rs.
extern "C" {
    void * tiny_open(const uint8_t * path, size_t path_n, const uint8_t * lang, size_t lang_n, size_t threads);
    bool tiny_learn(void * e, const uint8_t * table, size_t table_n, const float * weights, const uint8_t * words, size_t words_n, float push);
    bool tiny_understand(void * e, const float * pcm, size_t n);
    bool tiny_read(void * e, size_t beam, size_t most, void * to, void (*take)(void *, const uint8_t *, size_t, float));
    void tiny_close(void * e);
}
struct Tiny { void * ear = nullptr; std::atomic<bool> stop{false}; ~Tiny() { tiny_close(ear); } };
const uint8_t * u8(const std::string & s) { return (const uint8_t *) s.data(); }
void take(void * to, const uint8_t * s, size_t n, float score) { auto & o = *(std::string *) to; o += std::to_string(score); o += '\t'; for (size_t i = 0; i < n; i++) o += s[i] == '\n' || s[i] == '\t' ? ' ' : (char) s[i]; o += '\n'; }

struct Ears { whisper_context * ctx = nullptr; std::atomic<bool> stop{false}; ~Ears() { if (ctx) whisper_free(ctx); } };
bool halted(void * p) { return static_cast<std::atomic<bool> *>(p)->load(); }
std::once_flag once;
}

extern "C" {

JNIEXPORT jlong JNICALL Java_tellyum_runtime_Native_open(JNIEnv * e, jobject, jbyteArray path, jbyteArray eyes, jint n_ctx, jint threads, jint image_tokens) {
    std::call_once(once, [] { llama_log_set(quiet, nullptr); mtmd_helper_log_set(quiet, nullptr); whisper_log_set(quiet, nullptr); llama_backend_init(); });
    Brain * b = nullptr;
    try {
        b = new Brain(); auto mp = llama_model_default_params(); mp.n_gpu_layers = 0;
        b->model = llama_model_load_from_file(text(e, path).c_str(), mp); if (!b->model) { delete b; return 0; }
        auto cp = llama_context_default_params(); cp.n_ctx = (uint32_t) n_ctx; cp.n_batch = (uint32_t) b->batch; cp.n_ubatch = (uint32_t) b->batch; cp.n_threads = threads; cp.n_threads_batch = threads; cp.abort_callback = halted; cp.abort_callback_data = &b->stop;
        b->ctx = llama_init_from_model(b->model, cp); if (!b->ctx) { delete b; return 0; }
        std::string m = text(e, eyes);
        if (!m.empty()) { auto vp = mtmd_context_params_default(); vp.use_gpu = false; vp.n_threads = threads; vp.print_timings = false; vp.warmup = false; vp.image_max_tokens = image_tokens; b->eyes = mtmd_init_from_file(m.c_str(), b->model, vp); if (!b->eyes || !mtmd_support_vision(b->eyes)) { delete b; return 0; } }
        return (jlong) b;
    } catch (...) { delete b; return 0; }
}

// Returns 0 when finished, 1 stopped, 2 too long, 3 engine error, 4 picture unusable, 5 grammar error.
JNIEXPORT jint JNICALL Java_tellyum_runtime_Native_write(JNIEnv * e, jobject, jlong h, jbyteArray jprompt, jbyteArray rgb, jint w, jint hgt, jbyteArray jgrammar, jint most, jfloat temp, jobject sink) {
    auto * b = (Brain *) h; b->stop = false; b->first = b->prompt_ms = b->write_ms = 0; b->prompt_n = b->write_n = 0;
    try {
        const llama_vocab * v = llama_model_get_vocab(b->model); std::string p = text(e, jprompt), g = text(e, jgrammar); double t0 = now(); int n_past = 0; const int room = (int) llama_n_ctx(b->ctx);
        if (rgb) {
            if (!b->eyes) return 4; if (w < 8 || hgt < 8 || e->GetArrayLength(rgb) != w * hgt * 3) return 4;
            std::string px = text(e, rgb); mtmd_bitmap * bmp = mtmd_bitmap_init((uint32_t) w, (uint32_t) hgt, (const unsigned char *) px.data()); mtmd_input_chunks * ch = mtmd_input_chunks_init();
            mtmd_input_text it{}; it.text = p.c_str(); it.text_len = p.size(); it.add_special = true; it.parse_special = true; const mtmd_bitmap * l[] = { bmp };
            int r = mtmd_tokenize(b->eyes, ch, &it, l, 1); llama_pos np = 0; int res = 0;
            if (r != 0) res = 4; else if ((int) mtmd_helper_get_n_tokens(ch) + most + 8 > room) res = 2; else {
                const size_t n = mtmd_input_chunks_size(ch), key = std::hash<std::string>{}(px) ^ ((size_t) w << 20) ^ (size_t) hgt; size_t last = 0; for (size_t i = 0; i < n; i++) if (mtmd_input_chunk_get_type(mtmd_input_chunks_get(ch, i)) != MTMD_INPUT_CHUNK_TYPE_TEXT) last = i;
                const std::string head = p.substr(0, p.find(mtmd_default_marker())); size_t from = 0;
                if (b->pic_end > 0 && b->pic == key && b->pic_head == head && last + 1 < n && llama_memory_seq_rm(llama_get_memory(b->ctx), 0, b->pic_end, -1)) { from = last + 1; np = b->pic_end; } else b->wipe();
                for (size_t i = from; i < n && !res; i++) { if (mtmd_helper_eval_chunk_single(b->eyes, b->ctx, mtmd_input_chunks_get(ch, i), np, 0, b->batch, i + 1 == n, &np) != 0) res = b->stop ? 1 : 3; else if (i == last) { b->pic = key; b->pic_head = head; b->pic_end = np; } }
                b->prompt_n = (int) mtmd_helper_get_n_tokens(ch);
            }
            mtmd_input_chunks_free(ch); mtmd_bitmap_free(bmp); if (res) { b->wipe(); return res; } n_past = (int) np;
        } else {
            int n = -llama_tokenize(v, p.c_str(), (int32_t) p.size(), nullptr, 0, true, true); if (n <= 0) return 3; std::vector<llama_token> t((size_t) n); llama_tokenize(v, p.c_str(), (int32_t) p.size(), t.data(), n, true, true); if (n + most + 8 > room) return 2;
            // The unchanged beginning of a conversation need not be read again.
            size_t same = 0; while (same < b->past.size() && same + 1 < t.size() && b->past[same] == t[same]) same++;
            if (same == 0 || !llama_memory_seq_rm(llama_get_memory(b->ctx), 0, (llama_pos) same, -1)) { b->wipe(); same = 0; }
            b->past.resize(same);
            for (size_t i = same; i < t.size(); i += (size_t) b->batch) { int k = (int) std::min((size_t) b->batch, t.size() - i); if (llama_decode(b->ctx, llama_batch_get_one(t.data() + i, k)) != 0) { b->wipe(); return b->stop ? 1 : 3; } b->past.insert(b->past.end(), t.begin() + (long) i, t.begin() + (long) i + k); }
            b->prompt_n = n - (int) same; n_past = n;
        }
        b->prompt_ms = now() - t0;
        llama_sampler * s = llama_sampler_chain_init(llama_sampler_chain_default_params());
        if (!g.empty()) { llama_sampler * gs = llama_sampler_init_grammar(v, g.c_str(), "root"); if (!gs) { llama_sampler_free(s); b->wipe(); return 5; } llama_sampler_chain_add(s, gs); }
        if (temp <= 0) llama_sampler_chain_add(s, llama_sampler_init_greedy()); else { llama_sampler_chain_add(s, llama_sampler_init_top_k(20)); llama_sampler_chain_add(s, llama_sampler_init_top_p(0.9f, 1)); llama_sampler_chain_add(s, llama_sampler_init_temp(temp)); llama_sampler_chain_add(s, llama_sampler_init_dist(LLAMA_DEFAULT_SEED)); }
        jclass c = e->GetObjectClass(sink); jmethodID m = e->GetMethodID(c, "piece", "([B)Z"); std::string hold; int res = 0; double t1 = now();
        for (int i = 0; i < most; i++) {
            if (b->stop) { res = 1; break; }
            llama_token k = llama_sampler_sample(s, b->ctx, -1); if (i == 0) b->first = now() - t0; if (llama_vocab_is_eog(v, k)) break;
            char buf[256]; int n = llama_token_to_piece(v, k, buf, sizeof buf, 0, false); if (n > 0) hold.append(buf, (size_t) n); b->write_n++;
            size_t tail = open_tail(hold); if (hold.size() > tail) { jbyteArray a = bytes(e, hold.substr(0, hold.size() - tail)); hold.erase(0, hold.size() - tail); jboolean go = e->CallBooleanMethod(sink, m, a); e->DeleteLocalRef(a); if (e->ExceptionCheck()) { res = 3; break; } if (!go) { res = 1; break; } }
            if (++n_past >= room) break; if (llama_decode(b->ctx, llama_batch_get_one(&k, 1)) != 0) { res = b->stop ? 1 : 3; break; } if (!rgb) b->past.push_back(k);
        }
        b->write_ms = now() - t1; llama_sampler_free(s); if (res == 3) b->wipe(); return res;
    } catch (...) { b->wipe(); return 3; }
}
// One picture, several questions whose answer is a single letter. For each question: how likely the answer begins with A, B, C and so on, as logarithms. The picture is looked at only once. Null: stopped or failed.
JNIEXPORT jfloatArray JNICALL Java_tellyum_runtime_Native_weigh(JNIEnv * e, jobject, jlong h, jobjectArray asks, jbyteArray rgb, jint w, jint hgt, jint letters) {
    auto * b = (Brain *) h; b->stop = false; mtmd_bitmap * bmp = nullptr; mtmd_input_chunks * ch = nullptr; std::vector<float> out; bool good = false;
    try {
        if (b->eyes && w >= 8 && hgt >= 8 && e->GetArrayLength(rgb) == w * hgt * 3 && letters >= 2 && letters <= 26) {
            const llama_vocab * v = llama_model_get_vocab(b->model); const int words = llama_vocab_n_tokens(v), wide = llama_model_n_embd_inp(b->model); const jsize n_asks = e->GetArrayLength(asks);
            std::vector<std::vector<llama_token>> sign((size_t) letters);
            for (int i = 0; i < letters; i++) for (const char * before : { "", " " }) { std::string s = std::string(before) + (char) ('A' + i); llama_token t[4]; if (llama_tokenize(v, s.c_str(), (int32_t) s.size(), t, 4, false, false) == 1) sign[(size_t) i].push_back(t[0]); }
            std::string px = text(e, rgb); bmp = mtmd_bitmap_init((uint32_t) w, (uint32_t) hgt, (const unsigned char *) px.data()); std::vector<std::vector<float>> seen; good = bmp && n_asks > 0;
            for (jsize q = 0; q < n_asks && good; q++) {
                auto ja = (jbyteArray) e->GetObjectArrayElement(asks, q); std::string p = text(e, ja); e->DeleteLocalRef(ja); mtmd_input_text it{}; it.text = p.c_str(); it.text_len = p.size(); it.add_special = true; it.parse_special = true; const mtmd_bitmap * l[] = { bmp };
                ch = mtmd_input_chunks_init(); good = mtmd_tokenize(b->eyes, ch, &it, l, 1) == 0 && mtmd_helper_get_n_tokens(ch) + 8 < llama_n_ctx(b->ctx); b->wipe(); llama_pos np = 0; const size_t n = good ? mtmd_input_chunks_size(ch) : 0; size_t pic = 0;
                for (size_t i = 0; i < n && good; i++) {
                    const mtmd_input_chunk * c = mtmd_input_chunks_get(ch, i);
                    if (mtmd_input_chunk_get_type(c) == MTMD_INPUT_CHUNK_TYPE_TEXT) good = mtmd_helper_eval_chunk_single(b->eyes, b->ctx, c, np, 0, b->batch, i + 1 == n, &np) == 0;
                    else {
                        if (pic == seen.size()) { good = !b->stop && mtmd_encode_chunk(b->eyes, c) == 0; if (good) { const float * f = mtmd_get_output_embd(b->eyes); seen.emplace_back(f, f + (size_t) wide * mtmd_input_chunk_get_n_tokens(c)); } }
                        if (good) good = mtmd_helper_decode_image_chunk(b->eyes, b->ctx, c, seen[pic].data(), np, 0, b->batch, &np, nullptr, nullptr) == 0; pic++;
                    }
                    good = good && !b->stop;
                }
                const float * x = good ? llama_get_logits_ith(b->ctx, -1) : nullptr; good = x != nullptr;
                if (good) { const float top = *std::max_element(x, x + words); double sum = 0; for (int i = 0; i < words; i++) sum += std::exp((double) (x[i] - top)); const double all = std::log(sum) + top; for (auto & s : sign) { double best = -30; for (auto t : s) best = std::max(best, (double) x[t] - all); out.push_back((float) best); } }
                mtmd_input_chunks_free(ch); ch = nullptr;
            }
            b->wipe();
        }
    } catch (...) { good = false; b->wipe(); }
    if (ch) mtmd_input_chunks_free(ch); if (bmp) mtmd_bitmap_free(bmp); if (!good) return nullptr;
    jfloatArray a = e->NewFloatArray((jsize) out.size()); if (a) e->SetFloatArrayRegion(a, 0, (jsize) out.size(), out.data()); return a;
}
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_stop(JNIEnv *, jobject, jlong h) { if (h) ((Brain *) h)->stop = true; }
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_close(JNIEnv *, jobject, jlong h) { delete (Brain *) h; }
JNIEXPORT jdoubleArray JNICALL Java_tellyum_runtime_Native_times(JNIEnv * e, jobject, jlong h) { auto * b = (Brain *) h; double d[5] = { b->first, b->prompt_ms, (double) b->prompt_n, b->write_ms, (double) b->write_n }; jdoubleArray a = e->NewDoubleArray(5); e->SetDoubleArrayRegion(a, 0, 5, d); return a; }
JNIEXPORT jbyteArray JNICALL Java_tellyum_runtime_Native_marker(JNIEnv * e, jobject) { return bytes(e, mtmd_default_marker()); }

JNIEXPORT jlong JNICALL Java_tellyum_runtime_Native_openEars(JNIEnv * e, jobject, jbyteArray path) {
    whisper_log_set(quiet, nullptr); auto cp = whisper_context_default_params(); cp.use_gpu = false; auto * c = whisper_init_from_file_with_params(text(e, path).c_str(), cp); if (!c) return 0; auto * r = new Ears(); r->ctx = c; return (jlong) r;
}
// Null: stopped or failed. Empty: nobody spoke.
JNIEXPORT jbyteArray JNICALL Java_tellyum_runtime_Native_hear(JNIEnv * e, jobject, jlong h, jfloatArray pcm, jbyteArray lang, jbyteArray vad, jbyteArray hint, jint threads) {
    auto * r = (Ears *) h; r->stop = false; std::string l = text(e, lang), vm = text(e, vad), hi = text(e, hint); jsize n = e->GetArrayLength(pcm); std::vector<float> a((size_t) n); e->GetFloatArrayRegion(pcm, 0, n, a.data());
    try {
        auto p = whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH); p.beam_search.beam_size = 3; p.n_threads = threads; p.language = l.c_str(); p.detect_language = false; p.translate = false; p.no_context = true; p.no_timestamps = true; p.print_progress = p.print_realtime = p.print_timestamps = p.print_special = false; p.suppress_blank = true; p.suppress_nst = true; if (!hi.empty()) p.initial_prompt = hi.c_str();
        if (!vm.empty()) { p.vad = true; p.vad_model_path = vm.c_str(); p.vad_params = whisper_vad_default_params(); }
        p.abort_callback = halted; p.abort_callback_user_data = &r->stop;
        if (whisper_full(r->ctx, p, a.data(), (int) n) != 0 || r->stop) return nullptr;
        std::string o; for (int i = 0; i < whisper_full_n_segments(r->ctx); i++) if (whisper_full_get_segment_no_speech_prob(r->ctx, i) < 0.7f) o += whisper_full_get_segment_text(r->ctx, i); o.resize(o.size() - open_tail(o)); return bytes(e, o);
    } catch (...) { return nullptr; }
}
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_stopEars(JNIEnv *, jobject, jlong h) { if (h) ((Ears *) h)->stop = true; }
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_closeEars(JNIEnv *, jobject, jlong h) { delete (Ears *) h; }

JNIEXPORT jlong JNICALL Java_tellyum_runtime_Native_openTiny(JNIEnv * e, jobject, jbyteArray path, jbyteArray lang, jint threads) {
    std::string p = text(e, path), l = text(e, lang); void * ear = tiny_open(u8(p), p.size(), u8(l), l.size(), (size_t) threads); if (!ear) return 0; auto * r = new Tiny(); r->ear = ear; return (jlong) r;
}
JNIEXPORT jboolean JNICALL Java_tellyum_runtime_Native_teachTiny(JNIEnv * e, jobject, jlong h, jbyteArray table, jfloatArray weights, jbyteArray words, jfloat push) {
    if (e->GetArrayLength(weights) != 4) return false; float w[4]; e->GetFloatArrayRegion(weights, 0, 4, w); std::string t = text(e, table), l = text(e, words); return tiny_learn(((Tiny *) h)->ear, u8(t), t.size(), w, u8(l), l.size(), push);
}
// A reading a line, the best first: score, tab, words. Null: stopped, or it failed.
JNIEXPORT jbyteArray JNICALL Java_tellyum_runtime_Native_hearTiny(JNIEnv * e, jobject, jlong h, jfloatArray pcm, jint beam) {
    auto * r = (Tiny *) h; jsize n = e->GetArrayLength(pcm); std::vector<float> a((size_t) n); e->GetFloatArrayRegion(pcm, 0, n, a.data());
    if (r->stop || !tiny_understand(r->ear, a.data(), a.size()) || r->stop) return nullptr; std::string o; if (!tiny_read(r->ear, (size_t) beam, 12, &o, take)) return nullptr; return bytes(e, o);
}
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_stopTiny(JNIEnv *, jobject, jlong h, jboolean on) { if (h) ((Tiny *) h)->stop = on; }
JNIEXPORT void JNICALL Java_tellyum_runtime_Native_closeTiny(JNIEnv *, jobject, jlong h) { delete (Tiny *) h; }
}
