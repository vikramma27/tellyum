//! tiny hear <model.tzf> <vad> <language> <threads> <list> <out> <pause: 0|1> <beam> [<words> <push>]
//! tiny food <tzf> <vad> <lang> <threads> <list> <out folder> <settings>: readings weighed by what people say about food
//! tiny tell <tinylid.bin> <vad> <threads> <list> <out>
//! The list has one file name a line (wav/<name>.wav). Each line of the output: name, milliseconds, what was heard.
use std::{env, fmt::Write as _, fs, time::Instant};
use tinyasr::{Files, Models, Transcription, food::{Food, Weights}, lid};

fn sound(name: &str) -> Vec<f32> {
    let b = fs::read(format!("wav/{name}.wav")).unwrap();
    assert_eq!(&b[36..40], b"data");
    b[44..].chunks_exact(2).map(|c| i16::from_le_bytes([c[0], c[1]]) as f32 / 32768.0).collect()
}

/// The same pause with a faint hiss that the app puts around the sound for its own Tamil listener.
fn pause(x: &[f32]) -> Vec<f32> {
    let power = x.iter().map(|&v| (v * v) as f64).sum::<f64>() / x.len().max(1) as f64;
    let loud = power.sqrt().max(1e-3) * 0.1;
    let mut s = 7u64;
    let mut even = || { s ^= s << 13; s ^= s >> 7; s ^= s << 17; (s >> 11) as f64 / (1u64 << 53) as f64 };
    (0..x.len() + 12_800).map(|i| {
        let g = (-2.0 * (1.0 - even()).ln()).sqrt() * (std::f64::consts::TAU * even()).cos();
        i.checked_sub(6_400).and_then(|k| x.get(k)).copied().unwrap_or(0.0) + (g * loud) as f32
    }).collect()
}

fn memory(what: &str) -> f64 {
    let s = fs::read_to_string("/proc/self/status").unwrap();
    s.lines().find(|l| l.starts_with(what)).unwrap().split_whitespace().nth(1).unwrap().parse::<f64>().unwrap() / 1024.0
}

