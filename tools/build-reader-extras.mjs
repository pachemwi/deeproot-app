// Adds what the reading pane shows besides the plain text to app/src/main/assets/bible.db:
//
//   red       which parts of a verse are the words of Jesus, for each translation
//   headings  section titles, placed before the verse they introduce
//
//   node tools/build-reader-extras.mjs <kjvUsfmDir> <webUsfmDir> <bsbUsfmDir>
//
// Run it after build-bible-db.mjs (which starts the database afresh) and add-translations.mjs.
//
// Sources (unzip each into its own folder):
//   KJV  https://ebible.org/Scriptures/eng-kjv2006_usfm.zip   words of Jesus marked with \wj
//   WEB  https://ebible.org/Scriptures/eng-web_usfm.zip       words of Jesus marked with \wj
//   BSB  https://ebible.org/Scriptures/engbsb_usfm.zip        section headings (\s1, \s2); public domain
//
// The Bible in Basic English and the Berean Standard Bible have no such
// marking. Their red text is worked out from the King James:
// a verse that is wholly Jesus' words there is wholly red, and a verse that opens with a few words
// of narration ("Jesus said to him, ...") turns red after that opening when it can be found safely.
// Other mixed verses are left black rather than guessed.
//
// After changing the database, raise DB_VERSION in BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const [kjvDir, webDir, bsbDir] = process.argv.slice(2);
if (!kjvDir || !webDir || !bsbDir) {
  console.error('Usage: node tools/build-reader-extras.mjs <kjvUsfmDir> <webUsfmDir> <bsbUsfmDir>');
  process.exit(1);
}
const dbPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
const db = new DatabaseSync(dbPath);
const idByCode = new Map(db.prepare('SELECT id, code FROM books').all().map(b => [b.code, b.id]));

// Lines that are not part of any verse's text.
const SKIP = /^\\(id|ide|h|toc\d?|mt\d?|mte\d?|ms\d?|mr|r|d|sp|cl|cp|rem|sts|imt\d?|is\d?|ip|ili\d?|iot|io\d?|ie|periph)\b/;

/**
 * Reads a folder of USFM files. Calls onVerse(bookId, chapter, verse, rawText) for every verse and
 * onHeading(bookId, chapter, verse, title) for every section title, with the verse it comes before.
 */
function readUsfm(dir, onVerse, onHeading) {
  for (const file of fs.readdirSync(dir).filter(f => /\.(usfm|sfm)$/i.test(f)).sort()) {
    const text = fs.readFileSync(path.join(dir, file), 'utf8').replace(/^﻿/, '');
    const bookId = idByCode.get(/^\\id (\S+)/m.exec(text)?.[1]);
    if (!bookId) continue; // front matter, Apocrypha
    let chapter = 0, verse = 0, buffer = '', pending = null;
    const flush = () => { if (chapter && verse) onVerse(bookId, chapter, verse, buffer); buffer = ''; };
    for (const line of text.split(/\r?\n/)) {
      const c = /^\\c (\d+)/.exec(line);
      if (c) { flush(); chapter = Number(c[1]); verse = 0; continue; }
      const s = /^\\s[12]? +(.*)$/.exec(line);
      if (s) { pending = plain(s[1]); continue; }
      if (SKIP.test(line)) continue;
      const parts = line.split(/\\v (\d+)\s/);
      buffer += ' ' + parts[0];
      for (let i = 1; i < parts.length; i += 2) {
        flush();
        verse = Number(parts[i]);
        if (pending) { onHeading?.(bookId, chapter, verse, pending); pending = null; }
        buffer = parts[i + 1];
      }
    }
    flush();
  }
}

