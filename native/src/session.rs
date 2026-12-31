//! A live tinyasr session that keeps its transcript as plain text.

use std::sync::Arc;

use tinyasr::{Event, Models, Options, Session, Word};

pub struct LiveSession {
    // Borrows from `_models`; declared first so it is dropped first.
    session: Session<'static>,
    _models: Arc<Models>,
    final_text: String,
    partial_text: String,
}

impl LiveSession {
    pub fn new(models: Arc<Models>, lang: &str, low_cpu: bool) -> Result<Self, String> {
        // SAFETY: the Arc keeps the models at this address, and `_models` outlives `session`.
        let borrowed: &'static Models = unsafe { &*Arc::as_ptr(&models) };
        let session = Session::new(borrowed, lang, Options { low_cpu, ..Default::default() })?;
        Ok(Self { session, _models: models, final_text: String::new(), partial_text: String::new() })
    }

    pub fn push(&mut self, pcm: &[f32]) {
        let events = self.session.push(pcm);
        self.apply(events);
    }

    pub fn finish(&mut self) {
        let events = self.session.finish();
        self.apply(events);
        self.partial_text.clear();
    }

    /// Words that no longer change.
    pub fn final_text(&self) -> &str {
        &self.final_text
    }

    /// Words after `final_text` that may still change, with the space that separates them from it.
    pub fn partial_text(&self) -> &str {
        &self.partial_text
    }

    fn apply(&mut self, events: Vec<Event>) {
        for event in events {
            match event {
                Event::Commit(words) => append(&mut self.final_text, "", &words),
                Event::Replace(words) => {
                    self.final_text.clear();
                    append(&mut self.final_text, "", &words);
                }
                Event::Partial { open, tail } => {
                    self.partial_text.clear();
                    append(&mut self.partial_text, &self.final_text, &open);
                    append(&mut self.partial_text, &self.final_text, &tail);
                }
                Event::Eou { .. } => {}
            }
        }
    }
}

/// Appends `words` to `out`, whose text follows `before`.
fn append(out: &mut String, before: &str, words: &[Word]) {
    for w in words {
        let last = out.chars().next_back().or_else(|| before.chars().next_back());
        if !w.join && last.is_some_and(|c| !c.is_whitespace()) {
            out.push(' ');
        }
        out.push_str(&w.text);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn word(text: &str, join: bool) -> Word {
        Word { text: text.into(), start: 0.0, end: 0.0, join }
    }

    #[test]
    fn spaces_between_words_only() {
        let mut s = String::new();
        append(&mut s, "", &[word("Hello,", false), word("world.", false), word("\n", true), word("Next", false)]);
        assert_eq!(s, "Hello, world.\nNext");
        let mut zh = String::new();
        append(&mut zh, "", &[word("你", true), word("好", true)]);
        assert_eq!(zh, "你好");
    }

    #[test]
    fn partial_is_separated_from_final_text() {
        let mut s = String::new();
        append(&mut s, "Done.", &[word("And", false), word("more", false)]);
        assert_eq!(s, " And more");
    }

    /// Needs model files: MODELS=<dir with en-ru-uk.tzf, silero_vad.onnx, tinypar.tpar> WAV=<16 kHz mono PCM16>
    #[test]
    #[ignore]
    fn transcribes_speech() {
        let dir = std::path::PathBuf::from(std::env::var("MODELS").unwrap());
        let mut models = Models::load_file(dir.join("en-ru-uk.tzf"), dir.join("silero_vad.onnx")).unwrap();
        models.set_para_file(Some(&dir.join("tinypar.tpar"))).unwrap();
        let wav = std::fs::read(std::env::var("WAV").unwrap()).unwrap();
        let data = wav.windows(4).position(|w| w == b"data").unwrap() + 8;
        let pcm: Vec<f32> = wav[data..].chunks_exact(2).map(|b| i16::from_le_bytes([b[0], b[1]]) as f32 / 32768.0).collect();
        let mut s = LiveSession::new(Arc::new(models), "en", false).unwrap();
        for chunk in pcm.chunks(1600) {
            s.push(chunk);
            println!("{}|{}", s.final_text(), s.partial_text());
        }
        s.finish();
        println!("FINAL {:?}", s.final_text());
        assert!(s.final_text().to_lowercase().contains("voice to text"));
    }
}
