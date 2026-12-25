// "What does the Bible say about…" (Nave's Topical Bible and OpenBible key verses) and Easton's
// Bible Dictionary, as the Android app's TopicsScreen and DictionaryScreen.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { load, unpackRefs, verseText, type CrossRef } from './data';
import { closeOverlay, openOverlay, replaceTopOverlay } from './nav';
import { bookById, showInReader } from './reader';
import { readingFamily, settings } from './settings';
import { IconBack, IconClose, IconSearch } from './icons';

// ---- Data -----------------------------------------------------------------------------------

/** [id, name, number of passages] */
export type TopicSummary = [number, string, number];
/** [topic, source, heading, packed refs, see also] */
type TopicItem = [number, string, string | null, string, string | null];
interface TopicData { topics: TopicSummary[]; items: TopicItem[] }

const topicData = () => load<TopicData>('topics.json');

/** Topics whose names start with the query, then those containing it (200 at most). */
export async function findTopics(query: string, limit = 200): Promise<TopicSummary[]> {
  const { topics } = await topicData();
  const q = query.trim().toLowerCase();
  if (!q) return topics.slice(0, limit);
  const starting = topics.filter(t => t[1].toLowerCase().startsWith(q));
  if (starting.length >= limit) return starting.slice(0, limit);
  return [...starting, ...topics.filter(t => !t[1].toLowerCase().startsWith(q) && t[1].toLowerCase().includes(q))].slice(0, limit);
}

export async function topicNamed(name: string): Promise<TopicSummary | null> {
  const { topics } = await topicData();
  const n = name.trim().toLowerCase();
  return topics.find(t => t[1].toLowerCase() === n) ?? null;
}

function refLabel(r: CrossRef): string | null {
  const book = bookById(r.bookId);
  if (!book) return null;
  let label = `${book.name} ${r.chapter}:${r.verse}`;
  if (r.endChapter && r.endVerse) label += '-' + (r.endChapter === r.chapter ? r.endVerse : `${r.endChapter}:${r.endVerse}`);
  return label;
}

// ---- The topic list ---------------------------------------------------------------------------

function SearchField({ value, placeholder, onInput }: { value: string; placeholder: string; onInput: (v: string) => void }) {
  return (
    <div class="search-field">
      <IconSearch />
      <input type="search" value={value} placeholder={placeholder} enterKeyHint="search"
        onInput={e => onInput((e.target as HTMLInputElement).value)} />
      {value && <button class="icon-btn" aria-label="Clear" onClick={() => onInput('')}><IconClose /></button>}
    </div>
  );
}

export function TopicsPage() {
  const query = useSignal('');
  const list = useSignal<TopicSummary[] | null>(null);
  useEffect(() => {
    let stale = false;
    findTopics(query.value).then(found => { if (!stale) list.value = found; });
    return () => { stale = true; };
  }, [query.value]);
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">What does the Bible say about…</div>
      </div>
      <div class="body">
        <SearchField value={query.value} placeholder="What does the Bible say about…" onInput={v => { query.value = v; }} />
        {list.value === null && <p class="loading">Loading…</p>}
        {list.value?.length === 0 && <p class="note">No topic matches these letters. Try a shorter or different word.</p>}
        {list.value?.map(([id, name, n]) => (
          <button class="row" onClick={() => openOverlay({ kind: 'topic', id })}>
            <div class="row-head"><strong>{name}</strong><span class="dim small">{n === 1 ? '1 passage' : `${n} passages`}</span></div>
          </button>
        ))}
      </div>
    </div>
  );
}

// ---- One topic -------------------------------------------------------------------------------

interface OutlineLine { heading: string | null; refs: [string, CrossRef][]; see: TopicSummary | null }
interface TopicDetail { name: string; keyVerses: { label: string; ref: CrossRef; text: string }[]; outline: OutlineLine[] }

async function topicDetail(id: number, translation: string): Promise<TopicDetail | null> {
  const { topics, items } = await topicData();
  const topic = topics.find(t => t[0] === id);
  if (!topic) return null;
  const mine = items.filter(i => i[0] === id);
  const keyVerses: TopicDetail['keyVerses'] = [];
  for (const ref of mine.filter(i => i[1] === 'OB').flatMap(i => unpackRefs(i[3]))) {
    const label = refLabel(ref);
    const text = await verseText(translation, ref.bookId, ref.chapter, ref.verse);
    if (label && text != null) keyVerses.push({ label, ref, text });
  }
  const outline: OutlineLine[] = [];
  for (const i of mine.filter(i => i[1] !== 'OB')) {
    outline.push({
      heading: i[4] ? null : i[2],
      refs: unpackRefs(i[3]).flatMap(r => { const l = refLabel(r); return l ? [[l, r] as [string, CrossRef]] : []; }),
      see: i[4] ? await topicNamed(i[4]) : null,
    });
  }
  return { name: topic[1], keyVerses, outline };
}

