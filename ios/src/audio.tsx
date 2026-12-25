// The audio Bible on iPhone: Winfred W. Henson's recording of the World English Bible New
// Testament, a real human voice. Chapters play from the site while online, or from books saved
// on the phone for offline listening (about 1 MB a chapter), kept in the "deeproot-audio" cache
// and served by the service worker. Built by tools/build-web-audio.mjs.
import { signal } from '@preact/signals';
import { closeOverlay } from './nav';
import { info, openChapter } from './reader';
import { settings } from './settings';
import { toast } from './toast';
import { IconBack, IconClose, IconNext, IconPrev } from './icons';

export const NARRATOR = 'Winfred W. Henson';
const CACHE = 'deeproot-audio';
const FIRST = 40;
const LAST = 66;
const SPEEDS = [0.75, 1, 1.25, 1.5, 2];
const TIMERS: [string, number][] = [['Timer', 0], ['15 min', 15], ['30 min', 30], ['1 hour', 60], ['End of chapter', -1]];

export function hasRecording(bookId: number) {
  return bookId >= FIRST && bookId <= LAST;
}

function chapterUrl(bookId: number, chapter: number) {
  return `audio/web/${bookId}/${String(chapter).padStart(3, '0')}.mp3`;
}

// ---- Playing --------------------------------------------------------------------------------

export const audio = signal<{ active: boolean; playing: boolean; bookId: number; chapter: number; loading: boolean }>(
  { active: false, playing: false, bookId: 0, chapter: 0, loading: false });
export const speed = signal(Number(localStorage.getItem('audioSpeed')) || 1);
export const timer = signal(0);

let player: HTMLAudioElement | null = null;
let sleepAt: ReturnType<typeof setTimeout> | null = null;

function element(): HTMLAudioElement {
  if (player) return player;
  const a = new Audio();
  a.preload = 'auto';
  a.addEventListener('playing', () => { audio.value = { ...audio.value, playing: true, loading: false }; });
  a.addEventListener('pause', () => { audio.value = { ...audio.value, playing: false }; });
  a.addEventListener('waiting', () => { audio.value = { ...audio.value, loading: true }; });
  a.addEventListener('ended', () => {
    if (timer.value === -1) { timer.value = 0; step(1, false); return; }
    step(1, true);
  });
  a.addEventListener('error', () => {
    if (!audio.value.active) return;
    audio.value = { ...audio.value, playing: false, loading: false };
    toast(navigator.onLine ? 'This recording could not be played.' : 'No internet. Save this book under More, Audio Bible, to listen offline.');
  });
  player = a;
  if ('mediaSession' in navigator) {
    navigator.mediaSession.setActionHandler('play', () => resume());
    navigator.mediaSession.setActionHandler('pause', () => pause());
    navigator.mediaSession.setActionHandler('nexttrack', () => step(1, audio.value.playing));
    navigator.mediaSession.setActionHandler('previoustrack', () => step(-1, audio.value.playing));
  }
  return a;
}

function chapters(bookId: number) {
  return info.value?.books.find(b => b.id === bookId)?.chapters ?? 0;
}

function bookName(bookId: number) {
  return info.value?.books.find(b => b.id === bookId)?.name ?? '';
}

/** Starts reading a New Testament chapter aloud. */
export function listen(bookId: number, chapter: number) {
  if (!hasRecording(bookId)) return;
  const a = element();
  audio.value = { active: true, playing: false, bookId, chapter, loading: true };
  a.src = chapterUrl(bookId, chapter);
  a.playbackRate = speed.value;
  a.play().catch(() => { audio.value = { ...audio.value, loading: false }; });
  if ('mediaSession' in navigator) {
    navigator.mediaSession.metadata = new MediaMetadata({
      title: `${bookName(bookId)} ${chapter}`, artist: NARRATOR, album: 'World English Bible',
    });
  }
}

