// Checks the study tools: Today card, devotionals, chapter notes, quizzes, search, topics,
// dictionary, memory verses and the Bible overview, in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/stage4.test.mjs [screenshot folder]
import { webkit, devices } from 'playwright';

const url = process.env.URL ?? 'http://localhost:4173/';
const shots = process.argv[2];
const browser = await webkit.launch();
const errors = [];

let failed = 0;
const check = (ok, what) => { console.log(`${ok ? 'PASS' : 'FAIL'}  ${what}`); if (!ok) failed++; };
const ok = p => p.then(() => true, () => false);

async function newPage(date) {
  const context = await browser.newContext({ ...devices['iPhone 13'] });
  const page = await context.newPage();
  page.on('pageerror', e => errors.push(e.message));
  if (date) await page.clock.setFixedTime(new Date(date));
  return page;
}
const shot = async (page, name) => {
  if (!shots) return;
  await page.waitForTimeout(300); // let sheets finish sliding up
  await page.screenshot({ path: `${shots}/${name}.png` });
};
const title = (page, t) => page.waitForFunction(t => [...document.querySelectorAll('.page-title')].at(-1)?.textContent === t, t, { timeout: 10000 });

// ---- The Today card, and which Deeproot reading falls on which day
{
  const page = await newPage('2026-12-23T08:00:00');
  await page.goto(url);
  const today = page.getByRole('dialog', { name: 'Today' });
  check(await ok(today.waitFor({ timeout: 10000 })), 'the Today card opens with the app');
  await page.locator('.passage-text.big').waitFor();
  check((await today.innerText()).includes('Wednesday 23 December'), 'it shows the date');
  check(await ok(today.getByText('Today’s devotional · day 357').waitFor({ timeout: 5000 })), '23 December is Deeproot day 357 (as on Android)');
  await shot(page, '1-today');

  let opened = null;
  page.context().on('page', p => { opened = p.url(); });
  const popup = page.waitForEvent('popup', { timeout: 5000 }).catch(() => null);
  await today.getByRole('button', { name: 'Share to WhatsApp' }).click();
  const p = await popup;
  const waUrl = p ? p.url() : opened ?? '';
  check(waUrl.includes('wa.me') || waUrl.includes('whatsapp'), `Share to WhatsApp opens WhatsApp (${waUrl.slice(0, 60)}…)`);
  check(decodeURIComponent(waUrl.replace(/\+/g, ' ')).includes('Deeproot Daily, day 357'), 'the WhatsApp message carries the day\'s reading');
  if (p) await p.close();

  await today.getByRole('button', { name: 'Read devotional' }).click();
  await title(page, 'Daily devotional');
  check(await ok(page.getByText(/^Day 357 · /).waitFor({ timeout: 5000 })), 'Read devotional opens day 357');
  for (const h of ['Story', 'Reflection', 'Think about it', 'Declarations', 'Prayer']) {
    check(await page.locator('.fact-label', { hasText: h }).count() === 1, `the reading has its "${h}" section`);
  }
  await shot(page, '2-devotional');
  await page.getByRole('button', { name: 'Mark as read' }).click();
  check(await page.getByRole('button', { name: 'Read. Tap to undo' }).isVisible(), 'Mark as read');
  await page.reload();
  // Back on the reader after a reload; the Today card opens again.
  await page.getByRole('dialog', { name: 'Today' }).getByRole('button', { name: 'Read devotional' }).click();
  check(await ok(page.getByRole('button', { name: 'Read. Tap to undo' }).waitFor({ timeout: 5000 })), 'marked as read is kept after a reload');

  await page.getByRole('button', { name: /^Read / }).click(); // the Scripture chip
  check(await ok(page.locator('.sheet .passage-text').waitFor({ timeout: 5000 })), 'the Scripture chip shows the passage');
  await page.goBack();

  await page.getByRole('button', { name: 'Morning and Evening' }).click();
  check(await ok(page.locator('.big-idea').waitFor({ timeout: 5000 })), 'Morning and Evening shows a reading');
  await page.getByRole('button', { name: 'Evening', exact: true }).click();
  check(await page.getByRole('button', { name: 'Evening', exact: true }).evaluate(b => b.classList.contains('on')), 'Evening reading can be chosen');
  await page.getByRole('button', { name: 'Next day', exact: true }).click();
  check(await page.locator('.date-label').innerText() === 'Thursday 24 December', 'Next day moves to 24 December');
  check(await page.getByRole('button', { name: 'Go to today', exact: true }).isVisible(), '"Go to today" appears on another day');
  await page.getByRole('button', { name: 'Deeproot Daily', exact: true }).click();
  await page.context().close();
}
for (const [date, day, why] of [['2027-03-26T09:00:00', 101, 'Good Friday 2027'], ['2027-03-28T09:00:00', 103, 'Easter Sunday 2027'], ['2028-02-29T09:00:00', 59, '29 February repeats 28 February']]) {
  const page = await newPage(date);
  await page.goto(url);
  check(await ok(page.getByText(`Today’s devotional · day ${day}`).waitFor({ timeout: 10000 })), `${why} is Deeproot day ${day}`);
  await page.context().close();
}

