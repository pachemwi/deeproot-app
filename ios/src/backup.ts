// Backups: everything the reader has added, saved as one file they keep somewhere safe, and brought
// back from that file. The file has the same layout as the Android app's backup, so a backup made
// on an Android phone restores here, and one made here restores on an Android phone. Settings
// that only the web version has travel in an extra "web" part, which Android ignores.
import {
  bookmarks, bookPlace, devotionalsRead, highlights, journal, memoryVerses, planProgress, quizBest,
  type JournalEntry, type MemoryVerse, type PlanProgress,
} from './userdata';
import { settings } from './settings';

const APP_ID = 'com.pcm.bibleapp';

type Row = Record<string, string | number | undefined>;

const isoDay = (epochDay: number) => new Date(epochDay * 86400000).toISOString().slice(0, 10);
const epochDay = (iso: string) => Math.floor(Date.parse(`${iso}T00:00:00Z`) / 86400000);
const split = (key: string) => key.split(':').map(Number);

/** "deeproot-backup-2026-12-24.json" */
export const backupFileName = () => {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `deeproot-backup-${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}.json`;
};

export function exportBackup(): string {
  const now = Date.now();
  const plans: Row[] = [];
  const planDays: Row[] = [];
  for (const [id, p] of Object.entries(planProgress.value)) {
    plans.push({ id, start: isoDay(p.start) });
    for (const [day, at] of Object.entries(p.done)) planDays.push({ plan: id, day: Number(day), done_at: at });
  }
  const backup = {
    app: APP_ID,
    format: 1,
    exported: now,
    bookmarks: bookmarks.value.map(({ key, at }) => { const [b, c, v] = split(key); return { b, c, v, created: at }; }),
    highlights: Object.entries(highlights.value).map(([key, color]) => { const [b, c, v] = split(key); return { b, c, v, color, created: now }; }),
    plans,
    plan_days: planDays,
    journal: journal.value.map(e => ({
      id: e.id, created: e.created, updated: e.updated, title: e.title, body: e.body,
      b: e.bookId ?? undefined, c: e.chapter ?? undefined, v: e.verse ?? undefined,
    })),
    memory: memoryVerses.value.map(m => { const [b, c, v] = split(m.key); return { b, c, v, added: m.added, level: m.level, due: m.due, reviews: m.reviews }; }),
    quiz: Object.entries(quizBest.value).map(([key, best]) => { const [b, c] = split(key); return { b, c, best, last: best, attempts: 1, taken: now }; }),
    devotions: Object.keys(devotionalsRead.value).map(key => { const [src, day, part] = key.split('/'); return { src, day, part, read_at: now }; }),
    book_place: Object.entries(bookPlace.value).map(([book, seq]) => ({ book, seq, opened: now })),
    my_books: [],
    web: {
      settings: Object.fromEntries(Object.entries(settings).map(([k, s]) => [k, s.value])),
    },
  };
  return JSON.stringify(backup, null, 2);
}

const num = (v: unknown) => (typeof v === 'number' ? v : Number(v));
const rows = (x: unknown): Row[] => (Array.isArray(x) ? x.filter(r => r && typeof r === 'object') : []);

/**
 * Replaces everything with what is in a backup file. The whole file is checked first, so a file
 * that is not a backup changes nothing.
 */
export function restoreBackup(text: string) {
  let data: Record<string, unknown>;
  try { data = JSON.parse(text); } catch { throw new Error('This file is not a Deeproot Bible App backup.'); }
  if (data?.app !== APP_ID) throw new Error('This file is not a Deeproot Bible App backup.');

  const nextBookmarks = rows(data.bookmarks)
    .map(r => ({ key: `${num(r.b)}:${num(r.c)}:${num(r.v)}`, at: num(r.created) || 0 }))
    .sort((a, b) => b.at - a.at);
  const nextHighlights: Record<string, number> = {};
  for (const r of rows(data.highlights)) nextHighlights[`${num(r.b)}:${num(r.c)}:${num(r.v)}`] = num(r.color);

  const nextPlans: Record<string, PlanProgress> = {};
  for (const r of rows(data.plans)) nextPlans[String(r.id)] = { start: epochDay(String(r.start)), done: {} };
  for (const r of rows(data.plan_days)) {
    const p = nextPlans[String(r.plan)];
    if (p) p.done[num(r.day)] = num(r.done_at);
  }

  const nextJournal: JournalEntry[] = rows(data.journal).map((r, i) => ({
    id: num(r.created) * 1000 + i, // unique, and not tied to the other phone's numbering
    created: num(r.created), updated: num(r.updated) || num(r.created),
    title: String(r.title ?? ''), body: String(r.body ?? ''),
    bookId: r.b == null ? null : num(r.b), chapter: r.c == null ? null : num(r.c), verse: r.v == null ? null : num(r.v),
  })).sort((a, b) => b.created - a.created);

  const nextMemory: MemoryVerse[] = rows(data.memory).map(r => ({
    key: `${num(r.b)}:${num(r.c)}:${num(r.v)}`, level: num(r.level), due: num(r.due), reviews: num(r.reviews), added: num(r.added),
  }));
  const nextQuiz: Record<string, number> = {};
  for (const r of rows(data.quiz)) nextQuiz[`${num(r.b)}:${num(r.c)}`] = num(r.best);
  const nextDevotions: Record<string, true> = {};
  for (const r of rows(data.devotions)) nextDevotions[`${r.src}/${r.day}/${r.part}`] = true;
  const nextBookPlace: Record<string, number> = {};
  for (const r of rows(data.book_place)) nextBookPlace[String(r.book)] = num(r.seq);

  bookmarks.value = nextBookmarks;
  highlights.value = nextHighlights;
  planProgress.value = nextPlans;
  journal.value = nextJournal;
  memoryVerses.value = nextMemory;
  quizBest.value = nextQuiz;
  devotionalsRead.value = nextDevotions;
  bookPlace.value = nextBookPlace;

  // Settings saved by the web version. (Android's own settings are left as they are here.)
  const saved = (data.web as { settings?: Record<string, unknown> } | undefined)?.settings;
  if (saved) {
    for (const [k, s] of Object.entries(settings)) {
      if (k in saved && saved[k] != null) (s as { value: unknown }).value = saved[k];
    }
  }
}

/** Plain text of the whole journal, newest first, to read, print or email. */
export function journalText(label: (e: JournalEntry) => string, date: (ms: number) => string): string {
  return journal.value.map(e => [date(e.created), label(e), e.title, e.body].filter(Boolean).join('\n')).join('\n\n———\n\n');
}

/** Hands a file to the phone: the share sheet where it can take files (iPhone), else a download. */
export async function deliverFile(name: string, text: string, type: string) {
  const file = new File([text], name, { type });
  const nav = navigator as Navigator & { canShare?: (d: ShareData) => boolean };
  if (nav.canShare?.({ files: [file] })) {
    try { await nav.share({ files: [file], title: name }); return 'shared'; } catch (e) {
      if ((e as Error).name === 'AbortError') return 'cancelled';
    }
  }
  const url = URL.createObjectURL(file);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10000);
  return 'downloaded';
}
