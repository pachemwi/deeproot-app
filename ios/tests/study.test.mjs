// Checks tapping a verse, highlights, bookmarks and the study page, in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/study.test.mjs [screenshot folder]
import { webkit, devices } from 'playwright';

const url = process.env.URL ?? 'http://localhost:4173/';
const shots = process.argv[2];
const browser = await webkit.launch();
const page = await browser.newPage({ ...devices['iPhone 13'] });
// The Today card is tested in stage4.test.mjs; here it would cover the reader.
await page.addInitScript(() => localStorage.setItem('deeproot.verseOfDay', 'false'));
const errors = [];
page.on('pageerror', e => errors.push(e.message));

let failed = 0;
const check = (ok, what) => { console.log(`${ok ? 'PASS' : 'FAIL'}  ${what}`); if (!ok) failed++; };
const shot = async name => { if (shots) await page.screenshot({ path: `${shots}/${name}.png` }); };
const waitTitle = t => page.waitForFunction(t => document.querySelector('.page-title')?.textContent === t, t);

async function open(book, chapter, verse) {
  await page.click('.topbar .title');
  await page.getByRole('button', { name: book.testament ?? 'New Testament' }).click();
  await page.getByRole('button', { name: book.name, exact: true }).click();
  await page.locator('.grid button', { hasText: new RegExp(`^${chapter}$`) }).click();
  if (verse) await page.locator('.grid button', { hasText: new RegExp(`^${verse}$`) }).click();
  else await page.getByText('Read the whole chapter').click();
  await page.waitForFunction(t => document.querySelector('.chapter h1')?.textContent === t, `${book.name} ${chapter}`);
}

await page.goto(url);
await page.waitForSelector('.verse');
await open({ name: 'Romans' }, 8, 28);

// ---- The verse sheet
await page.locator('[data-v="28"]').click();
await page.waitForSelector('.sheet');
check(await page.locator('.sheet h3').innerText() === 'Romans 8:28', 'tapping verse 28 opens its sheet');
await page.waitForFunction(() => document.querySelector('.sheet-text')?.textContent.startsWith('And we know'), null, { timeout: 5000 }).catch(() => {});
check((await page.locator('.sheet-text').innerText()).startsWith('And we know'), 'sheet shows the verse text');
await page.waitForTimeout(400); // let the sheet finish sliding up
await shot('1-sheet');

await page.getByRole('button', { name: 'Yellow highlight' }).click();
await page.waitForSelector('.sheet', { state: 'detached' });
const bg = await page.locator('[data-v="28"]').evaluate(el => el.style.background);
check(bg.includes('255, 238, 153') || bg.includes('#ffee99'), 'yellow highlight shows on the verse');

await page.locator('[data-v="28"]').click();
await page.getByRole('button', { name: 'Bookmark this verse' }).click();
check(await page.locator('[data-v="28"] .star').count() === 1, 'bookmark star shows');

await page.reload();
await page.waitForSelector('[data-v="28"]');
check((await page.locator('[data-v="28"]').evaluate(el => el.style.background)) !== '', 'highlight kept after reload');
check(await page.locator('[data-v="28"] .star').count() === 1, 'bookmark kept after reload');
await shot('2-marked');

await page.locator('[data-v="28"]').click();
check(await page.getByRole('button', { name: 'Remove bookmark' }).isVisible(), 'sheet offers "Remove bookmark"');
await page.goBack();
check(await page.locator('.sheet').count() === 0, 'Back closes the sheet');

// ---- Study page: words
await page.locator('[data-v="28"]').click();
await page.getByRole('button', { name: 'Study this verse' }).click();
await waitTitle('Romans 8:28');
await page.waitForSelector('.verse-card');
const wordRows = await page.locator('.body .row').count();
check(wordRows > 5, `Words tab lists the Greek words (${wordRows})`);
await shot('3-words');
await page.locator('.body .row').first().click();
await page.waitForSelector('.lemma');
check(/Greek\s+·\s+Strong's G\d+/.test(await page.locator('.sheet .accent').innerText()), 'word sheet shows a Greek Strong\'s entry');
await page.waitForTimeout(400);
await shot('4-word');
await page.getByRole('button', { name: 'Find every verse with this word' }).click();
await page.waitForFunction(() => /\(G\d+\)$/.test([...document.querySelectorAll('.page-title')].at(-1)?.textContent ?? ''));
const search = page.locator('.overlay').last();
await search.locator('.note').waitFor({ timeout: 30000 });
const found = await search.locator('.note').innerText();
await shot('4b-word-search');
check(/\d+ verse/.test(found), `word search finds verses (${found})`);
await page.goBack();
await waitTitle('Romans 8:28');

