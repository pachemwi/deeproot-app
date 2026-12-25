// Builds app/src/main/assets/bible.db from the public-domain source texts.
//
//   node tools/build-bible-db.mjs <KJV.json> <eng-web_vpl.txt> <engBBE_vpl.txt>
//
// This starts the database afresh: run build-study-data.mjs, build-topics.mjs and
// build-reader-extras.mjs afterwards.
//
// Sources:
//   KJV  https://github.com/scrollmapper/bible_databases  (formats/json/KJV.json)
//   WEB  https://ebible.org/Scriptures/eng-web_vpl.zip    (eng-web_vpl.txt)
//   BBE  https://ebible.org/Scriptures/engBBE_vpl.zip     (engBBE_vpl.txt)  Bible in Basic English
//
// After changing the database, raise DB_VERSION in BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const [kjvPath, webPath, bbePath] = process.argv.slice(2);
if (!kjvPath || !webPath || !bbePath) {
  console.error('Usage: node tools/build-bible-db.mjs <KJV.json> <eng-web_vpl.txt> <engBBE_vpl.txt>');
  process.exit(1);
}

// [USFM code, name, chapters] in canonical order. The codes match the companion JSON files.
const BOOKS = [
  ['GEN', 'Genesis', 50], ['EXO', 'Exodus', 40], ['LEV', 'Leviticus', 27], ['NUM', 'Numbers', 36],
  ['DEU', 'Deuteronomy', 34], ['JOS', 'Joshua', 24], ['JDG', 'Judges', 21], ['RUT', 'Ruth', 4],
  ['1SA', '1 Samuel', 31], ['2SA', '2 Samuel', 24], ['1KI', '1 Kings', 22], ['2KI', '2 Kings', 25],
  ['1CH', '1 Chronicles', 29], ['2CH', '2 Chronicles', 36], ['EZR', 'Ezra', 10], ['NEH', 'Nehemiah', 13],
  ['EST', 'Esther', 10], ['JOB', 'Job', 42], ['PSA', 'Psalms', 150], ['PRO', 'Proverbs', 31],
  ['ECC', 'Ecclesiastes', 12], ['SNG', 'Song of Solomon', 8], ['ISA', 'Isaiah', 66], ['JER', 'Jeremiah', 52],
  ['LAM', 'Lamentations', 5], ['EZK', 'Ezekiel', 48], ['DAN', 'Daniel', 12], ['HOS', 'Hosea', 14],
  ['JOL', 'Joel', 3], ['AMO', 'Amos', 9], ['OBA', 'Obadiah', 1], ['JON', 'Jonah', 4], ['MIC', 'Micah', 7],
  ['NAM', 'Nahum', 3], ['HAB', 'Habakkuk', 3], ['ZEP', 'Zephaniah', 3], ['HAG', 'Haggai', 2],
  ['ZEC', 'Zechariah', 14], ['MAL', 'Malachi', 4],
  ['MAT', 'Matthew', 28], ['MRK', 'Mark', 16], ['LUK', 'Luke', 24], ['JHN', 'John', 21], ['ACT', 'Acts', 28],
  ['ROM', 'Romans', 16], ['1CO', '1 Corinthians', 16], ['2CO', '2 Corinthians', 13], ['GAL', 'Galatians', 6],
  ['EPH', 'Ephesians', 6], ['PHP', 'Philippians', 4], ['COL', 'Colossians', 4], ['1TH', '1 Thessalonians', 5],
  ['2TH', '2 Thessalonians', 3], ['1TI', '1 Timothy', 6], ['2TI', '2 Timothy', 4], ['TIT', 'Titus', 3],
  ['PHM', 'Philemon', 1], ['HEB', 'Hebrews', 13], ['JAS', 'James', 5], ['1PE', '1 Peter', 5],
  ['2PE', '2 Peter', 3], ['1JN', '1 John', 5], ['2JN', '2 John', 1], ['3JN', '3 John', 1], ['JUD', 'Jude', 1],
  ['REV', 'Revelation', 22],
];

