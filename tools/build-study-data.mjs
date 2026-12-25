// Adds the study tables to app/src/main/assets/bible.db. Run tools/build-bible-db.mjs first.
//
//   node tools/build-study-data.mjs <dataDir>
//
// <dataDir> must hold these public-domain / openly licensed sources, unzipped:
//   kjvusfm/   https://ebible.org/Scriptures/eng-kjv2006_usfm.zip        KJV with Strong's numbers
//   strongs/   hebrew.js, greek.js from https://github.com/openscriptures/strongs  (CC-BY-SA)
//   xref/      https://a.openbible.info/data/cross-references.zip        (CC-BY, openbible.info)
//   barnes/    https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/Barnes.zip  Barnes' Notes (New Testament only)
//   jfb/       https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/JFB.zip     Jamieson-Fausset-Brown
//   easton/    https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/Easton.zip  Easton's Bible Dictionary
//
// After changing the database, raise DB_VERSION in BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const dataDir = process.argv[2];
if (!dataDir) {
  console.error('Usage: node tools/build-study-data.mjs <dataDir>');
  process.exit(1);
}
const dbPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
const db = new DatabaseSync(dbPath);

const books = db.prepare('SELECT id, code, chapters FROM books ORDER BY id').all();
const idByCode = new Map(books.map(b => [b.code, b.id]));
// verseCounts[bookId][chapter] = number of verses (KJV numbering)
const verseCounts = {};
for (const row of db.prepare("SELECT b, c, COUNT(*) AS n FROM verses WHERE t = 'KJV' GROUP BY b, c").all()) {
  (verseCounts[row.b] ??= {})[row.c] = row.n;
}

db.exec(`
  PRAGMA journal_mode = OFF;
  DROP TABLE IF EXISTS kjv_words;
  DROP TABLE IF EXISTS strongs;
  DROP TABLE IF EXISTS xref;
  DROP TABLE IF EXISTS commentary;
  DROP TABLE IF EXISTS dictionary;
  -- words: the verse cut into pieces, "text^H1.H2.|text|text^G3.|". A piece with ^ carries Strong's numbers.
  CREATE TABLE kjv_words (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, words TEXT NOT NULL,
                          PRIMARY KEY (b, c, v)) WITHOUT ROWID;
  CREATE TABLE strongs (id TEXT PRIMARY KEY, lemma TEXT, translit TEXT, pron TEXT, def TEXT, deriv TEXT, kjv TEXT) WITHOUT ROWID;
  -- refs: "book.chapter.verse" or "book.chapter.verse-chapter.verse", joined by ";", best first.
  CREATE TABLE xref (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, refs TEXT NOT NULL,
                     PRIMARY KEY (b, c, v)) WITHOUT ROWID;
  -- c = 0 is a book introduction; v1 = 0 is a chapter introduction.
  CREATE TABLE commentary (src TEXT NOT NULL, b INTEGER NOT NULL, c INTEGER NOT NULL, v1 INTEGER NOT NULL,
                           v2 INTEGER NOT NULL, text TEXT NOT NULL, PRIMARY KEY (src, b, c, v1)) WITHOUT ROWID;
  CREATE TABLE dictionary (term TEXT PRIMARY KEY COLLATE NOCASE, def TEXT NOT NULL) WITHOUT ROWID;
  BEGIN;
`);

