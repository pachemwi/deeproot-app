// Checks stage 6: installing to the Home Screen, saving everything for use without internet,
// and using the app with the internet off, in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/stage6.test.mjs [screenshot folder]
import { webkit, devices } from 'playwright';
import { readFileSync } from 'node:fs';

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

/** [installed]: as if opened from the Home Screen icon. */
async function newPage({ installed, today = true }) {
  const context = await browser.newContext({ ...devices['iPhone 13'] });
  await context.addInitScript(({ installed, today }) => {
    if (installed) Object.defineProperty(navigator, 'standalone', { get: () => true });
    if (!today && !sessionStorage.getItem('seeded')) {
      sessionStorage.setItem('seeded', '1');
      localStorage.setItem('deeproot.verseOfDay', 'false');
    }
  }, { installed, today });
  const page = await context.newPage();
  page.on('pageerror', e => errors.push(e.message));
  await page.goto(url);
  return page;
}

// ---- What the Home Screen needs
{
  const page = await newPage({ installed: false });
  const manifest = await page.evaluate(async () => {
    const href = document.querySelector('link[rel=manifest]').href;
    return (await fetch(href)).json();
  });
  check(manifest.name === 'Deeproot Bible App' && manifest.short_name === 'Deeproot', 'the manifest names the app');
  check(manifest.display === 'standalone', 'it opens without the browser bars');
  check(manifest.icons.length === 3 && manifest.icons.some(i => i.purpose === 'maskable'), 'it has icons, including one for Android');
  const touch = await page.evaluate(async () => {
    const r = await fetch(document.querySelector('link[rel=apple-touch-icon]').href);
    return r.ok && r.headers.get('content-type');
  });
  check(touch === 'image/png', 'there is an iPhone Home Screen icon');

  // In Safari on an iPhone, before installing
  const today = page.getByRole('dialog', { name: 'Today' });
  check(await ok(today.getByText('Put Deeproot on your Home Screen').waitFor({ timeout: 10000 })), 'the Today card shows how to install, in Safari');
  check(await ok(today.getByText('Add to Home Screen', { exact: false }).first().waitFor({ timeout: 3000 })), 'with the Share, Add to Home Screen steps');
  await shot(page, '1-today-in-safari');
  await page.getByRole('dialog', { name: 'Today' }).locator('..').locator('.scrim').click({ force: true }).catch(() => {});
  await page.keyboard.press('Escape');
  await page.goBack().catch(() => {});
  await page.locator('.tabs button', { hasText: 'More' }).click();
  check(await ok(page.getByText('Put the app on your Home Screen first', { exact: false }).waitFor({ timeout: 5000 })), 'in Safari on an iPhone, nothing is saved until it is installed');
  await page.waitForTimeout(3000);
  check(!(await page.locator('.saving-bar').isVisible()), 'and no saving starts');
  await page.context().close();
}

// ---- Opened from the Home Screen: everything is saved
let page;
{
  page = await newPage({ installed: true, today: false });
  check(await page.evaluate(async () => !!(await navigator.serviceWorker.ready).active), 'the service worker starts');
  await page.reload();
  check(await page.evaluate(() => !!navigator.serviceWorker.controller), 'and looks after the page');
  check(await page.locator('.install-card').count() === 0, 'no install card once installed');
  const bar = page.locator('.saving-bar');
  check(await ok(bar.waitFor({ timeout: 10000 })), 'saving starts by itself, with progress above the tabs');
  await shot(page, '2-saving');
  await page.locator('.tabs button', { hasText: 'More' }).click();
  check(await ok(page.getByText('Ready. Everything is saved on this phone (77 MB).').waitFor({ timeout: 240000 })), 'everything is saved (77 MB)');
  check(await ok(page.getByText('Saved on this phone: the app now works without internet').waitFor({ timeout: 5000 })), 'and the reader is told');
  check(!(await bar.isVisible()), 'the progress bar goes away');
  await shot(page, '3-ready');
  const counts = await page.evaluate(async () => {
    const data = await (await caches.open('deeproot-data')).keys();
    const shell = (await caches.keys()).find(n => n.startsWith('deeproot-shell-'));
    return { data: data.length, shell: shell ? (await (await caches.open(shell)).keys()).length : 0 };
  });
  const expected = JSON.parse(readFileSync(new URL('../public/data/files.json', import.meta.url), 'utf8')).files.length;
  check(counts.data === expected, `all ${expected} data files are saved (${counts.data})`);
  check(counts.shell > 10, `the app's own files are saved (${counts.shell})`);
}

