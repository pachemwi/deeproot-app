// Which tab is showing, and the stack of full-screen pages on top of it.
// Each page opened adds a browser history entry, so the iPhone's swipe-back gesture and the
// browser's Back button close it, the same as the phone's Back button on Android.
import { signal } from '@preact/signals';

export type Tab = 'bible' | 'plans' | 'study' | 'journal' | 'more';

/** Tabs on the study page, in order. */
export type StudyTab = 'words' | 'xref' | 'commentary' | 'versions';

export type Overlay =
  | { kind: 'picker' }
  | { kind: 'verse'; bookId: number; chapter: number; verse: number }
  | { kind: 'study'; bookId: number; chapter: number; verse: number; tab: StudyTab }
  | { kind: 'word'; id: string }
  | { kind: 'wordVerses'; id: string }
  | { kind: 'notes'; bookId: number; chapter: number }
  | { kind: 'quiz'; bookId: number | null; chapter: number }
  | { kind: 'passage'; reference: string }
  | { kind: 'today' }
  | { kind: 'devotional' }
  | { kind: 'overview' }
  | { kind: 'topics' }
  | { kind: 'topic'; id: number }
  | { kind: 'dictionary'; query: string }
  | { kind: 'article'; term: string }
  | { kind: 'memory' }
  | { kind: 'search'; query: string }
  | { kind: 'plan'; id: string }
  | { kind: 'entry'; id: number | null; bookId: number | null; chapter: number | null; verse: number | null; title?: string }
  | { kind: 'saved' }
  | { kind: 'books' }
  | { kind: 'book'; id: string }
  | { kind: 'section'; id: string; seq: number }
  | { kind: 'pdf'; id: string }
  | { kind: 'settings' }
  | { kind: 'help' }
  | { kind: 'bornagain' }
  | { kind: 'audio' };

export const tab = signal<Tab>('bible');
export const overlays = signal<Overlay[]>([]);

export function openOverlay(o: Overlay) {
  overlays.value = [...overlays.value, o];
  history.pushState({ depth: overlays.value.length }, '');
}

/** Changes the page on top without adding a history entry (moving to the next verse, say). */
export function replaceTopOverlay(o: Overlay) {
  if (!overlays.value.length) return;
  overlays.value = [...overlays.value.slice(0, -1), o];
}

/** Closes the top page, through history so the Back gesture stays in step. */
export function closeOverlay() {
  if (overlays.value.length) history.back();
}

/** Closes every page at once, returning to the tab underneath. */
export function closeAllOverlays() {
  const n = overlays.value.length;
  if (n) history.go(-n);
}

window.addEventListener('popstate', e => {
  const depth = (e.state as { depth?: number } | null)?.depth ?? 0;
  if (overlays.value.length > depth) overlays.value = overlays.value.slice(0, depth);
});

// Start from a clean entry so the first Back press closes a page rather than leaving the app.
history.replaceState({ depth: 0 }, '');
