import text from '../../shared/words.txt?raw';
import { random } from './crypto';

const list = text.trim().split('\n');
const bits = (n: number, size: number) => n.toString(2).padStart(size, '0');

/** 32 key bytes as 24 BIP39 words: 11 bits each, the last 8 bits a checksum. */
export async function toWords(entropy: Uint8Array<ArrayBuffer>): Promise<string> {
  const sum = new Uint8Array(await crypto.subtle.digest('SHA-256', entropy))[0];
  return [...entropy, sum].map((b) => bits(b, 8)).join('').match(/.{11}/g)!.map((b) => list[parseInt(b, 2)]).join(' ');
}

export const newWords = () => toWords(random(32));

/** The words in the form used as the password, or null if one is unknown or missing, or the checksum is wrong. */
export async function parseWords(input: string): Promise<string | null> {
  const words = input.toLowerCase().match(/[a-z]+/g) ?? [];
  const found = words.map((w) => list.indexOf(w));
  if (found.length !== 24 || found.includes(-1)) return null;
  const all = found.map((i) => bits(i, 11)).join('');
  const entropy = Uint8Array.from({ length: 32 }, (_, i) => parseInt(all.slice(i * 8, i * 8 + 8), 2));
  const clean = words.join(' ');
  return (await toWords(entropy)) === clean ? clean : null;
}
