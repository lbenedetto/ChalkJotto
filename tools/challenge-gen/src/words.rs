use crate::engine::mask;
use std::path::{Path, PathBuf};

pub const LENGTHS: [usize; 4] = [4, 5, 6, 7];

pub fn length_name(n: usize) -> &'static str {
    match n {
        4 => "four",
        5 => "five",
        6 => "six",
        7 => "seven",
        _ => panic!("unsupported word length {n}"),
    }
}

/// `app/src/main/res/raw`, resolved relative to this crate so the tool works from any directory.
pub fn raw_dir() -> PathBuf {
    Path::new(env!("CARGO_MANIFEST_DIR")).join("../../app/src/main/res/raw")
}

pub fn challenge_path(n: usize) -> PathBuf {
    raw_dir().join(format!("challenges_{}.bin", length_name(n)))
}

/// The Normal-tier word list for one length, exactly as the app reads it (`top_{len}.txt`).
pub struct WordList {
    pub n: usize,
    /// Every line's word, uppercased, in file order. Boards reference words by this index.
    pub words: Vec<String>,
    pub masks: Vec<u32>,
    /// Line indices of isograms: the challenge targets and the guess pool.
    pub isograms: Vec<usize>,
    /// CRC32 of the file's bytes, stored in the challenge file so a changed list is detected.
    pub crc: u32,
}

impl WordList {
    pub fn load(n: usize) -> std::io::Result<Self> {
        let path = raw_dir().join(format!("top_{}.txt", length_name(n)));
        let bytes = std::fs::read(&path)?;
        let text = String::from_utf8_lossy(&bytes);
        let words: Vec<String> =
            text.lines().map(|l| l.split('\t').next().unwrap_or("").trim().to_ascii_uppercase()).collect();
        let masks: Vec<u32> = words.iter().map(|w| mask(w)).collect();
        let isograms = (0..words.len())
            .filter(|&i| words[i].len() == n && masks[i].count_ones() as usize == n && words[i].bytes().all(|b| b.is_ascii_uppercase()))
            .collect();
        Ok(WordList { n, words, masks, isograms, crc: crc32fast::hash(&bytes) })
    }
}
