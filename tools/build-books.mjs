// Builds app/src/main/assets/books.db: the Christian classics offered under Study.
//
//   node tools/build-books.mjs <dataDir>
//
// <dataDir> holds each SWORD "RawGenBook" module unzipped into a folder named after its id, from
// https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/<Name>.zip  (all public domain):
//   Pilgrim, EMBReality, Practice, Imitation, JCRHoliness, JOMortSin, JOGlory, JEAffections,
//   JESermons, Finney, Josephus
//
// The books live in their own database so that bible.db stays a manageable size. After changing
// it, raise DB_VERSION in BooksDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const dataDir = process.argv[2];
if (!dataDir) {
  console.error('Usage: node tools/build-books.mjs <dataDir>');
  process.exit(1);
}

// In the order they are listed in the app.
const BOOKS = [
  ['pilgrim', "The Pilgrim's Progress", 'John Bunyan', "The story of Christian's journey from the City of Destruction to the Celestial City."],
  ['embreality', 'The Reality of Prayer', 'E. M. Bounds', 'What prayer is, and why nothing in the Christian life can take its place.'],
  ['practice', 'The Practice of the Presence of God', 'Brother Lawrence', 'Short conversations and letters on living every moment with God.'],
  ['imitation', 'The Imitation of Christ', 'Thomas à Kempis', 'Brief meditations on following Christ; one of the most widely read Christian books.'],
  ['jcrholiness', 'Holiness', 'J. C. Ryle', 'Plain teaching on sin, sanctification and growing as a Christian.'],
  ['jomortsin', 'The Mortification of Sin', 'John Owen', 'How a believer puts sin to death in daily life.'],
  ['joglory', 'The Glory of Christ', 'John Owen', 'Meditations on who Christ is and what it means to behold him.'],
  ['jeaffections', 'Religious Affections', 'Jonathan Edwards', 'How to tell true faith from what only looks like it.'],
  ['jesermons', 'Select Sermons', 'Jonathan Edwards', 'Includes "Sinners in the Hands of an Angry God".'],
  ['finney', 'Sermons on Gospel Themes', 'Charles G. Finney', 'Revival preaching on sin, grace and conversion.'],
  ['josephus', 'The Works of Josephus', 'Flavius Josephus', 'Jewish history written in the first century: background to the world of the Bible.'],
];

// Parts of a module that are about the electronic edition, not the book.
const SKIP = /^(SOURCE|TITLE|CONTENTS|Title Page|EMBReality|JOGlory|JOMortSin|JCRHoliness|JEAffections)$/i;

/** Reads a RawGenBook module into its parts, in reading order: { path: [names], text }. */
function readModule(dir) {
  const stem = fs.readdirSync(dir).find(f => f.endsWith('.bdt')).replace('.bdt', '');
  const bdt = fs.readFileSync(path.join(dir, stem + '.bdt'));
  const dat = fs.readFileSync(path.join(dir, stem + '.dat'));
  const idx = fs.readFileSync(path.join(dir, stem + '.idx'));
  // A node is found through the index; its links to other nodes are positions in the index too.
  const node = i => {
    const offset = idx.readUInt32LE(i);
    let end = offset + 12;
    while (dat[end] !== 0) end++;
    const size = dat.readUInt16LE(end + 1);
    const text = size >= 8 ? bdt.subarray(dat.readUInt32LE(end + 3), dat.readUInt32LE(end + 3) + dat.readUInt32LE(end + 7)).toString('utf8') : '';
    return { name: dat.subarray(offset + 12, end).toString('utf8').replace(/\s+/g, ' ').trim(), next: dat.readInt32LE(offset + 4), child: dat.readInt32LE(offset + 8), text };
  };
  const parts = [];
  const walk = (i, trail) => {
    for (let guard = 0; i >= 0 && guard < 100000; guard++) {
      const n = node(i);
      const here = n.name ? [...trail, n.name] : trail;
      parts.push({ path: here, text: n.text });
      if (n.child >= 0) walk(n.child, here);
      i = n.next;
    }
  };
  walk(0, []);
  return parts;
}

