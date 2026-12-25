// Adds further public-domain translations to an existing app/src/main/assets/bible.db.
//
//   node tools/add-translations.mjs BSB=<engbsb_vpl.txt>
//
// Each file is an eBible.org verse-per-line text ("GEN 1:1 text"). Any verses already stored
// under the same translation code are replaced, so the script can be run again safely.
//
// Sources:
//   BSB  https://ebible.org/Scriptures/engbsb_vpl.zip  Berean Standard Bible (public domain since 2023)
//
// Run it again after build-bible-db.mjs, which starts the database afresh.
// After changing the database, raise DB_VERSION in BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const jobs = process.argv.slice(2).map(arg => {
  const match = /^([A-Z0-9]+)=(.+)$/.exec(arg);
  if (!match) {
    console.error('Usage: node tools/add-translations.mjs CODE=<file_vpl.txt> [CODE=<file_vpl.txt> ...]');
    process.exit(1);
  }
  return { code: match[1], file: match[2] };
});
if (!jobs.length) {
  console.error('Usage: node tools/add-translations.mjs CODE=<file_vpl.txt> [CODE=<file_vpl.txt> ...]');
  process.exit(1);
}

// eBible.org verse-per-line files use a few book codes of their own.
const VPL_CODES = { SOL: 'SNG', EZE: 'EZK', JOE: 'JOL', NAH: 'NAM', MAR: 'MRK', JOH: 'JHN', PHI: 'PHP', JAM: 'JAS', '1JO': '1JN', '2JO': '2JN', '3JO': '3JN' };

const dbPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
const db = new DatabaseSync(dbPath);
const books = db.prepare('SELECT id, code, chapters FROM books ORDER BY id').all();
const idByCode = new Map(books.map(b => [b.code, b.id]));

db.exec('BEGIN');
const remove = db.prepare('DELETE FROM verses WHERE t = ?');
const insert = db.prepare('INSERT OR IGNORE INTO verses VALUES (?, ?, ?, ?, ?)');
for (const { code, file } of jobs) {
  remove.run(code);
  const chapters = new Map(); // book id -> set of chapters seen
  const skipped = new Set();
  let count = 0;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const match = /^(\S+) (\d+):(\d+) (.*)$/.exec(line.replace(/^﻿/, ''));
    if (!match) continue;
    const bookId = idByCode.get(VPL_CODES[match[1]] ?? match[1]);
    if (!bookId) { skipped.add(match[1]); continue; }
    const text = match[4].replace(/\s+/g, ' ').trim();
    if (!text) continue;
    insert.run(code, bookId, Number(match[2]), Number(match[3]), text);
    if (!chapters.has(bookId)) chapters.set(bookId, new Set());
    chapters.get(bookId).add(Number(match[2]));
    count++;
  }
  for (const b of books) {
    const found = chapters.get(b.id)?.size ?? 0;
    if (found !== b.chapters) throw new Error(`${code} ${b.code}: expected ${b.chapters} chapters, found ${found}`);
  }
  console.log(`${code}: ${count} verses${skipped.size ? ` (left out: ${[...skipped].join(' ')})` : ''}`);
}
db.exec('COMMIT');
db.exec('VACUUM');
db.close();
console.log(`Wrote ${dbPath} (${(fs.statSync(dbPath).size / 1048576).toFixed(1)} MB)`);
