// Checks stage 5: reading plans, the journal, saved verses, Christian books and PDFs, backups,
// settings and the guide, in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/stage5.test.mjs [screenshot folder]
import { webkit, devices } from 'playwright';
import { readFileSync } from 'node:fs';

const url = process.env.URL ?? 'http://localhost:4173/';
const shots = process.argv[2];
const browser = await webkit.launch();
const errors = [];

let failed = 0;
const check = (ok, what) => { console.log(`${ok ? 'PASS' : 'FAIL'}  ${what}`); if (!ok) failed++; };
const ok = p => p.then(() => true, () => false);

/** A new phone, with the Today card off. [storage] is put in place before the app starts. */
async function newPage(date, storage = {}) {
  const context = await browser.newContext({ ...devices['iPhone 13'], acceptDownloads: true });
  await context.addInitScript(s => {
    if (sessionStorage.getItem('seeded')) return;
    sessionStorage.setItem('seeded', '1');
    localStorage.setItem('deeproot.verseOfDay', 'false');
    for (const [k, v] of Object.entries(s)) localStorage.setItem(k, v);
  }, storage);
  const page = await context.newPage();
  page.on('pageerror', e => errors.push(e.message));
  if (date) await page.clock.setFixedTime(new Date(date));
  await page.goto(url);
  return page;
}
const shot = async (page, name) => {
  if (!shots) return;
  await page.waitForTimeout(300);
  await page.screenshot({ path: `${shots}/${name}.png` });
};
const title = (page, t) => page.waitForFunction(t => [...document.querySelectorAll('.page-title')].at(-1)?.textContent === t, t, { timeout: 10000 });
const tabTo = (page, name) => page.locator('.tabs button', { hasText: name }).click();
const text = async loc => (await loc.innerText()).replace(/\s+/g, ' ');

