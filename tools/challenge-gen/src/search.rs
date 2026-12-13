use crate::engine::{count_consistent, solve, Clue};
use crate::words::WordList;

/// Hardest-step rating bands for Normal, Hard and Insane.
pub const BANDS: [(u32, u32); 3] = [(2, 3), (4, 4), (5, u32::MAX)];

pub fn tier_of(rating: u32) -> Option<usize> {
    BANDS.iter().position(|&(lo, hi)| (lo..=hi).contains(&rating))
}

fn band_distance(rating: u32, (lo, hi): (u32, u32)) -> u32 {
    if rating < lo {
        lo - rating
    } else if rating > hi {
        rating - hi
    } else {
        0
    }
}

/// splitmix64: small, fast and seedable, so every board is reproducible from (seed, length, target, tier).
pub struct Rng(u64);

impl Rng {
    pub fn new(seed: u64) -> Self {
        Rng(seed)
    }
    pub fn next(&mut self) -> u64 {
        self.0 = self.0.wrapping_add(0x9E3779B97F4A7C15);
        let mut z = self.0;
        z = (z ^ (z >> 30)).wrapping_mul(0xBF58476D1CE4E5B9);
        z = (z ^ (z >> 27)).wrapping_mul(0x94D049BB133111EB);
        z ^ (z >> 31)
    }
    pub fn below(&mut self, n: usize) -> usize {
        (self.next() % n as u64) as usize
    }
    pub fn chance(&mut self, p: f64) -> bool {
        ((self.next() >> 11) as f64) < p * (1u64 << 53) as f64
    }
}

pub fn slot_seed(seed: u64, n: usize, target: usize, tier: usize) -> u64 {
    let mut r = Rng::new(seed ^ (n as u64) << 56 ^ (target as u64) << 8 ^ tier as u64);
    r.next();
    r.next()
}

pub struct Params {
    pub restarts: usize,
    pub climb_iters: usize,
    pub walk_iters: usize,
}

impl Default for Params {
    fn default() -> Self {
        Params { restarts: 4, climb_iters: 2000, walk_iters: 400 }
    }
}

/// Rating of a board if exactly one letter set fits it (and the engine proves it), else None.
pub fn rate(wl: &WordList, target: usize, guesses: &[usize]) -> Option<u32> {
    let tm = wl.masks[target];
    let clues: Vec<Clue> = guesses.iter().map(|&g| Clue::new(wl.masks[g], tm)).collect();
    if count_consistent(&clues, wl.n as u32) != 1 {
        return None;
    }
    let s = solve(&clues, wl.n as u32).ok()?;
    (s.inn == tm).then(|| s.rating())
}

/// Searches for the board with the fewest guesses whose rating falls in `BANDS[tier]`.
pub fn search(wl: &WordList, target: usize, tier: usize, seed: u64, p: &Params) -> Option<Vec<usize>> {
    let n = wl.n;
    let tm = wl.masks[target];
    let band = BANDS[tier];
    let cand: Vec<usize> = wl.isograms.iter().copied().filter(|&i| wl.masks[i] != tm).collect();
    let mut rng = Rng::new(seed);
    let count = |gs: &[usize]| {
        let clues: Vec<Clue> = gs.iter().map(|&g| Clue::new(wl.masks[g], tm)).collect();
        count_consistent(&clues, n as u32)
    };
    // proposes replacing one guess with a random word whose letter set is not already on the board
    let mutate = |cur: &[usize], rng: &mut Rng| -> Option<Vec<usize>> {
        let nw = cand[rng.below(cand.len())];
        if cur.iter().any(|&g| wl.masks[g] == wl.masks[nw]) {
            return None;
        }
        let mut next = cur.to_vec();
        next[rng.below(cur.len())] = nw;
        Some(next)
    };
    for k in (n - 1)..=(n + 4) {
        for _ in 0..p.restarts {
            let mut cur: Vec<usize> = Vec::with_capacity(k);
            while cur.len() < k {
                let w = cand[rng.below(cand.len())];
                if !cur.iter().any(|&g| wl.masks[g] == wl.masks[w]) {
                    cur.push(w);
                }
            }
            let mut c = count(&cur);
            for _ in 0..p.climb_iters {
                if c == 1 {
                    break;
                }
                let Some(next) = mutate(&cur, &mut rng) else { continue };
                let c2 = count(&next);
                if c2 >= 1 && (c2 <= c || rng.chance(0.02)) {
                    cur = next;
                    c = c2;
                }
            }
            if c != 1 {
                continue;
            }
            let Some(mut r) = rate(wl, target, &cur) else { continue };
            if band_distance(r, band) == 0 {
                return Some(cur);
            }
            // walk among unique boards toward the wanted difficulty
            for _ in 0..p.walk_iters {
                let Some(next) = mutate(&cur, &mut rng) else { continue };
                let Some(r2) = rate(wl, target, &next) else { continue };
                if band_distance(r2, band) == 0 {
                    return Some(next);
                }
                if band_distance(r2, band) <= band_distance(r, band) || rng.chance(0.1) {
                    cur = next;
                    r = r2;
                }
            }
        }
    }
    None
}
