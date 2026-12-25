// Builds the data for the web (iPhone) version from the same files the Android app uses.
// Output: ios/public/data/ — small JSON files, one per translation and book, so a phone
// only downloads what it opens, and the offline copy can be saved piece by piece.
//
//   node tools/build-ios-data.mjs
//
import fs from 'node:fs';
import crypto from 'node:crypto';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { DatabaseSync } from 'node:sqlite';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const assets = path.join(root, 'app/src/main/assets');
const out = path.join(root, 'ios/public/data');
fs.rmSync(out, { recursive: true, force: true });

const db = new DatabaseSync(path.join(assets, 'bible.db'), { readOnly: true });
const all = (sql, ...args) => db.prepare(sql).all(...args);

let files = 0, raw = 0, packed = 0;
const sizes = {};
/** Every file written, for files.json: the list the app saves for use without internet. */
const listed = [];
const fingerprint = crypto.createHash('sha256');
function write(rel, data) {
  const file = path.join(out, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const text = JSON.stringify(data);
  fs.writeFileSync(file, text);
  listed.push(rel);
  fingerprint.update(rel).update('\0').update(text).update('\0');
  const group = rel.split('/')[0].replace(/\.json$/, '');
  const br = zlib.brotliCompressSync(Buffer.from(text)).length;
  sizes[group] ??= { files: 0, raw: 0, br: 0 };
  sizes[group].files++; sizes[group].raw += Buffer.byteLength(text); sizes[group].br += br;
  files++; raw += Buffer.byteLength(text); packed += br;
}

// ---- Books, translations, chapter sizes -------------------------------------------------
const books = all('SELECT id, code, name, testament, chapters FROM books ORDER BY id');
const translations = [
  ['KJV', 'King James Version'],
  ['BSB', 'Berean Standard Bible'],
  ['WEB', 'World English Bible'],
  ['BBE', 'Bible in Basic English'],
];
const verseCounts = {};
for (const r of all("SELECT b, c, MAX(v) n FROM verses WHERE t = 'KJV' GROUP BY b, c ORDER BY b, c")) {
  (verseCounts[r.b] ??= []).push(r.n);
}
const commentaries = [
  ['BARNES', "Barnes' Notes on the New Testament"],
  ['JFB', 'Jamieson, Fausset and Brown'],
];
write('meta.json', { version: 1, books, translations, commentaries, verseCounts });

// ---- Bible text: bible/<T>/<book>.json --------------------------------------------------
// { c: [[verse text, ...] per chapter], red: { "c:v": "from-to,from-to" } }
// A missing verse (the BSB leaves out a few) is stored as null.
for (const [t] of translations) {
  for (const book of books) {
    const chapters = Array.from({ length: book.chapters }, (_, i) => Array(verseCounts[book.id][i]).fill(null));
    for (const r of all('SELECT c, v, text FROM verses WHERE t = ? AND b = ?', t, book.id)) {
      chapters[r.c - 1][r.v - 1] = r.text;
    }
    const red = {};
    for (const r of all('SELECT c, v, spans FROM red WHERE t = ? AND b = ?', t, book.id)) red[`${r.c}:${r.v}`] = r.spans;
    write(`bible/${t}/${book.id}.json`, Object.keys(red).length ? { c: chapters, red } : { c: chapters });
  }
}

// ---- Per-book study extras: section headings, cross-references, KJV words with Strong's --
for (const book of books) {
  const headings = {};
  for (const r of all('SELECT c, v, title FROM headings WHERE b = ?', book.id)) headings[`${r.c}:${r.v}`] = r.title;
  write(`headings/${book.id}.json`, headings);

  const xref = {};
  for (const r of all('SELECT c, v, refs FROM xref WHERE b = ?', book.id)) xref[`${r.c}:${r.v}`] = r.refs;
  write(`xref/${book.id}.json`, xref);

  const words = {};
  for (const r of all('SELECT c, v, words FROM kjv_words WHERE b = ?', book.id)) words[`${r.c}:${r.v}`] = r.words;
  write(`words/${book.id}.json`, words);
}

// ---- Commentaries: commentary/<src>/<book>.json — [[c, v1, v2, text], ...] ---------------
for (const [src] of commentaries) {
  for (const book of books) {
    const rows = all('SELECT c, v1, v2, text FROM commentary WHERE src = ? AND b = ? ORDER BY c, v1', src, book.id);
    if (rows.length) write(`commentary/${src}/${book.id}.json`, rows.map(r => [r.c, r.v1, r.v2, r.text]));
  }
}

// ---- Word study, dictionary, topics, classic devotionals --------------------------------
const strongs = {};
for (const r of all('SELECT * FROM strongs')) strongs[r.id] = [r.lemma, r.translit, r.pron, r.def, r.deriv, r.kjv];
write('strongs.json', strongs);

write('dictionary.json', all('SELECT term, def FROM dictionary ORDER BY term').map(r => [r.term, r.def]));

write('topics.json', {
  topics: all('SELECT id, name, verses FROM topics ORDER BY name').map(r => [r.id, r.name, r.verses]),
  items: all('SELECT topic, pos, src, heading, refs, see FROM topic_items ORDER BY topic, pos')
    .map(r => [r.topic, r.src, r.heading, r.refs, r.see]),
});

const devotional = {};
for (const r of all('SELECT src, md, part, verse, refs, body FROM devotional')) {
  (devotional[r.src] ??= []).push([r.md, r.part, r.verse, r.refs, r.body]);
}
for (const [src, rows] of Object.entries(devotional)) write(`devotional/${src}.json`, rows);

// ---- Files the Android app already keeps as JSON ----------------------------------------
write('deeproot-devotional.json', JSON.parse(fs.readFileSync(path.join(assets, 'deeproot-devotional.json'), 'utf8')));
// "Now that you are born again", the first steps for a new believer (Study tab).
write('born-again.json', JSON.parse(fs.readFileSync(path.join(assets, 'born_again.json'), 'utf8')));
const readJsonDir = dir => fs.readdirSync(path.join(assets, dir)).filter(f => f.endsWith('.json'))
  .map(f => JSON.parse(fs.readFileSync(path.join(assets, dir, f), 'utf8')));
const idByCode = Object.fromEntries(books.map(b => [b.code, b.id]));
const strs = a => (Array.isArray(a) ? a.filter(x => typeof x === 'string' && x.trim()) : []);

// Chapter notes, one file per book: companion/<book>.json = { intro, chapters: { n: notes } }
for (const file of readJsonDir('companion')) {
  for (const b of file.books ?? []) {
    const id = idByCode[b.book_code];
    if (!id) throw new Error(`Unknown book code ${b.book_code}`);
    const i = b.intro ?? {};
    const chapters = {};
    for (const c of b.chapters ?? []) {
      chapters[c.chapter] = {
        title: c.title ?? '', summary: c.summary ?? '', themes: strs(c.themes), background: c.background ?? '',
        keyVerses: strs(c.key_verses), peoplePlaces: strs(c.people_places),
        otLinks: strs(c.ot_links), ntLinks: strs(c.nt_links), otCrossRefs: strs(c.ot_cross_refs),
      };
    }
    write(`companion/${id}.json`, {
      intro: {
        author: i.author ?? '', date: i.date ?? '', audience: i.audience ?? '', purpose: i.purpose ?? '',
        structure: i.structure ?? '', keyThemes: strs(i.key_themes), interpretationNote: i.interpretation_note || null,
      },
      chapters,
    });
  }
}

// Chapter quizzes, one file per book: quiz/<book>.json = { n: quiz }. Each question is
// [kind, prompt, options, answerIndex, explanation, modelAnswer, keyPoints, reference].
const quizBooks = [];
for (const file of readJsonDir('quiz')) {
  for (const b of file.books ?? []) {
    const id = idByCode[b.book_code];
    if (!id) throw new Error(`Unknown book code ${b.book_code}`);
    const out = {};
    for (const c of b.chapters ?? []) {
      out[c.chapter] = {
        title: c.title ?? '', pass: c.pass_mark_percent ?? 70,
        questions: (c.questions ?? []).map(q => [
          q.type === 'short_answer' ? 'short' : q.type === 'reflection' ? 'reflection' : 'choice',
          q.prompt ?? '',
          q.type === 'true_false' ? ['True', 'False'] : strs(q.options),
          q.type === 'true_false' ? (q.answer ? 0 : 1) : (q.answer_index ?? -1),
          q.explanation ?? '', q.model_answer ?? '', strs(q.key_points), q.reference ?? '',
        ]),
      };
    }
    write(`quiz/${id}.json`, out);
    quizBooks.push(id);
  }
}

// The Bible overview, arranged into sections exactly as the Android app's OverviewRepo does.
// Blocks: ['p', text] ['h', text] ['item', title|null, text, refs[]] ['fact', label, value, detail|null]
// ['book', code, title, detail].
{
  const root = JSON.parse(fs.readFileSync(path.join(assets, 'overview/bible_overview.json'), 'utf8'));
  const obj = (o, k) => (Array.isArray(o?.[k]) ? o[k].filter(x => x && typeof x === 'object') : []);
  const text = (o, k) => (o?.[k] == null || String(o[k]).trim() === '' ? null : String(o[k]));
  const count = n => Number(n ?? 0).toLocaleString('en-GB');
  const ovBooks = obj(root, 'books');
  const byId = Object.fromEntries(ovBooks.map(b => [b.id, b]));
  const names = ids => ids.map(i => byId[i]?.name).filter(Boolean).join(', ');
  const sections = [];
  const section = (title, build) => { const blocks = []; build(blocks); if (blocks.length) sections.push({ title, blocks }); };
  const para = (bl, s) => { if (s && String(s).trim()) bl.push(['p', s]); };
  const sub = (bl, s) => bl.push(['h', s]);
  const item = (bl, title, s, refs = []) => bl.push(['item', title, s, refs.filter(Boolean)]);
  const fact = (bl, label, value, detail = null) => bl.push(['fact', label, value, detail]);

  const o = root.overview;
  if (o) section('What the Bible is', bl => {
    para(bl, o.summary); para(bl, o.nameMeaning); para(bl, o.testamentMeaning);
    if (text(o, 'centralMessage')) { sub(bl, 'Its central message'); para(bl, o.centralMessage); }
    const genres = obj(o, 'genres');
    if (genres.length) { sub(bl, 'Kinds of writing'); for (const g of genres) fact(bl, g.name ?? '', g.description ?? ''); }
    const stages = obj(o, 'storyStages');
    if (stages.length) {
      sub(bl, `The story in ${stages.length} stages`);
      for (const s of stages) item(bl, `${s.order ?? 0}. ${s.name ?? ''}`, s.summary ?? '', [text(s, 'reference')]);
    }
  });
  const a = root.authorship;
  if (a) section('Who wrote it', bl => {
    para(bl, a.summary);
    if (strs(a.writerBackgrounds).length) { sub(bl, "The writers' backgrounds"); for (const w of strs(a.writerBackgrounds)) item(bl, null, w); }
    if (obj(a, 'languages').length) { sub(bl, 'Languages'); for (const l of obj(a, 'languages')) fact(bl, l.name ?? '', l.where ?? ''); }
    if (strs(a.continents).length) { sub(bl, 'Where it was written'); para(bl, strs(a.continents).join(', ')); }
    if (obj(a, 'authors').length) {
      sub(bl, 'The authors');
      for (const au of obj(a, 'authors')) {
        const wrote = [names(strs(au.books)) || null, text(au, 'also')].filter(Boolean).join('; also ');
        item(bl, au.name ?? '', [text(au, 'role'), wrote || null].filter(Boolean).join('. '));
      }
    }
  });
  const ins = root.inspiration;
  if (ins) section("Why Christians call it God's Word", bl => {
    para(bl, ins.summary);
    if (ins.keyVerse) item(bl, 'Key verse', ins.keyVerse.point ?? '', [text(ins.keyVerse, 'reference')]);
    const truths = obj(ins, 'truths');
    if (truths.length) { sub(bl, `${truths.length} truths about the Bible`); for (const x of truths) item(bl, x.title ?? '', x.text ?? '', [text(x, 'reference')]); }
    const reasons = obj(ins, 'reasons');
    if (reasons.length) { sub(bl, 'Reasons Christians give'); for (const r of reasons) item(bl, r.title ?? '', r.text ?? '', strs(r.references)); }
    const sw = obj(ins, 'scripturesAboutTheWord');
    if (sw.length) { sub(bl, 'What Scripture says about itself'); for (const s of sw) item(bl, null, s.teaches ?? '', [text(s, 'reference')]); }
    if (text(ins, 'livingVsWrittenWord')) { sub(bl, 'The living Word and the written Word'); para(bl, ins.livingVsWrittenWord); }
    para(bl, text(ins, 'faithNote'));
  });
  const st = root.stats;
  if (st) section('The Bible in numbers', bl => {
    for (const x of obj(st, 'testaments')) {
      item(bl, x.name ?? '', `${x.books ?? 0} books, ${count(x.chapters)} chapters, ${count(x.verses)} verses, about ${count(x.wordsApprox)} words. ` +
        `Written ${x.written ?? ''} in ${x.language ?? ''}. ${x.summary ?? ''}`);
    }
    const tot = st.total;
    if (tot) {
      sub(bl, 'In total');
      fact(bl, 'Books', count(tot.books)); fact(bl, 'Chapters', count(tot.chapters)); fact(bl, 'Verses', count(tot.verses));
      fact(bl, 'Words', `about ${count(tot.wordsApprox)}`); fact(bl, 'Authors', `about ${tot.authorsApprox ?? 0}`);
      fact(bl, 'Written over', `about ${count(tot.yearsApprox)} years`);
    }
    if (obj(st, 'records').length) { sub(bl, 'Records'); for (const r of obj(st, 'records')) fact(bl, r.label ?? '', r.answer ?? '', text(r, 'detail')); }
  });
  const groups = obj(root, 'sections');
  if (groups.length) section(`The ${ovBooks.length} books`, bl => {
    const order = g => (g.testament === 'OT' ? 0 : 100) + (g.order ?? 0);
    for (const g of [...groups].sort((x, y) => order(x) - order(y))) {
      sub(bl, g.name ?? '');
      para(bl, `${g.summary ?? ''} ${g.bookCount ?? 0} books, ${count(g.chapters)} chapters, ${count(g.verses)} verses.`);
      for (const id of strs(g.bookIds)) {
        const b = byId[id]; if (!b) continue;
        const author = [text(b, 'author'), text(b, 'authorNote') && `(${b.authorNote})`].filter(Boolean).join(' ');
        bl.push(['book', b.usfm ?? '', b.name ?? '', [author, `${b.chapters ?? 0} chapters`, `${count(b.verses)} verses`].filter(s => s.trim()).join('  ·  ')]);
      }
    }
  });
  section('How it came to us', bl => {
    const ms = obj(root, 'datingMilestones');
    if (ms.length) {
      sub(bl, 'When the books were written');
      for (const m of ms) item(bl, m.label ?? '', [names(strs(m.bookIds)), m.approxDate ?? '', m.why ?? ''].filter(s => s.trim()).join('. '));
    }
    const cv = obj(root, 'chapterVerseHistory');
    if (cv.length) { sub(bl, 'Chapters and verses'); for (const e of cv) fact(bl, String(e.year ?? ''), e.event ?? ''); }
    const canons = obj(root, 'canons');
    if (canons.length) { sub(bl, 'How many books?'); for (const c of canons) fact(bl, c.tradition ?? '', `${c.books ?? ''} books`, text(c, 'note')); }
  });
  section('Where to start reading', bl => {
    const plan = obj(root, 'beginnerReadingPlan');
    if (plan.length) {
      sub(bl, 'A reading order for beginners');
      for (const step of [...plan].sort((x, y) => (x.order ?? 0) - (y.order ?? 0))) {
        const b = byId[step.bookId]; if (!b) continue;
        bl.push(['book', b.usfm ?? '', `${step.order ?? 0}. ${b.name ?? ''}`, step.why ?? '']);
      }
    }
    if (Array.isArray(root.readingTips)) { sub(bl, 'Reading tips'); for (const tip of root.readingTips) item(bl, null, String(tip)); }
    for (const method of obj(root, 'studyMethods')) {
      sub(bl, `A way to study: ${method.name ?? ''}`);
      for (const s of obj(method, 'steps')) fact(bl, `${s.letter ?? ''}  ${s.name ?? ''}`, s.prompt ?? '');
      const e = method.example;
      if (e) {
        const parts = [['Observation', 'observation'], ['Application', 'application'], ['Prayer', 'prayer']]
          .map(([label, k]) => text(e, k) && `${label}: ${e[k]}`).filter(Boolean);
        item(bl, 'An example', parts.join('\n\n'), [text(e, 'reference')]);
      }
    }
  });
  const meta = root.meta ?? {};
  write('overview.json', {
    title: meta.title || 'Bible overview',
    sections,
    notes: [text(meta, 'countsBasis'), text(meta, 'authorshipBasis')].filter(Boolean),
    quiz: obj(root, 'quiz').map(q => ['choice', q.question ?? '', strs(q.options), q.answerIndex ?? -1, q.explanation ?? '', '', [], '']),
  });
}

// Verse of the day and the "Did you know?" tips, taken from the Android app's Kotlin source.
{
  const src = name => fs.readFileSync(path.join(root, 'app/src/main/java/com/pcm/bibleapp/data', name), 'utf8');
  const votd = src('VerseOfDay.kt').match(/val REFERENCES: List<String> = """([\s\S]*?)"""/);
  if (!votd) throw new Error('VerseOfDay references not found');
  const refs = votd[1].split(';').map(s => s.trim()).filter(Boolean);
  const tipsBlock = src('Help.kt').match(/val TIPS = listOf\(([\s\S]*?)\n    \)/);
  if (!tipsBlock) throw new Error('Help tips not found');
  // Tips about things a web app on an iPhone cannot do (alarms, audio in the background) are left out.
  const tips = [...tipsBlock[1].matchAll(/"((?:[^"\\]|\\.)*)"/g)].map(m => JSON.parse(`"${m[1]}"`))
    .filter(tip => !/alarm|aloud|audio|listen|play button|sleep timer|screen off|automatic backup|PDF/i.test(tip));
  write('daily.json', { votd: refs, tips, quizBooks });
}

