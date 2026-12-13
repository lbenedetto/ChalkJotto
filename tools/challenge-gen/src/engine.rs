//! Letter-level Jotto deduction engine, modelled on how a human solves a board.
//!
//! Knowledge is a set of letters known to be IN and known to be OUT. Each clue (a guessed word and its score)
//! says "exactly r of its still-unknown letters are in". The secret also has exactly n distinct letters
//! (the "global" clue). A *step* is a set of clues from which some letter is forced: every 0/1 assignment
//! consistent with those clues agrees on it. Step cost = number of clues used, +1 if the global clue is used.
//! The solver always takes the cheapest step available, so the hardest step of a solve is the cheapest
//! way to get past that point, which makes it a fair difficulty rating.
//!
//! Letters with the same membership across the chosen clues are interchangeable, so assignments are
//! enumerated as counts per region rather than per letter.

pub const ALL: u32 = (1 << 26) - 1;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Clue {
    pub mask: u32,
    pub score: u32,
}

impl Clue {
    pub fn new(guess: u32, target: u32) -> Self {
        Clue { mask: guess, score: (guess & target).count_ones() }
    }
}

#[derive(Clone, Debug)]
pub struct Step {
    pub cost: u32,
    pub clues: Vec<usize>,
    pub global: bool,
    pub proves_in: u32,
    pub proves_out: u32,
}

#[derive(Clone, Debug)]
pub struct Solution {
    pub inn: u32,
    pub out: u32,
    pub steps: Vec<Step>,
}

impl Solution {
    /// Cost of the hardest step needed; 0 if nothing could be deduced.
    pub fn rating(&self) -> u32 {
        self.steps.iter().map(|s| s.cost).max().unwrap_or(0)
    }
}

/// The clues contradict each other (or the knowledge they were applied to).
#[derive(Debug, PartialEq, Eq)]
pub struct Contradiction;

fn binom(n: u32, k: u32) -> u64 {
    if k > n {
        return 0;
    }
    let k = k.min(n - k);
    let mut r: u64 = 1;
    for i in 0..k {
        r = r * (n - i) as u64 / (i + 1) as u64;
    }
    r
}

struct Enumeration {
    lo: Vec<u32>,
    hi: Vec<u32>,
    /// Number of distinct letter sets consistent with the constraints.
    count: u64,
}

struct Dfs<'a> {
    sizes: &'a [u32],
    memb: &'a [u32],
    targets: &'a [i32],
    remcap: Vec<Vec<i32>>,
    part: Vec<i32>,
    val: Vec<u32>,
    lo: Vec<u32>,
    hi: Vec<u32>,
    count: u64,
    found: bool,
    binom: &'a [[u64; 27]; 27],
}

impl Dfs<'_> {
    fn rec(&mut self, i: usize) {
        if i == self.sizes.len() {
            if self.part.iter().zip(self.targets).any(|(p, t)| p != t) {
                return;
            }
            let mut ways: u64 = 1;
            for k in 0..self.sizes.len() {
                let v = self.val[k];
                ways *= self.binom[self.sizes[k] as usize][v as usize];
                if !self.found {
                    self.lo[k] = v;
                    self.hi[k] = v;
                } else {
                    self.lo[k] = self.lo[k].min(v);
                    self.hi[k] = self.hi[k].max(v);
                }
            }
            self.found = true;
            self.count += ways;
            return;
        }
        let m = self.memb[i];
        'values: for v in 0..=self.sizes[i] {
            let mut bits = m;
            while bits != 0 {
                let j = bits.trailing_zeros() as usize;
                bits &= bits - 1;
                let p = self.part[j] + v as i32;
                if p > self.targets[j] || p + self.remcap[i + 1][j] < self.targets[j] {
                    continue 'values;
                }
            }
            let mut bits = m;
            while bits != 0 {
                let j = bits.trailing_zeros() as usize;
                bits &= bits - 1;
                self.part[j] += v as i32;
            }
            self.val[i] = v;
            self.rec(i + 1);
            let mut bits = m;
            while bits != 0 {
                let j = bits.trailing_zeros() as usize;
                bits &= bits - 1;
                self.part[j] -= v as i32;
            }
        }
    }
}

fn binom_table() -> &'static [[u64; 27]; 27] {
    use std::sync::OnceLock;
    static T: OnceLock<[[u64; 27]; 27]> = OnceLock::new();
    T.get_or_init(|| {
        let mut t = [[0u64; 27]; 27];
        for n in 0..27 {
            for k in 0..27 {
                t[n][k] = binom(n as u32, k as u32);
            }
        }
        t
    })
}