/** Moves to the next (+1) or previous (-1) chapter of the New Testament, keeping the reader in step. */
function step(direction: number, play: boolean) {
  const { bookId, chapter } = audio.value;
  let b = bookId, c = chapter + direction;
  if (c > chapters(b)) { b++; c = 1; }
  if (c < 1) { b--; c = chapters(b); }
  if (!hasRecording(b)) { if (direction > 0) stop(); return; }
  const place = settings.place.value;
  if (place.bookId === bookId && place.chapter === chapter) openChapter(b, c, null, false);
  if (play) listen(b, c);
  else {
    audio.value = { ...audio.value, bookId: b, chapter: c, playing: false };
    const a = element();
    a.src = chapterUrl(b, c);
    a.playbackRate = speed.value;
  }
}

export function pause() { player?.pause(); }

export function resume() {
  const a = element();
  a.playbackRate = speed.value;
  a.play().catch(() => undefined);
}

export function stop() {
  player?.pause();
  if (player) player.removeAttribute('src');
  audio.value = { active: false, playing: false, bookId: 0, chapter: 0, loading: false };
  setTimer(0);
}

function nextSpeed() {
  speed.value = SPEEDS[(SPEEDS.indexOf(speed.value) + 1) % SPEEDS.length];
  localStorage.setItem('audioSpeed', String(speed.value));
  if (player) player.playbackRate = speed.value;
}

function setTimer(minutes: number) {
  timer.value = minutes;
  if (sleepAt) clearTimeout(sleepAt);
  sleepAt = minutes > 0 ? setTimeout(() => { pause(); timer.value = 0; }, minutes * 60_000) : null;
}

function nextTimer() {
  const i = TIMERS.findIndex(t => t[1] === timer.value);
  setTimer(TIMERS[(i + 1) % TIMERS.length][1]);
}

/** The controls along the bottom of the Bible tab while listening. */
export function AudioBar() {
  const a = audio.value;
  if (!a.active) return null;
  const label = `${bookName(a.bookId)} ${a.chapter} · WEB · human voice${a.loading ? ' · loading…' : a.playing ? '' : ' · paused'}`;
  return (
    <div class="audio-bar">
      <div class="audio-top">
        <strong>{label}</strong>
        <button class="icon-btn" aria-label="Stop listening" onClick={stop}><IconClose /></button>
      </div>
      <div class="audio-controls">
        <button class="icon-btn" aria-label="Previous chapter" onClick={() => step(-1, a.playing)}><IconPrev /></button>
        <button class="btn filled" onClick={() => (a.playing ? pause() : resume())}>{a.playing ? 'Pause' : 'Play'}</button>
        <button class="icon-btn" aria-label="Next chapter" onClick={() => step(1, a.playing)}><IconNext /></button>
        <button class="text-btn" onClick={nextSpeed}>Speed {speed.value}x</button>
        <button class="text-btn" onClick={nextTimer}>{TIMERS.find(t => t[1] === timer.value)?.[0] ?? 'Timer'}</button>
      </div>
    </div>
  );
}

// ---- Saving books for offline listening -----------------------------------------------------

type Sizes = Record<string, { chapters: number; bytes: number }>;
const sizes = signal<Sizes | null>(null);
export const saved = signal<number[]>(JSON.parse(localStorage.getItem('audioSaved') ?? '[]'));
export const progress = signal<Record<number, number>>({});
const cancelled = new Set<number>();

function remember(list: number[]) {
  saved.value = list;
  localStorage.setItem('audioSaved', JSON.stringify(list));
}

async function loadSizes() {
  if (sizes.value) return;
  try {
    const cache = await caches.open(CACHE);
    const url = 'audio/web/index.json';
    let response = await fetch(url).catch(() => null);
    if (response?.ok) await cache.put(url, response.clone());
    else response = (await cache.match(url)) ?? null;
    if (response) sizes.value = (await response.json()).books;
  } catch {
    // Sizes are only shown when they can be found.
  }
}