// ---- Everything else, with the Today card closed
const page = await newPage();
await page.goto(url);
await page.getByRole('dialog', { name: 'Today' }).getByRole('button', { name: 'Close' }).click();
await page.waitForSelector('.verse');

async function open(book, chapter, testament = 'Old Testament') {
  await page.click('.topbar .title');
  await page.getByRole('button', { name: testament }).click();
  await page.getByRole('button', { name: book, exact: true }).click();
  await page.locator('.grid button', { hasText: new RegExp(`^${chapter}$`) }).click();
  await page.getByText('Read the whole chapter').click();
  await page.waitForFunction(t => document.querySelector('.chapter h1')?.textContent === t, `${book} ${chapter}`);
}

// Chapter notes
await open('Genesis', 1);
check(await ok(page.locator('.notes-title').waitFor({ timeout: 5000 })), 'Genesis 1 shows its notes title at the top');
await shot(page, '3-notes-button');
await page.getByRole('button', { name: /Summary, themes and background/ }).first().click();
await title(page, 'Genesis 1');
await page.locator('.fact-label', { hasText: 'Summary' }).waitFor();
for (const h of ['Summary', 'Main themes', 'Historical and cultural background', 'Key verses']) {
  check(await page.locator('.fact-label', { hasText: h }).count() >= 1, `notes have "${h}"`);
}
await page.getByRole('button', { name: 'About the book of Genesis' }).click();
check(await page.locator('.fold-body .fact-label', { hasText: 'Author' }).count() === 1, '"About the book" opens with the author');
await shot(page, '4-notes');
const person = page.locator('.fact-label', { hasText: 'People and places' });
if (await person.count()) {
  const chip = page.locator('.fact-label:has-text("People and places") + .chips .chip').first();
  const name = (await chip.innerText()).split('(')[0].trim();
  await chip.click();
  await title(page, 'Bible dictionary');
  check(await page.locator('.search-field input').inputValue() === name, `a person or place opens the dictionary at "${name}"`);
  const first = page.locator('.body .row').first();
  if (await ok(first.waitFor({ timeout: 5000 }))) {
    const term = await first.innerText();
    await first.click();
    await title(page, term);
    check((await page.locator('.passage-text').innerText()).length > 20, `the dictionary entry for ${term} opens`);
    await page.goBack();
  }
  await page.goBack();
}
await page.goBack();

// Quiz
await open('Matthew', 1, 'New Testament');
const quizButton = page.getByRole('button', { name: /Chapter quiz/ });
check(await ok(quizButton.waitFor({ timeout: 5000 })), 'Matthew 1 has a Chapter quiz button');
check((await quizButton.innerText()).includes('Tap to test what you have read'), 'quiz button invites a first try');
await quizButton.click();
await title(page, 'Matthew 1 quiz');
await page.locator('.quiz-prompt').waitFor();
let answered = 0;
for (let i = 0; i < 40; i++) {
  if (await page.locator('.quiz-score').count()) break;
  if (await page.locator('.option').count()) {
    await page.locator('.option').first().click();
    if (i === 0) {
      check(await page.locator('.verdict').count() === 1, 'choosing an answer says whether it was right');
      await shot(page, '5-quiz');
    }
    await page.locator('.overlay .btn.filled', { hasText: /^Next$/ }).click();
  } else if (await page.getByRole('button', { name: 'Show a model answer' }).count()) {
    await page.getByRole('button', { name: 'Show a model answer' }).click();
    await page.getByRole('button', { name: 'Yes, mostly' }).click();
  } else if (await page.getByRole('button', { name: 'Skip' }).count()) {
    await page.getByRole('button', { name: 'Skip' }).click();
  } else break;
  answered++;
}
check(await page.locator('.quiz-score').count() === 1, `the quiz ends with a score after ${answered} questions`);
const score = await page.locator('.quiz-score').innerText();
await shot(page, '6-quiz-score');
await page.goBack();
check(await ok(page.getByText(/best score is \d+%/).waitFor({ timeout: 5000 })), `the quiz button shows the best score (${score})`);

