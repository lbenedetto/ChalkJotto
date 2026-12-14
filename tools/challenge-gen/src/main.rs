mod content;
mod engine;
mod search;
mod words;

use content::Board;
use engine::{count_consistent, letters, mask, solve, Clue};
use rayon::prelude::*;
use search::{rate, search, slot_seed, tier_of, Params, Rng};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::time::Instant;
use words::{content_path, WordList, LENGTHS, TIERS};

const TIER_NAMES: [&str; TIERS] = ["Normal", "Hard", "Insane"];
const USAGE: &str = "usage:
  challenge-gen generate [--len N]... [--seed S] [--limit TARGETS]   regenerate boards and rewrite assets/content.db
  challenge-gen pack                                                 rewrite assets/content.db (after editing words/)
  challenge-gen verify [--len N]...                                  re-check every stored board
  challenge-gen stats [--len N]...                                   rating / guess-count / fill summary
  challenge-gen show WORD                                            print the stored boards for WORD
  challenge-gen solve TARGET GUESS...                                explain how the engine solves a board";

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let mut lens = Vec::new();
    let mut seed = 1u64;
    let mut limit = usize::MAX;
    let mut rest = Vec::new();
    let mut i = 1;
    while i < args.len() {
        match args[i].as_str() {
            "--len" => {
                lens.push(args[i + 1].parse().expect("--len takes 4..7"));
                i += 1;
            }
            "--seed" => {
                seed = args[i + 1].parse().expect("--seed takes a number");
                i += 1;
            }
            "--limit" => {
                limit = args[i + 1].parse().expect("--limit takes a number");
                i += 1;
            }
            a => rest.push(a.to_string()),
        }
        i += 1;
    }
    if lens.is_empty() {
        lens = LENGTHS.to_vec();
    }
    let ok = match args.first().map(String::as_str) {
        Some("generate") => {
            lens.iter().for_each(|&n| generate(n, seed, limit));
            true
        }
        Some("pack") => pack(Vec::new(), &[]),
        Some("verify") => lens.iter().all(|&n| verify(n)),
        Some("stats") => {
            lens.iter().for_each(|&n| stats(n));
            true
        }
        Some("show") if rest.len() == 1 => show(&rest[0]),
        Some("solve") if rest.len() >= 2 => explain(&rest[0], &rest[1..]),
        _ => {
            eprintln!("{USAGE}");
            false
        }
    };
    std::process::exit(if ok { 0 } else { 1 });
}

fn generate(n: usize, seed: u64, limit: usize) {
    let wl = WordList::load(n).expect("read word list");
    let targets: Vec<usize> = wl.isograms.iter().copied().take(limit).collect();
    let started = Instant::now();
    let done = AtomicUsize::new(0);
    let total = targets.len() * TIERS;
    println!("{n} letters: {} targets, {total} boards", targets.len());
    let params = Params::default();
    let slots: Vec<Option<Vec<usize>>> = (0..total)
        .into_par_iter()
        .map(|s| {
            let (t, tier) = (targets[s / TIERS], s % TIERS);
            let board = search(&wl, t, tier, slot_seed(seed, n, t, tier), &params);
            let d = done.fetch_add(1, Ordering::Relaxed) + 1;
            if d % 500 == 0 {
                eprintln!("  {d}/{total} ({:.0}s)", started.elapsed().as_secs_f64());
            }
            board
        })
        .collect();
    let boards: Vec<Board> = slots
        .iter()
        .enumerate()
        .filter_map(|(s, g)| {
            let g = g.as_ref()?;
            Some(Board {
                target: wl.words[targets[s / TIERS]].clone(),
                difficulty: s % TIERS,
                guesses: g.iter().map(|&i| wl.words[i].clone()).collect(),
            })
        })
        .collect();
    let missing = slots.iter().filter(|s| s.is_none()).count();
    println!("  generated in {:.0}s, {missing} slots empty", started.elapsed().as_secs_f64());
    pack(boards, &[n]);
}

