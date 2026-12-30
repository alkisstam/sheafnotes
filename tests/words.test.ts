import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { newWords, parseWords, toWords } from '../src/lib/words';

const list = readFileSync(new URL('../shared/words.txt', import.meta.url), 'utf8').trim().split('\n');
const zeros = 'abandon '.repeat(23) + 'art';
const ones = 'zoo '.repeat(23) + 'vote';

describe('sync words', () => {
  it('uses the whole BIP39 list', () => {
    expect(list).toHaveLength(2048);
    expect(new Set(list.map((w) => w.slice(0, 4))).size).toBe(2048);
  });

  it('turns key bytes into the standard words', async () => {
    expect(await toWords(new Uint8Array(32))).toBe(zeros);
    expect(await toWords(new Uint8Array(32).fill(255))).toBe(ones);
  });

  it('accepts a pasted numbered list in capitals', async () => {
    const numbered = zeros.split(' ').map((w, i) => `${i + 1} ${w.toUpperCase()}`).join('\n');
    expect(await parseWords(numbered)).toBe(zeros);
  });

  it('refuses a wrong checksum, an unknown word and a wrong count', async () => {
    expect(await parseWords(zeros.replace('art', 'zoo'))).toBeNull();
    expect(await parseWords(zeros.replace('art', 'sheaf'))).toBeNull();
    expect(await parseWords('abandon '.repeat(12))).toBeNull();
    expect(await parseWords('')).toBeNull();
  });

  it('makes new words that read back', async () => {
    const made = await newWords();
    expect(await parseWords(made)).toBe(made);
    expect(await newWords()).not.toBe(made);
  });
});