// Search
await page.getByRole('button', { name: 'Search the Bible' }).click();
await page.locator('.topbar-input').fill('love one another');
check(await ok(page.getByText(/verses? found/).waitFor({ timeout: 20000 })), 'searching words finds verses');
const found = await page.getByText(/verses? found/).innerText();
check(/^\d+ verses found$/.test(found) && Number(found.split(' ')[0]) > 5, `"love one another" (${found})`);
await shot(page, '7-search');
await page.getByRole('button', { name: 'Old Testament' }).click();
check(await ok(page.waitForFunction(f => !document.body.innerText.includes(f), found, { timeout: 20000 })), 'Old Testament only changes the results');
await page.locator('.topbar-input').fill('Psalm 23');
await page.getByRole('button', { name: 'Go to Psalms 23' }).click();
await page.waitForFunction(() => document.querySelector('.chapter h1')?.textContent === 'Psalms 23');
check(true, 'typing Psalm 23 offers "Go to Psalms 23", which opens it');
await page.getByRole('button', { name: 'Search the Bible' }).click();
await page.locator('.topbar-input').fill('G26');
check(await ok(page.getByText(/verses? found/).waitFor({ timeout: 20000 })), 'a Strong\'s number (G26) finds verses');
await page.goBack();

// Study tab
await page.locator('.tabs button', { hasText: 'Study' }).click();
check(await ok(page.getByText('Did you know?').waitFor({ timeout: 5000 })), 'the Study tab starts with a tip');
const tip1 = await page.locator('.tip-card p').innerText();
await page.getByRole('button', { name: 'Another tip' }).click();
check(await page.locator('.tip-card p').innerText() !== tip1, '"Another tip" shows the next one');
await shot(page, '8-study-tab');

// Topics
await page.getByRole('button', { name: /^What does the Bible say about/ }).click();
await page.locator('.search-field input').fill('anxiety');
const topicRow = page.locator('.body .row', { hasText: /^Anxiety/ }).first();
check(await ok(topicRow.waitFor({ timeout: 10000 })), 'the topic list finds "Anxiety"');
await topicRow.click();
await title(page, 'Anxiety').catch(() => {});
check(await ok(page.locator('.body .row').first().waitFor({ timeout: 10000 })), 'a topic shows its verses');
await shot(page, '9-topic');
await page.goBack(); await page.goBack();

// Memory verses: add one from the Bible, then practise it
await page.locator('.tabs button', { hasText: 'Bible' }).click();
await page.locator('[data-v="1"]').click();
await page.getByRole('button', { name: 'Add to memory verses' }).click();
check(await ok(page.getByText('Added. Practise it under Study, Memory verses').waitFor({ timeout: 3000 })), 'a verse can be added to memory verses');
await page.locator('.tabs button', { hasText: 'Study' }).click();
check(await page.getByText('1 verses, 1 to review today').isVisible(), 'the Study tab counts it as due today');
await page.getByRole('button', { name: /^Memory verses/ }).click();
await page.getByRole('button', { name: 'Practise now' }).click();
await page.getByRole('button', { name: 'First letters' }).click();
check(/^[A-Z]_* /.test(await page.locator('.verse-card').innerText()), 'First letters hides all but the first letter of each word');
await shot(page, '10-memory');
await page.getByRole('button', { name: 'Show verse' }).click();
await page.getByRole('button', { name: 'I knew it' }).click();
check(await page.getByText('Practice finished. You knew 1 of 1.').isVisible(), 'practice ends with a count');
check(await ok(page.getByText(/Learning\s+·\s+next review/).waitFor({ timeout: 3000 })), 'the verse moves to Learning, due later');
await page.goBack();

// Bible overview
await page.getByRole('button', { name: /^Bible overview/ }).click();
await page.getByRole('button', { name: 'What the Bible is' }).click();
const refChip = page.locator('.fold-body .chip:not([disabled])').first();
await refChip.click();
check(await ok(page.locator('.sheet .passage-text, .sheet .note').first().waitFor({ timeout: 5000 })), 'a reference in the overview opens in a box');
await shot(page, '11-overview');
await page.getByRole('button', { name: 'Open in the Bible' }).click();
check(await ok(page.waitForFunction(() => !document.querySelector('.overlay') && document.querySelector('.chapter h1'), null, { timeout: 5000 })), '"Open in the Bible" goes to the Bible tab');

check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join('; ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