/** Drops notes, word attributes and remaining markers, leaving the words. */
function plain(source) {
  return source
    .replace(/\\f .*?\\f\*/g, '')
    .replace(/\\x .*?\\x\*/g, '')
    .replace(/\\\+?w ([^|\\]*)(\|[^\\]*)?\\\+?w\*/g, '$1')
    .replace(/\\[a-z0-9+]+\*?/g, ' ')
    .replace(/[|¶]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
}

const wordsOf = text => text.toLowerCase().match(/[\p{L}\p{N}]+/gu) ?? [];

/** The verse as a list of [word, isRed]. */
function flaggedWords(raw) {
  const source = raw.replace(/\\f .*?\\f\*/g, '').replace(/\\x .*?\\x\*/g, '');
  const out = [];
  const marker = /\\\+?wj(\*?)/g;
  let red = false, last = 0, m;
  const take = end => { for (const w of wordsOf(plain(source.slice(last, end)))) out.push([w, red]); };
  while ((m = marker.exec(source))) {
    take(m.index);
    red = m[1] !== '*';
    last = marker.lastIndex;
  }
  take(source.length);
  return out;
}

/** Marks which words of the stored verse are red, given the marked-up words of the source. */
function redFlags(storedWords, flagged, stats) {
  const flags = new Array(storedWords.length).fill(false);
  if (storedWords.length === flagged.length && storedWords.every((w, i) => w === flagged[i][0])) {
    flagged.forEach(([, red], i) => { flags[i] = red; });
    return flags;
  }
  // The two texts differ a little: find each red run of words in the stored verse instead.
  stats.searched++;
  let cursor = 0;
  for (let i = 0; i < flagged.length; i++) {
    if (!flagged[i][1]) continue;
    let end = i;
    while (end < flagged.length && flagged[end][1]) end++;
    const run = flagged.slice(i, end).map(f => f[0]);
    let at = -1;
    for (let s = cursor; s + run.length <= storedWords.length; s++) {
      if (run.every((w, k) => storedWords[s + k] === w)) { at = s; break; }
    }
    if (at < 0) stats.missed++;
    else { for (let k = 0; k < run.length; k++) flags[at + k] = true; cursor = at + run.length; }
    i = end;
  }
  return flags;
}

/** Turns red words into character ranges of the stored text, "start-end,start-end" (end excluded). */
function spansOf(text, flags) {
  const words = [...text.matchAll(/[\p{L}\p{N}]+/gu)];
  const spans = [];
  for (let i = 0; i < words.length; i++) {
    if (!flags[i]) continue;
    let j = i;
    while (j + 1 < words.length && flags[j + 1]) j++;
    let start = words[i].index;
    let end = words[j].index + words[j][0].length;
    while (start > 0 && !/\s/.test(text[start - 1]) && !/[\p{L}\p{N}]/u.test(text[start - 1])) start--; // opening quote
    while (end < text.length && !/\s/.test(text[end]) && !/[\p{L}\p{N}]/u.test(text[end])) end++;       // closing punctuation
    spans.push(`${start}-${end}`);
    i = j;
  }
  return spans.join(',');
}

db.exec(`
  PRAGMA journal_mode = OFF;
  DROP TABLE IF EXISTS red;
  DROP TABLE IF EXISTS headings;
  CREATE TABLE red (t TEXT NOT NULL, b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL,
                    spans TEXT NOT NULL, PRIMARY KEY (t, b, c, v)) WITHOUT ROWID;
  CREATE TABLE headings (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, title TEXT NOT NULL,
                         PRIMARY KEY (b, c, v)) WITHOUT ROWID;
  BEGIN;
`);
const stored = db.prepare('SELECT text FROM verses WHERE t = ? AND b = ? AND c = ? AND v = ?');
const insertRed = db.prepare('INSERT OR REPLACE INTO red VALUES (?, ?, ?, ?, ?)');

// --- Words of Jesus: KJV and WEB, as marked in their source files ---------------------------------
const kjvRed = new Map(); // "b.c.v" -> { text, flags }
for (const [translation, dir] of [['KJV', kjvDir], ['WEB', webDir]]) {
  const stats = { verses: 0, searched: 0, missed: 0, noText: 0 };
  readUsfm(dir, (b, c, v, raw) => {
    if (!/\\\+?wj/.test(raw)) return;
    const flagged = flaggedWords(raw);
    if (!flagged.some(f => f[1])) return;
    const text = stored.get(translation, b, c, v)?.text;
    if (!text) { stats.noText++; return; }
    const flags = redFlags(wordsOf(text), flagged, stats);
    const spans = spansOf(text, flags);
    if (!spans) return;
    insertRed.run(translation, b, c, v, spans);
    stats.verses++;
    if (translation === 'KJV') kjvRed.set(`${b}.${c}.${v}`, { text, flags });
  });
  console.log(`${translation} red: ${stats.verses} verses (${stats.searched} matched by searching, ` +
    `${stats.missed} red passages not found, ${stats.noText} verses absent from the stored text)`);
  if (stats.verses < 1500) throw new Error(`${translation}: too few red-letter verses`);
}

// --- Words of Jesus: BBE and BSB, worked out from the KJV -------------------------------------
for (const translation of ['BBE', 'BSB']) {
  const SPEECH = /\b(said|saying|says|say|saith|answer|answered|answering|replied|replying|told|declared|continued|words|cried|crying|asked)\b[^,:;.!?]*[,:;] /g;
  let whole = 0, opened = 0, left = 0;
  for (const [key, { text: kjv, flags }] of kjvRed) {
    const [b, c, v] = key.split('.').map(Number);
    const bbe = stored.get(translation, b, c, v)?.text;
    if (!bbe) { left++; continue; }
    if (flags.every(Boolean)) { insertRed.run(translation, b, c, v, `0-${bbe.length}`); whole++; continue; }
    // Narration first, then Jesus' words to the end of the verse.
    const firstRed = flags.indexOf(true);
    if (flags.slice(firstRed).every(Boolean)) {
      const words = [...kjv.matchAll(/[\p{L}\p{N}]+/gu)];
      const wanted = words[firstRed].index / kjv.length;
      let best = -1;
      for (const m of bbe.matchAll(SPEECH)) {
        const at = m.index + m[0].length;
        if (best < 0 || Math.abs(at / bbe.length - wanted) < Math.abs(best / bbe.length - wanted)) best = at;
      }
      if (best >= 0 && Math.abs(best / bbe.length - wanted) < 0.15) {
        insertRed.run(translation, b, c, v, `${best}-${bbe.length}`);
        opened++;
        continue;
      }
    }
    left++;
  }
  console.log(`${translation} red: ${whole} whole verses, ${opened} after an opening such as "Jesus said," and ${left} mixed verses left black`);
}

// --- Section titles from the Berean Standard Bible -------------------------------------------------
{
  const insert = db.prepare('INSERT OR REPLACE INTO headings VALUES (?, ?, ?, ?)');
  const exists = db.prepare("SELECT 1 AS x FROM verses WHERE t = 'KJV' AND b = ? AND c = ? AND v = ?");
  let count = 0, dropped = 0;
  readUsfm(bsbDir, () => {}, (b, c, v, title) => {
    if (!title) return;
    if (!exists.get(b, c, v)) { dropped++; return; } // numbered differently from the King James
    insert.run(b, c, v, title);
    count++;
  });
  console.log(`headings: ${count} (${dropped} dropped for not matching King James verse numbers)`);
  if (count < 2000) throw new Error('Too few section headings were read');
}

db.exec('COMMIT; VACUUM;');
db.close();
console.log(`Updated ${dbPath} (${(fs.statSync(dbPath).size / 1048576).toFixed(1)} MB)`);