// ------------------------------------------------------------------------------------------------
// KJV with Strong's numbers (USFM)
// ------------------------------------------------------------------------------------------------
{
  const insert = db.prepare('INSERT INTO kjv_words VALUES (?, ?, ?, ?)');
  let verses = 0, tagged = 0;
  for (const file of fs.readdirSync(path.join(dataDir, 'kjvusfm')).filter(f => f.endsWith('.usfm'))) {
    const text = fs.readFileSync(path.join(dataDir, 'kjvusfm', file), 'utf8');
    const code = /^\\id (\S+)/m.exec(text)?.[1];
    const bookId = idByCode.get(code);
    if (!bookId) continue; // front matter, Apocrypha
    let chapter = 0;
    // Join each verse's lines together, then walk through chapter and verse markers.
    const body = text.replace(/\r?\n(?!\\(c|v) )/g, ' ');
    for (const line of body.split(/\r?\n/)) {
      const c = /^\\c (\d+)/.exec(line);
      if (c) { chapter = Number(c[1]); continue; }
      const v = /^\\v (\d+) (.*)$/.exec(line);
      if (!v) continue;
      const words = usfmToWords(v[2]);
      if (words.includes('^')) tagged++;
      insert.run(bookId, chapter, Number(v[1]), words);
      verses++;
    }
  }
  console.log(`kjv_words: ${verses} verses, ${tagged} with Strong's numbers`);
  if (verses < 31000) throw new Error('Too few tagged verses were read');
}

function usfmToWords(source) {
  const s = source
    .replace(/\\f .*?\\f\*/g, '')      // footnotes
    .replace(/\\x .*?\\x\*/g, '')      // cross-reference notes
    .replace(/\^/g, '');               // "^" is our own separator and must not occur in the text
  const pieces = [];
  const word = /\\\+?w (.*?)\\\+?w\*/g;
  let last = 0, m;
  // Drops the remaining markers (\add, \wj, \nd ...) and any stray "|", keeping the words.
  const plain = t => t.replace(/\\[a-z0-9+]+\*?/g, ' ').replace(/[|¶]/g, '').replace(/\s+/g, ' ');
  while ((m = word.exec(s))) {
    const before = plain(s.slice(last, m.index));
    if (before.trim()) pieces.push(before.trim());
    const [textPart, attrs = ''] = m[1].split('|');
    const codes = [...attrs.matchAll(/[HG]\d+/g)].map(x => x[0][0] + String(Number(x[0].slice(1))));
    const clean = plain(textPart).trim();
    if (clean) pieces.push(codes.length ? `${clean}^${codes.map(x => x + '.').join('')}` : clean);
    last = word.lastIndex;
  }
  const rest = plain(s.slice(last));
  if (rest.trim()) pieces.push(rest.trim());
  return pieces.join('|');
}

// ------------------------------------------------------------------------------------------------
// Strong's lexicons
// ------------------------------------------------------------------------------------------------
{
  const insert = db.prepare('INSERT OR REPLACE INTO strongs VALUES (?, ?, ?, ?, ?, ?, ?)');
  let count = 0;
  for (const file of ['hebrew.js', 'greek.js']) {
    const source = fs.readFileSync(path.join(dataDir, 'strongs', file), 'utf8');
    const start = source.indexOf('{', source.indexOf('var '));
    const entries = JSON.parse(source.slice(start, source.lastIndexOf('}') + 1));
    for (const [id, e] of Object.entries(entries)) {
      const tidy = t => (t ?? '').replace(/\s+/g, ' ').trim().replace(/^[;:,]\s*|[;:,]$/g, '');
      insert.run(id, e.lemma ?? '', e.xlit ?? e.translit ?? '', e.pron ?? '', tidy(e.strongs_def), tidy(e.derivation), tidy(e.kjv_def));
      count++;
    }
  }
  console.log(`strongs: ${count} entries`);
}

// ------------------------------------------------------------------------------------------------
// Cross-references (openbible.info, built on the Treasury of Scripture Knowledge)
// ------------------------------------------------------------------------------------------------
const OSIS = ['Gen', 'Exod', 'Lev', 'Num', 'Deut', 'Josh', 'Judg', 'Ruth', '1Sam', '2Sam', '1Kgs', '2Kgs', '1Chr', '2Chr',
  'Ezra', 'Neh', 'Esth', 'Job', 'Ps', 'Prov', 'Eccl', 'Song', 'Isa', 'Jer', 'Lam', 'Ezek', 'Dan', 'Hos', 'Joel', 'Amos',
  'Obad', 'Jonah', 'Mic', 'Nah', 'Hab', 'Zeph', 'Hag', 'Zech', 'Mal', 'Matt', 'Mark', 'Luke', 'John', 'Acts', 'Rom',
  '1Cor', '2Cor', 'Gal', 'Eph', 'Phil', 'Col', '1Thess', '2Thess', '1Tim', '2Tim', 'Titus', 'Phlm', 'Heb', 'Jas',
  '1Pet', '2Pet', '1John', '2John', '3John', 'Jude', 'Rev'];
