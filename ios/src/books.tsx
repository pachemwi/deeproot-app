// Christian books: the reader's own PDFs, then the classics stored in the app, a book's contents,
// and a part to read. Each step is its own page, so Back (or the swipe) moves up one step at a time.
import { useSignal } from '@preact/signals';
import { useEffect, useRef } from 'preact/hooks';
import { load } from './data';
import { closeOverlay, openOverlay, replaceTopOverlay } from './nav';
import { readingFamily, settings } from './settings';
import { bookPlace, myBooks, saveBookPlace, type MyBook } from './userdata';
import { deletePdf, readPdf, savePdf } from './pdfstore';
import { IconBack, IconClose, IconNext, IconPrev } from './icons';
import { toast } from './toast';

export interface LibraryBook { id: string; ord: number; title: string; author: string; about: string; sections: number }
/** One part of a book: [heading of the group it is in, title, text]. */
type Section = [string, string, string];

export const library = () => load<LibraryBook[]>('books/index.json');
const sections = (id: string) => load<Section[]>(`books/${id}.json`);

function useLoad<T>(get: () => Promise<T>, deps: unknown[]) {
  const value = useSignal<T | null>(null);
  useEffect(() => {
    let stale = false;
    get().then(v => { if (!stale) value.value = v; });
    return () => { stale = true; };
  }, deps);
  return value.value;
}

const Top = ({ title, children }: { title: string; children?: preact.ComponentChildren }) => (
  <div class="topbar">
    <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
    <div class="page-title">{title}</div>
    {children}
  </div>
);

