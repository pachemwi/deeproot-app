// Checks the audio Bible (the human-voice WEB New Testament), in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/audio.test.mjs [screenshot folder]
import { webkit, devices } from 'playwright';

const url = process.env.URL ?? 'http://localhost:4173/';
const shots = process.argv[2];
const browser = await webkit.launch();
const errors = [];

let failed = 0;
const check = (ok, what) => { console.log(`${ok ? 'PASS' : 'FAIL'}  ${what}`); if (!ok) failed++; };
const ok = p => p.then(() => true, () => false);
const shot = async (page, name) => {
  if (!shots) return;
  await page.waitForTimeout(300);
  await page.screenshot({ path: `${shots}/${name}.png` });
};
const title = (page, t) => page.waitForFunction(t => [...document.querySelectorAll('.page-title')].at(-1)?.textContent === t, t, { timeout: 10000 });

async function open(place) {
  const context = await browser.newContext(devices['iPhone 13']);
  await context.addInitScript(p => {
    if (sessionStorage.getItem('seeded')) return;
    sessionStorage.setItem('seeded', '1');
    localStorage.setItem('deeproot.verseOfDay', 'false');
    localStorage.setItem('deeproot.place', JSON.stringify(p));
  }, place);
  const page = await context.newPage();
  page.on('pageerror', e => errors.push(e.message));
  const audioRequests = [];
  page.on('response', r => { if (r.url().includes('/audio/web/') && r.url().endsWith('.mp3')) audioRequests.push([r.url(), r.status()]); });
  await page.goto(url);
  await page.locator('.verse').first().waitFor({ timeout: 15000 });
  return { context, page, audioRequests };
}

// ---- The Old Testament has no recording -------------------------------------------------------
{
  const { context, page } = await open({ bookId: 1, chapter: 1 });
  await page.waitForTimeout(500);
  check(await page.locator('.fab').count() === 0, 'Genesis 1 has no listen button (no recording)');
  await context.close();
}

// ---- Listening in the New Testament ------------------------------------------------------------
{
  const { context, page, audioRequests } = await open({ bookId: 43, chapter: 1 });
  const fab = page.locator('.fab');
  check(await ok(fab.waitFor({ timeout: 5000 })), 'John 1 has the listen button');
  await shot(page, '1-button');
  await fab.click();
  const bar = page.locator('.audio-bar');
  check(await ok(bar.waitFor({ timeout: 5000 })), 'the audio bar appears');
  check((await bar.innerText()).includes('John 1 · WEB · human voice'), `the bar names the chapter and the human voice (${(await bar.innerText()).split('\n')[0]})`);
  check(await fab.count() === 0, 'the listen button is replaced by the bar');
  const playing = (chapter) => page.waitForFunction(c => {
    const s = document.querySelector('.audio-bar strong')?.textContent ?? '';
    return s.startsWith(c) && !s.includes('loading') && !s.includes('paused');
  }, chapter, { timeout: 15000 });
  check(await ok(playing('John 1 ')), "John 1's recording loads and plays (the bar stops saying loading)");
  check(await ok(page.getByRole('button', { name: 'Pause' }).waitFor({ timeout: 3000 })), 'the button now says Pause');
  await shot(page, '2-bar');

  await bar.getByRole('button', { name: 'Next chapter' }).click();
  check(await ok(page.waitForFunction(() => document.querySelector('.topbar .title span')?.textContent === 'John 2', null, { timeout: 5000 })),
    'Next chapter moves the reader to John 2');
  check(await ok(page.waitForFunction(() => document.querySelector('.audio-bar strong')?.textContent?.startsWith('John 2'), null, { timeout: 5000 })),
    'the bar now says John 2');
  check(await ok(playing('John 2 ')), "John 2's recording plays straight on");
  await bar.getByRole('button', { name: 'Pause' }).click();
  check(await ok(page.waitForFunction(() => document.querySelector('.audio-bar strong')?.textContent?.includes('paused'), null, { timeout: 5000 })), 'Pause pauses it');
  await bar.getByRole('button', { name: 'Play' }).click();
  check(await ok(playing('John 2 ')), 'Play carries on');

  await bar.getByRole('button', { name: /Speed/ }).click();
  check((await bar.innerText()).includes('Speed 1.25x'), 'the speed button steps to 1.25x');
  await bar.getByRole('button', { name: 'Timer' }).click();
  check((await bar.innerText()).includes('15 min'), 'the timer button sets 15 minutes');

  await bar.getByRole('button', { name: 'Stop listening' }).click();
  check(await ok(bar.waitFor({ state: 'detached', timeout: 3000 })), 'Stop removes the bar');
  check(await ok(fab.waitFor({ timeout: 3000 })), 'and the listen button comes back');
  await context.close();
}