/** A small two-page PDF, made here so the test needs no file of its own. */
function tinyPdf() {
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 400] /Contents 5 0 R /Resources << /Font << /F1 6 0 R >> >> >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 400] /Contents 5 0 R /Resources << /Font << /F1 6 0 R >> >> >>',
    null,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
  ];
  const stream = 'BT /F1 24 Tf 40 300 Td (Hello) Tj ET';
  objects[4] = `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`;
  let out = '%PDF-1.4\n';
  const offsets = [];
  objects.forEach((o, i) => { offsets.push(out.length); out += `${i + 1} 0 obj\n${o}\nendobj\n`; });
  const xref = out.length;
  out += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  for (const o of offsets) out += `${String(o).padStart(10, '0')} 00000 n \n`;
  out += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF`;
  return Buffer.from(out, 'latin1');
}

// ---- Reading plans
{
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'Plans');
  check(await ok(page.getByText('Choose a plan').waitFor({ timeout: 5000 })), 'the Plans tab offers plans to choose');
  check(await page.locator('.plan-card').count() === 9, 'all nine plans are listed');
  check(await ok(page.getByText('No reading streak yet.', { exact: false }).waitFor({ timeout: 3000 })), 'no streak before any reading');
  await shot(page, '1-plans');
  await page.locator('.plan-card', { hasText: "New believer's path in 1 year" }).getByRole('button', { name: 'Start today' }).click();
  await title(page, "New believer's path in 1 year");
  const day1 = page.locator('[data-day="1"]');
  check((await text(day1)).includes('Day 1 · Today'), 'Day 1 is today');
  check((await day1.locator('.chip').allInnerTexts()).join('|') === 'John 1–2', 'Day 1 is John 1–2 (as on Android)');
  check((await page.locator('[data-day="2"] .chip').allInnerTexts()).join('|') === 'John 3–4', 'Day 2 is John 3–4 (as on Android)');
  const last = await page.locator('[data-day="365"] .chip').allInnerTexts();
  check(last.at(-1) === 'Malachi 1–4', `the plan ends with Malachi 1–4 on Day 365 (${last.join(', ')})`);
  check((await text(page.locator('[data-day="2"]'))).includes('Fri 25 Dec 2026'), 'Day 2 shows its date');
  await day1.locator('.tick').check();
  check(await ok(page.locator('.overlay').getByText("Today's reading is done").waitFor({ timeout: 3000 })), 'ticking today gives "Today\'s reading is done"');
  check(await ok(page.locator('.overlay').getByText('Reading streak: 1 day').waitFor({ timeout: 3000 })), 'and a streak of 1 day');
  await shot(page, '2-plan');

  await page.locator('[data-day="2"] .chip').click();
  check(await ok(page.locator('.chapter h1', { hasText: 'John 3' }).waitFor({ timeout: 5000 })), 'tapping a reading opens it in the Bible tab');
  const backBtn = page.getByRole('button', { name: 'Back to reading plan' });
  check(await ok(backBtn.waitFor({ timeout: 5000 })), 'the chapter has a Back to reading plan button');
  await shot(page, '3-back-to-plan');
  await backBtn.click();
  await title(page, "New believer's path in 1 year");
  check(true, 'Back to reading plan returns to the plan');
  await page.goBack();
  const card = page.locator('.plan-card', { hasText: "New believer's path in 1 year" });
  check((await text(card)).includes('1 of 365 days read · 0%'), 'the plan card shows progress');
  check((await text(card)).includes('Next: Day 2 · John 3–4'), 'and the next reading');
  check(await ok(page.getByText('Start another plan').waitFor({ timeout: 3000 })), 'other plans are under Start another plan');

  // Whole Bible in 1 year gives an Old and a New Testament reading each day.
  await page.locator('.plan-card', { hasText: 'Whole Bible in 1 year' }).getByRole('button', { name: 'Start today' }).click();
  await title(page, 'Whole Bible in 1 year');
  const d1 = await page.locator('[data-day="1"] .chip').allInnerTexts();
  check(d1.length === 2 && d1[0].startsWith('Genesis') && d1[1].startsWith('Matthew'), `Whole Bible day 1 has Genesis and Matthew (${d1.join(', ')})`);
  await page.getByRole('button', { name: 'Plan options' }).click();
  await page.getByRole('button', { name: 'Leave this plan' }).click();
  await page.getByRole('dialog', { name: 'Leave this plan?' }).getByRole('button', { name: 'Leave plan' }).click();
  check(await ok(page.locator('.tab-title', { hasText: 'Reading plans' }).waitFor({ timeout: 3000 })), 'leaving a plan goes back to the Plans tab');
  check(await page.locator('.plan-card', { hasText: 'Whole Bible in 1 year' }).getByRole('button', { name: 'Start today' }).isVisible(), 'the plan left can be started again');
  await page.context().close();
}

// ---- Falling behind, and moving the schedule
{
  const start = Math.floor(Date.UTC(2026, 11, 20) / 86400000); // Day 1 on 20 December
  const page = await newPage('2026-12-24T09:00:00', {
    'deeproot.plans': JSON.stringify({ nt1: { start, done: { 1: Date.UTC(2026, 11, 20, 9) } } }),
  });
  await tabTo(page, 'Plans');
  const card = page.locator('.plan-card', { hasText: 'New Testament in 1 year' });
  check((await text(card)).includes('3 days behind'), 'reading Day 1 only, by Day 5, is 3 days behind');
  await card.click();
  await title(page, 'New Testament in 1 year');
  check((await text(page.locator('[data-day="2"]'))).includes('missed'), 'missed days are marked');
  await page.getByRole('button', { name: 'Move schedule to today' }).click();
  check(await ok(page.locator('.overlay').getByText('On track').waitFor({ timeout: 3000 })), 'Move schedule to today puts the plan on track');
  check((await text(page.locator('[data-day="2"]'))).includes('Day 2 · Today'), 'and Day 2 becomes today');
  await page.context().close();
}

// ---- Journal, and journal notes from a verse and a devotional
let backupText = '';
{
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'Journal');
  check(await ok(page.getByText('Nothing written yet.', { exact: false }).waitFor({ timeout: 3000 })), 'the journal starts empty');
  await page.getByRole('button', { name: 'New entry' }).click();
  await title(page, 'Thu 24 Dec 2026');
  await page.goBack();
  check(await page.locator('.journal-row').count() === 0, 'an entry left empty is not kept');

  await page.getByRole('button', { name: 'New entry' }).click();
  await page.getByLabel('Title').fill('Thankful');
  await page.getByLabel('Entry').fill('For family and for grace.\nAnd for rain.');
  await shot(page, '4-entry');
  await page.goBack();
  const row = page.locator('.journal-row').first();
  check((await text(row)).includes('Thankful') && (await text(row)).includes('For family'), 'the entry is listed with its title and words');

  await page.getByPlaceholder('Search your journal').fill('rain');
  check(await page.locator('.journal-row').count() === 1, 'search finds it');
  await page.getByPlaceholder('Search your journal').fill('zebra');
  check(await ok(page.getByText('No entries contain these words.').waitFor({ timeout: 3000 })), 'search with no match says so');
  await page.getByPlaceholder('Search your journal').fill('');

  // From a verse
  await tabTo(page, 'Bible');
  await page.locator('[data-v="3"]').click();
  await page.getByRole('button', { name: 'Write a journal note' }).click();
  await title(page, 'Thu 24 Dec 2026');
  const ref = page.locator('.link-card');
  check(await ok(ref.getByText('John 1:3').waitFor({ timeout: 5000 })), 'a note from a verse shows the verse reference');
  check(await ok(ref.getByText('All things were made by him', { exact: false }).waitFor({ timeout: 5000 })), 'and the verse itself');
  await page.getByLabel('Entry').fill('Everything was made through him.');
  await page.goBack();
  await tabTo(page, 'Journal');
  check((await text(page.locator('.journal-row').first())).includes('John 1:3'), 'the note is listed with its reference');

  // Delete
  await page.locator('.journal-row', { hasText: 'Thankful' }).click();
  await page.getByRole('button', { name: 'Delete' }).click();
  await page.getByRole('dialog', { name: 'Delete this entry?' }).getByRole('button', { name: 'Delete' }).click();
  check(await ok(page.locator('.tab-title', { hasText: 'Journal' }).waitFor({ timeout: 3000 })), 'deleting returns to the journal');
  check(await page.locator('.journal-row').count() === 1, 'the deleted entry is gone');

  // From the devotional
  await tabTo(page, 'Study');
  await page.getByRole('button', { name: /Daily devotional/ }).click();
  await title(page, 'Daily devotional');
  await page.getByRole('button', { name: 'Journal note' }).click();
  check(await ok(page.locator('.link-card .accent').waitFor({ timeout: 5000 })), 'Journal note on the devotional starts a note about its passage');
  await page.goBack();
  await page.goBack();

  // ---- Saved verses
  await tabTo(page, 'Bible');
  await page.locator('[data-v="1"]').click();
  await page.getByRole('button', { name: 'Bookmark this verse' }).click();
  await page.locator('[data-v="14"]').click();
  await page.getByRole('button', { name: 'Green highlight' }).click();
  await tabTo(page, 'More');
  await page.getByRole('button', { name: /Saved verses/ }).click();
  await title(page, 'Saved verses');
  check(await ok(page.getByRole('button', { name: 'Bookmarks (1)' }).waitFor({ timeout: 3000 })), 'Saved verses counts the bookmark');
  check(await ok(page.getByText('In the beginning was the Word', { exact: false }).waitFor({ timeout: 5000 })), 'and shows the bookmarked verse');
  await page.getByRole('button', { name: 'Highlights (1)' }).click();
  check(await ok(page.getByText('John 1:14').waitFor({ timeout: 3000 })), 'Highlights lists the highlighted verse');
  check(await page.locator('.colour-bar').count() === 1, 'with its colour');
  await shot(page, '5-saved');
  await page.goBack();

  // ---- Back up to a file
  const [download] = await Promise.all([
    page.waitForEvent('download', { timeout: 10000 }),
    page.getByRole('button', { name: /Back up to a file/ }).click(),
  ]);
  check(download.suggestedFilename() === 'deeproot-backup-2026-12-24.json', `the backup is named by date (${download.suggestedFilename()})`);
  backupText = readFileSync(await download.path(), 'utf8');
  const b = JSON.parse(backupText);
  check(b.app === 'com.pcm.bibleapp' && b.format === 1, 'the backup has the Android app\'s layout');
  check(b.journal.length === 1 && b.bookmarks.length === 1 && b.highlights.length === 1, 'it holds the journal, bookmark and highlight');
  check(b.journal.some(j => j.b === 43 && j.c === 1 && j.v === 3), 'with the note\'s verse');
  check(await ok(page.getByText('Last backup: Thursday 24 December 2026', { exact: false }).waitFor({ timeout: 3000 })), 'More shows when the last backup was made');
  await page.context().close();
}

// ---- Restore, on a new phone
{
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'More');
  await page.locator('input[type=file][accept*="json"]').setInputFiles({ name: 'not-a-backup.json', mimeType: 'application/json', buffer: Buffer.from('{"hello":1}') });
  await page.getByRole('dialog', { name: 'Restore this backup?' }).getByRole('button', { name: 'Restore' }).click();
  check(await ok(page.getByText('Nothing was changed.', { exact: false }).waitFor({ timeout: 3000 })), 'a file that is not a backup changes nothing');

  await page.locator('input[type=file][accept*="json"]').setInputFiles({ name: 'backup.json', mimeType: 'application/json', buffer: Buffer.from(backupText) });
  await page.getByRole('dialog', { name: 'Restore this backup?' }).getByRole('button', { name: 'Restore' }).click();
  check(await ok(page.getByText('Backup restored').waitFor({ timeout: 3000 })), 'restoring says Backup restored');
  await tabTo(page, 'Journal');
  check(await ok(page.locator('.journal-row', { hasText: 'John 1:3' }).waitFor({ timeout: 3000 })), 'the journal is back');
  await page.context().close();
}

// ---- A backup made by the Android app restores here
{
  const android = {
    app: 'com.pcm.bibleapp', format: 1, exported: Date.UTC(2026, 11, 1),
    bookmarks: [{ b: 19, c: 23, v: 1, created: 1 }],
    highlights: [{ b: 45, c: 8, v: 28, color: 2, created: 1 }],
    plans: [{ id: 'nt1', start: '2026-12-22' }],
    plan_days: [{ plan: 'nt1', day: 1, done_at: Date.UTC(2026, 11, 22, 8) }],
    journal: [{ id: 7, created: Date.UTC(2026, 11, 2), updated: Date.UTC(2026, 11, 2), title: 'From Android', body: 'Hello', b: 19, c: 23, v: 1 }],
    memory: [{ b: 43, c: 3, v: 16, added: 1, level: 2, due: 20800, reviews: 3 }],
    quiz: [{ b: 43, c: 3, best: 90, last: 80, attempts: 2, taken: 1 }],
    devotions: [{ src: 'DEEP', day: '2026-12-01', part: 'am', read_at: 1 }],
    book_place: [{ book: 'pilgrim', seq: 4, opened: 1 }],
    my_books: [{ uri: 'content://x', title: 'Mine', page: 3, added: 1 }],
    preferences: { settings: { translation: { t: 's', v: 'WEB' } } },
  };
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'More');
  await page.locator('input[type=file][accept*="json"]').setInputFiles({ name: 'android.json', mimeType: 'application/json', buffer: Buffer.from(JSON.stringify(android)) });
  await page.getByRole('dialog', { name: 'Restore this backup?' }).getByRole('button', { name: 'Restore' }).click();
  await page.getByText('Backup restored').waitFor({ timeout: 3000 });
  await tabTo(page, 'Plans');
  const card = page.locator('.plan-card', { hasText: 'New Testament in 1 year' });
  check((await text(card)).includes('1 of 365 days read'), 'an Android backup brings back plan progress');
  check((await text(card)).includes('1 day behind'), 'with its start date (Day 3 today, Day 2 unread)');
  await tabTo(page, 'Journal');
  check((await text(page.locator('.journal-row').first())).includes('From Android') && (await text(page.locator('.journal-row').first())).includes('Psalms 23:1'),
    'and the journal, with its verse');
  await tabTo(page, 'Study');
  await page.getByRole('button', { name: /Christian books/ }).click();
  check(await ok(page.getByText('You are at part 4 of 23').waitFor({ timeout: 5000 })), 'and the place in each book');
  await page.context().close();
}

// ---- Christian books and PDFs
{
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'Study');
  await page.getByRole('button', { name: /Christian books/ }).click();
  await title(page, 'Christian books');
  await page.locator('.book-row').first().waitFor({ timeout: 5000 });
  check(await page.locator('.book-row').count() === 11, 'the eleven classics are listed');
  await shot(page, '6-books');
  await page.locator('.book-row', { hasText: "The Pilgrim's Progress" }).click();
  await title(page, "The Pilgrim's Progress");
  check(await ok(page.locator('.overlay').last().getByText('John Bunyan').waitFor({ timeout: 3000 })), 'a book shows its author');
  await page.getByRole('button', { name: 'Start reading' }).click();
  check(await ok(page.getByText('WHEN at the first I took my pen in hand').waitFor({ timeout: 5000 })), 'Start reading opens part 1');
  check(await page.locator('.book-text .reading-title').innerText() === "THE AUTHOR'S APOLOGY FOR HIS BOOK", 'with its title');
  await shot(page, '7-book-text');
  await page.locator('.book-text').getByRole('button', { name: 'Next' }).click();
  await page.waitForTimeout(300);
  check(await ok(page.getByText('As I walked through the wilderness of this world', { exact: false }).waitFor({ timeout: 5000 })), 'Next moves to part 2');
  check(await page.locator('.book-text .reading-title').innerText() === 'THE FIRST STAGE', 'with its title shown once, not repeated in the text');
  await page.goBack();
  check(await ok(page.getByRole('button', { name: 'Continue reading' }).waitFor({ timeout: 3000 })), 'Back returns to the contents, now with Continue reading');
  await page.goBack();
  check(await ok(page.getByText('You are at part 2 of 23').waitFor({ timeout: 3000 })), 'the library shows the part reached');

  // A PDF of the reader's own
  await page.locator('input[type=file][accept*="pdf"]').setInputFiles({ name: 'My_Prayer_Book.pdf', mimeType: 'application/pdf', buffer: tinyPdf() });
  const mine = page.locator('.row', { hasText: 'My Prayer Book' });
  const listed = await ok(mine.waitFor({ timeout: 5000 }));
  check(listed, `an added PDF is listed by its name${listed ? '' : ' (' + (await page.locator('.toast').allInnerTexts()).join() + ')'}`);
  await mine.getByText('My Prayer Book').click();
  await title(page, 'My Prayer Book');
  check(await ok(page.getByText('1 of 2').waitFor({ timeout: 15000 })), 'the PDF opens with its page count');
  const drawn = await page.waitForFunction(() => {
    const c = document.querySelector('canvas[data-page="0"]');
    return c && c.width > 300;
  }, null, { timeout: 15000 }).then(() => true, () => false);
  check(drawn, 'its first page is drawn');
  await shot(page, '8-pdf');
  await page.getByRole('button', { name: 'Zoom' }).click();
  check(await ok(page.getByRole('button', { name: 'Zoom 1.5x' }).waitFor({ timeout: 3000 })), 'Zoom enlarges the pages');
  await page.goBack();
  await mine.getByRole('button', { name: 'Remove My Prayer Book' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Remove' }).click();
  check(await page.locator('.row', { hasText: 'My Prayer Book' }).count() === 0, 'a PDF can be removed from the list');
  await page.context().close();
}

// ---- More: settings and the guide
{
  const page = await newPage('2026-12-24T09:00:00');
  await tabTo(page, 'More');
  check(await ok(page.getByText('pcmwila@gmail.com').waitFor({ timeout: 3000 })), 'More shows the contact details');
  await shot(page, '9-more');
  await page.getByRole('button', { name: /^Settings/ }).click();
  await title(page, 'Settings');
  await page.getByRole('button', { name: 'WEB', exact: true }).click();
  check(await ok(page.getByText('Keep the screen on while the app is open').waitFor({ timeout: 3000 })), 'Settings has Keep the screen on');
  await page.getByRole('button', { name: 'Clean' }).click();
  await shot(page, '10-settings');
  await page.goBack();
  await tabTo(page, 'Bible');
  check(await page.locator('.topbar .text-btn').last().innerText() === 'WEB', 'choosing WEB in Settings changes the translation');
  await tabTo(page, 'More');
  await page.getByRole('button', { name: /How to use the app/ }).click();
  await title(page, 'How to use the app');
  const topics = await page.locator('.help-topic h3').allInnerTexts();
  check(topics.length === 11 && topics.includes('Reading plans') && topics.includes('Listening to the Bible') && !topics.includes('Alarms'), `the guide has 11 topics, with Listening and without Alarms (${topics.length})`);
  await shot(page, '11-help');
  await page.context().close();
}

check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join(' | ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