// ---- Commentary and versions
await page.getByRole('button', { name: 'Commentary', exact: true }).click();
const names = await page.locator('.comment h4').allInnerTexts();
check(names.includes("Barnes' Notes on the New Testament") && names.includes('Jamieson, Fausset and Brown'), `Romans 8:28 has both commentaries (${names.join(', ')})`);
check(await page.locator('.link-card', { hasText: 'EasyEnglish' }).count() === 1, 'EasyEnglish link shown');
await shot('5-commentary');
await page.getByRole('button', { name: 'Versions', exact: true }).click();
check(await page.locator('.body .row.static').count() === 4, 'Versions tab shows all 4 translations');

// ---- Stepping through verses and chapters
await page.getByRole('button', { name: /Next verse/ }).click();
await waitTitle('Romans 8:29');
check(true, 'Next verse goes to Romans 8:29');
await page.goBack(); // back to the reader, which followed along
await page.waitForSelector('.verse.focus');
check(await page.locator('.verse.focus').getAttribute('data-v') === '29', 'the reader followed to verse 29');

await page.locator('[data-v="39"]').click();
await page.getByRole('button', { name: 'Study this verse' }).click();
await waitTitle('Romans 8:39');
check(await page.getByRole('button', { name: /Next chapter/ }).waitFor({ timeout: 5000 }).then(() => true, () => false), 'last verse offers "Next chapter"');
await page.getByRole('button', { name: /Next chapter/ }).click();
await waitTitle('Romans 9:1');
await page.getByRole('button', { name: /Previous chapter/ }).click();
await waitTitle('Romans 8:39');
check(true, 'Next chapter → Romans 9:1, Previous chapter → Romans 8:39');

// ---- Cross-references and the way back
await page.getByRole('button', { name: 'Cross-references', exact: true }).click();
await page.getByText('Show in').waitFor();
const firstRef = await page.locator('.body .row .accent').first().innerText();
const kjvText = await page.locator('.body .row').first().locator('div').nth(1).innerText();
await page.getByRole('button', { name: 'WEB', exact: true }).click();
await page.waitForFunction(k => { const r = document.querySelector('.body .row div:nth-child(2)'); return r && r.textContent !== k; }, kjvText, { timeout: 10000 })
  .then(() => check(true, 'cross-references switch to the WEB wording'), () => check(false, 'cross-references switch to the WEB wording'));
await shot('5b-xref-web');
await page.locator('.body .row').first().click();
await page.waitForSelector('.return-bar');
await page.waitForFunction(() => !document.querySelector('.overlay') && document.querySelector('.verse.focus'));
check(await page.locator('.return-bar').innerText() === 'Back to Romans 8:39', `following ${firstRef} offers "Back to Romans 8:39"`);
await shot('6-return');
const focusTop = () => page.locator('[data-v="28"]').evaluate(el => el.getBoundingClientRect().top);
check(await page.waitForFunction(() => { const el = document.querySelector('[data-v="28"]'); return el && Math.abs(el.getBoundingClientRect().top - 400) < 300; }, null, { timeout: 3000 }).then(() => true, () => false), 'John 10:28 is in view');
await page.waitForTimeout(3000); // the outline fades; the page must stay where it is
check(Math.abs(await focusTop() - 400) < 300, 'the page stays at verse 28 after the outline fades');
await page.locator('[data-v="28"]').click();
await page.getByRole('button', { name: 'Study this verse' }).click();
await waitTitle('John 10:28');
await page.goBack(); await page.waitForFunction(() => !document.querySelector('.overlay'));
await page.waitForTimeout(300);
check(Math.abs(await focusTop() - 400) < 300, 'closing the study page keeps the place in the chapter');
await page.locator('.return-main').click();
await page.waitForFunction(() => document.querySelector('.chapter h1')?.textContent === 'Romans 8');
check(await page.locator('.return-bar').count() === 0, 'going back returns to Romans 8 and hides the bar');

// ---- Old Testament: Jamieson-Fausset-Brown only
await open({ name: 'Genesis', testament: 'Old Testament' }, 1, 1);
await page.locator('[data-v="1"]').click();
await page.getByRole('button', { name: 'Study this verse' }).click();
await waitTitle('Genesis 1:1');
check((await page.locator('.body .row .tag').first().innerText()).startsWith('H'), 'Genesis 1:1 words are Hebrew');
await page.getByRole('button', { name: 'Commentary', exact: true }).click();
const ot = await page.locator('.comment h4').allInnerTexts();
check(ot.length === 1 && ot[0] === 'Jamieson, Fausset and Brown', `Genesis 1:1 has Jamieson-Fausset-Brown (${ot.join(', ')})`);

// ---- A tab tapped with a page open does not hang
await page.goBack();
await page.locator('[data-v="2"]').click();
await page.waitForSelector('.sheet');
// The sheet covers the tab bar, so press the tab's button directly (this used to freeze the page).
await page.locator('.tabs button', { hasText: 'Plans' }).evaluate(b => b.click());
await page.waitForTimeout(500);
check(await page.locator('.tab-title', { hasText: 'Reading plans' }).isVisible(), 'tapping a tab with the sheet open moves to that tab');

check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join('; ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