const osisId = new Map(OSIS.map((name, i) => [name, i + 1]));
function osisRef(text) {
  const [book, chapter, verse] = text.split('.');
  const b = osisId.get(book);
  return b ? { b, c: Number(chapter), v: Number(verse) } : null;
}
{
  const MAX_PER_VERSE = 24;
  const byVerse = new Map();
  const lines = fs.readFileSync(path.join(dataDir, 'xref', 'cross_references.txt'), 'utf8').split(/\r?\n/).slice(1);
  for (const line of lines) {
    const [from, to, votes] = line.split('\t');
    if (!to || Number(votes) <= 0) continue;
    const source = osisRef(from);
    const [startText, endText] = to.split('-');
    const start = osisRef(startText), end = endText ? osisRef(endText) : null;
    if (!source || !start) continue;
    let target = `${start.b}.${start.c}.${start.v}`;
    if (end && end.b === start.b && (end.c !== start.c || end.v !== start.v)) target += `-${end.c}.${end.v}`;
    const key = `${source.b}.${source.c}.${source.v}`;
    if (!byVerse.has(key)) byVerse.set(key, []);
    byVerse.get(key).push([Number(votes), target]);
  }
  const insert = db.prepare('INSERT INTO xref VALUES (?, ?, ?, ?)');
  let total = 0;
  for (const [key, list] of byVerse) {
    list.sort((a, b) => b[0] - a[0]);
    const kept = list.slice(0, MAX_PER_VERSE).map(x => x[1]);
    total += kept.length;
    const [b, c, v] = key.split('.').map(Number);
    insert.run(b, c, v, kept.join(';'));
  }
  console.log(`xref: ${byVerse.size} verses, ${total} references`);
}

// ------------------------------------------------------------------------------------------------
// SWORD modules (commentaries and the dictionary)
// ------------------------------------------------------------------------------------------------
function markupToText(markup) {
  return markup
    .replace(/<title[^>]*>(.*?)<\/title>/gs, '\n$1\n')
    .replace(/<(note|figure)\b[^>]*>.*?<\/\1>/gs, '')
    .replace(/<div\b[^>]*type="x-p"[^>]*\/>/g, '\n')   // paragraph milestones
    .replace(/<\/cell>/g, ' ')
    .replace(/<\/(p|div|item|l|lg|list|row)>|<(lb|br|milestone)\b[^>]*\/?>/g, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)))
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&')
    .replace(/[ \t]+/g, ' ')
    .replace(/ ?\n ?/g, '\n')
    .replace(/\n{2,}/g, '\n\n')
    .trim();
}