// ---- With the internet off
{
  await page.evaluate(() => localStorage.setItem('deeproot.place', JSON.stringify({ bookId: 1, chapter: 1 })));
  await page.context().setOffline(true);
  await page.reload();
  check(await ok(page.getByText('In the beginning God created the heaven and the earth.').waitFor({ timeout: 10000 })), 'offline, the app opens and shows Genesis 1');
  await page.locator('.text-btn', { hasText: 'KJV' }).click();
  await page.getByRole('button', { name: /^BSB/ }).click();
  check(await ok(page.getByText('In the beginning God created the heavens and the earth.').waitFor({ timeout: 10000 })), 'another translation works offline');
  await page.locator('[data-v="1"]').click();
  await page.getByRole('button', { name: 'Study this verse' }).click();
  await page.getByRole('button', { name: 'Commentary', exact: true }).click();
  check(await ok(page.locator('.comment h4', { hasText: 'Jamieson, Fausset and Brown' }).waitFor({ timeout: 10000 })), 'commentary works offline');
  await page.getByRole('button', { name: 'Cross-references', exact: true }).click();
  check(await ok(page.locator('.body .row').first().waitFor({ timeout: 10000 })), 'cross-references work offline');
  await page.goBack();
  await page.locator('.tabs button', { hasText: 'Study' }).click();
  await page.getByRole('button', { name: /Daily devotional/ }).click();
  check(await ok(page.locator('.big-idea').waitFor({ timeout: 10000 })), 'the devotional works offline');
  await page.goBack();
  await page.getByRole('button', { name: /Christian books/ }).click();
  await page.locator('.book-row', { hasText: 'The Practice of the Presence of God' }).click();
  await page.getByRole('button', { name: 'Start reading' }).click();
  check(await ok(page.locator('.book-text p').first().waitFor({ timeout: 10000 })), 'Christian books work offline');
  await page.goBack(); await page.goBack(); await page.goBack();
  await page.getByRole('button', { name: /Bible overview/ }).click();
  check(await ok(page.locator('.fold').first().waitFor({ timeout: 10000 })), 'the Bible overview works offline');
  await page.goBack();
  await page.locator('.tabs button', { hasText: 'Bible' }).click();
  await page.locator('button[aria-label="Search the Bible"]').click();
  await page.locator('.topbar-input').fill('shepherd');
  await page.keyboard.press('Enter');
  check(await ok(page.getByText(/verses? found/).waitFor({ timeout: 20000 })), 'search works offline');
  await shot(page, '4-offline-search');
  await page.goBack();
  const pdfCode = await page.evaluate(async () => {
    const names = (await (await caches.open((await caches.keys()).find(n => n.startsWith('deeproot-shell-')))).keys()).map(r => r.url);
    const pdf = names.find(u => /assets\/pdf-.*\.js$/.test(u));
    return pdf ? (await fetch(pdf)).ok : false;
  });
  check(pdfCode, 'the PDF reader is saved too');
  await page.locator('.tabs button', { hasText: 'More' }).click();
  check(await ok(page.getByText('Ready. Everything is saved', { exact: false }).waitFor({ timeout: 5000 })), 'More still says Ready when offline');
  await page.context().setOffline(false);
}

// ---- When the content changes, it is saved again
{
  await page.evaluate(() => localStorage.setItem('deeproot.offlineVersion', 'older'));
  await page.getByRole('button', { name: 'Check for new content' }).click();
  check(await ok(page.locator('.saving-bar').waitFor({ timeout: 10000 })), 'changed content is saved again');
  check(await ok(page.getByText('Ready. Everything is saved', { exact: false }).waitFor({ timeout: 240000 })), 'and is ready afterwards');
  const v = await page.evaluate(async () => [localStorage.getItem('deeproot.offlineVersion'), (await (await fetch('data/files.json')).json()).version]);
  check(v[0] === v[1], 'the saved version matches the current content');
  await page.context().close();
}

check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join(' | ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
