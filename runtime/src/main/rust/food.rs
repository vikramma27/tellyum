//! Not part of TinyASR: added by Tellyum.
//! Which words a person may say about food and which follow which, weighed while the beam search runs. The table comes from
//! core/Talk.kt (table()); the sums are the same as there: gain() for a finished word, hope() for a word still open.
use alloc::collections::BTreeMap;
use alloc::string::{String, ToString};

#[derive(Clone, Default)]
pub struct State { last: String, word: String, won: f32, ahead: f32 }

#[derive(Clone, Copy)]
pub struct Weights { pub word: f32, pub each: f32, pub strange: f32, pub long: f32 }

pub struct Food {
    /// Share of all words.
    words: BTreeMap<String, f32>,
    /// How often any word followed this one, and how many different ones did.
    follows: BTreeMap<String, (f32, f32)>,
    pairs: BTreeMap<String, BTreeMap<String, f32>>,
    /// The best share of any word that begins so.
    starts: BTreeMap<String, f32>,
    pub w: Weights,
}

impl Food {
    /// Lines "w word share", "f word follows different", "p word next times", tab separated.
    pub fn read(text: &str, w: Weights) -> Food {
        let mut f = Food { words: BTreeMap::new(), follows: BTreeMap::new(), pairs: BTreeMap::new(), starts: BTreeMap::new(), w };
        for l in text.lines() {
            let a: alloc::vec::Vec<&str> = l.split('\t').collect();
            match a[0] {
                "w" => {
                    let u: f32 = a[2].parse().unwrap();
                    f.words.insert(a[1].to_string(), u);
                    for (i, c) in a[1].char_indices() { let s = f.starts.entry(a[1][..i + c.len_utf8()].to_string()).or_insert(0.0); if u > *s { *s = u } }
                }
                "f" => { f.follows.insert(a[1].to_string(), (a[2].parse().unwrap(), a[3].parse().unwrap())); }
                "p" => { f.pairs.entry(a[1].to_string()).or_default().insert(a[2].to_string(), a[3].parse().unwrap()); }
                _ => {}
            }
        }
        f
    }
    fn strange(&self, word: &str) -> f32 { self.w.strange + self.w.long * word.chars().count() as f32 }
    pub fn gain(&self, last: &str, word: &str) -> f32 {
        let Some(&u) = self.words.get(word) else { return -self.strange(word) };
        let last = if last.is_empty() { "\u{2}" } else { last };
        let p = match self.follows.get(last) { None => u, Some(&(n, d)) => (self.pairs.get(last).and_then(|m| m.get(word)).copied().unwrap_or(0.0) + d * u) / (n + d) };
        self.w.word * p.max(1e-12).ln() + self.w.each
    }
    fn hope(&self, open: &str) -> f32 { if open.is_empty() { 0.0 } else { self.starts.get(open).map_or_else(|| -self.strange(open), |u| self.w.word * u.ln() + self.w.each) } }
    fn close(&self, s: &mut State) { if !s.word.is_empty() { s.won += self.gain(&s.last, &s.word); s.last = core::mem::take(&mut s.word) } }
    /// The state after one more piece, and what that is worth.
    pub fn step(&self, s: &State, piece: &str) -> (State, f32) {
        let mut n = s.clone();
        for c in piece.chars() {
            // Vowel signs of Tamil are not all letters for Rust.
            if c.is_alphanumeric() || ('\u{b80}'..='\u{bff}').contains(&c) { n.word.extend(c.to_lowercase()) } else { self.close(&mut n) }
        }
        n.ahead = self.hope(&n.word);
        let d = n.won + n.ahead - s.won - s.ahead;
        (n, d)
    }
    /// The last word is over: what the guess about it was off by.
    pub fn end(&self, s: &State) -> f32 { let mut n = s.clone(); self.close(&mut n); n.won - s.won - s.ahead }
    pub fn won(&self, s: &State) -> f32 { let mut n = s.clone(); self.close(&mut n); n.won }
}
