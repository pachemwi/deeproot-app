// Choosing a passage: book, then chapter, then verse; with the recently opened list on top.
import { useSignal } from '@preact/signals';
import type { Book } from './data';
import { clearRecent, settings } from './settings';
import { closeOverlay } from './nav';
import { info, openChapter, placeLabel } from './reader';
import { IconBack } from './icons';

export function Picker() {
  const books = info.value?.books ?? [];
  const current = settings.place.value;
  const currentBook = books.find(b => b.id === current.bookId);
  const showOld = useSignal(currentBook ? currentBook.testament === 'OT' : true);
  const book = useSignal<Book | null>(null);
  const chapter = useSignal<number | null>(null);

  const go = (bookId: number, ch: number, verse: number | null) => {
    openChapter(bookId, ch, verse);
    closeOverlay();
  };

  const pickBook = (b: Book) => {
    book.value = b;
    chapter.value = b.chapters === 1 ? 1 : null; // one-chapter books go straight to verses
  };

  const back = () => {
    if (chapter.value != null && book.value && book.value.chapters > 1) chapter.value = null;
    else if (book.value) { book.value = null; chapter.value = null; }
    else closeOverlay();
  };

  let title = 'Choose a book';
  let body;
  if (book.value && chapter.value != null) {
    const b = book.value, ch = chapter.value;
    const count = info.value?.verseCounts[b.id]?.[ch - 1] ?? 0;
    title = b.chapters === 1 ? b.name : `${b.name} ${ch}`;
    body = (
      <>
        <div style={{ margin: '12px 0 4px' }}>
          <button class="btn tonal" onClick={() => go(b.id, ch, null)}>Read the whole chapter</button>
        </div>
        <div class="section-label">Or choose a verse</div>
        <div class="grid">
          {Array.from({ length: count }, (_, i) => (
            <button onClick={() => go(b.id, ch, i + 1)}>{i + 1}</button>
          ))}
        </div>
      </>
    );
  } else if (book.value) {
    const b = book.value;
    title = b.name;
    body = (
      <>
        <div class="section-label">Chapter</div>
        <div class="grid">
          {Array.from({ length: b.chapters }, (_, i) => (
            <button class={b.id === current.bookId && i + 1 === current.chapter ? 'current' : ''}
              onClick={() => { chapter.value = i + 1; }}>{i + 1}</button>
          ))}
        </div>
      </>
    );
  } else {
    const recent = settings.recent.value;
    body = (
      <>
        {recent.length > 0 && (
          <>
            <div class="section-label">
              <span>Recently opened</span>
              <button class="text-btn" onClick={clearRecent}>Clear</button>
            </div>
            <div class="chips">
              {recent.map(p => (
                <button class="chip" onClick={() => go(p.bookId, p.chapter, p.verse)}>
                  {placeLabel(p.bookId, p.chapter, p.verse)}
                </button>
              ))}
            </div>
          </>
        )}
        <div class="chips" style={{ margin: '18px 0 6px' }}>
          <button class={`chip${showOld.value ? ' on' : ''}`} onClick={() => { showOld.value = true; }}>Old Testament</button>
          <button class={`chip${!showOld.value ? ' on' : ''}`} onClick={() => { showOld.value = false; }}>New Testament</button>
        </div>
        <div class="book-list">
          {books.filter(b => (b.testament === 'OT') === showOld.value).map(b => (
            <button class={b.id === current.bookId ? 'current' : ''} onClick={() => pickBook(b)}>{b.name}</button>
          ))}
        </div>
      </>
    );
  }

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={back} aria-label="Back"><IconBack /></button>
        <div class="page-title">{title}</div>
      </div>
      <div class="body">{body}</div>
    </div>
  );
}