// ---- Saving a book for offline listening -------------------------------------------------------
{
  const { context, page } = await open({ bookId: 43, chapter: 3 });
  await page.locator('.tabs button', { hasText: 'More' }).click();
  await page.locator('.hub-row', { hasText: 'Audio Bible' }).click();
  check(await ok(title(page, 'Audio Bible')), 'More, Audio Bible opens the downloads page');
  const rows = page.locator('.audio-book');
  check(await ok(rows.first().waitFor({ timeout: 5000 })) && await rows.count() === 27, `it lists the 27 New Testament books (${await rows.count()})`);
  check(await ok(page.locator('.audio-book', { hasText: 'Jude' }).getByText(/\d+ MB/).waitFor({ timeout: 8000 })), 'each book shows its size');
  check(await ok(page.getByText(/Save the whole New Testament \(\d+ MB\)/).waitFor({ timeout: 3000 })), 'the whole New Testament size is shown');
  await shot(page, '3-downloads');

  const jude = page.locator('.audio-book', { hasText: 'Jude' });
  await jude.getByRole('button', { name: 'Save' }).click();
  check(await ok(jude.getByText('Saved for offline listening').waitFor({ timeout: 30000 })), 'saving Jude finishes');
  const cached = await page.evaluate(async () => (await (await caches.open('deeproot-audio')).keys()).map(r => r.url).filter(u => u.endsWith('.mp3')));
  check(cached.length === 1 && cached[0].endsWith('/audio/web/65/001.mp3'), `Jude's chapter is on the phone (${cached.length})`);
  await shot(page, '4-saved');

  // Offline, the saved recording is served by the app itself, in pieces as Safari asks for it.
  const controlled = await ok(page.waitForFunction(() => !!navigator.serviceWorker.controller, null, { timeout: 15000 }));
  if (!controlled) { await page.reload(); await page.waitForFunction(() => !!navigator.serviceWorker.controller, null, { timeout: 15000 }).catch(() => {}); }
  await context.setOffline(true);
  const piece = await page.evaluate(async () => {
    const r = await fetch('audio/web/65/001.mp3', { headers: { Range: 'bytes=0-99' } });
    return { status: r.status, size: (await r.arrayBuffer()).byteLength, range: r.headers.get('content-range') };
  }).catch(e => ({ status: 0, size: 0, range: String(e) }));
  check(piece.status === 206 && piece.size === 100, `offline, a saved recording is served in pieces (${piece.status}, ${piece.size} bytes, ${piece.range})`);
  await context.setOffline(false);

  await page.locator('.audio-book', { hasText: 'Jude' }).getByRole('button', { name: 'Remove' }).click();
  check(await ok(page.locator('.audio-book', { hasText: 'Jude' }).getByRole('button', { name: 'Save' }).waitFor({ timeout: 5000 })), 'Remove takes Jude off the phone');
  const left = await page.evaluate(async () => (await (await caches.open('deeproot-audio')).keys()).filter(r => r.url.endsWith('.mp3')).length);
  check(left === 0, 'and its recording is deleted');
  await context.close();
}

check(errors.length === 0, `no page errors${errors.length ? ': ' + errors.join(' | ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
