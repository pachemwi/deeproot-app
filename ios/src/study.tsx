// Tapping a verse: the action sheet, the study page (words, cross-references, commentary,
// translations), a Hebrew or Greek word's meaning, and every verse that uses that word.
import { signal, useSignal } from '@preact/signals';
import { useEffect, useRef } from 'preact/hooks';
import {
  chapter as loadChapter, commentary, crossRefs, easyEnglishUrl, verseText, versesWithStrongs, words,
  strongs, type Comment, type Strongs, type VerseRef,
} from './data';
import { closeOverlay, openOverlay, overlays, replaceTopOverlay, type Overlay, type StudyTab } from './nav';
import { bookById, followReference, info, openChapter, placeLabel } from './reader';
import { FONTS, settings } from './settings';
import { bookmarkSet, highlights, HIGHLIGHTERS, HIGHLIGHTER_NAMES, memorySet, setHighlight, toggleBookmark, toggleMemoryVerse, verseKey } from './userdata';
import { copyText, shareText, toast } from './toast';
import { newJournalEntry } from './journal';
import { IconBack, IconClose, IconNext, IconPrev } from './icons';
import { onlineUrl } from './menus';
import { isDark } from './theme';

const readingFont = () => FONTS.find(f => f[0] === settings.readingFont.value)?.[2];

// ---- The sheet that rises when a verse is tapped ------------------------------------------

export function VerseSheet({ bookId, chapter, verse }: { bookId: number; chapter: number; verse: number }) {
  const text = useSignal('');
  const t = settings.translation.value;
  // Effects that use props list them as dependencies: signal effects only re-run for signals.
  useEffect(() => {
    let stale = false;
    verseText(t, bookId, chapter, verse).then(x => { if (!stale) text.value = x ?? ''; });
    return () => { stale = true; };
  }, [t, bookId, chapter, verse]);

  const label = placeLabel(bookId, chapter, verse);
  const key = verseKey(bookId, chapter, verse);
  const current = highlights.value[key];
  const marked = bookmarkSet.value.has(key);
  const memorising = memorySet.value.has(key);
  const share = `${text.value}\n${label} (${t})`;
  const dark = isDark.value;

  // Each action closes the sheet first, then does its work, so Back is never left pointing at it.
  const then = (action: () => void) => () => { closeOverlay(); setTimeout(action, 0); };

  return (
    <>
      <div class="scrim" onClick={closeOverlay} />
      <div class="sheet" role="dialog" aria-label={label}>
        <div class="grabber" />
        <h3 style={{ fontFamily: readingFont() }}>{label}</h3>
        <p class="sheet-text">{text.value}</p>
        <button class="btn filled wide" onClick={then(() => openOverlay({ kind: 'study', bookId, chapter, verse, tab: 'words' }))}>
          Study this verse
        </button>
        <button class="btn outlined wide" onClick={then(() => openOverlay({ kind: 'study', bookId, chapter, verse, tab: 'versions' }))}>
          Compare translations
        </button>

        <div class="section-label">Highlight</div>
        <div class="swatches">
          {HIGHLIGHTERS.map((pair, i) => (
            <button class={`swatch${current === i ? ' on' : ''}`} style={{ background: pair[dark ? 1 : 0] }}
              aria-label={`${HIGHLIGHTER_NAMES[i]} highlight`}
              onClick={() => { setHighlight(key, i); closeOverlay(); }} />
          ))}
          {current != null && (
            <button class="icon-btn" aria-label="Remove highlight" onClick={() => { setHighlight(key, null); closeOverlay(); }}>
              <IconClose />
            </button>
          )}
        </div>

        <hr />
        <button class="action" onClick={() => { toggleBookmark(key); closeOverlay(); }}>
          <span class="action-icon">★</span>{marked ? 'Remove bookmark' : 'Bookmark this verse'}
        </button>
        <button class="action" onClick={() => {
          const adding = toggleMemoryVerse(key);
          closeOverlay();
          toast(adding ? 'Added. Practise it under Study, Memory verses' : 'Removed from memory verses');
        }}>
          <span class="action-icon">♥</span>{memorising ? 'Remove from memory verses' : 'Add to memory verses'}
        </button>
        <button class="action" onClick={then(() => newJournalEntry(bookId, chapter, verse))}>
          <span class="action-icon">✎</span>Write a journal note
        </button>
        <button class="action" onClick={then(() => copyText(share, label))}>
          <span class="action-icon">⧉</span>Copy
        </button>
        <button class="action" onClick={then(() => shareText(share, label))}>
          <span class="action-icon">↗</span>Share
        </button>
      </div>
    </>
  );
}

