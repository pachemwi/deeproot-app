// Adds the topical glossary to app/src/main/assets/bible.db. Run tools/build-bible-db.mjs first.
//
//   node tools/build-topics.mjs <dataDir>
//
// <dataDir> must hold, unzipped:
//   topics/  https://a.openbible.info/data/topic-scores.zip   everyday topics with ranked verses (CC-BY, openbible.info)
//   nave/    https://www.crosswire.org/ftpmirror/pub/sword/packages/rawzip/Nave.zip   Nave's Topical Bible (public domain)
//
// After changing the database, raise DB_VERSION in BibleDb.kt so phones replace their copy.

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const dataDir = process.argv[2];
if (!dataDir) {
  console.error('Usage: node tools/build-topics.mjs <dataDir>');
  process.exit(1);
}
const dbPath = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'app', 'src', 'main', 'assets', 'bible.db');
const db = new DatabaseSync(dbPath);

const OSIS = ['Gen', 'Exod', 'Lev', 'Num', 'Deut', 'Josh', 'Judg', 'Ruth', '1Sam', '2Sam', '1Kgs', '2Kgs', '1Chr', '2Chr',
  'Ezra', 'Neh', 'Esth', 'Job', 'Ps', 'Prov', 'Eccl', 'Song', 'Isa', 'Jer', 'Lam', 'Ezek', 'Dan', 'Hos', 'Joel', 'Amos',
  'Obad', 'Jonah', 'Mic', 'Nah', 'Hab', 'Zeph', 'Hag', 'Zech', 'Mal', 'Matt', 'Mark', 'Luke', 'John', 'Acts', 'Rom',
  '1Cor', '2Cor', 'Gal', 'Eph', 'Phil', 'Col', '1Thess', '2Thess', '1Tim', '2Tim', 'Titus', 'Phlm', 'Heb', 'Jas',
  '1Pet', '2Pet', '1John', '2John', '3John', 'Jude', 'Rev'];
const osisId = new Map(OSIS.map((name, i) => [name, i + 1]));

// Only keep references that point at a verse that exists.
const verseCounts = {};
for (const row of db.prepare("SELECT b, c, COUNT(*) AS n FROM verses WHERE t = 'KJV' GROUP BY b, c").all()) {
  (verseCounts[row.b] ??= {})[row.c] = row.n;
}
function point(text) {
  const [book, chapter, verse] = text.split('.');
  const b = osisId.get(book), c = Number(chapter), v = Number(verse);
  return b && verseCounts[b]?.[c] >= v && v >= 1 ? { b, c, v } : null;
}
/** "Matt.5.39-Matt.5.41" becomes "40.5.39-5.41", the form the app reads. */
function packRef(osis) {
  const [startText, endText] = osis.split('-');
  const start = point(startText);
  if (!start) return null;
  const end = endText ? point(endText) : null;
  let packed = `${start.b}.${start.c}.${start.v}`;
  if (end && end.b === start.b && (end.c > start.c || (end.c === start.c && end.v > start.v))) packed += `-${end.c}.${end.v}`;
  return packed;
}

/** topics: lower-case name -> { name, items: [{ src, heading, refs: [packed], see }] } */
const topics = new Map();
function topic(name) {
  const key = name.toLowerCase().replace(/\s+/g, ' ').trim();
  if (!topics.has(key)) topics.set(key, { name: displayName(key), items: [] });
  return topics.get(key);
}
function displayName(key) {
  return key.replace(/(^|[\s\-(])([a-z])/g, (_, before, letter) => before + letter.toUpperCase());
}

// ------------------------------------------------------------------------------------------------
// Everyday topics from openbible.info: "topic <tab> passage <tab> score", best passages first.
// ------------------------------------------------------------------------------------------------
{
  const MIN_PASSAGES = 3;   // thinner topics than this are mostly noise
  const MAX_PASSAGES = 80;
  const byTopic = new Map();
  const lines = fs.readFileSync(path.join(dataDir, 'topics', 'topic-scores.txt'), 'utf8').split(/\r?\n/).slice(1);
  for (const line of lines) {
    const [name, osis, score] = line.split('\t');
    if (!osis) continue;
    const packed = packRef(osis);
    if (!packed) continue;
    if (!byTopic.has(name)) byTopic.set(name, []);
    byTopic.get(name).push([Number(score), packed]);
  }
  let kept = 0;
  for (const [name, list] of byTopic) {
    if (list.length < MIN_PASSAGES || !/^[a-z]/i.test(name)) continue;
    list.sort((a, b) => b[0] - a[0]);
    topic(name).items.push({ src: 'OB', heading: null, refs: list.slice(0, MAX_PASSAGES).map(x => x[1]), see: null });
    kept++;
  }
  console.log(`openbible: ${kept} topics kept of ${byTopic.size}`);
}

// ------------------------------------------------------------------------------------------------
// Nave's Topical Bible (SWORD zLD module): each topic is an outline of headings with references.
// ------------------------------------------------------------------------------------------------
{
  const dir = path.join(dataDir, 'nave', 'modules', 'lexdict', 'zld', 'nave');
  const idx = fs.readFileSync(path.join(dir, 'dict.idx'));
  const dat = fs.readFileSync(path.join(dir, 'dict.dat'));
  const zdx = fs.readFileSync(path.join(dir, 'dict.zdx'));
  const zdt = fs.readFileSync(path.join(dir, 'dict.zdt'));
  const blocks = new Map();
  const block = n => {
    if (!blocks.has(n)) {
      const offset = zdx.readUInt32LE(n * 8), size = zdx.readUInt32LE(n * 8 + 4);
      blocks.set(n, zlib.inflateSync(zdt.subarray(offset, offset + size)));
    }
    return blocks.get(n);
  };
  const entities = t => t.replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');

  let count = 0;
  for (let i = 0; i < idx.length / 8; i++) {
    const offset = idx.readUInt32LE(i * 8), size = idx.readUInt32LE(i * 8 + 4);
    const record = dat.subarray(offset, offset + size);
    const keyEnd = record.indexOf('\n');
    const key = record.subarray(0, keyEnd).toString('utf8').trim();
    const data = block(record.readUInt32LE(keyEnd + 1));
    const entry = record.readUInt32LE(keyEnd + 5);
    const start = data.readUInt32LE(4 + entry * 8), length = data.readUInt32LE(8 + entry * 8);
    const raw = data.subarray(start, start + length).toString('utf8').replace(/\0+$/, '');

    const items = [];
    // Every line break or list item starts a new heading.
    for (const segment of raw.split(/<lb\s*\/>|<\/?item>|<\/?list>/)) {
      const refs = [...segment.matchAll(/osisRef="([^"]+)"/g)]
        .flatMap(m => m[1].split(/\s+/)).map(packRef).filter(Boolean);
      const see = /target="Nave:([^"]+)"/.exec(segment)?.[1] ?? null;
      const heading = entities(
        segment
          .replace(/<ref osisRef="[^"]*">.*?<\/ref>/gs, '')   // the references themselves are kept separately
          .replace(/<[^>]+>/g, '')
      )
        .replace(/→/g, '')                 // the arrow that opens each heading
        .replace(/:\d+(-\d+)?/g, '')            // verse numbers left behind by a split reference
        .replace(/(\s*[,;]\s*)+/g, ' ')         // the commas and semicolons that sat between references
        .replace(/\s+/g, ' ')
        .trim();
      if (!heading && refs.length === 0) continue;
      items.push({ src: 'NAVE', heading: tidyHeading(heading), refs: [...new Set(refs)], see: see ? see.toLowerCase() : null });
    }
    if (items.length === 0 || !key) continue;
    topic(key).items.push(...items);
    count++;
  }
  console.log(`nave: ${count} topics`);
}