function megabytes(bytes: number) {
  return `${Math.max(1, Math.round(bytes / 1_048_576))} MB`;
}

async function download(bookId: number) {
  if (progress.value[bookId] != null) return;
  const total = chapters(bookId);
  cancelled.delete(bookId);
  progress.value = { ...progress.value, [bookId]: 0 };
  try {
    const cache = await caches.open(CACHE);
    for (let c = 1; c <= total; c++) {
      if (cancelled.has(bookId)) break;
      const url = chapterUrl(bookId, c);
      if (!(await cache.match(url))) {
        const response = await fetch(url, { cache: 'no-store' });
        if (!response.ok) throw new Error(String(response.status));
        await cache.put(url, response);
      }
      progress.value = { ...progress.value, [bookId]: c / total };
    }
    if (!cancelled.has(bookId)) remember([...new Set([...saved.value, bookId])]);
  } catch {
    toast('The download stopped. Check the internet connection and try again.');
  }
  const { [bookId]: _, ...rest } = progress.value;
  progress.value = rest;
}

async function remove(bookId: number) {
  cancelled.add(bookId);
  const cache = await caches.open(CACHE);
  for (let c = 1; c <= chapters(bookId); c++) await cache.delete(chapterUrl(bookId, c));
  remember(saved.value.filter(id => id !== bookId));
}

/** Choose which New Testament books to keep on the phone for listening without internet. */
export function AudioPage() {
  void loadSizes();
  const books = (info.value?.books ?? []).filter(b => hasRecording(b.id));
  const list = sizes.value;
  const total = list ? Object.values(list).reduce((n, b) => n + b.bytes, 0) : 0;
  const kept = list ? saved.value.reduce((n, id) => n + (list[id]?.bytes ?? 0), 0) : 0;
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Audio Bible</div>
      </div>
      <div class="body">
        <p>
          The New Testament is read aloud by a real person, {NARRATOR}, in the World English Bible. Tap the
          ▶ button on the Bible tab in any New Testament chapter.
        </p>
        <p>
          While online, chapters play straight from the internet (about 1 MB each). Save books below to listen without
          internet. Use WiFi if you can.
        </p>
        <p><strong>Saved on this phone: {saved.value.length ? (list ? megabytes(kept) : `${saved.value.length} books`) : 'nothing yet'}</strong></p>
        <button class="btn filled wide" onClick={() => books.forEach(b => { if (!saved.value.includes(b.id)) void download(b.id); })}>
          Save the whole New Testament{list ? ` (${megabytes(total)})` : ''}
        </button>
        <div class="card" style={{ marginTop: '14px' }}>
          {books.map(b => {
            const p = progress.value[b.id];
            const isSaved = saved.value.includes(b.id);
            const size = list?.[b.id] ? megabytes(list[b.id].bytes) : '';
            return (
              <div class="audio-book" key={b.id}>
                <div>
                  <strong>{b.name}</strong>
                  <div class="dim small">
                    {p != null ? `Saving… ${Math.round(p * 100)}%` : isSaved ? `Saved for offline listening${size ? ` · ${size}` : ''}` : size}
                  </div>
                  {p != null && <span class="progress" style={{ display: 'block', marginTop: '6px' }}><span style={{ width: `${p * 100}%` }} /></span>}
                </div>
                {p != null ? <button class="text-btn" onClick={() => cancelled.add(b.id)}>Cancel</button>
                  : isSaved ? <button class="text-btn" onClick={() => void remove(b.id)}>Remove</button>
                    : <button class="btn outlined" onClick={() => void download(b.id)}>Save</button>}
              </div>
            );
          })}
        </div>
        <p class="note">
          Recording of the World English Bible by {NARRATOR}, from eBible.org, free to copy and share. The Old Testament
          has no recording in this version of the app.
        </p>
      </div>
    </div>
  );
}
