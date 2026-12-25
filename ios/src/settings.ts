// The reader's preferences and place, kept in the browser's storage on the phone.
// Same choices and defaults as the Android app (data/Settings.kt).
import { effect, signal, type Signal } from '@preact/signals';

export type ThemeMode = 'system' | 'light' | 'dark';
export type Palette = 'parchment' | 'purple';
export type ReadingFont =
  | 'serif' | 'sans' | 'lora' | 'nunito' | 'comic' | 'patrick' | 'fredoka' | 'dancing';

export const THEME_MODES: [ThemeMode, string][] = [
  ['system', 'Follow phone'], ['light', 'Light'], ['dark', 'Dark'],
];
export const PALETTES: [Palette, string][] = [['parchment', 'Parchment'], ['purple', 'Royal purple']];
export const FONTS: [ReadingFont, string, string][] = [
  // key, label, CSS font-family
  ['serif', 'Classic', 'Georgia, "Times New Roman", serif'],
  ['sans', 'Clean', 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif'],
  ['lora', 'Elegant', 'Lora, Georgia, serif'],
  ['nunito', 'Rounded', 'Nunito, system-ui, sans-serif'],
  ['comic', 'Casual', '"Comic Neue", system-ui, sans-serif'],
  ['patrick', 'Handwritten', '"Patrick Hand", system-ui, sans-serif'],
  ['fredoka', 'Bubbly', 'Fredoka, system-ui, sans-serif'],
  ['dancing', 'Script', '"Dancing Script", cursive'],
];

export type DevotionalSource = 'DEEP' | 'SME' | 'DAILY';
export const DEVOTIONALS: [DevotionalSource, string, string][] = [
  ['DEEP', 'Deeproot Daily', '365 days of growing in Christ, for new believers'],
  ['SME', 'Morning and Evening', 'C. H. Spurgeon'],
  ['DAILY', 'Daily Light', 'Scripture readings gathered by the Bagster family'],
];

/** The CSS font family for Scripture and study text. */
export const readingFamily = () => FONTS.find(f => f[0] === settings.readingFont.value)?.[2];

/** A passage opened on purpose, for the "Recently opened" list. */
export interface RecentPlace { bookId: number; chapter: number; verse: number | null }
export interface Place { bookId: number; chapter: number }

const PREFIX = 'deeproot.';

function stored<T>(key: string, fallback: T, valid?: (v: unknown) => boolean): Signal<T> {
  let initial = fallback;
  try {
    const raw = localStorage.getItem(PREFIX + key);
    if (raw != null) {
      const parsed = JSON.parse(raw);
      if (!valid || valid(parsed)) initial = parsed;
    }
  } catch { /* storage blocked or bad value: use the default */ }
  const s = signal<T>(initial);
  effect(() => {
    try { localStorage.setItem(PREFIX + key, JSON.stringify(s.value)); } catch { /* full or blocked */ }
  });
  return s;
}

const oneOf = (list: [string, ...unknown[]][]) => (v: unknown) => list.some(([k]) => k === v);

export const settings = {
  translation: stored('translation', 'KJV', v => ['KJV', 'BSB', 'WEB', 'BBE'].includes(v as string)),
  fontSize: stored('fontSize', 18, v => typeof v === 'number' && v >= 14 && v <= 30),
  themeMode: stored<ThemeMode>('themeMode', 'system', oneOf(THEME_MODES)),
  palette: stored<Palette>('palette', 'parchment', oneOf(PALETTES)),
  readingFont: stored<ReadingFont>('readingFont', 'serif', oneOf(FONTS)),
  redLetters: stored('redLetters', true),
  sectionTitles: stored('sectionTitles', true),
  recent: stored<RecentPlace[]>('recent', [], Array.isArray),
  /** Which daily devotional to show: Deeproot Daily, Morning and Evening, or Daily Light. */
  devotional: stored<DevotionalSource>('devotional', 'DEEP', oneOf(DEVOTIONALS)),
  /** Show the Today card (verse of the day and devotional) when the app opens. */
  verseOfDay: stored('verseOfDay', true),
  /** Keep the phone's screen on while the app is open. */
  keepScreenOn: stored('keepScreenOn', false),
  place: stored<Place>('place', { bookId: 43, chapter: 1 },
    v => typeof v === 'object' && v != null && 'bookId' in v && 'chapter' in v),
};

const RECENT_LIMIT = 10;

/** Puts a passage at the front of the recent list; an earlier visit to the same chapter is dropped. */
export function addRecent(place: RecentPlace) {
  const rest = settings.recent.value.filter(p => !(p.bookId === place.bookId && p.chapter === place.chapter));
  settings.recent.value = [place, ...rest].slice(0, RECENT_LIMIT);
}

export function clearRecent() { settings.recent.value = []; }