const REFS_SHOWN = 12;

function OutlineRow({ line }: { line: OutlineLine }) {
  const all = useSignal(false);
  if (line.see) {
    const [id, name] = line.see;
    return <button class="row" onClick={() => openOverlay({ kind: 'topic', id })}><span class="accent">See also: {name}</span></button>;
  }
  if (!line.heading && !line.refs.length) return null;
  const shown = all.value ? line.refs : line.refs.slice(0, REFS_SHOWN);
  return (
    <div class="row static">
      {line.heading && <div style={{ fontWeight: line.refs.length ? 400 : 700 }}>{line.heading}</div>}
      {line.refs.length > 0 && (
        <div class="chips" style={{ marginTop: '6px' }}>
          {shown.map(([label, r]) => <button class="chip small-chip" onClick={() => showInReader(r.bookId, r.chapter, r.verse)}>{label}</button>)}
        </div>
      )}
      {line.refs.length > REFS_SHOWN && !all.value && (
        <button class="text-btn" onClick={() => { all.value = true; }}>Show all {line.refs.length} references</button>
      )}
    </div>
  );
}

export function TopicPage({ id }: { id: number }) {
  const detail = useSignal<TopicDetail | null | undefined>(undefined);
  const tab = useSignal<0 | 1>(0);
  const t = settings.translation.value;
  useEffect(() => {
    let stale = false;
    detail.value = undefined;
    topicDetail(id, t).then(d => {
      if (stale) return;
      detail.value = d;
      tab.value = d && d.keyVerses.length ? 0 : 1;
    });
    return () => { stale = true; };
  }, [id, t]);
  const d = detail.value;
  const hasBoth = !!d && d.keyVerses.length > 0 && d.outline.length > 0;
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{d?.name ?? 'Topic'}</div>
      </div>
      <div class="body">
        {d === undefined && <p class="loading">Loading…</p>}
        {d === null && <p class="note">This topic could not be found.</p>}
        {d && hasBoth && (
          <div class="chips" style={{ marginBottom: '8px' }}>
            <button class={`chip${tab.value === 0 ? ' on' : ''}`} onClick={() => { tab.value = 0; }}>Key verses</button>
            <button class={`chip${tab.value === 1 ? ' on' : ''}`} onClick={() => { tab.value = 1; }}>Full outline</button>
          </div>
        )}
        {d && tab.value === 0 && d.keyVerses.map(({ label, ref, text }) => (
          <button class="row" onClick={() => showInReader(ref.bookId, ref.chapter, ref.verse)}>
            <div class="accent"><strong>{label}</strong></div>
            <div style={{ fontFamily: readingFamily() }}>{text}</div>
          </button>
        ))}
        {d && tab.value === 1 && (
          <>
            <p class="note">From Nave's Topical Bible. Tap a reference to read it.</p>
            {d.outline.map(line => <OutlineRow line={line} />)}
          </>
        )}
      </div>
    </div>
  );
}

// ---- The Bible dictionary ------------------------------------------------------------------------

const dictionary = () => load<[string, string][]>('dictionary.json');

export function DictionaryPage({ query }: { query: string }) {
  const terms = useSignal<string[] | null>(null);
  useEffect(() => {
    let stale = false;
    const q = query.trim().toLowerCase();
    dictionary().then(all => {
      if (!stale) terms.value = all.filter(([term]) => term.toLowerCase().startsWith(q)).slice(0, 200).map(([term]) => term);
    });
    return () => { stale = true; };
  }, [query]);
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Bible dictionary</div>
      </div>
      <div class="body">
        <SearchField value={query} placeholder="Type a name, place or word"
          onInput={v => replaceTopOverlay({ kind: 'dictionary', query: v })} />
        {terms.value === null && <p class="loading">Loading…</p>}
        {terms.value?.length === 0 && <p class="note">Nothing in the dictionary starts with these letters.</p>}
        {terms.value?.map(term => <button class="row" onClick={() => openOverlay({ kind: 'article', term })}>{term}</button>)}
      </div>
    </div>
  );
}

export function ArticlePage({ term }: { term: string }) {
  const text = useSignal<string | null | undefined>(undefined);
  useEffect(() => {
    let stale = false;
    dictionary().then(all => { if (!stale) text.value = all.find(([t]) => t === term)?.[1] ?? null; });
    return () => { stale = true; };
  }, [term]);
  const size = Math.max(14, settings.fontSize.value - 1);
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{term}</div>
      </div>
      <div class="body">
        {text.value === undefined && <p class="loading">Loading…</p>}
        {text.value === null && <p class="note">This entry could not be found.</p>}
        {text.value && (
          <div class="passage-text" style={{ fontFamily: readingFamily(), fontSize: `${size}px`, lineHeight: 1.5, paddingBottom: '32px' }}>{text.value}</div>
        )}
      </div>
    </div>
  );
}

