// Loads the JSON files made by tools/build-ios-data.mjs. Each file is fetched once and kept
// in memory; the service worker (stage 6) will also keep them for use without internet.

export interface Book { id: number; code: string; name: string; testament: string; chapters: number }

export interface Meta {
  version: number;
  books: Book[];
  translations: [string, string][];
  commentaries: [string, string][];
  /** verseCounts[bookId][chapter - 1] = number of verses (KJV numbering). */
  verseCounts: Record<string, number[]>;
}

interface BookText { c: (string | null)[][]; red?: Record<string, string> }

export interface Verse { v: number; text: string; red: [number, number][] }

const cache = new Map<string, Promise<unknown>>();

export function load<T>(file: string): Promise<T> {
  let p = cache.get(file);
  if (!p) {
    p = fetch(`data/${file}`).then(r => {
      if (!r.ok) throw new Error(`Could not load ${file} (${r.status})`);
      return r.json();
    });
    p.catch(() => cache.delete(file));
    cache.set(file, p);
  }
  return p as Promise<T>;
}

export const meta = () => load<Meta>('meta.json');

/** "29-133,140-200" → [[29, 133], [140, 200]]: the parts of a verse that are words of Jesus. */
function spans(s: string | undefined): [number, number][] {
  if (!s) return [];
  return s.split(',').map(p => p.split('-').map(Number) as [number, number]);
}

export async function chapter(translation: string, bookId: number, chapterNo: number): Promise<Verse[]> {
  const book = await load<BookText>(`bible/${translation}/${bookId}.json`);
  const verses = book.c[chapterNo - 1] ?? [];
  const result: Verse[] = [];
  verses.forEach((text, i) => {
    if (text != null) result.push({ v: i + 1, text, red: spans(book.red?.[`${chapterNo}:${i + 1}`]) });
  });
  return result;
}

/** Section headings for a chapter, keyed by the verse they stand above. */
export async function headings(bookId: number, chapterNo: number): Promise<Map<number, string>> {
  const all = await load<Record<string, string>>(`headings/${bookId}.json`);
  const result = new Map<number, string>();
  for (const [key, title] of Object.entries(all)) {
    const [c, v] = key.split(':').map(Number);
    if (c === chapterNo) result.set(v, title);
  }
  return result;
}

// ---- Single verses ------------------------------------------------------------------------

export async function verseText(translation: string, bookId: number, chapterNo: number, verse: number): Promise<string | null> {
  const book = await load<BookText>(`bible/${translation}/${bookId}.json`);
  return book.c[chapterNo - 1]?.[verse - 1] ?? null;
}

// ---- Original-language words (KJV wording with Strong's numbers) --------------------------

export interface Strongs {
  id: string; lemma: string; translit: string; pron: string; def: string; deriv: string; kjv: string;
  language: 'Hebrew' | 'Greek';
}

export async function strongs(id: string): Promise<Strongs | null> {
  const all = await load<Record<string, [string, string, string, string, string, string]>>('strongs.json');
  const e = all[id];
  if (!e) return null;
  const [lemma, translit, pron, def, deriv, kjv] = e.map(x => x ?? '');
  return { id, lemma, translit, pron, def, deriv, kjv, language: id.startsWith('H') ? 'Hebrew' : 'Greek' };
}

/** "In the|beginning^H7225.|God^H430." → each English piece with the Hebrew or Greek behind it. */
export async function words(bookId: number, chapterNo: number, verse: number): Promise<{ english: string; entry: Strongs }[]> {
  const all = await load<Record<string, string>>(`words/${bookId}.json`);
  const packed = all[`${chapterNo}:${verse}`];
  if (!packed) return [];
  const result: { english: string; entry: Strongs }[] = [];
  for (const piece of packed.split('|')) {
    const [english, codes = ''] = piece.split('^');
    for (const code of codes.split('.').filter(Boolean)) {
      const entry = await strongs(code);
      if (entry) result.push({ english, entry });
    }
  }
  return result;
}

export interface VerseRef { bookId: number; chapter: number; verse: number; text: string }

/** Every verse whose King James wording translates a Strong's number, in Bible order. */
export async function versesWithStrongs(translation: string, id: string, limit = 300): Promise<{ total: number; hits: VerseRef[] }> {
  const m = await meta();
  const needle = `${id.toUpperCase()}.`;
  const hits: VerseRef[] = [];
  let total = 0;
  for (const book of m.books) {
    const all = await load<Record<string, string>>(`words/${book.id}.json`);
    const keys = Object.keys(all).filter(k => all[k].includes(`^${needle}`) || all[k].includes(`.${needle}`));
    keys.sort((a, b) => { const [ac, av] = a.split(':').map(Number); const [bc, bv] = b.split(':').map(Number); return ac - bc || av - bv; });
    for (const k of keys) {
      total++;
      if (hits.length < limit) {
        const [c, v] = k.split(':').map(Number);
        hits.push({ bookId: book.id, chapter: c, verse: v, text: (await verseText(translation, book.id, c, v)) ?? '' });
      }
    }
  }
  return { total, hits };
}

// ---- Cross-references ---------------------------------------------------------------------

export interface CrossRef { bookId: number; chapter: number; verse: number; endChapter?: number; endVerse?: number }

/** Reads "book.chapter.verse" or "book.chapter.verse-chapter.verse" items joined by ";". */
export function unpackRefs(packed: string): CrossRef[] {
  return packed.split(';').flatMap(item => {
    const [start, end] = item.split('-');
    const s = start.split('.').map(Number);
    if (s.length !== 3 || s.some(isNaN)) return [];
    const e = end ? end.split('.').map(Number) : [];
    return [{ bookId: s[0], chapter: s[1], verse: s[2], endChapter: e[0], endVerse: e[1] }];
  });
}

export async function crossRefs(bookId: number, chapterNo: number, verse: number): Promise<CrossRef[]> {
  const all = await load<Record<string, string>>(`xref/${bookId}.json`);
  const packed = all[`${chapterNo}:${verse}`];
  return packed ? unpackRefs(packed) : [];
}

// ---- Commentaries -------------------------------------------------------------------------

export interface Comment { fromVerse: number; toVerse: number; text: string }

/**
 * The note covering a verse: the latest one starting at or before it that reaches it, or else
 * the latest one starting before it (as the Android app does).
 */
export async function commentary(source: string, bookId: number, chapterNo: number, verse: number): Promise<Comment | null> {
  let rows: [number, number, number, string][];
  try { rows = await load(`commentary/${source}/${bookId}.json`); } catch { return null; }
  const inChapter = rows.filter(r => r[0] === chapterNo && r[1] > 0 && r[1] <= verse).sort((a, b) => b[1] - a[1]);
  const hit = inChapter.find(r => r[2] >= verse) ?? inChapter[0];
  return hit ? { fromVerse: hit[1], toVerse: hit[2], text: hit[3] } : null;
}

/** The EasyEnglish commentary page for a chapter (on the web; the text is not in the app). */
export async function easyEnglishUrl(bookId: number, chapterNo: number): Promise<string | null> {
  if (bookId === 19) return 'https://www.easyenglish.bible/psalms/';
  const pages = (await load<Record<string, [number, number, string][]>>('easyenglish.json'))[bookId];
  if (!pages) return null;
  const page = pages.find(p => chapterNo >= p[0] && chapterNo <= p[1]) ?? pages.find(p => p[0] === 0);
  return page ? `https://www.easyenglish.bible/bible-commentary/${page[2]}` : null;
}
