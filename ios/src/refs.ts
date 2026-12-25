// Turning written references into places in the Bible, as the Android app does (data/RefParser.kt
// and AppViewModel.passageFor).
import { meta, verseText, type Book } from './data';

export interface ParsedRef { book: Book; chapter: number; verse: number | null }

const PATTERN = /^\s*((?:[1-3]\s*)?[A-Za-z][A-Za-z ]*?)\.?\s*(\d+)(?:\s*[:.]\s*(\d+))?/;
const ALIASES: Record<string, string> = {
  psalm: 'psalms', songofsongs: 'songofsolomon', canticles: 'songofsolomon', revelations: 'revelation',
};
const squash = (s: string) => s.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');

function findBook(raw: string, books: Book[]): Book | undefined {
  const typed = squash(raw);
  if (!typed) return undefined;
  const wanted = ALIASES[typed] ?? typed;
  return books.find(b => squash(b.name) === wanted)
    ?? books.find(b => b.code.toLowerCase() === wanted)
    // Abbreviations such as "gen", "1 cor", "phil" need at least two letters, to avoid wild guesses.
    ?? ((wanted.match(/\p{L}/gu)?.length ?? 0) < 2 ? undefined : books.find(b => squash(b.name).startsWith(wanted)));
}

/** "John 3:16", "1 cor 13", "Genesis 6-7", "Jude 5": the place it starts. Null if it is not a reference. */
export function parseRef(text: string, books: Book[]): ParsedRef | null {
  const m = PATTERN.exec(text);
  if (!m) return null;
  const book = findBook(m[1], books);
  if (!book) return null;
  let chapter = Number(m[2]);
  let verse: number | null = m[3] ? Number(m[3]) : null;
  if (book.chapters === 1 && verse == null && chapter > 1) { verse = chapter; chapter = 1; } // "Jude 5"
  if (chapter < 1 || chapter > book.chapters) return null;
  return { book, chapter, verse };
}

export interface Passage { label: string; text: string; bookId: number; chapter: number; verse: number | null }

/**
 * The words of a reference, to show in a box: one verse, a range (up to 31 verses), or a short
 * chapter. A long chapter comes back with no text, to be opened in the Bible instead.
 */
export async function passageFor(reference: string, translation: string): Promise<Passage | null> {
  const m = await meta();
  const start = parseRef(reference, m.books);
  if (!start) return null;
  const length = m.verseCounts[start.book.id]?.[start.chapter - 1];
  if (start.verse == null && (length == null || length > 31)) {
    return { label: reference, text: '', bookId: start.book.id, chapter: start.chapter, verse: null };
  }
  const first = start.verse ?? 1;
  const firstPart = reference.split(',')[0].trim().replace(/–/g, '-');
  const end = start.verse == null ? length! : Number(/-(\d+)$/.exec(firstPart)?.[1] ?? first);
  const last = Math.min(Math.max(end, first), first + 30);
  const parts: string[] = [];
  for (let v = first; v <= last; v++) {
    const t = await verseText(translation, start.book.id, start.chapter, v);
    if (t != null) parts.push(first === last ? t : `${v}  ${t}`);
  }
  if (!parts.length) return null;
  return { label: reference, text: parts.join('\n\n'), bookId: start.book.id, chapter: start.chapter, verse: first };
}