fn enumerate(sizes: &[u32], memb: &[u32], targets: &[i32]) -> Option<Enumeration> {
    let nreg = sizes.len();
    let ncons = targets.len();
    if targets.iter().any(|&t| t < 0) {
        return None;
    }
    let mut remcap = vec![vec![0i32; ncons]; nreg + 1];
    for i in (0..nreg).rev() {
        for j in 0..ncons {
            remcap[i][j] = remcap[i + 1][j] + if memb[i] >> j & 1 == 1 { sizes[i] as i32 } else { 0 };
        }
    }
    if (0..ncons).any(|j| remcap[0][j] < targets[j]) {
        return None;
    }
    let mut d = Dfs {
        sizes,
        memb,
        targets,
        remcap,
        part: vec![0; ncons],
        val: vec![0; nreg],
        lo: vec![0; nreg],
        hi: vec![0; nreg],
        count: 0,
        found: false,
        binom: binom_table(),
    };
    d.rec(0);
    if !d.found {
        return None;
    }
    Some(Enumeration { lo: d.lo, hi: d.hi, count: d.count })
}

/// Letters forced IN / OUT by the selected clues (optionally with the global letter count),
/// plus how many letter sets are consistent with them.
fn analyze(
    clues: &[Clue],
    sel: &[usize],
    use_global: bool,
    inn: u32,
    out: u32,
    n: u32,
) -> Result<(u32, u32, u64), Contradiction> {
    let unknown = ALL & !inn & !out;
    let us: Vec<u32> = sel.iter().map(|&j| clues[j].mask & unknown).collect();
    let mut targets: Vec<i32> =
        sel.iter().map(|&j| clues[j].score as i32 - (clues[j].mask & inn).count_ones() as i32).collect();
    let letters = if use_global { unknown } else { us.iter().fold(0, |a, b| a | b) };
    let gbit = if use_global { 1u32 << sel.len() } else { 0 };
    if use_global {
        targets.push(n as i32 - inn.count_ones() as i32);
    }
    // group letters by which selected clues contain them
    let mut regions: Vec<(u32, u32)> = Vec::new(); // (signature, letters)
    let mut bits = letters;
    while bits != 0 {
        let l = bits & bits.wrapping_neg();
        bits &= bits - 1;
        let mut sig = gbit;
        for (j, u) in us.iter().enumerate() {
            if u & l != 0 {
                sig |= 1 << j;
            }
        }
        match regions.iter_mut().find(|(s, _)| *s == sig) {
            Some((_, ls)) => *ls |= l,
            None => regions.push((sig, l)),
        }
    }
    let sizes: Vec<u32> = regions.iter().map(|(_, l)| l.count_ones()).collect();
    let memb: Vec<u32> = regions.iter().map(|(s, _)| *s).collect();
    let e = enumerate(&sizes, &memb, &targets).ok_or(Contradiction)?;
    let mut fi = 0;
    let mut fo = 0;
    for (k, (_, ls)) in regions.iter().enumerate() {
        if e.lo[k] == sizes[k] {
            fi |= ls;
        }
        if e.hi[k] == 0 {
            fo |= ls;
        }
    }
    Ok((fi, fo, e.count))
}

/// Number of n-letter sets consistent with all clues. A fair board has exactly 1.
pub fn count_consistent(clues: &[Clue], n: u32) -> u64 {
    let sel: Vec<usize> = (0..clues.len()).collect();
    analyze(clues, &sel, true, 0, 0, n).map(|r| r.2).unwrap_or(0)
}

fn connected(clues: &[Clue], sel: &[usize], unknown: u32) -> bool {
    if sel.len() <= 1 {
        return true;
    }
    let sets: Vec<u32> = sel.iter().map(|&j| clues[j].mask & unknown).collect();
    let mut seen = 1u32;
    let mut stack = vec![0usize];
    while let Some(i) = stack.pop() {
        for j in 0..sets.len() {
            if seen >> j & 1 == 0 && sets[i] & sets[j] != 0 {
                seen |= 1 << j;
                stack.push(j);
            }
        }
    }
    seen.count_ones() as usize == sets.len()
}

/// Advances `c` to the next k-combination of 0..n in lexicographic order.
fn next_combination(c: &mut [usize], n: usize) -> bool {
    let k = c.len();
    let mut i = k;
    while i > 0 {
        i -= 1;
        if c[i] != i + n - k {
            c[i] += 1;
            for j in i + 1..k {
                c[j] = c[j - 1] + 1;
            }
            return true;
        }
    }
    false
}

