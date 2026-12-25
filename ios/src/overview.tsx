// The beginner's overview of the whole Bible (sections that open and close), as the Android
// app's OverviewScreen. The sections are put together by tools/build-ios-data.mjs.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { load } from './data';
import { closeOverlay, openOverlay } from './nav';
import { info, showInReader } from './reader';
import { parseRef } from './refs';
import { readingFamily, settings } from './settings';
import { IconBack, IconNext } from './icons';

type Block =
  | ['p', string] | ['h', string]
  | ['item', string | null, string, string[]]
  | ['fact', string, string, string | null]
  | ['book', string, string, string];
interface Overview { title: string; sections: { title: string; blocks: Block[] }[]; notes: string[]; quiz: unknown[] }

/** Which sections are open; kept while the app is open, as on Android. */
const opened = new Set<number>();

export function OverviewPage() {
  const data = useSignal<Overview | null>(null);
  const tick = useSignal(0);
  useEffect(() => { load<Overview>('overview.json').then(o => { data.value = o; }); }, []);
  const o = data.value;
  const books = info.value?.books ?? [];
  const size = Math.max(14, settings.fontSize.value - 1);
  const body = { fontFamily: readingFamily(), fontSize: `${size}px`, lineHeight: 1.5 };
  void tick.value;

  const block = (b: Block) => {
    switch (b[0]) {
      case 'p': return <p style={body}>{b[1]}</p>;
      case 'h': return <div class="fact-label">{b[1]}</div>;
      case 'item': return (
        <div style={{ marginBottom: '10px' }}>
          {b[1] && <div><strong>{b[1]}</strong></div>}
          <div style={{ ...body, whiteSpace: 'pre-line' }}>{b[1] ? b[2] : `•  ${b[2]}`}</div>
          {b[3].length > 0 && (
            <div class="chips" style={{ marginTop: '6px' }}>
              {/* "The Gospels" names no single passage, so it is shown but cannot be opened. */}
              {b[3].map(ref => <button class="chip" disabled={!parseRef(ref, books)} onClick={() => openOverlay({ kind: 'passage', reference: ref })}>{ref}</button>)}
            </div>
          )}
        </div>
      );
      case 'fact': return (
        <div class="fact-row">
          <div class="fact-pair"><strong>{b[1]}</strong><span>{b[2]}</span></div>
          {b[3] && <div class="dim small">{b[3]}</div>}
        </div>
      );
      case 'book': {
        const book = books.find(x => x.code === b[1]);
        return (
          <button class="book-link" disabled={!book} onClick={() => book && showInReader(book.id, 1, null)}>
            <div><strong>{b[2]}</strong><div class="dim small">{b[3]}</div></div>
            <IconNext />
          </button>
        );
      }
    }
  };

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Bible overview</div>
      </div>
      <div class="body">
        {!o && <p class="loading">Loading…</p>}
        {o && (
          <>
            <h2 class="reading-title" style={{ fontFamily: readingFamily() }}>{o.title}</h2>
            {o.sections.map((s, i) => {
              const open = opened.has(i);
              return (
                <div class="fold">
                  <button class="fold-head" aria-expanded={open} onClick={() => { if (open) opened.delete(i); else opened.add(i); tick.value++; }}>
                    <span>{s.title}</span><span class="fold-arrow">{open ? '▴' : '▾'}</span>
                  </button>
                  {open && <div class="fold-body">{s.blocks.map(block)}</div>}
                </div>
              );
            })}
            {o.quiz.length > 0 && (
              <button class="btn filled wide" style={{ marginTop: '12px' }} onClick={() => openOverlay({ kind: 'quiz', bookId: null, chapter: 0 })}>
                Test yourself: {o.quiz.length} questions
              </button>
            )}
            {o.notes.map(n => <p class="note" style={{ fontStyle: 'italic' }}>{n}</p>)}
            <div style={{ height: '24px' }} />
          </>
        )}
      </div>
    </div>
  );
}