fn main() {
    let a: Vec<String> = env::args().collect();
    let before = memory("VmRSS");
    let t = Instant::now();
    let mut out = String::new();
    let mut spent = 0.0;
    let loaded;
    if a[1] == "tell" {
        let vad = fs::read(&a[3]).unwrap();
        let mut m = lid::Model::from_file(&a[2]).unwrap();
        m.set_vad(&vad).unwrap();
        m.set_threads(a[4].parse().unwrap());
        loaded = t.elapsed().as_secs_f64();
        for name in fs::read_to_string(&a[5]).unwrap().lines() {
            let x = sound(name);
            let t = Instant::now();
            let whole = m.detect(&x, &["ta", "en"]);
            let ms = t.elapsed().as_secs_f64() * 1e3;
            spent += ms;
            write!(out, "{name}\t{ms:.1}\t{}", whole.map_or("-".into(), |(l, p)| format!("{l} {p:.3}"))).unwrap();
            // Only the first moments of speech, as if somebody had said less; then the slow way, padded to 30 s.
            let speech = m.speech(&x).unwrap_or_default();
            for s in [1, 2, 3] {
                let part = &speech[..speech.len().min(s * 16_000)];
                write!(out, "\t{}", if part.is_empty() { "-".into() } else { m.detect(part, &["ta", "en"]).map_or("-".into(), |(l, p)| format!("{l} {p:.3}")) }).unwrap();
            }
            let p = m.restrict(&m.predict_parallel(if speech.is_empty() { &x } else { &speech }, lid::Mode::Exact), &["ta", "en"]);
            let at = |l: &str| p[m.languages().iter().position(|k| k == l).unwrap()];
            writeln!(out, "\t{}", if at("ta") >= at("en") { "ta" } else { "en" }).unwrap();
        }
        fs::write(&a[6], &out).unwrap();
    } else if a[1] == "food" {
        // Settings, one a line, tab separated: name, beam, table or "-", word:each:strange:long, words to expect or "-", push. A sound is
        // understood once and searched with every setting. A line of the output: name, ms of the search, then text, sound, food for each reading.
        let mut m = Models::load_file(&a[2], &a[3]).unwrap();
        m.set_threads(a[5].parse().unwrap());
        loaded = t.elapsed().as_secs_f64();
        let settings = fs::read_to_string(&a[8]).unwrap();
        let mut all: Vec<_> = settings.lines().map(|l| {
            let f: Vec<&str> = l.split('\t').collect();
            let w: Vec<f32> = f[3].split(':').map(|x| x.parse().unwrap()).collect();
            let food = (f[2] != "-").then(|| Food::read(&fs::read_to_string(f[2]).unwrap(), Weights { word: w[0], each: w[1], strange: w[2], long: w[3] }));
            let graph = (f[4] != "-").then(|| {
                let words = fs::read_to_string(f[4]).unwrap();
                let mut s = Transcription::new(&m, &a[4], 4).unwrap();
                s.set_context_phrases(&words.lines().collect::<Vec<_>>(), f[5].parse().unwrap());
                s.ctx_graph.clone().unwrap()
            });
            (f[0].to_string(), f[1].parse::<usize>().unwrap(), food, graph, String::new(), 0.0)
        }).collect();
        for name in fs::read_to_string(&a[6]).unwrap().lines() {
            let x = pause(&sound(name));
            let t = Instant::now();
            let heard = m.understand(&x, &a[4]);
            spent += t.elapsed().as_secs_f64() * 1e3;
            for (_, beam, food, graph, out, ms) in &mut all {
                let t = Instant::now();
                let r = m.readings(&heard, &a[4], *beam, graph.as_ref(), food.as_ref());
                let took = t.elapsed().as_secs_f64() * 1e3;
                *ms += took;
                write!(out, "{name}\t{took:.1}").unwrap();
                for (text, sound, words) in r.iter().take(12) { write!(out, "\t{}\t{sound:.3}\t{words:.3}", text.replace(['\t', '\n'], " ")).unwrap() }
                out.push('\n');
            }
            out.push('\n');
        }
        for (name, _, _, _, text, ms) in &all { fs::write(format!("{}/{name}.tsv", a[7]), text).unwrap(); println!("{name} search_ms={:.0}", ms / text.lines().count() as f64) }
    } else {
        let mut m = Models::load_file(&a[2], &a[3]).unwrap();
        m.set_threads(a[5].parse().unwrap());
        loaded = t.elapsed().as_secs_f64();
        let words = a.get(10).map(|f| fs::read_to_string(f).unwrap()).unwrap_or_default();
        let words: Vec<&str> = words.lines().collect();
        // Building the table of words takes long; an app would do it once.
        let mut known = Transcription::new(&m, &a[4], 4).unwrap();
        if !words.is_empty() { known.set_context_phrases(&words, a[11].parse().unwrap()); assert!(known.ctx_graph.is_some()); }
        for name in fs::read_to_string(&a[6]).unwrap().lines() {
            let x = sound(name);
            let t = Instant::now();
            let x = if a[8] == "1" { pause(&x) } else { x };
            let mut s = Transcription::new(&m, &a[4], a[9].parse().unwrap()).unwrap();
            s.ctx_graph = known.ctx_graph.clone();
            s.push(&x);
            s.finish();
            let mut text = String::new();
            for w in s.by_ref().flatten() { if !w.join && !text.is_empty() { text.push(' ') } text.push_str(&w.text) }
            let ms = t.elapsed().as_secs_f64() * 1e3;
            spent += ms;
            writeln!(out, "{name}\t{ms:.1}\t{}", text.replace(['\t', '\n'], " ")).unwrap();
        }
        fs::write(&a[7], &out).unwrap();
    }
    println!("load_s={loaded:.2} memory_mb={:.0} mean_ms={:.0}", memory("VmHWM") - before, spent / out.lines().count() as f64);
}