// The WEB verse-per-line file uses a few codes of its own.
const VPL_CODES = { SOL: 'SNG', EZE: 'EZK', JOE: 'JOL', NAH: 'NAM', MAR: 'MRK', JOH: 'JHN', PHI: 'PHP', JAM: 'JAS', '1JO': '1JN', '2JO': '2JN', '3JO': '3JN' };

const rows = []; // [translation, bookId, chapter, verse, text]

// --- KJV: 66 books in canonical order -------------------------------------------------------
const kjv = JSON.parse(fs.readFileSync(kjvPath, 'utf8'));
if (kjv.books.length !== 66) throw new Error(`KJV: expected 66 books, found ${kjv.books.length}`);
kjv.books.forEach((book, index) => {
  for (const chapter of book.chapters) {
    for (const verse of chapter.verses) {
      rows.push(['KJV', index + 1, chapter.chapter, verse.verse, clean(verse.text)]);
    }
  }
});

// --- WEB and BBE: lines of "GEN 1:1 text" ---------------------------------------------------
const idByCode = new Map(BOOKS.map(([code], index) => [code, index + 1]));
const skippedCodes = new Set();
for (const [translation, vplPath] of [['WEB', webPath], ['BBE', bbePath]]) {
  for (const line of fs.readFileSync(vplPath, 'utf8').split(/\r?\n/)) {
    const match = /^(\S+) (\d+):(\d+) (.*)$/.exec(line.replace(/^﻿/, ''));
    if (!match) continue;
    const code = VPL_CODES[match[1]] ?? match[1];
    const bookId = idByCode.get(code);
    if (!bookId) { skippedCodes.add(match[1]); continue; } // Apocrypha and front matter
    const text = clean(match[4]);
    if (text) rows.push([translation, bookId, Number(match[2]), Number(match[3]), text]);
  }
}

function clean(text) {
  return text.replace(/\s+/g, ' ').trim();
}

// --- Checks -----------------------------------------------------------------------------------
for (const translation of ['KJV', 'WEB', 'BBE']) {
  const mine = rows.filter(r => r[0] === translation);
  BOOKS.forEach(([code, , chapters], index) => {
    const found = new Set(mine.filter(r => r[1] === index + 1).map(r => r[2]));
    if (found.size !== chapters) {
      throw new Error(`${translation} ${code}: expected ${chapters} chapters, found ${found.size}`);
    }
  });
  console.log(`${translation}: ${mine.length} verses`);
}
if (skippedCodes.size) console.log(`Books left out (not in the 66): ${[...skippedCodes].join(' ')}`);

// --- Write ------------------------------------------------------------------------------------
const outPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
fs.mkdirSync(path.dirname(outPath), { recursive: true });
fs.rmSync(outPath, { force: true });

const db = new DatabaseSync(outPath);
db.exec(`
  PRAGMA journal_mode = OFF;
  CREATE TABLE books (id INTEGER PRIMARY KEY, code TEXT NOT NULL, name TEXT NOT NULL,
                      testament TEXT NOT NULL, chapters INTEGER NOT NULL);
  CREATE TABLE verses (t TEXT NOT NULL, b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL,
                       text TEXT NOT NULL, PRIMARY KEY (t, b, c, v)) WITHOUT ROWID;
  BEGIN;
`);
const insertBook = db.prepare('INSERT INTO books VALUES (?, ?, ?, ?, ?)');
BOOKS.forEach(([code, name, chapters], index) => {
  insertBook.run(index + 1, code, name, index < 39 ? 'OT' : 'NT', chapters);
});
const insertVerse = db.prepare('INSERT OR IGNORE INTO verses VALUES (?, ?, ?, ?, ?)');
for (const row of rows) insertVerse.run(...row);
db.exec('COMMIT; VACUUM;');
db.close();

console.log(`Wrote ${outPath} (${(fs.statSync(outPath).size / 1048576).toFixed(1)} MB)`);