/// Rewrites content.db with `boards`, keeping the stored boards for lengths not in `replace`.
fn pack(boards: Vec<Board>, replace: &[usize]) -> bool {
    let path = content_path();
    let mut all: Vec<Board> = content::read_boards(&path)
        .expect("read content.db")
        .into_iter()
        .filter(|b| !replace.contains(&b.target.len()))
        .collect();
    all.extend(boards);
    match content::write(&path, &all) {
        Ok(version) => {
            let bytes = std::fs::metadata(&path).map(|m| m.len()).unwrap_or(0);
            println!("wrote {} ({bytes} bytes, {} boards, version {version})", path.display(), all.len());
            true
        }
        Err(e) => {
            eprintln!("content.db not written: {e}");
            false
        }
    }
}

/// Stored boards for one length, by target position in `wl.isograms`: boards[t][tier] = guess indices into
/// `wl.words` (empty if none). A guess missing from the word list becomes `usize::MAX`, which `verify` rejects.
struct Stored {
    boards: Vec<[Vec<usize>; TIERS]>,
    problems: Vec<String>,
}

fn load(n: usize) -> Option<(WordList, Stored)> {
    let wl = WordList::load(n).expect("read word list");
    let stored = match content::read_boards(&content_path()) {
        Ok(b) => b,
        Err(e) => {
            eprintln!("{n} letters: {e}");
            return None;
        }
    };
    let mut boards: Vec<[Vec<usize>; TIERS]> = vec![Default::default(); wl.isograms.len()];
    let mut problems = Vec::new();
    for b in stored.into_iter().filter(|b| b.target.len() == n) {
        let Some(ti) = wl.index_of(&b.target).and_then(|t| wl.isograms.iter().position(|&i| i == t)) else {
            problems.push(format!("{}: not a target in top_*.txt", b.target));
            continue;
        };
        boards[ti][b.difficulty] = b.guesses.iter().map(|g| wl.index_of(g).unwrap_or(usize::MAX)).collect();
    }
    Some((wl, Stored { boards, problems }))
}

fn verify(n: usize) -> bool {
    let Some((wl, file)) = load(n) else { return false };
    let mut problems = file.problems.clone();
    let checked = AtomicUsize::new(0);
    let bad: Vec<String> = file
        .boards
        .par_iter()
        .zip(wl.isograms.par_iter())
        .flat_map_iter(|(tiers, &t)| {
            let mut out = Vec::new();
            for (tier, g) in tiers.iter().enumerate() {
                if g.is_empty() {
                    continue;
                }
                checked.fetch_add(1, Ordering::Relaxed);
                let gs: Vec<usize> = g.clone();
                let name = format!("{} {}", wl.words[t], TIER_NAMES[tier]);
                if gs.iter().any(|&i| i >= wl.words.len() || !wl.isograms.contains(&i) || wl.masks[i] == wl.masks[t]) {
                    out.push(format!("{name}: invalid guess"));
                    continue;
                }
                match rate(&wl, t, &gs) {
                    None => out.push(format!("{name}: not uniquely solvable")),
                    Some(r) if tier_of(r) != Some(tier) => out.push(format!("{name}: rating {r} outside tier")),
                    _ => {}
                }
            }
            out
        })
        .collect();
    problems.extend(bad);
    // independent brute-force uniqueness check on a sample
    let mut rng = Rng::new(7);
    let all_sets = n_sets(n);
    for _ in 0..100.min(file.boards.len()) {
        let ti = rng.below(file.boards.len());
        let t = wl.isograms[ti];
        for g in &file.boards[ti] {
            if g.is_empty() || g.iter().any(|&i| i >= wl.words.len()) {
                continue;
            }
            let clues: Vec<Clue> = g.iter().map(|&i| Clue::new(wl.masks[i], wl.masks[t])).collect();
            let fits: Vec<u32> = all_sets.iter().copied().filter(|&m| clues.iter().all(|c| (c.mask & m).count_ones() == c.score)).collect();
            if fits != [wl.masks[t]] {
                problems.push(format!("{}: brute force found {} letter sets", wl.words[t], fits.len()));
            }
        }
    }
    println!("{n} letters: {} boards checked, {} problems", checked.load(Ordering::Relaxed), problems.len());
    for p in problems.iter().take(20) {
        println!("  {p}");
    }
    problems.is_empty()
}

