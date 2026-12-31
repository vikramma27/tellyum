//! Not part of TinyASR: the door through which Tellyum's native.cpp comes in. A sound of at most half a minute is understood
//! as a whole and then searched with what people say about food. No voice detector is needed for that, so none is downloaded.
//! A panic ends at this door: the app is told that it failed and stays alive.
#![allow(unsafe_code)]
use crate::{context::ContextGraph, food::{Food, Weights}, model::Model, par, pool};
use std::{boxed::Box, ffi::c_void, panic::{AssertUnwindSafe, catch_unwind}, path::Path, slice, string::String, sync::Arc, vec::Vec};

pub struct Ear { m: Model, lang: usize, exec: Option<Arc<par::Exec>>, food: Option<Food>, words: Option<ContextGraph>, heard: Option<(Vec<f32>, usize)> }

unsafe fn text<'a>(p: *const u8, n: usize) -> &'a str { if p.is_null() || n == 0 { "" } else { core::str::from_utf8(unsafe { slice::from_raw_parts(p, n) }).unwrap_or("") } }
impl Ear {
    fn work<R>(&self, body: impl FnOnce() -> R) -> R { let r = par::enter(self.exec.as_ref(), body); pool::clear(); r }
}

/// Null: the file is damaged, or it does not know the language.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tiny_open(path: *const u8, path_n: usize, lang: *const u8, lang_n: usize, threads: usize) -> *mut Ear {
    catch_unwind(|| {
        let (path, lang) = unsafe { (text(path, path_n), text(lang, lang_n)) };
        let m = Model::from_file(Path::new(path)).ok()?;
        let lang = m.langs.iter().position(|l| l.code == lang)?;
        let exec = (threads > 1).then(|| Arc::new(par::Exec::Pool(par::Pool::new(threads))));
        Some(Box::into_raw(Box::new(Ear { m, lang, exec, food: None, words: None, heard: None })))
    }).ok().flatten().unwrap_or(core::ptr::null_mut())
}
/// `table`: see food.rs. `words`: one a line, expected a little more (`push`); none: only the table counts.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tiny_learn(e: *mut Ear, table: *const u8, table_n: usize, w: *const f32, words: *const u8, words_n: usize, push: f32) -> bool {
    catch_unwind(AssertUnwindSafe(|| {
        let (e, w) = unsafe { (&mut *e, slice::from_raw_parts(w, 4)) };
        let (table, words) = unsafe { (text(table, table_n), text(words, words_n)) };
        e.food = Some(Food::read(table, Weights { word: w[0], each: w[1], strange: w[2], long: w[3] }));
        let words: Vec<&str> = words.lines().filter(|l| !l.is_empty()).collect();
        e.words = if words.is_empty() { None } else { e.m.build_context_phrases(e.lang, &words, push) };
    })).is_ok()
}
/// The slow half: from sound to meaning.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tiny_understand(e: *mut Ear, pcm: *const f32, n: usize) -> bool {
    catch_unwind(AssertUnwindSafe(|| {
        let e = unsafe { &mut *e };
        let x = if n == 0 { &[][..] } else { unsafe { slice::from_raw_parts(pcm, n) } };
        let heard = e.work(|| e.m.encode_audio(x, e.lang));
        e.heard = heard;
    })).is_ok()
}
/// The other half: from meaning to words. Each reading goes to `take`, best first, with its score.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tiny_read(e: *mut Ear, beam: usize, most: usize, to: *mut c_void, take: extern "C" fn(*mut c_void, *const u8, usize, f32)) -> bool {
    catch_unwind(AssertUnwindSafe(|| {
        let e = unsafe { &mut *e };
        let Some((enc, te)) = e.heard.take() else { return };
        let e = &*e;
        let all = e.work(|| e.m.readings(&enc, te, e.lang, beam, e.words.as_ref(), e.food.as_ref()));
        for (toks, sound, food) in all.into_iter().take(most) {
            // 12 is the sign for "has finished speaking".
            let s: String = toks.iter().filter(|t| t.id != 12).map(|t| e.m.pieces[t.id as usize].replace('\u{2581}', " ")).collect();
            let s = s.trim();
            take(to, s.as_ptr(), s.len(), sound + food);
        }
    })).is_ok()
}
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tiny_close(e: *mut Ear) { if !e.is_null() { let _ = catch_unwind(AssertUnwindSafe(|| drop(unsafe { Box::from_raw(e) }))); } }
