// The journal: a list of entries with search, and the page for writing one. As on Android there
// is no Save button: what is typed is kept as it is typed, and an entry left empty is never kept.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { verseText } from './data';
import { closeOverlay, openOverlay } from './nav';
import { placeLabel, showInReader } from './reader';
import { readingFamily, settings } from './settings';
import { deleteJournalEntry, journal, newJournalId, saveJournalEntry, type JournalEntry } from './userdata';
import { IconBack, IconSearch } from './icons';
import { shareText } from './toast';

const refOf = (e: Pick<JournalEntry, 'bookId' | 'chapter' | 'verse'>) =>
  e.bookId != null && e.chapter != null ? placeLabel(e.bookId, e.chapter, e.verse) : '';

/** "Thursday 24 December 2026", the full date as the Android app shows it. */
export const fullDate = (ms: number) =>
  new Date(ms).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }).replace(',', '');

/** Starts a new entry, optionally about a verse. Nothing is kept until something is written. */
export function newJournalEntry(bookId: number | null = null, chapter: number | null = null, verse: number | null = null) {
  openOverlay({ kind: 'entry', id: null, bookId, chapter, verse });
}

export function JournalTab() {
  const query = useSignal('');
  const words = query.value.trim().toLowerCase().split(/\s+/).filter(Boolean);
  const shown = journal.value.filter(e => {
    const all = `${e.title}\n${e.body}\n${refOf(e)}`.toLowerCase();
    return words.every(w => all.includes(w));
  });
  return (
    <div class="screen">
      <div class="body tab-body">
        <h1 class="tab-title">Journal</h1>
        <label class="search-field">
          <IconSearch />
          <input type="search" placeholder="Search your journal" value={query.value}
            onInput={e => { query.value = (e.target as HTMLInputElement).value; }} />
        </label>
        <button class="btn filled wide" onClick={() => newJournalEntry()}>New entry</button>
        {!shown.length && (
          <p class="note">{words.length ? 'No entries contain these words.'
            : 'Nothing written yet. Tap New entry to record a prayer, a thought, or what you learned today. '
              + 'You can also tap any verse while reading and choose “Write a journal note”.'}</p>
        )}
        {shown.map(e => (
          <button class="row journal-row" onClick={() => openOverlay({ kind: 'entry', id: e.id, bookId: e.bookId, chapter: e.chapter, verse: e.verse })}>
            <div class="dim small">{fullDate(e.created)}{refOf(e) && `  ·  ${refOf(e)}`}</div>
            {e.title && <div class="strong one-line">{e.title}</div>}
            <div class="clamp3">{e.body}</div>
          </button>
        ))}
      </div>
    </div>
  );
}

export function EntryPage({ id, bookId, chapter, verse, title }: { id: number | null; bookId: number | null; chapter: number | null; verse: number | null; title?: string }) {
  // The entry being written. A new one has no id until its first word is kept.
  const entry = useSignal<JournalEntry>(
    journal.value.find(e => e.id === id)
    ?? { id: 0, created: Date.now(), updated: Date.now(), title: title ?? '', body: '', bookId, chapter, verse },
  );
  const verseLine = useSignal<string | null>(null);
  const deleting = useSignal(false);
  const e = entry.value;
  const label = refOf(e);

  useEffect(() => {
    if (e.bookId == null || e.chapter == null || e.verse == null) return;
    verseText(settings.translation.value, e.bookId, e.chapter, e.verse).then(t => { verseLine.value = t; });
  }, []);

  const change = (part: Partial<JournalEntry>) => {
    const next = { ...entry.value, ...part, updated: Date.now() };
    if (!next.id) {
      if (!next.title.trim() && !next.body.trim()) { entry.value = next; return; }
      next.id = newJournalId();
    }
    entry.value = next;
    saveJournalEntry({ ...next, title: next.title });
  };

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{new Date(e.created).toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' }).replace(',', '')}</div>
        <button class="text-btn" disabled={!e.title.trim() && !e.body.trim()}
          onClick={() => shareText([e.title.trim(), label, e.body.trim()].filter(Boolean).join('\n\n'), 'Journal entry')}>Share</button>
        <button class="text-btn" onClick={() => { deleting.value = true; }}>Delete</button>
      </div>
      <div class="body">
        {label && (
          <button class="link-card" onClick={() => showInReader(e.bookId!, e.chapter!, e.verse)}>
            <div>
              <strong class="accent">{label}</strong>
              {verseLine.value && <div style={{ fontFamily: readingFamily() }} class="clamp3">{verseLine.value}</div>}
            </div>
          </button>
        )}
        <input class="field" placeholder="Title (optional)" aria-label="Title" value={e.title}
          onInput={ev => change({ title: (ev.target as HTMLInputElement).value })} />
        <textarea class="field" rows={10} placeholder="Write here…" aria-label="Entry" value={e.body}
          onInput={ev => change({ body: (ev.target as HTMLTextAreaElement).value })} />
      </div>
      {deleting.value && (
        <>
          <div class="scrim" onClick={() => { deleting.value = false; }} />
          <div class="sheet" role="dialog" aria-label="Delete this entry?">
            <h3>Delete this entry?</h3>
            <p class="note">It cannot be brought back.</p>
            <button class="btn filled wide" onClick={() => {
              if (entry.value.id) deleteJournalEntry(entry.value.id);
              deleting.value = false;
              closeOverlay();
            }}>Delete</button>
            <button class="btn outlined wide" onClick={() => { deleting.value = false; }}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}