// ---- The study page -----------------------------------------------------------------------

const STUDY_TABS: [StudyTab, string][] = [
  ['words', 'Words'], ['xref', 'Cross-references'], ['commentary', 'Commentary'], ['versions', 'Versions'],
];

interface StudyData {
  key: string;
  text: string;
  words: { english: string; entry: Strongs }[];
  refs: { label: string; ref: VerseRef }[];
  comments: { name: string; entry: Comment }[];
  versions: { code: string; name: string; text: string }[];
  easyEnglish: string | null;
}

/** "Romans 8:28" or "Romans 8:28–30" or "Romans 8:28–9:2". */
function refLabel(bookId: number, chapter: number, verse: number, endChapter?: number, endVerse?: number) {
  const name = bookById(bookId)?.name ?? '';
  let label = `${name} ${chapter}:${verse}`;
  if (endChapter && endVerse) label += '–' + (endChapter === chapter ? `${endVerse}` : `${endChapter}:${endVerse}`);
  return label;
}

/** Which translation the cross-references are shown in; starts as the reading translation. */
const crossRefTranslation = signal<string | null>(null);

export function StudyPage({ bookId, chapter, verse, tab }: { bookId: number; chapter: number; verse: number; tab: StudyTab }) {
  const data = useSignal<StudyData | null>(null);
  const word = useSignal<Strongs | null>(null);
  const chapterVerses = useSignal<number[]>([]);
  const body = useRef<HTMLDivElement>(null);
  const t = settings.translation.value;
  const refT = crossRefTranslation.value ?? t;
  const key = `${t}/${refT}/${bookId}/${chapter}/${verse}`;
  const size = Math.max(14, settings.fontSize.value - 1);
  const fontStyle = { fontFamily: readingFont(), fontSize: `${size}px`, lineHeight: 1.5 };

  const m0 = info.value;
  useEffect(() => {
    let stale = false;
    (async () => {
      const m = m0;
      if (!m) return;
      const [text, w, refs, comments, versions, ee, verses] = await Promise.all([
        verseText(t, bookId, chapter, verse),
        words(bookId, chapter, verse),
        crossRefs(bookId, chapter, verse).then(list => Promise.all(list.map(async r => {
          const text = await verseText(refT, r.bookId, r.chapter, r.verse);
          return text == null ? null : { label: refLabel(r.bookId, r.chapter, r.verse, r.endChapter, r.endVerse), ref: { bookId: r.bookId, chapter: r.chapter, verse: r.verse, text } };
        }))),
        Promise.all(m.commentaries.map(async ([code, name]) => {
          const entry = await commentary(code, bookId, chapter, verse);
          return entry ? { name, entry } : null;
        })),
        Promise.all(m.translations.map(async ([code, name]) => {
          const text = await verseText(code, bookId, chapter, verse);
          return text == null ? null : { code, name, text };
        })),
        easyEnglishUrl(bookId, chapter),
        loadChapter(t, bookId, chapter).then(v => v.map(x => x.v)),
      ]);
      if (stale) return;
      chapterVerses.value = verses;
      data.value = {
        key, text: text ?? '', words: w,
        refs: refs.filter(Boolean) as StudyData['refs'],
        comments: comments.filter(Boolean) as StudyData['comments'],
        versions: versions.filter(Boolean) as StudyData['versions'],
        easyEnglish: ee,
      };
      if (body.current) body.current.scrollTop = 0;
    })();
    return () => { stale = true; };
  }, [key, m0]);

  const set = (patch: Partial<Extract<Overlay, { kind: 'study' }>>) =>
    replaceTopOverlay({ kind: 'study', bookId, chapter, verse, tab, ...patch });

  // Previous and Next: through the verses, then on into the neighbouring chapter or book.
  const m = info.value;
  const book = bookById(bookId);
  const index = chapterVerses.value.indexOf(verse);
  const hasPrevChapter = chapter > 1 || bookId > 1;
  const hasNextChapter = (book && chapter < book.chapters) || bookId < 66;
  const prevKind = index > 0 ? 'verse' : index === 0 && hasPrevChapter ? 'chapter' : null;
  const nextKind = index >= 0 && index < chapterVerses.value.length - 1 ? 'verse'
    : index >= 0 && hasNextChapter ? 'chapter' : null;

  const step = async (direction: 1 | -1) => {
    if (!m || !book) return;
    const kind = direction > 0 ? nextKind : prevKind;
    if (kind === 'verse') {
      const v = chapterVerses.value[index + direction];
      openChapter(bookId, chapter, v, false); // the reader follows, so Back lands on this verse
      set({ verse: v });
      return;
    }
    if (kind !== 'chapter') return;
    if (direction > 0) {
      const [b, c] = chapter < book.chapters ? [bookId, chapter + 1] : [bookId + 1, 1];
      openChapter(b, c, 1, false);
      set({ bookId: b, chapter: c, verse: 1 });
    } else {
      const [b, c] = chapter > 1 ? [bookId, chapter - 1] : [bookId - 1, m.books[bookId - 2].chapters];
      const last = (await loadChapter(t, b, c)).at(-1)?.v ?? 1;
      openChapter(b, c, last, false);
      set({ bookId: b, chapter: c, verse: last });
    }
  };

  const d = data.value?.key === key ? data.value : null;
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{placeLabel(bookId, chapter, verse)}</div>
      </div>
      <div class="body" ref={body}>
        {!d && <p class="loading">Loading…</p>}
        {d && (
          <>
            <div class="verse-card" style={fontStyle}>{d.text}</div>
            <div class="chips" style={{ margin: '10px 0' }}>
              {STUDY_TABS.map(([k, label]) => (
                <button class={`chip${tab === k ? ' on' : ''}`} onClick={() => set({ tab: k })}>{label}</button>
              ))}
            </div>

            {tab === 'words' && (
              <>
                <p class="note">{d.words.length
                  ? 'The Hebrew or Greek word behind each part of the King James wording. Tap one for its meaning.'
                  : 'No original-language words are recorded for this verse.'}</p>
                {d.words.map(({ english, entry }) => (
                  <button class="row" onClick={() => { word.value = entry; }}>
                    <div class="row-head"><strong>{english}</strong><span class="tag">{entry.id}</span></div>
                    <div class="accent">{entry.lemma}  {entry.translit}</div>
                    <div class="dim clamp2">{entry.def}</div>
                  </button>
                ))}
              </>
            )}

            {tab === 'xref' && (
              <>
                {d.refs.length > 0 && (
                  <div class="chips" style={{ alignItems: 'center', marginBottom: '6px' }}>
                    <span class="dim" style={{ fontSize: '14px' }}>Show in</span>
                    {m?.translations.map(([code]) => (
                      <button class={`chip${refT === code ? ' on' : ''}`} onClick={() => { crossRefTranslation.value = code; }}>{code}</button>
                    ))}
                  </div>
                )}
                {!d.refs.length && <p class="note">No cross-references are recorded for this verse.</p>}
                {d.refs.map(({ label, ref }) => (
                  <button class="row" onClick={() => followReference(ref.bookId, ref.chapter, ref.verse)}>
                    <div class="accent"><strong>{label}</strong></div>
                    <div style={{ fontFamily: readingFont() }}>{ref.text}</div>
                  </button>
                ))}
              </>
            )}

            {tab === 'commentary' && (
              <>
                {d.easyEnglish && (
                  <a class="link-card" href={d.easyEnglish} target="_blank" rel="noopener">
                    <div><strong>EasyEnglish commentary</strong>
                      <div class="small">Simple English. Opens easyenglish.bible; needs internet.</div></div>
                    <IconNext />
                  </a>
                )}
                {!d.comments.length && <p class="note">No commentary is stored in the app for this verse.</p>}
                {d.comments.map(({ name, entry }) => (
                  <div class="comment">
                    <h4>{name}</h4>
                    <div class="accent small">{entry.fromVerse === entry.toVerse ? `On verse ${entry.fromVerse}` : `On verses ${entry.fromVerse}–${entry.toVerse}`}</div>
                    <div class="comment-text" style={fontStyle}>{entry.text}</div>
                  </div>
                ))}
              </>
            )}

            {tab === 'versions' && (
              <>
                <p class="note">This verse in each translation in the app.</p>
                {d.versions.map(v => (
                  <div class="row static">
                    <div class="accent"><strong>{v.code}  ·  {v.name}</strong></div>
                    <div style={fontStyle}>{v.text}</div>
                  </div>
                ))}
                {book && (
                  <div style={{ padding: '12px 0' }}>
                    <strong>Other translations online</strong>
                    <div class="small dim" style={{ margin: '2px 0 8px' }}>Opens the verse on BibleGateway or YouVersion. Needs internet.</div>
                    <div class="chips">
                      {['NIV', 'NLT', 'MSG', 'TPT', 'ILL15', 'NRSVUE', 'AMPC', 'NKJV'].map(code => (
                        <a class="chip" href={onlineUrl(code, book, chapter, verse)} target="_blank" rel="noopener" style={{ textDecoration: 'none' }}>{code}</a>
                      ))}
                    </div>
                  </div>
                )}
              </>
            )}
          </>
        )}
      </div>
      <div class="bottom-bar">
        <button class="btn outlined" disabled={!prevKind} onClick={() => step(-1)}>
          <IconPrev /> {prevKind === 'chapter' ? 'Previous chapter' : 'Previous verse'}
        </button>
        <button class="btn outlined" disabled={!nextKind} onClick={() => step(1)}>
          {nextKind === 'chapter' ? 'Next chapter' : 'Next verse'} <IconNext />
        </button>
      </div>
      {word.value && <WordSheet entry={word.value} onClose={() => { word.value = null; }} />}
    </div>
  );
}

