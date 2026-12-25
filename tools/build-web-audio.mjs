// Builds the human-voice audio for the World English Bible New Testament.
//
// Source: Winfred W. Henson's recording on eBible.org (https://ebible.org/eng-web/audio/),
// which "you may download, copy, and listen to freely". Each chapter is downloaded once into a
// cache folder, then compressed for speech (MP3, mono, 22 kHz, 32 kbps), which cuts the size to
// about a quarter with the voice still clear.
//
// Output: ios/public/audio/web/<book id>/<chapter, 3 digits>.mp3 plus index.json with each book's
// size. These are published with the iOS site on Cloudflare and downloaded by both apps.
// The output is not kept in git (about 290 MB); run this again to rebuild it.
//
// Usage: node tools/build-web-audio.mjs   (needs ffmpeg: set FFMPEG=path, or have it on PATH)

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const out = path.join(root, 'ios', 'public', 'audio', 'web');
const cache = process.env.AUDIO_CACHE || path.join(os.tmpdir(), 'deeproot-web-audio');
const ffmpeg = process.env.FFMPEG || 'ffmpeg';
const base = 'https://ebible.org/eng-web/audio/';

// Matthew (40) to Revelation (66): chapter counts.
const CHAPTERS = [28, 16, 24, 21, 28, 16, 16, 13, 6, 6, 4, 4, 5, 3, 6, 4, 3, 1, 13, 5, 5, 3, 5, 1, 1, 1, 22];

async function text(url) {
  for (let attempt = 1; ; attempt++) {
    try {
      const r = await fetch(url);
      if (!r.ok) throw new Error(`${r.status} ${url}`);
      return await r.text();
    } catch (e) {
      if (attempt >= 4) throw e;
      await new Promise((ok) => setTimeout(ok, 2000 * attempt));
    }
  }
}

async function download(url, file) {
  if (fs.existsSync(file) && fs.statSync(file).size > 0) return;
  for (let attempt = 1; ; attempt++) {
    try {
      const r = await fetch(url);
      if (!r.ok) throw new Error(`${r.status} ${url}`);
      const tmp = file + '.part';
      fs.writeFileSync(tmp, Buffer.from(await r.arrayBuffer()));
      fs.renameSync(tmp, file);
      return;
    } catch (e) {
      if (attempt >= 4) throw e;
      await new Promise((ok) => setTimeout(ok, 3000 * attempt));
    }
  }
}

// Book folders on eBible.org, in Bible order; the New Testament is the 40th to 66th.
const index = await text(base);
const folders = [...index.matchAll(/href="(\d{2}_[^"/]+)\/"/g)].map((m) => m[1]).slice(39, 66);
if (folders.length !== 27) throw new Error(`expected 27 New Testament folders, found ${folders.length}`);

const jobs = [];
for (let i = 0; i < 27; i++) {
  const bookId = 40 + i;
  const listing = await text(base + folders[i] + '/');
  // Chapter files carry a running number ("01 0929 Matthew-Chapter One.mp3"); a few folders also
  // hold a duplicate copy marked "(1)", which is skipped.
  const files = [...listing.matchAll(/href="([^"]+\.mp3)"/gi)]
    .map((m) => m[1])
    .filter((f) => !/%281%29|\(1\)/.test(f))
    .sort((a, b) => Number(decodeURIComponent(a).split(' ')[1]) - Number(decodeURIComponent(b).split(' ')[1]));
  if (files.length !== CHAPTERS[i]) {
    throw new Error(`${folders[i]}: ${files.length} files for ${CHAPTERS[i]} chapters`);
  }
  files.forEach((f, c) => jobs.push({ bookId, chapter: c + 1, url: base + folders[i] + '/' + f }));
}

fs.mkdirSync(cache, { recursive: true });
let done = 0;
async function worker() {
  for (;;) {
    const job = jobs.shift();
    if (!job) return;
    const name = `${job.bookId}-${String(job.chapter).padStart(3, '0')}`;
    const raw = path.join(cache, name + '.mp3');
    const dir = path.join(out, String(job.bookId));
    const target = path.join(dir, String(job.chapter).padStart(3, '0') + '.mp3');
    await download(job.url, raw);
    if (!fs.existsSync(target)) {
      fs.mkdirSync(dir, { recursive: true });
      execFileSync(ffmpeg, ['-hide_banner', '-loglevel', 'error', '-y', '-i', raw,
        '-map_metadata', '-1', '-ac', '1', '-ar', '22050', '-c:a', 'libmp3lame', '-b:a', '32k', target + '.tmp.mp3']);
      fs.renameSync(target + '.tmp.mp3', target);
    }
    if (++done % 20 === 0) console.log(`${done} chapters ready`);
  }
}
await Promise.all([worker(), worker(), worker(), worker()]);

// Sizes per book, so the apps can say how big each download is.
const books = {};
let total = 0;
for (let i = 0; i < 27; i++) {
  const bookId = 40 + i;
  let bytes = 0;
  for (let c = 1; c <= CHAPTERS[i]; c++) {
    bytes += fs.statSync(path.join(out, String(bookId), String(c).padStart(3, '0') + '.mp3')).size;
  }
  books[bookId] = { chapters: CHAPTERS[i], bytes };
  total += bytes;
}
const summary = JSON.stringify({
  translation: 'WEB',
  narrator: 'Winfred W. Henson',
  source: 'https://ebible.org/eng-web/audio/',
  format: 'mp3, mono, 22050 Hz, 32 kbps',
  totalBytes: total,
  books,
}, null, 1);
fs.writeFileSync(path.join(out, 'index.json'), summary);
// The Android app shows each book's download size from this copy.
fs.writeFileSync(path.join(root, 'app', 'src', 'main', 'assets', 'web_audio.json'), summary + '\n');
console.log(`Done: ${Object.keys(books).length} books, ${(total / 1048576).toFixed(0)} MB in ${out}`);
