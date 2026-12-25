// Checks "Now that you are born again" on the Study tab, in WebKit on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/bornagain.test.mjs [screenshot folder]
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
const top = page => page.locator('.overlay').last();

const context = await browser.newContext(devices['iPhone 13']);
await context.addInitScript(() => {
  if (sessionStorage.getItem('seeded')) return;
  sessionStorage.setItem('seeded', '1');
  localStorage.setItem('deeproot.verseOfDay', 'false');
});
const page = await context.newPage();
page.on('pageerror', e => errors.push(e.message));
await page.goto(url);

await page.locator('.tabs button', { hasText: 'Study' }).click();
const card = page.locator('.ba-card');
check(await ok(card.waitFor({ timeout: 10000 })), 'the Study tab has the "Just given your life to Christ?" card');
check((await card.innerText()).includes('Start here'), 'the card says Start here');
const cardTop = await card.boundingBox();
const tipTop = await page.locator('.tip-card:not(.ba-card)').first().boundingBox();
check(cardTop && tipTop && cardTop.y < tipTop.y, 'the card comes before the Did you know tip');
await shot(page, '1-study');

await card.click();
check(await ok(title(page, 'Born again')), 'the card opens the Born again page');
check(await ok(top(page).getByText('Now that you are born again', { exact: true }).waitFor({ timeout: 5000 })), 'the page has its title');
const heads = top(page).locator('.ba-head');
check(await heads.count() === 9, `there are nine steps (${await heads.count()})`);
check((await heads.allInnerTexts()).every(t => !/baptis/i.test(t)), 'no step is about baptism');
check(await ok(top(page).getByText('Salvation is a gift', { exact: false }).waitFor({ timeout: 3000 })), 'step 1 starts open');
await shot(page, '2-step1');

// A Bible reference opens the verses in the chosen translation.
await top(page).locator('.chip', { hasText: '1 John 5:11–13' }).click();
const sheet = page.locator('.sheet');
check(await ok(sheet.getByText('eternal life', { exact: false }).first().waitFor({ timeout: 5000 })), 'tapping 1 John 5:11–13 shows the verses');
await sheet.getByRole('button', { name: 'Close' }).click();
await page.waitForTimeout(300);

// The memory verse button.
await top(page).getByRole('button', { name: 'Add 1 John 5:13 to memory verses' }).click();
check(await ok(page.getByText('1 John 5:13 is in your memory verses').waitFor({ timeout: 3000 })), 'the memory button confirms');
const memory = await page.evaluate(() => JSON.parse(localStorage.getItem('deeproot.memory') ?? '[]').map(m => m.key));
check(memory.includes('62:5:13'), `1 John 5:13 is now a memory verse (${memory.join(', ')})`);

// Step 2: SOAP and OIA, and the plan button.
await heads.nth(1).click();
check(await ok(top(page).getByText('The SOAP method').waitFor({ timeout: 3000 })), 'step 2 explains the SOAP method');
check(await ok(top(page).getByText('The OIA method').waitFor({ timeout: 3000 })), 'step 2 explains the OIA method');
check(!(await top(page).getByText('Salvation is a gift', { exact: false }).isVisible()), 'opening step 2 closes step 1');
await shot(page, '3-step2');
await top(page).getByRole('button', { name: "Start the New believer's path" }).click();
check(await ok(title(page, "New believer's path in 1 year")), 'the plan button opens the New believer\'s path');
const plans = await page.evaluate(() => JSON.parse(localStorage.getItem('deeproot.plans') ?? '{}'));
check('newbeliever1' in plans, 'and starts it');
await page.goBack();
check(await ok(title(page, 'Born again')), 'Back returns to the Born again page');

// Step 3: ACTS and at least 10 minutes; no alarm button on iPhone.
await heads.nth(2).click();
check(await ok(top(page).getByText('at least 10 minutes', { exact: false }).waitFor({ timeout: 3000 })), 'step 3 asks for at least 10 minutes a day');
for (const part of ['A, Adoration', 'C, Confession', 'T, Thanksgiving', 'S, Supplication']) {
  check(await top(page).getByText(part, { exact: false }).count() > 0, `step 3 explains ${part}`);
}
check(await top(page).getByRole('button', { name: 'Set a daily prayer alarm' }).count() === 0, 'there is no alarm button on iPhone');
check(await top(page).getByText("phone's Clock app", { exact: false }).count() > 0, 'it suggests the Clock app instead');
await shot(page, '4-step3');

// Step 4: church every Sunday and a Bible study.
await heads.nth(3).click();
check(await ok(top(page).getByText('Bible believing church every Sunday', { exact: false }).waitFor({ timeout: 3000 })), 'step 4 says to attend a Bible believing church every Sunday');
check(await top(page).getByText('join a Bible study', { exact: false }).count() > 0, 'step 4 says to join a Bible study');

// Step 5: the journal button opens an entry with its question as the title.
await heads.nth(4).click();
await top(page).getByRole('button', { name: 'Write in your journal: who could be my mentor?' }).click();
check(await ok(page.locator('.overlay').last().locator('input').first().waitFor({ timeout: 5000 })), 'the journal button opens a new entry');
check(await page.locator('.overlay').last().locator('input').first().inputValue() === 'Who could be my mentor?', 'with the question as its title');
await page.goBack();
const journal = await page.evaluate(() => JSON.parse(localStorage.getItem('deeproot.journal') ?? '[]'));
check(journal.length === 0, 'leaving it untouched keeps no empty entry');

// Step 8 reads Galatians 5; the routine, closing and share button are at the end.
await heads.nth(7).click();
await top(page).getByRole('button', { name: 'Read Galatians 5' }).click();
check(await ok(page.locator('.sheet').getByText('fruit of the Spirit', { exact: false }).first().waitFor({ timeout: 5000 })), 'Read Galatians 5 shows the chapter');
await page.locator('.sheet').getByRole('button', { name: 'Close' }).click();
await page.waitForTimeout(300);
check(await top(page).getByText('A simple daily routine').count() === 1, 'the daily routine is shown');
for (const word of ['Pray', 'Read', 'Reflect', 'Obey', 'Review']) {
  check(await top(page).locator('.ba-point', { hasText: `${word}:` }).count() > 0, `the routine has ${word}`);
}
check(await top(page).getByText('spiritual maturity takes time', { exact: false }).count() > 0, 'the closing reminder is shown');
check(await top(page).getByRole('button', { name: 'Share these steps on WhatsApp' }).count() === 1, 'there is a Share on WhatsApp button');
check(await top(page).locator('input[type=checkbox], .tick').count() === 0, 'there are no ticks');
await top(page).locator('.ba-closing').scrollIntoViewIfNeeded();
await shot(page, '5-end');

await context.close();
check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join(' | ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