/** Reads a SWORD "zCom" commentary: one entry per verse, with shared entries for verse ranges. */
function readCommentary(src, folder, label, splitSections = false) {
  const insert = db.prepare('INSERT OR IGNORE INTO commentary VALUES (?, ?, ?, ?, ?, ?)');
  let count = 0;
  for (const [testament, bookIds] of [['ot', books.filter(b => b.id <= 39)], ['nt', books.filter(b => b.id >= 40)]]) {
    const dir = path.join(dataDir, folder, 'modules', 'comments', 'zcom', folder);
    // The files are named for how the module is packed: "b" by book, "c" by chapter.
    const pack = ['b', 'c'].find(letter => fs.existsSync(path.join(dir, `${testament}.${letter}zs`)));
    if (!pack) { console.log(`commentary ${label}: no ${testament.toUpperCase()} volume`); continue; }
    const bzs = fs.readFileSync(path.join(dir, `${testament}.${pack}zs`));
    const bzv = fs.readFileSync(path.join(dir, `${testament}.${pack}zv`));
    const bzz = fs.readFileSync(path.join(dir, `${testament}.${pack}zz`));

    // Where every index slot points: slot 0 and 1 are module and testament headings, then for
    // each book a heading, and for each chapter a heading followed by its verses.
    const slots = [null, null];
    for (const book of bookIds) {
      slots.push({ b: book.id, c: 0, v: 0 });
      for (let c = 1; c <= book.chapters; c++) {
        slots.push({ b: book.id, c, v: 0 });
        for (let v = 1; v <= verseCounts[book.id][c]; v++) slots.push({ b: book.id, c, v });
      }
    }
    const entrySize = bzv.length / slots.length;
    if (entrySize !== 10 && entrySize !== 12) throw new Error(`${label}: unexpected index layout (${entrySize})`);

    const blocks = new Map();
    const block = n => {
      if (!blocks.has(n)) {
        const offset = bzs.readUInt32LE(n * 12), size = bzs.readUInt32LE(n * 12 + 4);
        blocks.set(n, zlib.inflateSync(bzz.subarray(offset, offset + size)));
      }
      return blocks.get(n);
    };

    let open = null; // the entry being extended across a verse range
    const flush = () => {
      if (!open) return;
      const text = markupToText(open.raw);
      // Matthew Henry: one stored entry often holds several "Verses 9-13" sections.
      // Each is stored on its own so a verse shows only the part written about it.
      const heading = /(?:^|\n)Verses? (\d+)(?:-(\d+))?[ \t]*\n?/g;
      const marks = splitSections ? [...text.matchAll(heading)] : [];
      if (marks.length === 0) {
        if (text) { insert.run(src, open.b, open.c, open.v1, open.v2, text); count++; }
      } else {
        // Whatever comes before the first section is the chapter outline.
        const intro = text.slice(0, marks[0].index).trim();
        if (intro) { insert.run(src, open.b, open.c, 0, 0, intro); count++; }
        marks.forEach((mark, i) => {
          const body = text.slice(mark.index + mark[0].length, marks[i + 1]?.index ?? text.length).trim();
          const from = Number(mark[1]), to = Number(mark[2] ?? mark[1]);
          if (body) { insert.run(src, open.b, open.c, from, Math.max(from, to), body); count++; }
        });
      }
      open = null;
    };
    slots.forEach((slot, i) => {
      if (!slot) return;
      const at = i * entrySize;
      const blockNum = bzv.readUInt32LE(at), start = bzv.readUInt32LE(at + 4);
      const size = entrySize === 10 ? bzv.readUInt16LE(at + 8) : bzv.readUInt32LE(at + 8);
      if (size === 0) { flush(); return; }
      const key = `${blockNum}:${start}:${size}`;
      if (open && open.key === key && open.b === slot.b && open.c === slot.c && slot.v === open.v2 + 1) {
        open.v2 = slot.v; // same text as the verse before: one comment covering a range
        return;
      }
      flush();
      const raw = block(blockNum).subarray(start, start + size).toString('utf8');
      open = { key, b: slot.b, c: slot.c, v1: slot.v, v2: slot.v, raw };
    });
    flush();
  }
  console.log(`commentary ${label}: ${count} entries`);
}
readCommentary('BARNES', 'barnes', "Barnes' Notes (New Testament)");
readCommentary('JFB', 'jfb', 'Jamieson-Fausset-Brown');

