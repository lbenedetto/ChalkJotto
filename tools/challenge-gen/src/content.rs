//! `content.db`: the SQLite file the app ships in `assets/` and copies into its Room database whenever
//! `PRAGMA user_version` changes. Column names match the app's Room tables so it can import with
//! `INSERT INTO main.t SELECT ... FROM content.t`.
//!
//! - `words`: every valid guess: the target lists plus `guess_only.txt` (valid guesses that are in no
//!   target list). `tier` is 0/1/2 (Normal/Hard/Insane) for words in the target lists, else NULL. `isogram`: no repeated letters, so it can be a target or a challenge guess.
//! - `challenges`: one pre-generated board per (target, difficulty).
//! - `challenge_guesses`: the board's guesses in order.
//!
//! Ids are assigned in sorted order, so they stay put while the word lists and boards do. The file only
//! carries data to the app, so it has no indexes or constraints; `write` checks uniqueness and references.

use crate::words::{is_isogram, read_list, tier_file, LENGTHS, TIER_FILES};
use rusqlite::{params, Connection};
use std::collections::HashMap;
use std::path::Path;

#[derive(Clone, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub struct Board {
    pub target: String,
    pub difficulty: usize,
    pub guesses: Vec<String>,
}

const SCHEMA: &str = "
CREATE TABLE words (
    id INTEGER PRIMARY KEY NOT NULL,
    word TEXT NOT NULL,
    length INTEGER NOT NULL,
    tier INTEGER,
    isogram INTEGER NOT NULL
);
CREATE TABLE challenges (
    id INTEGER PRIMARY KEY NOT NULL,
    targetWordId INTEGER NOT NULL,
    difficulty INTEGER NOT NULL
);
CREATE TABLE challenge_guesses (
    challengeId INTEGER NOT NULL,
    position INTEGER NOT NULL,
    wordId INTEGER NOT NULL
);
";

/// Every stored board, or none if the file does not exist yet.
pub fn read_boards(path: &Path) -> rusqlite::Result<Vec<Board>> {
    if !path.exists() {
        return Ok(Vec::new());
    }
    let db = Connection::open(path)?;
    let mut guesses: HashMap<i64, Vec<String>> = HashMap::new();
    let mut q = db.prepare(
        "SELECT g.challengeId, w.word FROM challenge_guesses g JOIN words w ON w.id = g.wordId ORDER BY g.challengeId, g.position",
    )?;
    for row in q.query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?)))? {
        let (id, word) = row?;
        guesses.entry(id).or_default().push(word);
    }
    let mut q = db.prepare("SELECT c.id, w.word, c.difficulty FROM challenges c JOIN words w ON w.id = c.targetWordId")?;
    let boards = q
        .query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)? as usize)))?
        .map(|row| {
            row.map(|(id, target, difficulty)| Board { target, difficulty, guesses: guesses.remove(&id).unwrap_or_default() })
        })
        .collect::<rusqlite::Result<Vec<_>>>()?;
    Ok(boards)
}

/// Writes the whole content file from the word lists and `boards`; returns its content version.
pub fn write(path: &Path, boards: &[Board]) -> Result<i32, String> {
    let guess_only = read_list("guess_only.txt").map_err(|e| format!("guess_only.txt: {e}"))?;
    let mut tiers: HashMap<String, usize> = HashMap::new();
    for n in LENGTHS {
        for tier in 0..TIER_FILES.len() {
            let file = tier_file(tier, n);
            for w in read_list(&file).map_err(|e| format!("{file}: {e}"))? {
                if let Some(prev) = tiers.insert(w.clone(), tier) {
                    return Err(format!("{w} is in tier {prev} and {file}"));
                }
            }
        }
    }
    // Kept apart so the website can download a length's guess-only words without the target words again
    if let Some(w) = guess_only.iter().find(|w| tiers.contains_key(*w)) {
        return Err(format!("{w} is in guess_only.txt and in tier {}; remove it from guess_only.txt", tiers[w]));
    }
    let mut words: Vec<String> = guess_only.into_iter().chain(tiers.keys().cloned()).collect();
    words.sort();
    words.dedup();
    let ids: HashMap<&str, i64> = words.iter().enumerate().map(|(i, w)| (w.as_str(), i as i64 + 1)).collect();
    let mut boards = boards.to_vec();
    boards.sort();
    for b in &boards {
        for w in std::iter::once(&b.target).chain(&b.guesses) {
            if !ids.contains_key(w.as_str()) {
                return Err(format!("board for {} uses {w}, which is not a valid guess", b.target));
            }
        }
    }

    // The content version is a checksum of everything written, so any change makes the app re-import.
    let mut crc = crc32fast::Hasher::new();
    let tmp = path.with_extension("db.tmp");
    let _ = std::fs::remove_file(&tmp);
    if let Some(dir) = path.parent() {
        std::fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    }
    let mut db = Connection::open(&tmp).map_err(|e| e.to_string())?;
    let sql = |e: rusqlite::Error| e.to_string();
    db.execute_batch(SCHEMA).map_err(sql)?;
    let tx = db.transaction().map_err(sql)?;
    {
        let mut ins = tx.prepare("INSERT INTO words (id, word, length, tier, isogram) VALUES (?, ?, ?, ?, ?)").map_err(sql)?;
        for w in &words {
            let tier = tiers.get(w).copied();
            ins.execute(params![ids[w.as_str()], w, w.len() as i64, tier.map(|t| t as i64), is_isogram(w, w.len())]).map_err(sql)?;
            crc.update(format!("{w} {tier:?}\n").as_bytes());
        }
        let mut ins_c = tx.prepare("INSERT INTO challenges (id, targetWordId, difficulty) VALUES (?, ?, ?)").map_err(sql)?;
        let mut ins_g = tx.prepare("INSERT INTO challenge_guesses (challengeId, position, wordId) VALUES (?, ?, ?)").map_err(sql)?;
        for (i, b) in boards.iter().enumerate() {
            let id = i as i64 + 1;
            ins_c.execute(params![id, ids[b.target.as_str()], b.difficulty as i64]).map_err(sql)?;
            for (p, g) in b.guesses.iter().enumerate() {
                ins_g.execute(params![id, p as i64, ids[g.as_str()]]).map_err(sql)?;
            }
            crc.update(format!("{} {} {}\n", b.target, b.difficulty, b.guesses.join(" ")).as_bytes());
        }
    }
    tx.commit().map_err(sql)?;
    let version = (crc.finalize() & 0x7FFF_FFFF).max(1) as i32;
    db.execute_batch(&format!("PRAGMA user_version = {version}; VACUUM;")).map_err(sql)?;
    db.close().map_err(|(_, e)| e.to_string())?;
    std::fs::rename(&tmp, path).map_err(|e| e.to_string())?;
    Ok(version)
}