/** Markup to plain paragraphs separated by blank lines. Headings stand as paragraphs of their own. */
function toText(markup) {
  return markup
    .replace(/<(note|figure|table)\b[^>]*>.*?<\/\1>/gs, '')
    .replace(/<(title|h[1-6]|head)\b[^>]*>(.*?)<\/\1>/gs, '\n\n$2\n\n')
    .replace(/<\/?(p|div|lg|list|item|blockquote|br|lb)\b[^>]*>|<l\b[^>]*>|<\/l>/g, '\n\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)))
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&')
    .split(/\n\s*\n/)
    .map(p => p.replace(/\s+/g, ' ').trim())
    .filter(Boolean)
    .join('\n\n');
}

const outPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'books.db');
fs.rmSync(outPath, { force: true });
const db = new DatabaseSync(outPath);
db.exec(`
  PRAGMA journal_mode = OFF;
  CREATE TABLE book (id TEXT PRIMARY KEY, ord INTEGER NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL,
                     about TEXT NOT NULL, sections INTEGER NOT NULL) WITHOUT ROWID;
  -- grp is the part of the book a section belongs to ("Part I", "Antiquities of the Jews / Book 1"), or ''.
  CREATE TABLE section (book TEXT NOT NULL, seq INTEGER NOT NULL, grp TEXT NOT NULL, title TEXT NOT NULL,
                        text TEXT NOT NULL, PRIMARY KEY (book, seq)) WITHOUT ROWID;
  BEGIN;
`);
const insertBook = db.prepare('INSERT INTO book VALUES (?, ?, ?, ?, ?, ?)');
const insertSection = db.prepare('INSERT INTO section VALUES (?, ?, ?, ?, ?)');

BOOKS.forEach(([id, title, author, about], order) => {
  const parts = readModule(path.join(dataDir, id, 'modules', 'genbook', 'rawgenbook', id));
  // Josephus is cut into thousands of numbered paragraphs: join those back into their chapters.
  const sections = [];
  for (const part of parts) {
    const leaf = part.path.at(-1) ?? '';
    if (part.path.length === 0 || part.path.some(name => SKIP.test(name))) continue;
    const text = toText(part.text);
    if (/^Section \d+$/.test(leaf) && part.path.length > 1) {
      const parent = part.path.slice(0, -1);
      const last = sections.at(-1);
      if (last && last.path.join('/') === parent.join('/')) last.text += (last.text ? '\n\n' : '') + text;
      else sections.push({ path: parent, text });
    } else {
      sections.push({ path: part.path, text });
    }
  }
  // A part with next to no text of its own is only a heading for the parts beneath it.
  const kept = sections.filter(s => s.text.length >= 200);
  kept.forEach((s, i) => {
    let names = s.path;
    if (names.length > 1 && names[0].toLowerCase() === title.toLowerCase()) names = names.slice(1);
    if (names.length > 1 && /^select sermons/i.test(names[0])) names = names.slice(1);
    insertSection.run(id, i + 1, names.slice(0, -1).join(' / '), names.at(-1), s.text);
  });
  insertBook.run(id, order + 1, title, author, about, kept.length);
  const chars = kept.reduce((n, s) => n + s.text.length, 0);
  console.log(`${title}: ${kept.length} sections, ${(chars / 1000).toFixed(0)}k characters, longest ${Math.max(...kept.map(s => s.text.length))}`);
  if (kept.length < 5) throw new Error(`${title}: too few sections`);
});

db.exec('COMMIT; VACUUM;');
for (const [id, seq] of [['pilgrim', 3], ['imitation', 4], ['josephus', 30]]) {
  const row = db.prepare('SELECT grp, title, text FROM section WHERE book = ? AND seq = ?').get(id, seq);
  console.log(`\n[${id} ${seq}] ${row.grp} | ${row.title}\n${row.text.slice(0, 380)}`);
}
db.close();
console.log(`\nWrote ${outPath} (${(fs.statSync(outPath).size / 1048576).toFixed(1)} MB)`);