export function BooksPage() {
  const books = useLoad(library, []);
  const removing = useSignal<MyBook | null>(null);
  const picker = useRef<HTMLInputElement>(null);

  const add = async (file: File | undefined) => {
    if (!file) return;
    const id = `pdf-${Date.now()}`;
    try {
      await savePdf(id, file);
    } catch {
      toast('That PDF could not be kept on this phone. There may not be enough room.');
      return;
    }
    const title = file.name.replace(/\.pdf$/i, '').replace(/_/g, ' ').trim() || 'My book';
    myBooks.value = [...myBooks.value, { id, title, page: 0, added: Date.now() }];
  };

  return (
    <div class="overlay">
      <Top title="Christian books" />
      <div class="body">
        <p class="note">Read PDF books you already have on this phone. A copy is kept inside this app on this phone only; it is not part of a backup.</p>
        {myBooks.value.map(b => (
          <div class="row static row-with-action">
            <div role="button" tabIndex={0} style={{ cursor: 'pointer' }} onClick={() => openOverlay({ kind: 'pdf', id: b.id })}>
              <div class="accent"><strong>{b.title}</strong></div>
              <div class="dim small">{b.page > 0 ? `PDF  ·  you are at page ${b.page + 1}` : 'PDF'}</div>
            </div>
            <button class="icon-btn" aria-label={`Remove ${b.title}`} onClick={() => { removing.value = b; }}><IconClose /></button>
          </div>
        ))}
        <input ref={picker} type="file" accept="application/pdf,.pdf" hidden
          onChange={e => { const input = e.target as HTMLInputElement; add(input.files?.[0]); input.value = ''; }} />
        <button class="btn outlined wide" onClick={() => picker.current?.click()}>Add a PDF from this phone</button>

        <div class="section-label">Classics in the app</div>
        <p class="note">Classics that are free to share, stored in the app for reading offline. They are written in the English of their day.</p>
        {!books && <p class="loading">Loading…</p>}
        {books?.map(b => (
          <button class="hub-row book-row" onClick={() => openOverlay({ kind: 'book', id: b.id })}>
            <div>
              <strong>{b.title}</strong>
              <div class="small">{b.author}</div>
              <div class="dim small">{b.about}</div>
              {bookPlace.value[b.id] && <div class="small accent">You are at part {bookPlace.value[b.id]} of {b.sections}</div>}
            </div>
            <IconNext />
          </button>
        ))}
      </div>
      {removing.value && (
        <>
          <div class="scrim" onClick={() => { removing.value = null; }} />
          <div class="sheet" role="dialog" aria-label={`Remove "${removing.value.title}" from the list?`}>
            <h3>Remove "{removing.value.title}" from the list?</h3>
            <p class="note">The copy kept in this app is deleted. The PDF itself stays where it was on your phone.</p>
            <button class="btn filled wide" onClick={() => {
              const id = removing.value!.id;
              myBooks.value = myBooks.value.filter(b => b.id !== id);
              deletePdf(id).catch(() => { /* already gone */ });
              removing.value = null;
            }}>Remove</button>
            <button class="btn outlined wide" onClick={() => { removing.value = null; }}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}

export function BookPage({ id }: { id: string }) {
  const books = useLoad(library, []);
  const parts = useLoad(() => sections(id), [id]);
  const book = books?.find(b => b.id === id);
  const place = bookPlace.value[id];
  const list = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (place && parts) list.current?.querySelector(`[data-seq="${place}"]`)?.scrollIntoView({ block: 'center' });
  }, [parts != null]);
  return (
    <div class="overlay">
      <Top title={book?.title ?? 'Christian books'} />
      <div class="body" ref={list}>
        {book && (
          <>
            <div class="strong">{book.author}</div>
            <p class="dim" style={{ marginTop: '4px' }}>{book.about}</p>
            <button class="btn filled" disabled={!parts} onClick={() => openOverlay({ kind: 'section', id, seq: place ?? 1 })}>
              {place ? 'Continue reading' : 'Start reading'}
            </button>
          </>
        )}
        {parts?.map(([group, title], i) => (
          <>
            {group && group !== parts[i - 1]?.[0] && <div class="section-label">{group}</div>}
            <button class="hub-row" data-seq={i + 1} onClick={() => openOverlay({ kind: 'section', id, seq: i + 1 })}>
              <div><span class={place === i + 1 ? 'accent strong' : ''}>{title}</span></div>
              <IconNext />
            </button>
          </>
        ))}
      </div>
    </div>
  );
}

export function SectionPage({ id, seq }: { id: string; seq: number }) {
  const books = useLoad(library, []);
  const parts = useLoad(() => sections(id), [id]);
  const book = books?.find(b => b.id === id);
  const part = parts?.[seq - 1];
  const scroller = useRef<HTMLDivElement>(null);
  useEffect(() => { saveBookPlace(id, seq); if (scroller.current) scroller.current.scrollTop = 0; }, [id, seq]);
  let paragraphs = part ? part[2].split(/\n\s*\n/).map(p => p.trim()).filter(Boolean) : [];
  if (part && paragraphs[0]?.toLowerCase() === part[1].toLowerCase()) paragraphs = paragraphs.slice(1);
  const go = (to: number) => replaceTopOverlay({ kind: 'section', id, seq: to });
  return (
    <div class="overlay">
      <Top title={book?.title ?? ''} />
      <div class="body book-text" ref={scroller} style={{ fontFamily: readingFamily() }}>
        {!part && <p class="loading">Loading…</p>}
        {part && (
          <>
            {part[0] && <div class="dim small">{part[0]}</div>}
            <h2 class="reading-title">{part[1]}</h2>
            {paragraphs.map(p => <p style={{ fontSize: `${settings.fontSize.value}px`, lineHeight: 1.6 }}>{p}</p>)}
            <div class="nav-row">
              <button class="btn outlined" disabled={seq <= 1} onClick={() => go(seq - 1)}><IconPrev /> Previous</button>
              <button class="btn outlined" disabled={!parts || seq >= parts.length} onClick={() => go(seq + 1)}>Next <IconNext /></button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}

// ---- A PDF of the reader's own ---------------------------------------------------------------

export function PdfPage({ id }: { id: string }) {
  const book = myBooks.value.find(b => b.id === id);
  const pages = useSignal(0);
  const page = useSignal(book?.page ?? 0);
  const failure = useSignal('');
  const zoom = useSignal(1);
  const holder = useRef<HTMLDivElement>(null);
  const doc = useRef<import('pdfjs-dist').PDFDocumentProxy | null>(null);

  // Open the file and lay out an empty box for each page; pages are drawn as they come into view.
  useEffect(() => {
    let stale = false;
    let task: import('pdfjs-dist').PDFDocumentLoadingTask | null = null;
    (async () => {
      try {
        const bytes = await readPdf(id);
        if (!bytes) throw new Error('missing');
        const pdfjs = await import('pdfjs-dist');
        pdfjs.GlobalWorkerOptions.workerSrc = (await import('pdfjs-dist/build/pdf.worker.min.mjs?url')).default;
        task = pdfjs.getDocument({ data: new Uint8Array(bytes) });
        const d = await task.promise;
        if (stale) return;
        doc.current = d;
        pages.value = d.numPages;
      } catch (e) {
        failure.value = (e as { name?: string })?.name === 'PasswordException'
          ? 'This PDF is protected with a password, so it cannot be opened here.'
          : 'This file could not be opened. Try removing it and adding it again.';
      }
    })();
    return () => { stale = true; task?.destroy(); doc.current = null; };
  }, [id]);

  // Draw pages near the screen, at the current zoom, and note the page being read.
  useEffect(() => {
    const box = holder.current;
    const d = doc.current;
    if (!box || !d || !pages.value) return;
    const drawn = new Set<number>();
    const draw = async (n: number) => {
      if (drawn.has(n)) return;
      drawn.add(n);
      const p = await d.getPage(n + 1);
      const width = box.clientWidth * zoom.value;
      const base = p.getViewport({ scale: 1 });
      const scale = (width / base.width) * Math.min(window.devicePixelRatio || 1, 2);
      const viewport = p.getViewport({ scale });
      const canvas = box.querySelector<HTMLCanvasElement>(`canvas[data-page="${n}"]`);
      if (!canvas) return;
      canvas.width = viewport.width;
      canvas.height = viewport.height;
      canvas.style.aspectRatio = `${viewport.width} / ${viewport.height}`;
      await p.render({ canvas, viewport }).promise;
    };
    const watch = new IntersectionObserver(entries => {
      for (const e of entries) if (e.isIntersecting) draw(Number((e.target as HTMLElement).dataset.page));
    }, { root: box, rootMargin: '800px 0px' });
    box.querySelectorAll('canvas').forEach(c => watch.observe(c));
    const start = box.querySelector<HTMLElement>(`canvas[data-page="${page.value}"]`);
    start?.scrollIntoView({ block: 'start' });
    const onScroll = () => {
      const top = box.scrollTop + 40;
      let n = 0;
      box.querySelectorAll<HTMLElement>('canvas').forEach(c => { if (c.offsetTop <= top) n = Number(c.dataset.page); });
      if (n !== page.value) {
        page.value = n;
        myBooks.value = myBooks.value.map(b => (b.id === id ? { ...b, page: n } : b));
      }
    };
    box.addEventListener('scroll', onScroll, { passive: true });
    return () => { watch.disconnect(); box.removeEventListener('scroll', onScroll); };
  }, [pages.value, zoom.value]);

  return (
    <div class="overlay">
      <Top title={book?.title ?? 'PDF'}>
        {pages.value > 0 && <span class="small" style={{ whiteSpace: 'nowrap' }}>{page.value + 1} of {pages.value}</span>}
        {pages.value > 0 && (
          <button class="text-btn" onClick={() => { zoom.value = zoom.value >= 2 ? 1 : zoom.value + 0.5; }}>
            {zoom.value === 1 ? 'Zoom' : `Zoom ${zoom.value}x`}
          </button>
        )}
      </Top>
      <div class="pdf-pages" ref={holder}>
        {failure.value && <p class="error" style={{ padding: '24px' }}>{failure.value}</p>}
        {!failure.value && !pages.value && <p class="loading" style={{ padding: '24px' }}>Opening…</p>}
        {Array.from({ length: pages.value }, (_, n) => (
          <canvas data-page={n} aria-label={`Page ${n + 1}`} style={{ width: `${zoom.value * 100}%` }} />
        ))}
      </div>
    </div>
  );
}
