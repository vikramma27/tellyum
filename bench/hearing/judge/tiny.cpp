// TinyASR through the same door as in the app (runtime/src/main/rust/tellyum.rs), as native.cpp uses it. tiny <model> <ta|en> <list> <settings> <out folder>
// A setting: name, table, word, each, strange, long, words or "-", push; tab separated. The list names calm/<name>.f32. Out: one file a setting; a line: name, then score and text of each reading.
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <iterator>
#include <sstream>
#include <string>
#include <vector>
struct Ear;
extern "C" { Ear * tiny_open(const uint8_t *, size_t, const uint8_t *, size_t, size_t); bool tiny_learn(Ear *, const uint8_t *, size_t, const float *, const uint8_t *, size_t, float); bool tiny_understand(Ear *, const float *, size_t); bool tiny_read(Ear *, size_t, size_t, void *, void (*)(void *, const uint8_t *, size_t, float)); void tiny_close(Ear *); }
static const uint8_t * u(const std::string & s) { return (const uint8_t *) s.data(); }
static std::string all(const std::string & p) { std::ifstream f(p, std::ios::binary); if (!f) { fprintf(stderr, "%s is missing\n", p.c_str()); exit(1); } return { std::istreambuf_iterator<char>(f), {} }; }
static void take(void * to, const uint8_t * s, size_t n, float score) { std::string t((const char *) s, n); for (auto & c : t) if (c == '\t' || c == '\n') c = ' '; *(std::string *) to += "\t" + std::to_string(score) + "\t" + t; }
int main(int, char ** a) {
    std::string path = a[1], lang = a[2]; Ear * e = tiny_open(u(path), path.size(), u(lang), lang.size(), 1); if (!e) { fprintf(stderr, "The app cannot open this model, or it does not know %s\n", a[2]); return 1; }
    std::vector<std::pair<std::string, std::string>> sounds; { std::ifstream l(a[3]); std::string n; while (std::getline(l, n)) if (!n.empty()) sounds.push_back({ n, all("calm/" + n + ".f32") }); }
    std::ifstream settings(a[4]); std::string line;
    while (std::getline(settings, line)) {
        std::vector<std::string> f; std::stringstream s(line); std::string x; while (std::getline(s, x, '\t')) f.push_back(x); if (f.size() != 8) return 2;
        std::string table = all(f[1]), words = f[6] == "-" ? "" : all(f[6]); float w[4]; for (int i = 0; i < 4; i++) w[i] = std::stof(f[2 + i]);
        if (!tiny_learn(e, u(table), table.size(), w, u(words), words.size(), std::stof(f[7]))) return 3;
        std::ofstream out(std::string(a[5]) + "/" + f[0] + ".tsv");
        for (auto & [n, b] : sounds) { std::string o; if (!tiny_understand(e, (const float *) b.data(), b.size() / 4) || !tiny_read(e, 12, 12, &o, take)) { fprintf(stderr, "failed inside at %s\n", n.c_str()); return 4; } out << n << o << '\n'; }
    }
    tiny_close(e);
}
