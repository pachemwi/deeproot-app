// Searching the Bible: words (every one must appear), a reference such as "John 3:16" to jump
// to, or a Strong's number such as G26. The same as the Android app's SearchScreen.
import { useSignal } from '@preact/signals';
import { useEffect, useRef } from 'preact/hooks';
import { chapter as loadChapter, versesWithStrongs, type VerseRef } from './data';
import { closeOverlay, openOverlay, replaceTopOverlay } from './nav';
import { info, placeLabel, showInReader } from './reader';
import { parseRef } from './refs';
import { readingFamily, settings } from './settings';
import { topicNamed, type TopicSummary } from './topics';
import { IconBack, IconClose, IconNext } from './icons';

type Scope = 'all' | 'old' | 'new';
const SCOPES: [Scope, string][] = [['all', 'Whole Bible'], ['old', 'Old Testament'], ['new', 'New Testament']];
const scope = { value: 'all' as Scope };

interface Result { total: number; hits: VerseRef[] }

/** Verses containing every word typed (in any letter case), in Bible order; the first 300 are kept. */
async function searchText(translation: string, query: string, where: Scope, limit = 300): Promise<Result> {
  const terms = query.toLowerCase().split(/\s+/).filter(Boolean);
  const books = (info.value?.books ?? []).filter(b => where === 'all' || (where === 'old' ? b.id <= 39 : b.id >= 40));
  let total = 0;
  const hits: VerseRef[] = [];
  for (const book of books) {
    for (let c = 1; c <= book.chapters; c++) {
      for (const v of await loadChapter(translation, book.id, c)) {
        const text = v.text.toLowerCase();
        if (terms.every(term => text.includes(term))) {
          total++;
          if (hits.length < limit) hits.push({ bookId: book.id, chapter: c, verse: v.v, text: v.text });
        }
      }
    }
  }
  return { total, hits };
}

const STRONGS = /^[GgHh]\d{1,5}$/;

export function SearchPage({ query }: { query: string }) {
  const result = useSignal<Result | null>(null);
  const searching = useSignal(false);
  const topic = useSignal<TopicSummary | null>(null);
  const where = useSignal<Scope>(scope.value);
  const input = useRef<HTMLInputElement>(null);
  const t = settings.translation.value;
  const q = query.trim();

  useEffect(() => { if (!query) input.current?.focus(); }, []);
  useEffect(() => {
    let stale = false;
    topic.value = null;
    if (q.length < 2) { result.value = null; searching.value = false; return; }
    searching.value = true;
    // Wait for a pause in typing before searching the whole Bible.
    const timer = setTimeout(async () => {
      const r = STRONGS.test(q) ? await versesWithStrongs(t, q.toUpperCase()) : await searchText(t, q, where.value);
      if (stale) return;
      result.value = r;
      searching.value = false;
      topic.value = await topicNamed(q);
    }, 250);
    return () => { stale = true; clearTimeout(timer); };
  }, [q, t, where.value]);

  const reference = q ? parseRef(q, info.value?.books ?? []) : null;
  const r = result.value;
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <input ref={input} class="topbar-input" type="search" value={query} placeholder="Words or John 3:16" enterKeyHint="search"
          aria-label="Search the Bible"
          onInput={e => replaceTopOverlay({ kind: 'search', query: (e.target as HTMLInputElement).value })}
          onKeyDown={e => { if (e.key === 'Enter') (e.target as HTMLInputElement).blur(); }} />
        {query && <button class="icon-btn" aria-label="Clear" onClick={() => { replaceTopOverlay({ kind: 'search', query: '' }); input.current?.focus(); }}><IconClose /></button>}
      </div>
      <div class="body">
        <div class="chips">
          {SCOPES.map(([key, label]) => (
            <button class={`chip${where.value === key ? ' on' : ''}`} onClick={() => { where.value = key; scope.value = key; }}>{label}</button>
          ))}
        </div>
        {reference && (
          <button class="link-card" style={{ marginTop: '12px' }} onClick={() => showInReader(reference.book.id, reference.chapter, reference.verse)}>
            <div><strong>Go to {reference.book.name} {reference.chapter}{reference.verse ? `:${reference.verse}` : ''}</strong></div>
            <IconNext />
          </button>
        )}
        {topic.value && (
          <button class="link-card" style={{ marginTop: '12px' }} onClick={() => openOverlay({ kind: 'topic', id: topic.value![0] })}>
            <div><div class="small">What does the Bible say about</div><strong>{topic.value[1]}</strong></div>
            <IconNext />
          </button>
        )}
        {q.length < 2 && !reference && <p class="note">Type a word or phrase. Every word you type must appear in the verse.</p>}
        {searching.value && <p class="loading">Searching…</p>}
        {!searching.value && r && r.total === 0 && !reference && <p class="note">No verses found in the {t} for these words.</p>}
        {!searching.value && r && r.total > 0 && (
          <>
            <p class="note">{r.hits.length < r.total ? `${r.total} verses found, showing the first ${r.hits.length}`
              : r.total === 1 ? '1 verse found' : `${r.total} verses found`}</p>
            {r.hits.map(h => (
              <button class="row" onClick={() => showInReader(h.bookId, h.chapter, h.verse)}>
                <div class="accent"><strong>{placeLabel(h.bookId, h.chapter, h.verse)}</strong></div>
                <div style={{ fontFamily: readingFamily() }}>{h.text}</div>
              </button>
            ))}
          </>
        )}
      </div>
    </div>
  );
}
