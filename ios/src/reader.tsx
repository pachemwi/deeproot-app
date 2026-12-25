// The Bible tab: the chapter being read, with the book name, Aa and translation at the top.
import { signal, useComputed, useSignal, useSignalEffect } from '@preact/signals';
import { useEffect, useRef } from 'preact/hooks';
import { chapter as loadChapter, headings as loadHeadings, meta, type Book, type Meta, type Verse } from './data';
import { addRecent, FONTS, settings } from './settings';
import { closeAllOverlays, openOverlay, overlays, tab } from './nav';
import { bookmarkSet, highlights, HIGHLIGHTERS, readingFromPlan, verseKey } from './userdata';
import { returnToPlan } from './plans';
import { isDark } from './theme';
import { IconBack, IconClose, IconDropDown, IconInfo, IconNext, IconPlay, IconPrev, IconQuiz, IconSearch } from './icons';
import { AudioBar, audio, hasRecording, listen } from './audio';
import { chapterNotes, chapterQuiz, quizDetail, type ChapterNotes, type Quiz } from './notes';
import { PreferencesMenu, TranslationMenu } from './menus';

export const info = signal<Meta | null>(null);
meta().then(m => { info.value = m; });

/** A verse to outline and scroll to after opening a chapter at that verse. */
export const focusVerse = signal<number | null>(null);

export function bookById(id: number): Book | undefined {
  return info.value?.books.find(b => b.id === id);
}

/** "John 3:16", "Psalms 23", or "Jude" for a one-chapter book read whole. */
export function placeLabel(bookId: number, chapter: number, verse: number | null): string {
  const book = bookById(bookId);
  if (!book) return '';
  if (book.chapters === 1) return verse ? `${book.name} ${verse}` : book.name;
  return verse ? `${book.name} ${chapter}:${verse}` : `${book.name} ${chapter}`;
}

/**
 * Opens a chapter, at [verse] if one is given. [remember] adds it to the recent list:
 * true when the reader chose it, false for page turns with Next and Previous.
 */
export function openChapter(bookId: number, chapter: number, verse: number | null = null, remember = true) {
  settings.place.value = { bookId, chapter };
  focusVerse.value = verse;
  if (remember) addRecent({ bookId, chapter, verse });
}

/** Where the reader was before following a cross-reference, so they can go back. */
export const returnPlace = signal<{ bookId: number; chapter: number; verse: number | null; label: string } | null>(null);

/**
 * Follows a reference away from the passage being read, remembering that passage so the reader
 * can go back. Following several references in a row keeps the first one, as on Android.
 */
export function followReference(bookId: number, chapter: number, verse: number | null) {
  const from = settings.place.value;
  if (!returnPlace.value && (from.bookId !== bookId || from.chapter !== chapter)) {
    // The verse being studied or acted on, if any, is the one to come back to.
    const top = [...overlays.value].reverse().find(o => o.kind === 'study' || o.kind === 'verse');
    const fromVerse = top && 'verse' in top && top.bookId === from.bookId && top.chapter === from.chapter ? top.verse : null;
    returnPlace.value = { ...from, verse: fromVerse, label: placeLabel(from.bookId, from.chapter, fromVerse) };
  }
  closeAllOverlays();
  tab.value = 'bible';
  openChapter(bookId, chapter, verse);
}

/** Opens a passage in the Bible tab from a study page (no "Back to" bar), as Android's showInReader. */
export function showInReader(bookId: number, chapter: number, verse: number | null) {
  returnPlace.value = null;
  readingFromPlan.value = null;
  closeAllOverlays();
  tab.value = 'bible';
  openChapter(bookId, chapter, verse);
}

export function returnToPlace() {
  const p = returnPlace.value;
  if (!p) return;
  returnPlace.value = null;
  openChapter(p.bookId, p.chapter, p.verse, false);
}

function VerseText({ verse, red }: { verse: Verse; red: boolean }) {
  if (!red || !verse.red.length) return <>{verse.text}</>;
  const parts = [];
  let at = 0;
  for (const [from, to] of verse.red) {
    if (from > at) parts.push(verse.text.slice(at, from));
    parts.push(<span class="red">{verse.text.slice(from, to)}</span>);
    at = to;
  }
  parts.push(verse.text.slice(at));
  return <>{parts}</>;
}

