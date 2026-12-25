// Use without internet. The service worker (src/sw.js) keeps the app itself; this saves all the
// Bible data (translations, notes, commentaries, books) onto the phone, a few files at a time,
// and saves it again when the data changes. Progress is shown above the tabs and under More.
import { signal } from '@preact/signals';
import { toast } from './toast';

export interface OfflineState {
  status: 'checking' | 'saving' | 'ready' | 'paused' | 'unsupported' | 'install-first';
  done: number;
  total: number;
  /** Size of everything saved, in bytes, once known. */
  bytes: number;
}

export const offline = signal<OfflineState>({ status: 'checking', done: 0, total: 0, bytes: 0 });

const DATA_CACHE = 'deeproot-data';
const VERSION_KEY = 'deeproot.offlineVersion';
const AT_ONCE = 6;

interface FileList { version: string; bytes: number; compressed: number; files: string[] }

let running = false;

/** Saves whatever is missing, or everything again if the data has changed since last time. */
export async function saveForOffline() {
  if (running) return;
  if (!('caches' in window) || !('serviceWorker' in navigator)) {
    offline.value = { status: 'unsupported', done: 0, total: 0, bytes: 0 };
    return;
  }
  running = true;
  try {
    const list: FileList = await (await fetch('data/files.json', { cache: 'no-store' })).json();
    const cache = await caches.open(DATA_CACHE);
    const changed = localStorage.getItem(VERSION_KEY) !== list.version;
    const base = new URL('data/', document.baseURI);
    const urls = list.files.map(f => new URL(f, base).href);
    const have = new Set((await cache.keys()).map(r => r.url));
    const todo = changed ? urls : urls.filter(u => !have.has(u));
    const total = urls.length;
    let done = total - todo.length;
    if (!todo.length) {
      offline.value = { status: 'ready', done: total, total, bytes: list.bytes };
      return;
    }
    offline.value = { status: 'saving', done, total, bytes: list.bytes };

    let failed = false;
    const queue = [...todo];
    const worker = async () => {
      while (queue.length && !failed) {
        const url = queue.shift()!;
        try {
          // "reload" skips the browser's own short-term store, so a changed file is not missed.
          const response = await fetch(url, { cache: changed ? 'reload' : 'default' });
          if (!response.ok) throw new Error(String(response.status));
          await cache.put(url, response);
          done++;
          offline.value = { ...offline.value, done };
        } catch {
          failed = true;
        }
      }
    };
    await Promise.all(Array.from({ length: AT_ONCE }, worker));

    if (failed) {
      offline.value = { ...offline.value, status: 'paused' };
      return;
    }
    // Files no longer in the app are let go.
    const wanted = new Set(urls);
    for (const r of await cache.keys()) {
      if (!wanted.has(r.url) && !r.url.endsWith('/files.json')) await cache.delete(r);
    }
    localStorage.setItem(VERSION_KEY, list.version);
    offline.value = { status: 'ready', done: total, total, bytes: list.bytes };
    toast('Saved on this phone: the app now works without internet');
  } catch {
    // No internet, or the list could not be read: try again next time.
    const ready = localStorage.getItem(VERSION_KEY) != null;
    offline.value = { ...offline.value, status: ready ? 'ready' : 'paused' };
  } finally {
    running = false;
  }
}

/** Starts the service worker and, a moment after the app opens, the saving. */
export function startOffline() {
  if (!('serviceWorker' in navigator) || location.protocol === 'file:') {
    offline.value = { status: 'unsupported', done: 0, total: 0, bytes: 0 };
    return;
  }
  navigator.serviceWorker.register('./sw.js').catch(() => { /* offline use not available */ });
  // Ask the phone to keep what is saved even when space runs low (some browsers ignore this).
  navigator.storage?.persist?.().catch(() => { /* not offered */ });

  // A new version of the app takes over in the background; the page reloads into it the next
  // time the app is brought back to the front, so nothing changes while it is being used.
  let updated = false;
  const hadController = !!navigator.serviceWorker.controller;
  navigator.serviceWorker.addEventListener('controllerchange', () => { if (hadController) updated = true; });
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && updated) location.reload();
  });

  // On an iPhone, Safari and the Home Screen app keep separate storage, so saving in Safari would
  // be wasted: it is done once the app is opened from its icon.
  if (isIos() && !isInstalled()) {
    offline.value = { status: 'install-first', done: 0, total: 0, bytes: 0 };
    return;
  }
  setTimeout(saveForOffline, 2000);
  window.addEventListener('online', () => { if (offline.value.status === 'paused') saveForOffline(); });
}

/** True when opened from the Home Screen rather than in Safari. */
export const isInstalled = () =>
  (navigator as Navigator & { standalone?: boolean }).standalone === true || window.matchMedia('(display-mode: standalone)').matches;

/** iPhone or iPad Safari, where installing is done with Share, Add to Home Screen. */
export const isIos = () =>
  /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);

/** A short line on where saving stands. */
export function offlineLine(s: OfflineState): string {
  const mb = Math.round(s.bytes / 1e6);
  switch (s.status) {
    case 'ready': return `Ready. Everything is saved on this phone (${mb} MB).`;
    case 'saving': return `Saving… ${Math.floor(s.done * 100 / Math.max(s.total, 1))}%. Keep the app open until this finishes.`;
    case 'paused': return s.done
      ? `Partly saved (${Math.floor(s.done * 100 / Math.max(s.total, 1))}%). It carries on when you are online again.`
      : 'Not saved yet. Open the app while connected to the internet to save it.';
    case 'unsupported': return 'This browser cannot save the app for use without internet.';
    case 'install-first': return 'Put the app on your Home Screen first (see above). It saves everything once it is opened from there.';
    default: return 'Checking…';
  }
}
