//! `challenges_{len}.bin`: one file per word length.
//!
//! Header (12 bytes): magic "CJCH", version u8, word length u8, isogram target count u16 LE,
//! CRC32 of `top_{len}.txt` u32 LE.
//! Body: for each isogram target of `top_{len}.txt` in file order, for each tier (Normal, Hard, Insane):
//! guess count u8 (0 = no board), then that many u16 LE line indices into `top_{len}.txt`.
//! Target and tier are implied by position, so they cost nothing.

use std::io::{Error, ErrorKind, Result};

pub const MAGIC: &[u8; 4] = b"CJCH";
pub const VERSION: u8 = 1;
pub const TIERS: usize = 3;

pub struct ChallengeFile {
    pub n: usize,
    pub crc: u32,
    /// boards[target][tier] = guess line indices (empty if none)
    pub boards: Vec<[Vec<u16>; TIERS]>,
}

impl ChallengeFile {
    pub fn encode(&self) -> Vec<u8> {
        let mut b = Vec::new();
        b.extend_from_slice(MAGIC);
        b.push(VERSION);
        b.push(self.n as u8);
        b.extend_from_slice(&(self.boards.len() as u16).to_le_bytes());
        b.extend_from_slice(&self.crc.to_le_bytes());
        for tiers in &self.boards {
            for g in tiers {
                b.push(g.len() as u8);
                for i in g {
                    b.extend_from_slice(&i.to_le_bytes());
                }
            }
        }
        b
    }

    pub fn decode(b: &[u8]) -> Result<Self> {
        let bad = |m: &str| Error::new(ErrorKind::InvalidData, m.to_string());
        if b.len() < 12 || &b[0..4] != MAGIC {
            return Err(bad("bad magic"));
        }
        if b[4] != VERSION {
            return Err(bad("unsupported version"));
        }
        let n = b[5] as usize;
        let count = u16::from_le_bytes([b[6], b[7]]) as usize;
        let crc = u32::from_le_bytes([b[8], b[9], b[10], b[11]]);
        let mut p = 12;
        let mut boards = Vec::with_capacity(count);
        for _ in 0..count {
            let mut tiers: [Vec<u16>; TIERS] = Default::default();
            for t in tiers.iter_mut() {
                let k = *b.get(p).ok_or_else(|| bad("truncated"))? as usize;
                p += 1;
                for _ in 0..k {
                    let s = b.get(p..p + 2).ok_or_else(|| bad("truncated"))?;
                    t.push(u16::from_le_bytes([s[0], s[1]]));
                    p += 2;
                }
            }
            boards.push(tiers);
        }
        if p != b.len() {
            return Err(bad("trailing bytes"));
        }
        Ok(ChallengeFile { n, crc, boards })
    }
}
