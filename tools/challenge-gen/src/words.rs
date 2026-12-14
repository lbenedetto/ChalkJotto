use crate::engine::mask;
use std::path::{Path, PathBuf};

pub const LENGTHS: [usize; 4] = [4, 5, 6, 7];
/// Target word list prefix per difficulty tier (Normal, Hard, Insane).
pub const TIER_FILES: [&str; TIERS] = ["top", "middle", "bottom"];
pub const TIERS: usize = 3;

pub fn length_name(n: usize) -> &'static str {
    match n {
        4 => "four",
        5 => "five",
        6 => "six",
        7 => "seven",
        _ => panic!("unsupported word length {n}"),
    }
}

fn crate_dir() -> &'static Path {
    Path::new(env!("CARGO_MANIFEST_DIR"))
}

/// The source word lists, one uppercase word per line.
pub fn words_dir() -> PathBuf {
    crate_dir().join("words")
}

/// The content database the app ships and imports.
pub fn content_path() -> PathBuf {
    crate_dir().join("../../app/src/main/assets/content.db")
}

/// Reads one word list as uppercase words, skipping blank lines.
pub fn read_list(name: &str) -> std::io::Result<Vec<String>> {
    let text = std::fs::read_to_string(words_dir().join(name))?;
    Ok(text.lines().map(|l| l.trim().to_ascii_uppercase()).filter(|w| !w.is_empty()).collect())
}

pub fn tier_file(tier: usize, n: usize) -> String {
    format!("{}_{}.txt", TIER_FILES[tier], length_name(n))
}

/// The Normal-tier word list for one length (`top_{len}.txt`): challenge targets and guesses come from it.
pub struct WordList {
    pub n: usize,
    /// Every word in file order. Boards are built from indices into this list.
    pub words: Vec<String>,
    pub masks: Vec<u32>,
    /// Indices of isograms: the challenge targets and the guess pool.
    pub isograms: Vec<usize>,
}

impl WordList {
    pub fn load(n: usize) -> std::io::Result<Self> {
        let words = read_list(&tier_file(0, n))?;
        let masks: Vec<u32> = words.iter().map(|w| mask(w)).collect();
        let isograms = (0..words.len()).filter(|&i| is_isogram(&words[i], n)).collect();
        Ok(WordList { n, words, masks, isograms })
    }

    pub fn index_of(&self, word: &str) -> Option<usize> {
        self.words.iter().position(|w| w == word)
    }
}

pub fn is_isogram(word: &str, n: usize) -> bool {
    word.len() == n && word.bytes().all(|b| b.is_ascii_uppercase()) && mask(word).count_ones() as usize == n
}
