// The reader's own marks on the Bible: highlights and bookmarks, kept on the phone.
// Keys are "book:chapter:verse", the same verse numbering in every translation.
import { computed, effect, signal } from '@preact/signals';

const PREFIX = 'deeproot.';

function stored<T>(key: string, fallback: T) {
  let initial = fallback;
  try {
    const raw = localStorage.getItem(PREFIX + key);
    if (raw != null) initial = JSON.parse(raw);
  } catch { /* use the default */ }
  const s = signal<T>(initial);
  effect(() => {
    try { localStorage.setItem(PREFIX + key, JSON.stringify(s.value)); } catch { /* full or blocked */ }
  });
  return s;
}

export const verseKey = (bookId: number, chapter: number, verse: number) => `${bookId}:${chapter}:${verse}`;

/** Highlighter colour index (0–3) for each highlighted verse. */
export const highlights = stored<Record<string, number>>('highlights', {});

/** Bookmarked verses, newest first, with when they were added. */
export const bookmarks = stored<{ key: string; at: number }[]>('bookmarks', []);
export const bookmarkSet = computed(() => new Set(bookmarks.value.map(b => b.key)));

export function setHighlight(key: string, colour: number | null) {
  const next = { ...highlights.value };
  if (colour == null) delete next[key]; else next[key] = colour;
  highlights.value = next;
}

export function toggleBookmark(key: string) {
  bookmarks.value = bookmarkSet.value.has(key)
    ? bookmarks.value.filter(b => b.key !== key)
    : [{ key, at: Date.now() }, ...bookmarks.value];
}

/** Highlighter colours, as [light page, dark page], the same as the Android app. */
export const HIGHLIGHTERS: [string, string][] = [
  ['#ffee99', '#6b5a12'],
  ['#c9efc0', '#2f5a2a'],
  ['#c4e1fa', '#234c6e'],
  ['#f9cfe0', '#6e2a47'],
];

export const HIGHLIGHTER_NAMES = ['Yellow', 'Green', 'Blue', 'Pink'];

// ---- Memory verses ------------------------------------------------------------------------
// The same schedule as the Android app (data/Models.kt): recalling a verse when it is due moves it
// up a level and further into the future; missing it starts it again tomorrow.

export interface MemoryVerse { key: string; level: number; due: number; reviews: number; added: number }

/** Days since 1 January 1970 in the phone's own time zone, like Android's LocalDate.toEpochDay. */
export function today(date = new Date()): number {
  return Math.floor(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86400000);
}

export const memoryVerses = stored<MemoryVerse[]>('memory', []);
export const memorySet = computed(() => new Set(memoryVerses.value.map(m => m.key)));

export function toggleMemoryVerse(key: string): boolean {
  if (memorySet.value.has(key)) {
    memoryVerses.value = memoryVerses.value.filter(m => m.key !== key);
    return false;
  }
  memoryVerses.value = [...memoryVerses.value, { key, level: 0, due: today(), reviews: 0, added: Date.now() }];
  return true;
}

const INTERVALS = [1, 2, 4, 7, 14, 30, 60];

export function reviewMemoryVerse(key: string, knew: boolean) {
  const now = today();
  memoryVerses.value = memoryVerses.value.map(m => {
    if (m.key !== key) return m;
    if (!knew) return { ...m, level: 0, due: now + 1, reviews: m.reviews + 1 };
    if (m.due > now) return { ...m, reviews: m.reviews + 1 };
    const level = Math.min(m.level + 1, INTERVALS.length);
    return { ...m, level, due: now + INTERVALS[level - 1], reviews: m.reviews + 1 };
  });
}

export function memoryLevelLabel(level: number): string {
  return level <= 0 ? 'New' : level <= 2 ? 'Learning' : level <= 4 ? 'Nearly there' : 'Known well';
}

// ---- Quiz scores, devotionals read, journal ---------------------------------------------------

/** The best percentage for each chapter quiz, keyed "book:chapter". */
export const quizBest = stored<Record<string, number>>('quizBest', {});