export function Reader() {
  const verses = useSignal<Verse[] | null>(null);
  /** Which chapter and translation [verses] holds, so the old chapter is never outlined. */
  const loaded = useSignal('');
  const titles = useSignal<Map<number, string>>(new Map());
  const error = useSignal('');
  const menu = useSignal<'none' | 'prefs' | 'translation'>('none');
  const scroller = useRef<HTMLDivElement>(null);
  /** The chapter's study notes and quiz, found separately so that reading never waits for them. */
  const extras = useSignal<{ key: string; notes: ChapterNotes | null; quiz: Quiz | null } | null>(null);

  const place = settings.place.value;
  const current = loaded.value === `${settings.translation.value}/${place.bookId}/${place.chapter}`;
  const book = bookById(place.bookId);
  const fontFamily = FONTS.find(f => f[0] === settings.readingFont.value)?.[2];

  useSignalEffect(() => {
    const { bookId, chapter } = settings.place.value;
    let stale = false;
    Promise.all([chapterNotes(bookId, chapter), chapterQuiz(bookId, chapter).catch(() => null)]).then(([notes, quiz]) => {
      if (!stale) extras.value = { key: `${bookId}/${chapter}`, notes, quiz };
    });
    return () => { stale = true; };
  });

  // Load the chapter whenever the place or translation changes.
  useSignalEffect(() => {
    const { bookId, chapter } = settings.place.value;
    const t = settings.translation.value;
    let stale = false;
    error.value = '';
    Promise.all([loadChapter(t, bookId, chapter), loadHeadings(bookId, chapter)]).then(
      ([v, h]) => { if (!stale) { titles.value = h; loaded.value = `${t}/${bookId}/${chapter}`; verses.value = v; } },
      e => { if (!stale) error.value = `This chapter could not be loaded. ${e instanceof Error ? e.message : ''}`; },
    );
    return () => { stale = true; };
  });

  // After a new chapter appears, or a verse is chosen: go to that verse, or to the top. This
  // waits until no page covers the reader, because Safari may not redraw a scroll made while
  // the reader was hidden. It happens once per chapter or verse, so closing a page keeps your place.
  const covered = overlays.value.some(o => o.kind !== 'verse');
  const pending = useRef(false);
  useEffect(() => { pending.current = true; }, [verses.value]);
  useEffect(() => { if (focusVerse.value != null) pending.current = true; }, [focusVerse.value]);
  useEffect(() => {
    const el = scroller.current;
    if (!el || !verses.value || !current || covered || !pending.current) return;
    pending.current = false;
    const v = focusVerse.value;
    const go = () => {
      const target = v ? el.querySelector<HTMLElement>(`[data-v="${v}"]`) : null;
      if (target) target.scrollIntoView({ block: 'center' });
      else el.scrollTop = 0;
    };
    go();
    requestAnimationFrame(go);
    if (v) setTimeout(() => { if (focusVerse.value === v) focusVerse.value = null; }, 2500);
  }, [verses.value, focusVerse.value, current, covered]);

  const neighbour = useComputed(() => {
    const m = info.value;
    const { bookId, chapter } = settings.place.value;
    const b = m?.books.find(x => x.id === bookId);
    if (!m || !b) return { prev: null, next: null };
    const prev = chapter > 1 ? { bookId, chapter: chapter - 1 }
      : bookId > 1 ? { bookId: bookId - 1, chapter: m.books[bookId - 2].chapters } : null;
    const next = chapter < b.chapters ? { bookId, chapter: chapter + 1 }
      : bookId < 66 ? { bookId: bookId + 1, chapter: 1 } : null;
    return { prev, next };
  });
  const { prev, next } = neighbour.value;
  const marks = (v: number) => {
    const colour = highlights.value[verseKey(place.bookId, place.chapter, v)];
    return colour == null ? undefined : { background: HIGHLIGHTERS[colour]?.[isDark.value ? 1 : 0] };
  };
  const back = returnPlace.value;
  const ex = extras.value?.key === `${place.bookId}/${place.chapter}` ? extras.value : null;
  const openNotes = () => openOverlay({ kind: 'notes', bookId: place.bookId, chapter: place.chapter });
  const NotesButton = () => (
    <button class="big-button" onClick={openNotes}>
      <IconInfo />
      <div><strong>Summary, themes and background</strong><span>Tap to read about this chapter</span></div>
      <IconNext />
    </button>
  );

  return (
    <div class="screen" ref={scroller}>
      <div class="topbar">
        <button class="title" onClick={() => openOverlay({ kind: 'picker' })} aria-label="Choose book and chapter">
          <span>{book ? `${book.name} ${place.chapter}` : ''}</span>
          <IconDropDown />
        </button>
        <button class="icon-btn" aria-label="Search the Bible" onClick={() => openOverlay({ kind: 'search', query: '' })}><IconSearch /></button>
        <button class="text-btn big" onClick={() => { menu.value = 'prefs'; }}>Aa</button>
        <button class="text-btn" onClick={() => { menu.value = 'translation'; }}>{settings.translation.value}</button>
      </div>

      <article class="chapter" style={{ fontFamily, fontSize: `${settings.fontSize.value}px`, lineHeight: 1.6 }}>
        <h1>{book ? (book.chapters === 1 ? book.name : `${book.name} ${place.chapter}`) : ''}</h1>
        {ex?.notes && (
          <div class="chapter-notes">
            <div class="notes-title">{ex.notes.title}</div>
            <NotesButton />
          </div>
        )}
        {error.value && <p class="error">{error.value}</p>}
        {!current && !error.value && <p class="loading">Loading…</p>}
        {current && verses.value?.map(v => (
          <>
            {settings.sectionTitles.value && titles.value.get(v.v) && <h2>{titles.value.get(v.v)}</h2>}
            <p class={`verse${focusVerse.value === v.v ? ' focus' : ''}`} data-v={v.v}
              style={marks(v.v)} role="button" tabIndex={0}
              onClick={() => openOverlay({ kind: 'verse', bookId: place.bookId, chapter: place.chapter, verse: v.v })}>
              <sup>{v.v}</sup><VerseText verse={v} red={settings.redLetters.value} />
              {bookmarkSet.value.has(verseKey(place.bookId, place.chapter, v.v)) && <span class="star" aria-label="Bookmarked"> ★</span>}
            </p>
          </>
        ))}
        {current && ex?.quiz && (
          <button class="big-button after" onClick={() => openOverlay({ kind: 'quiz', bookId: place.bookId, chapter: place.chapter })}>
            <IconQuiz />
            <div><strong>Chapter quiz</strong><span>{quizDetail(place.bookId, place.chapter, ex.quiz.pass)}</span></div>
            <IconNext />
          </button>
        )}
        {current && ex && !ex.quiz && ex.notes && <div class="after"><NotesButton /></div>}
        {current && readingFromPlan.value && (
          <button class="btn filled wide" style={{ marginTop: '16px' }} onClick={returnToPlan}><IconBack /> Back to reading plan</button>
        )}
        {verses.value && (
          <div class="nav-row">
            <button class="btn outlined" disabled={!prev} onClick={() => prev && openChapter(prev.bookId, prev.chapter, null, false)}>
              <IconPrev /> Previous
            </button>
            <button class="btn outlined" disabled={!next} onClick={() => next && openChapter(next.bookId, next.chapter, null, false)}>
              Next <IconNext />
            </button>
          </div>
        )}
      </article>

      {current && hasRecording(place.bookId) && !audio.value.active && !back && (
        <button class="fab" aria-label="Listen to this chapter, read by a human voice" onClick={() => listen(place.bookId, place.chapter)}>
          <IconPlay />
        </button>
      )}
      <AudioBar />
      {back && (
        <div class="return-bar">
          <button class="return-main" onClick={returnToPlace}><IconBack /><span>Back to {back.label}</span></button>
          <button class="icon-btn" aria-label="Stay here" onClick={() => { returnPlace.value = null; }}><IconClose /></button>
        </div>
      )}
      {menu.value === 'prefs' && <PreferencesMenu onClose={() => { menu.value = 'none'; }} />}
      {menu.value === 'translation' && book && (
        <TranslationMenu book={book} chapter={place.chapter} onClose={() => { menu.value = 'none'; }} />
      )}
    </div>
  );
}