/** Reads a SWORD "zLD" dictionary. */
{
  const dir = path.join(dataDir, 'easton', 'modules', 'lexdict', 'zld', 'easton');
  const idx = fs.readFileSync(path.join(dir, 'easton.idx'));
  const dat = fs.readFileSync(path.join(dir, 'easton.dat'));
  const zdx = fs.readFileSync(path.join(dir, 'easton.zdx'));
  const zdt = fs.readFileSync(path.join(dir, 'easton.zdt'));
  const blocks = new Map();
  const block = n => {
    if (!blocks.has(n)) {
      const offset = zdx.readUInt32LE(n * 8), size = zdx.readUInt32LE(n * 8 + 4);
      blocks.set(n, zlib.inflateSync(zdt.subarray(offset, offset + size)));
    }
    return blocks.get(n);
  };
  const titleCase = s => s.toLowerCase().replace(/(^|[\s\-(])([a-z])/g, (_, p, ch) => p + ch.toUpperCase());
  const insert = db.prepare('INSERT OR IGNORE INTO dictionary VALUES (?, ?)');
  let count = 0;
  for (let i = 0; i < idx.length / 8; i++) {
    const offset = idx.readUInt32LE(i * 8), size = idx.readUInt32LE(i * 8 + 4);
    const record = dat.subarray(offset, offset + size);
    const keyEnd = record.indexOf('\n');
    const key = record.subarray(0, keyEnd).toString('utf8').trim();
    const blockNum = record.readUInt32LE(keyEnd + 1), entryNum = record.readUInt32LE(keyEnd + 5);
    const data = block(blockNum);
    const start = data.readUInt32LE(4 + entryNum * 8), length = data.readUInt32LE(8 + entryNum * 8);
    let raw = data.subarray(start, start + length).toString('utf8').replace(/\0+$/, '');
    raw = raw.replace(/<orth[^>]*>.*?<\/orth>/gs, ''); // the headword again
    let text = markupToText(raw);
    // The text repeats its own headword on the first line.
    const firstLine = text.split('\n', 1)[0];
    if (firstLine.trim().toLowerCase() === key.toLowerCase()) text = text.slice(firstLine.length).trim();
    if (key && text) { insert.run(titleCase(key), text); count++; }
  }
  console.log(`dictionary: ${count} entries`);
}

db.exec('COMMIT; VACUUM;');

// A few spot checks so a broken source is noticed here and not on a phone.
const show = (label, value) => console.log(`\n[${label}]\n${String(value).slice(0, 420)}`);
show('John 3:16 words', db.prepare('SELECT words FROM kjv_words WHERE b = 43 AND c = 3 AND v = 16').get()?.words);
show('G26', JSON.stringify(db.prepare("SELECT * FROM strongs WHERE id = 'G26'").get()));
show('H7225', JSON.stringify(db.prepare("SELECT * FROM strongs WHERE id = 'H7225'").get()));
show('John 3:16 xref', db.prepare('SELECT refs FROM xref WHERE b = 43 AND c = 3 AND v = 16').get()?.refs);
for (const src of ['BARNES', 'JFB']) {
  const row = db.prepare('SELECT v1, v2, text FROM commentary WHERE src = ? AND b = 43 AND c = 3 AND v1 <= 16 AND v2 >= 16').get(src);
  show(`${src} on John 3:16 (verses ${row?.v1}-${row?.v2})`, row?.text);
  const g = db.prepare('SELECT v1, v2, text FROM commentary WHERE src = ? AND b = 1 AND c = 1 AND v1 <= 1 AND v2 >= 1').get(src);
  show(`${src} on Genesis 1:1 (verses ${g?.v1}-${g?.v2})`, g?.text);
  const p = db.prepare('SELECT v1, v2, text FROM commentary WHERE src = ? AND b = 66 AND c = 22 AND v2 >= 21 ORDER BY v1 DESC').get(src);
  show(`${src} on Revelation 22:21 (verses ${p?.v1}-${p?.v2})`, p?.text);
}
show('Dictionary: Aaron', db.prepare("SELECT def FROM dictionary WHERE term = 'Aaron'").get()?.def);
show('Dictionary: Zion', db.prepare("SELECT def FROM dictionary WHERE term = 'Zion'").get()?.def);
db.close();
console.log(`\n${dbPath}: ${(fs.statSync(dbPath).size / 1048576).toFixed(1)} MB`);