fn n_sets(n: usize) -> Vec<u32> {
    let mut out = Vec::new();
    let mut c: Vec<usize> = (0..n).collect();
    loop {
        out.push(c.iter().fold(0u32, |m, &i| m | 1 << i));
        let mut i = n;
        let mut advanced = false;
        while i > 0 {
            i -= 1;
            if c[i] != i + 26 - n {
                c[i] += 1;
                for j in i + 1..n {
                    c[j] = c[j - 1] + 1;
                }
                advanced = true;
                break;
            }
        }
        if !advanced {
            return out;
        }
    }
}

fn stats(n: usize) {
    let Some((wl, file)) = load(n) else { return };
    println!("{n} letters: {} targets", file.boards.len());
    for tier in 0..TIERS {
        let mut ks = std::collections::BTreeMap::new();
        let mut ratings = std::collections::BTreeMap::new();
        let mut empty = 0;
        for (ti, tiers) in file.boards.iter().enumerate() {
            let g = &tiers[tier];
            if g.is_empty() {
                empty += 1;
                continue;
            }
            *ks.entry(g.len()).or_insert(0) += 1;
            if let Some(r) = rate(&wl, wl.isograms[ti], g) {
                *ratings.entry(r).or_insert(0) += 1;
            }
        }
        println!("  {:<6} empty {empty:>4}  guesses {ks:?}  ratings {ratings:?}", TIER_NAMES[tier]);
    }
}

fn show(word: &str) -> bool {
    let word = word.to_ascii_uppercase();
    let Some((wl, file)) = load(word.len()) else { return false };
    let Some(ti) = wl.isograms.iter().position(|&i| wl.words[i] == word) else {
        eprintln!("{word} is not a challenge target");
        return false;
    };
    for (tier, g) in file.boards[ti].iter().enumerate() {
        let gs: Vec<String> = g.iter().map(|&i| wl.words.get(i).cloned().unwrap_or_else(|| "?".into())).collect();
        println!("== {} ==", TIER_NAMES[tier]);
        if gs.is_empty() {
            println!("  (none)");
        } else {
            let refs: Vec<&str> = gs.iter().map(String::as_str).collect();
            print_solution(&word, &refs);
        }
    }
    true
}

fn explain(target: &str, guesses: &[String]) -> bool {
    let refs: Vec<&str> = guesses.iter().map(String::as_str).collect();
    print_solution(&target.to_ascii_uppercase(), &refs)
}

fn print_solution(target: &str, guesses: &[&str]) -> bool {
    let n = target.len() as u32;
    let tm = mask(target);
    let gs: Vec<String> = guesses.iter().map(|g| g.to_ascii_uppercase()).collect();
    let clues: Vec<Clue> = gs.iter().map(|g| Clue::new(mask(g), tm)).collect();
    let board: Vec<String> = gs.iter().zip(&clues).map(|(g, c)| format!("{g}={}", c.score)).collect();
    println!("  {target}: {}", board.join(" "));
    println!("  letter sets consistent: {}", count_consistent(&clues, n));
    match solve(&clues, n) {
        Err(_) => println!("  contradiction"),
        Ok(s) => {
            for st in &s.steps {
                let used: Vec<&str> = st.clues.iter().map(|&j| gs[j].as_str()).collect();
                println!(
                    "  cost {} {} [{}] in [{}] out [{}]",
                    st.cost,
                    if st.global { "G" } else { " " },
                    used.join(","),
                    letters(st.proves_in),
                    letters(st.proves_out)
                );
            }
            println!("  proven in: {}  rating {}", letters(s.inn), s.rating());
        }
    }
    true
}