/** Nave's headings are in capitals ("OF ENEMIES"); make them read as a sentence. */
function tidyHeading(text) {
  if (!text) return null;
  const letters = text.replace(/[^A-Za-z]/g, '');
  const mostlyCapitals = letters.length > 3 && letters.replace(/[^A-Z]/g, '').length / letters.length > 0.8;
  const result = mostlyCapitals ? text.charAt(0) + text.slice(1).toLowerCase() : text;
  return result.charAt(0).toUpperCase() + result.slice(1);
}

// ------------------------------------------------------------------------------------------------
// Write
// ------------------------------------------------------------------------------------------------
db.exec(`
  PRAGMA journal_mode = OFF;
  DROP TABLE IF EXISTS topic_items;
  DROP TABLE IF EXISTS topics;
  -- verses: how many references the topic holds in all, shown beside its name.
  CREATE TABLE topics (id INTEGER PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE, verses INTEGER NOT NULL);
  CREATE INDEX topics_name ON topics (name);
  -- src: OB = ranked verses from openbible.info, NAVE = a heading from Nave's Topical Bible.
  -- refs: "book.chapter.verse" or "book.chapter.verse-chapter.verse", joined by ";".
  -- see: lower-case name of another topic this line points to.
  CREATE TABLE topic_items (topic INTEGER NOT NULL, pos INTEGER NOT NULL, src TEXT NOT NULL, heading TEXT,
                            refs TEXT NOT NULL, see TEXT, PRIMARY KEY (topic, pos)) WITHOUT ROWID;
  BEGIN;
`);
const insertTopic = db.prepare('INSERT INTO topics VALUES (?, ?, ?)');
const insertItem = db.prepare('INSERT INTO topic_items VALUES (?, ?, ?, ?, ?, ?)');
let id = 0, itemCount = 0, refCount = 0;
for (const key of [...topics.keys()].sort()) {
  const entry = topics.get(key);
  // A "see" line is only useful if the topic it names exists.
  const items = entry.items.filter(item => item.refs.length > 0 || (item.see && topics.has(item.see)) || (item.heading && !item.see));
  const total = items.reduce((sum, item) => sum + item.refs.length, 0);
  if (total === 0 && !items.some(item => item.see)) continue;
  id++;
  insertTopic.run(id, entry.name, total);
  items.forEach((item, pos) => {
    insertItem.run(id, pos, item.src, item.heading, item.refs.join(';'), item.see && topics.has(item.see) ? item.see : null);
    itemCount++;
    refCount += item.refs.length;
  });
}
db.exec('COMMIT; VACUUM;');
console.log(`topics: ${id} topics, ${itemCount} headings, ${refCount} references`);

for (const name of ['Forgiveness', 'Anxiety', 'Marriage', 'Faith']) {
  const row = db.prepare('SELECT id, name, verses FROM topics WHERE name = ?').get(name);
  console.log(`\n[${row?.name}: ${row?.verses} references]`);
  if (!row) continue;
  for (const item of db.prepare('SELECT src, heading, refs, see FROM topic_items WHERE topic = ? ORDER BY pos LIMIT 6').all(row.id)) {
    console.log(`  ${item.src} | ${item.heading ?? ''} | ${item.refs.slice(0, 70)}${item.refs.length > 70 ? '...' : ''} ${item.see ? '| see ' + item.see : ''}`);
  }
}
db.close();
console.log(`\n${dbPath}: ${(fs.statSync(dbPath).size / 1048576).toFixed(1)} MB`);