/// The cheapest step that proves something new, if any.
pub fn step(clues: &[Clue], inn: u32, out: u32, n: u32) -> Result<Option<Step>, Contradiction> {
    let unknown = ALL & !inn & !out;
    let act: Vec<usize> = (0..clues.len()).filter(|&j| clues[j].mask & unknown != 0).collect();
    let top = act.len() as u32 + 1;
    for cost in 1..=top {
        for use_global in [false, true] {
            let k = cost as i64 - use_global as i64;
            if k < 0 || k as usize > act.len() || (k == 0 && !use_global) {
                continue;
            }
            let k = k as usize;
            let mut c: Vec<usize> = (0..k).collect();
            loop {
                let sel: Vec<usize> = c.iter().map(|&i| act[i]).collect();
                if use_global || connected(clues, &sel, unknown) {
                    let (fi, fo, _) = analyze(clues, &sel, use_global, inn, out, n)?;
                    let fi = fi & !inn;
                    let fo = fo & !out;
                    if fi | fo != 0 {
                        return Ok(Some(Step { cost, clues: sel, global: use_global, proves_in: fi, proves_out: fo }));
                    }
                }
                if k == 0 || !next_combination(&mut c, act.len()) {
                    break;
                }
            }
        }
    }
    Ok(None)
}

/// Repeatedly applies the cheapest step until nothing more can be proven.
pub fn solve(clues: &[Clue], n: u32) -> Result<Solution, Contradiction> {
    let mut inn = 0;
    let mut out = 0;
    let mut steps = Vec::new();
    while let Some(s) = step(clues, inn, out, n)? {
        inn |= s.proves_in;
        out |= s.proves_out;
        steps.push(s);
    }
    Ok(Solution { inn, out, steps })
}

pub fn mask(word: &str) -> u32 {
    word.bytes().fold(0, |m, b| m | 1 << (b.to_ascii_uppercase() - b'A'))
}

pub fn letters(m: u32) -> String {
    (0..26).filter(|i| m >> i & 1 == 1).map(|i| (b'A' + i as u8) as char).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn board(target: &str, guesses: &[&str]) -> Vec<Clue> {
        guesses.iter().map(|g| Clue::new(mask(g), mask(target))).collect()
    }

    fn brute_count(clues: &[Clue], n: u32) -> u64 {
        let mut count = 0;
        let mut c: Vec<usize> = (0..n as usize).collect();
        loop {
            let m = c.iter().fold(0u32, |m, &i| m | 1 << i);
            if clues.iter().all(|cl| (cl.mask & m).count_ones() == cl.score) {
                count += 1;
            }
            if !next_combination(&mut c, 26) {
                break;
            }
        }
        count
    }

    #[test]
    fn lesson_exams_are_fully_proven() {
        for (t, gs, rating) in [
            ("FUNK", vec!["GLUE", "LOAN", "OVEN", "SOFA", "FAKE", "FOUR"], 5),
            ("PRIME", vec!["PRINT", "CORPS", "TIGER", "VIDEO", "TIMES", "CLEAN"], 5),
            ("DRAWN", vec!["THIRD", "WHALE", "BLINK", "WORSE", "LARGE", "SANDY", "RIDGE"], 5),
        ] {
            let clues = board(t, &gs);
            let s = solve(&clues, t.len() as u32).unwrap();
            assert_eq!(s.inn, mask(t), "{t}");
            assert_eq!(s.rating(), rating, "{t}");
            assert_eq!(count_consistent(&clues, t.len() as u32), 1);
        }
    }

    #[test]
    fn ambiguous_board_is_not_unique() {
        let clues = board("WORK", &["KNOW", "KEPT"]);
        let s = solve(&clues, 4).unwrap();
        assert_ne!(s.inn, mask("WORK"));
        assert!(count_consistent(&clues, 4) > 1);
    }

    #[test]
    fn region_count_matches_brute_force() {
        for (t, gs) in [
            ("MARK", vec!["DUTY", "USER", "MASK", "MAKE"]),
            ("WORK", vec!["KNOW", "KEPT", "PARK"]),
            ("PRIME", vec!["PRINT", "CORPS", "TIGER"]),
            ("PRIME", vec!["PRINT", "CORPS", "TIGER", "VIDEO", "TIMES", "CLEAN"]),
        ] {
            let clues = board(t, &gs);
            let n = t.len() as u32;
            assert_eq!(count_consistent(&clues, n), brute_count(&clues, n), "{t} {gs:?}");
        }
    }
}
