// Adds the daily devotionals to app/src/main/assets/bible.db.
//
//   node tools/build-devotionals.mjs <dataDir>
//
// <dataDir> holds each source unzipped into its own folder:
//   sme/    https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/SME.zip    Spurgeon, Morning and Evening
//   daily/  https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/Daily.zip  Bagster, Daily Light on the Daily Path
// Both are in the public domain.
//
// Run it after the other build scripts. After changing the database, raise DB_VERSION in
// BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const dataDir = process.argv[2];
if (!dataDir) {
  console.error('Usage: node tools/build-devotionals.mjs <dataDir>');
  process.exit(1);
}
const dbPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
const db = new DatabaseSync(dbPath);
db.exec(`
  PRAGMA journal_mode = OFF;
  DROP TABLE IF EXISTS devotional;
  -- md is the day as "MM.DD"; part is "am" or "pm"; verse is the day's text and refs where it is found.
  CREATE TABLE devotional (src TEXT NOT NULL, md TEXT NOT NULL, part TEXT NOT NULL, verse TEXT NOT NULL,
                           refs TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY (src, md, part)) WITHOUT ROWID;
  BEGIN;
`);
const insert = db.prepare('INSERT INTO devotional VALUES (?, ?, ?, ?, ?, ?)');
const DAY = /^(0[1-9]|1[0-2])\.(0[1-9]|[12]\d|3[01])$/;

const entities = s => s
  .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
  .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)))
  .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&');
const strip = s => entities(s.replace(/<[^>]+>/g, '')).replace(/\s+/g, ' ').trim();

// --- Spurgeon's Morning and Evening (SWORD zLD) -------------------------------------------------
{
  const dir = path.join(dataDir, 'sme', 'modules', 'lexdict', 'zld', 'devotionals', 'sme');
  const read = ext => fs.readFileSync(path.join(dir, 'sme.' + ext));
  const idx = read('idx'), dat = read('dat'), zdx = read('zdx'), zdt = read('zdt');
  const blocks = new Map();
  const block = n => {
    if (!blocks.has(n)) {
      const offset = zdx.readUInt32LE(n * 8), size = zdx.readUInt32LE(n * 8 + 4);
      blocks.set(n, zlib.inflateSync(zdt.subarray(offset, offset + size)));
    }
    return blocks.get(n);
  };
  let count = 0;
  for (let i = 0; i < idx.length / 8; i++) {
    const offset = idx.readUInt32LE(i * 8), size = idx.readUInt32LE(i * 8 + 4);
    const record = dat.subarray(offset, offset + size);
    const keyEnd = record.indexOf('\n');
    const key = record.subarray(0, keyEnd).toString('utf8').trim();
    if (!DAY.test(key)) continue;
    const data = block(record.readUInt32LE(keyEnd + 1));
    const entry = record.readUInt32LE(keyEnd + 5);
    const start = data.readUInt32LE(4 + entry * 8), length = data.readUInt32LE(8 + entry * 8);
    const raw = data.subarray(start, start + length).toString('utf8').replace(/\0+$/, '');
    for (const part of ['am', 'pm']) {
      const section = new RegExp(`<div type="section" osisID="${key.replace('.', '\\.')}\\.${part}">(.*?)</div>`, 's').exec(raw)?.[1];
      if (!section) continue;
      const paragraphs = [...section.matchAll(/<p>(.*?)<\/p>/gs)].map(m => m[1]);
      if (paragraphs.length < 2) continue;
      // The first paragraph is the text for the day and, after a line break, where it is found.
      const [verseMarkup, ...refMarkup] = paragraphs[0].split(/<lb\s*\/>/);
      const refs = [...refMarkup.join(' ').matchAll(/<reference[^>]*>(.*?)<\/reference>/gs)].map(m => strip(m[1])).join('; ') || strip(refMarkup.join(' '));
      const verse = strip(verseMarkup).replace(/^[“"]|[”"]$/g, '');
      const body = paragraphs.slice(1).map(strip).filter(Boolean).join('\n\n');
      insert.run('SME', key, part, verse, refs, body);
      count++;
    }
  }
  console.log(`Morning and Evening: ${count} readings`);
  if (count < 730) throw new Error('Too few Morning and Evening readings were read');
}