export function saveQuizResult(bookId: number, chapter: number, percent: number) {
  const k = `${bookId}:${chapter}`;
  quizBest.value = { ...quizBest.value, [k]: Math.max(quizBest.value[k] ?? 0, percent) };
}

/** Devotional readings marked as read, keyed "SOURCE/yyyy-mm-dd/am" (or "/pm"). */
export const devotionalsRead = stored<Record<string, true>>('devotionalsRead', {});

export function setDevotionalRead(key: string, read: boolean) {
  const next = { ...devotionalsRead.value };
  if (read) next[key] = true; else delete next[key];
  devotionalsRead.value = next;
}

export interface JournalEntry {
  id: number; created: number; updated: number; title: string; body: string;
  bookId: number | null; chapter: number | null; verse: number | null;
}

/** Journal entries, newest first. (The Journal tab itself comes in a later stage.) */
export const journal = stored<JournalEntry[]>('journal', []);

/** A number no other entry has: the time now, or one more than the largest so far. */
export function newJournalId(): number {
  return Math.max(Date.now(), ...journal.value.map(e => e.id + 1));
}

export function addJournalEntry(entry: Omit<JournalEntry, 'id' | 'created' | 'updated'>) {
  const now = Date.now();
  journal.value = [{ ...entry, id: newJournalId(), created: now, updated: now }, ...journal.value];
}

export function saveJournalEntry(entry: JournalEntry) {
  const rest = journal.value.filter(e => e.id !== entry.id);
  journal.value = [entry, ...rest].sort((a, b) => b.created - a.created);
}

export function deleteJournalEntry(id: number) {
  journal.value = journal.value.filter(e => e.id !== id);
}

// ---- Reading plans --------------------------------------------------------------------------
// For each plan joined: the day (as today()) on which Day 1 falls, and when each day was ticked.

export interface PlanProgress { start: number; done: Record<string, number> }

export const planProgress = stored<Record<string, PlanProgress>>('plans', {});

/** Which plan the reader opened a passage from, for the "Back to reading plan" button. */
export const readingFromPlan = signal<string | null>(null);

export function startPlan(id: string, start = today()) {
  planProgress.value = { ...planProgress.value, [id]: { start, done: {} } };
}

export function leavePlan(id: string) {
  const next = { ...planProgress.value };
  delete next[id];
  planProgress.value = next;
  if (readingFromPlan.value === id) readingFromPlan.value = null;
}

export function setPlanStart(id: string, start: number) {
  const p = planProgress.value[id];
  if (p) planProgress.value = { ...planProgress.value, [id]: { ...p, start } };
}

export function setPlanDayDone(id: string, day: number, done: boolean) {
  const p = planProgress.value[id];
  if (!p) return;
  const marks = { ...p.done };
  if (done) marks[day] = Date.now(); else delete marks[day];
  planProgress.value = { ...planProgress.value, [id]: { ...p, done: marks } };
}

/**
 * Days in a row on which at least one plan day was ticked off, counting back from today, or from
 * yesterday when nothing has been ticked yet today. The same rule as the Android app.
 */
export function readingStreak(): number {
  const days = new Set<number>();
  for (const p of Object.values(planProgress.value)) {
    for (const at of Object.values(p.done)) days.add(today(new Date(at)));
  }
  let day = today();
  if (!days.has(day)) day--;
  let streak = 0;
  while (days.has(day)) { streak++; day--; }
  return streak;
}

// ---- Christian books and the reader's own PDFs ----------------------------------------------

/** The part (section number) reached in each book of the library. */
export const bookPlace = stored<Record<string, number>>('bookPlace', {});

export function saveBookPlace(id: string, seq: number) {
  bookPlace.value = { ...bookPlace.value, [id]: seq };
}

/** PDFs added by the reader. The files themselves are kept in the browser's file store (pdfstore.ts). */
export interface MyBook { id: string; title: string; page: number; added: number }
export const myBooks = stored<MyBook[]>('myBooks', []);