// ---- A Hebrew or Greek word ---------------------------------------------------------------

function Fact({ label, text }: { label: string; text: string }) {
  if (!text.trim()) return null;
  return (<><div class="fact-label">{label}</div><div style={{ fontFamily: readingFont() }}>{text}</div></>);
}

function WordSheet({ entry, onClose }: { entry: Strongs; onClose: () => void }) {
  return (
    <>
      <div class="scrim" onClick={onClose} />
      <div class="sheet" role="dialog" aria-label={`${entry.language} word ${entry.id}`}>
        <div class="grabber" />
        <div class="lemma">{entry.lemma}</div>
        <div class="translit">{[entry.translit, entry.pron].filter(x => x.trim()).join('  ·  ')}</div>
        <div class="accent small">{entry.language}  ·  Strong's {entry.id}</div>
        <Fact label="Meaning" text={entry.def} />
        <Fact label="Origin" text={entry.deriv} />
        <Fact label="Translated in the King James Version as" text={entry.kjv} />
        <button class="btn filled wide" style={{ marginTop: '20px' }}
          onClick={() => { onClose(); openOverlay({ kind: 'wordVerses', id: entry.id }); }}>
          Find every verse with this word
        </button>
      </div>
    </>
  );
}

export function WordVersesPage({ id }: { id: string }) {
  const result = useSignal<{ total: number; hits: VerseRef[] } | null>(null);
  const entry = useSignal<Strongs | null>(null);
  const t = settings.translation.value;
  useEffect(() => {
    let stale = false;
    result.value = null;
    strongs(id).then(e => { if (!stale) entry.value = e; });
    versesWithStrongs(t, id).then(r => { if (!stale) result.value = r; });
    return () => { stale = true; };
  }, [id, t]);
  const r = result.value;
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{entry.value ? `${entry.value.lemma} (${id})` : id}</div>
      </div>
      <div class="body">
        {!r && <p class="loading">Searching the whole Bible…</p>}
        {r && <p class="note">{r.total === 1 ? '1 verse' : `${r.total.toLocaleString()} verses`}
          {r.total > r.hits.length ? `; the first ${r.hits.length} are shown.` : '.'}</p>}
        {r?.hits.map(h => (
          <button class="row" onClick={() => followReference(h.bookId, h.chapter, h.verse)}>
            <div class="accent"><strong>{placeLabel(h.bookId, h.chapter, h.verse)}</strong></div>
            <div style={{ fontFamily: readingFont() }}>{h.text}</div>
          </button>
        ))}
      </div>
    </div>
  );
}