// Daily Light lists its verses in shorthand: "Mic 7:8 Isa 43:2,3 42:16". These are the book names behind it.
const SHORT = {
  Ge: 'Genesis', Ex: 'Exodus', Le: 'Leviticus', Nu: 'Numbers', De: 'Deuteronomy', Jos: 'Joshua', Jud: 'Judges', Ru: 'Ruth',
  '1Sa': '1 Samuel', '2Sa': '2 Samuel', '1Ki': '1 Kings', '2Ki': '2 Kings', '1Ch': '1 Chronicles', '2Ch': '2 Chronicles',
  Ezr: 'Ezra', Ne: 'Nehemiah', Neh: 'Nehemiah', Es: 'Esther', Job: 'Job', Ps: 'Psalm', Psa: 'Psalm', Pr: 'Proverbs',
  Ec: 'Ecclesiastes', Ca: 'Song of Solomon', So: 'Song of Solomon', Is: 'Isaiah', Isa: 'Isaiah', Jer: 'Jeremiah',
  La: 'Lamentations', Lam: 'Lamentations', Eze: 'Ezekiel', Da: 'Daniel', Ho: 'Hosea', Hos: 'Hosea', Joe: 'Joel', Am: 'Amos',
  Jon: 'Jonah', Mi: 'Micah', Mic: 'Micah', Na: 'Nahum', Hab: 'Habakkuk', Zep: 'Zephaniah', Hag: 'Haggai', Zec: 'Zechariah',
  Mal: 'Malachi', Mt: 'Matthew', Mr: 'Mark', Lu: 'Luke', Joh: 'John', Ac: 'Acts', Ro: 'Romans', '1Co': '1 Corinthians',
  '2Co': '2 Corinthians', Ga: 'Galatians', Eph: 'Ephesians', EPh: 'Ephesians', Php: 'Philippians', Col: 'Colossians',
  '1Th': '1 Thessalonians', '2Th': '2 Thessalonians', '1Ti': '1 Timothy', '2Ti': '2 Timothy', Tit: 'Titus',
  He: 'Hebrews', Heb: 'Hebrews', Jas: 'James', '1Pe': '1 Peter', '2Pe': '2 Peter', '1Jo': '1 John', '1Joh': '1 John',
  '3Jo': '3 John', Jude: 'Jude', Re: 'Revelation',
};
const unknownShort = new Set();
/** "Mic 7:8 Isa 43:2,3 42:16" becomes "Micah 7:8; Isaiah 43:2,3; Isaiah 42:16". */
function spellOut(refs) {
  const out = [];
  let book = '';
  for (const token of refs.split(/\s+/).filter(Boolean)) {
    if (/^[1-3]?[A-Za-z]+$/.test(token)) {
      book = SHORT[token] ?? token;
      if (!SHORT[token]) unknownShort.add(token);
    } else if (book) {
      out.push(`${book} ${token}`);
    }
  }
  return out.join('; ');
}

// --- Daily Light on the Daily Path (SWORD RawLD) -------------------------------------------------
{
  const dir = path.join(dataDir, 'daily', 'modules', 'lexdict', 'rawld', 'devotionals', 'daily');
  const idx = fs.readFileSync(path.join(dir, 'daily.idx')), dat = fs.readFileSync(path.join(dir, 'daily.dat'));
  let count = 0;
  for (let i = 0; i < idx.length / 6; i++) {
    const offset = idx.readUInt32LE(i * 6), size = idx.readUInt16LE(i * 6 + 4);
    const record = dat.subarray(offset, offset + size).toString('utf8');
    const newline = record.indexOf('\n');
    const key = record.slice(0, newline).trim();
    if (!DAY.test(key)) continue;
    const text = record.slice(newline + 1);
    const evening = text.search(/<i>Evening<\/i>:/);
    const halves = { am: text.slice(0, evening < 0 ? text.length : evening), pm: evening < 0 ? '' : text.slice(evening) };
    for (const part of ['am', 'pm']) {
      let half = halves[part].replace(/<i>(Morning|Evening)<\/i>:/, '');
      const refs = spellOut(strip(/<scripRef[^>]*>(.*?)<\/scripRef>/s.exec(half)?.[1] ?? ''));
      half = half.replace(/<scripRef[^>]*>.*?<\/scripRef>/s, '');
      // Lines are hard-wrapped; a blank line separates paragraphs. Square brackets mark words the
      // King James translators supplied, which read more easily without them.
      const paragraphs = half.split(/(?:<br \/>\s*){2,}/)
        .map(p => strip(p.replace(/<br \/>/g, ' ')).replace(/\[([^\]]*)\]/g, '$1').replace(/\s*--\s*/g, ' — ').replace(/\s+/g, ' ').trim())
        .filter(Boolean);
      if (paragraphs.length < 2) continue;
      insert.run('DAILY', key, part, paragraphs[0], refs, paragraphs.slice(1).join('\n\n'));
      count++;
    }
  }
  console.log(`Daily Light: ${count} readings`);
  if (unknownShort.size) throw new Error('Book names not recognised: ' + [...unknownShort].join(' '));
  if (count < 730) throw new Error('Too few Daily Light readings were read');
}

db.exec('COMMIT; VACUUM;');
for (const src of ['SME', 'DAILY']) {
  const row = db.prepare("SELECT verse, refs, body FROM devotional WHERE src = ? AND md = '11.20' AND part = 'am'").get(src);
  console.log(`\n[${src} 20 November, morning]\n${row.verse}\n(${row.refs})\n${row.body.slice(0, 400)}`);
}
console.log(db.prepare("SELECT src, COUNT(*) n, MIN(LENGTH(body)) shortest, MAX(LENGTH(body)) longest, SUM(refs = '') noRefs FROM devotional GROUP BY src").all());
db.close();
console.log(`\nUpdated ${dbPath} (${(fs.statSync(dbPath).size / 1048576).toFixed(1)} MB)`);
