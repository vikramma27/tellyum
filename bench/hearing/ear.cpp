// Whisper as the app runs it (runtime/src/main/cpp/native.cpp): same settings, same hint, same voice detector.
// ear <model> <vad> <language> <threads> <list> <out>
#include "whisper.h"
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <iterator>
#include <string>
#include <vector>
static double now() { return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now().time_since_epoch()).count(); }
static double memory(const char * what) { std::ifstream f("/proc/self/status"); std::string l; while (std::getline(f, l)) if (l.rfind(what, 0) == 0) return atof(l.c_str() + strlen(what) + 1) / 1024; return 0; }
int main(int, char ** a) {
    whisper_log_set([](ggml_log_level, const char *, void *) {}, nullptr); double before = memory("VmRSS"), t = now();
    auto cp = whisper_context_default_params(); cp.use_gpu = false; auto * c = whisper_init_from_file_with_params(a[1], cp); if (!c) return 1; double loaded = now() - t, spent = 0; int n = 0;
    std::ifstream list(a[5]); std::ofstream out(a[6]); std::string name;
    while (std::getline(list, name)) {
        std::ifstream f("wav/" + name + ".wav", std::ios::binary); std::vector<char> b((std::istreambuf_iterator<char>(f)), {}); std::vector<float> x((b.size() - 44) / 2); for (size_t i = 0; i < x.size(); i++) { int16_t v; memcpy(&v, &b[44 + 2 * i], 2); x[i] = v / 32768.f; }
        t = now(); auto p = whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH); p.beam_search.beam_size = 3; p.n_threads = atoi(a[4]); p.language = a[3]; p.detect_language = false; p.translate = false; p.no_context = true; p.no_timestamps = true; p.print_progress = p.print_realtime = p.print_timestamps = p.print_special = false; p.suppress_blank = true; p.suppress_nst = true;
        p.initial_prompt = "idli, dosa, sambar, rasam, poriyal, chapati, curd rice, filter coffee"; p.vad = true; p.vad_model_path = a[2]; p.vad_params = whisper_vad_default_params();
        if (whisper_full(c, p, x.data(), (int) x.size()) != 0) return 2;
        std::string o; for (int i = 0; i < whisper_full_n_segments(c); i++) if (whisper_full_get_segment_no_speech_prob(c, i) < 0.7f) o += whisper_full_get_segment_text(c, i);
        for (auto & k : o) if (k == '\n' || k == '\t') k = ' ';
        t = now() - t; spent += t; n++; out << name << '\t' << t << '\t' << o << '\n';
    }
    printf("load_s=%.2f memory_mb=%.0f mean_ms=%.0f\n", loaded / 1000, memory("VmHWM") - before, spent / n); whisper_free(c);
}