// ---- EasyEnglish commentary pages (links only: the text is copyright MissionAssist) ------
// Taken from the Android app's generated EasyEnglishLinks.kt: { book: [[from, to, file], ...] }.
const eeSource = fs.readFileSync(path.join(root, 'app/src/main/java/com/pcm/bibleapp/data/EasyEnglishLinks.kt'), 'utf8');
const easyEnglish = {};
for (const m of eeSource.matchAll(/^\s*(\d+) to listOf\((.*)\),?$/gm)) {
  easyEnglish[m[1]] = [...m[2].matchAll(/Page\((\d+), (\d+), "([^"]+)"\)/g)].map(p => [+p[1], +p[2], p[3]]);
}
write('easyenglish.json', easyEnglish);

// ---- Christian books: books/index.json and books/<id>.json ------------------------------
const lib = new DatabaseSync(path.join(assets, 'books.db'), { readOnly: true });
const library = lib.prepare('SELECT id, ord, title, author, about, sections FROM book ORDER BY ord').all();
write('books/index.json', library);
for (const b of library) {
  write(`books/${b.id}.json`, lib.prepare('SELECT seq, grp, title, text FROM section WHERE book = ? ORDER BY seq').all(b.id)
    .map(r => [r.grp, r.title, r.text]));
}

// ---- files.json: what to save for offline use, and a version that changes with the content ----
{
  const version = fingerprint.digest('hex').slice(0, 12);
  fs.writeFileSync(path.join(out, 'files.json'), JSON.stringify({ version, bytes: raw, compressed: packed, files: listed.sort() }));
  console.log(`files.json: ${listed.length} files, version ${version}`);
}

// ---- Report ------------------------------------------------------------------------------
const mb = n => (n / 1e6).toFixed(1).padStart(6) + ' MB';
console.log('group'.padEnd(26), 'files'.padStart(5), '   raw', '    compressed');
for (const [g, s] of Object.entries(sizes).sort((a, b) => b[1].br - a[1].br)) {
  console.log(g.padEnd(26), String(s.files).padStart(5), mb(s.raw), mb(s.br));
}
console.log('TOTAL'.padEnd(26), String(files).padStart(5), mb(raw), mb(packed));
