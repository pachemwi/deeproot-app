// Checks the Bible reading screens in WebKit (Safari's engine) on a simulated iPhone.
//   npm run build && npx vite preview --port 4173   (in another window)
//   node tests/reader.test.mjs [screenshot folder]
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
const title = () => page.locator('.topbar .title span').innerText();

await page.goto(url);
await page.waitForSelector('.verse');
check(await title() === 'John 1', 'opens at John 1 the first time');
await shot('1-reader');

// Book, chapter, verse
await page.click('.topbar .title');
await page.getByRole('button', { name: 'New Testament' }).click();
await page.getByRole('button', { name: 'Romans', exact: true }).click();
await page.locator('.grid button', { hasText: /^8$/ }).click();
check(await page.getByText('Read the whole chapter').isVisible(), 'chapter step offers "Read the whole chapter"');
check(await page.locator('.grid button').count() === 39, 'Romans 8 has 39 verses to choose from');
await shot('2-verses');
await page.locator('.grid button', { hasText: /^28$/ }).click();
await page.waitForFunction(() => document.querySelector('.chapter h1')?.textContent === 'Romans 8' && document.querySelector('.verse.focus'));
check(await title() === 'Romans 8', 'Romans 8 opens');
check(await page.locator('.verse.focus').getAttribute('data-v') === '28', 'verse 28 is outlined');
await page.waitForTimeout(300);
const box = await page.locator('.verse.focus').boundingBox();
const height = page.viewportSize().height;
check(box && box.y > 0 && box.y + box.height < height, `verse 28 is scrolled into view (top at ${Math.round(box?.y)} of ${height})`);
await shot('3-romans-8-28');

// Next and Previous don't go in the recent list
await page.getByRole('button', { name: 'Next' }).click();
await page.waitForFunction(() => document.querySelector('.topbar .title span')?.textContent === 'Romans 9');
check(true, 'Next goes to Romans 9');

// One-chapter book goes straight to verses
await page.click('.topbar .title');
await page.getByRole('button', { name: 'New Testament' }).click();
await page.getByRole('button', { name: 'Jude', exact: true }).click();
check(await page.getByText('Read the whole chapter').isVisible(), 'Jude goes straight to its verses');
await page.getByText('Read the whole chapter').click();
await page.waitForFunction(() => document.querySelector('.topbar .title span')?.textContent === 'Jude 1');

// Recent list
await page.click('.topbar .title');
const recent = await page.locator('.chips').first().locator('.chip').allInnerTexts();
check(JSON.stringify(recent) === JSON.stringify(['Jude', 'Romans 8:28']), `recent list is Jude, Romans 8:28 (got ${recent.join(', ')})`);
await shot('4-recent');

// Swipe-back / Back closes the picker
await page.goBack();
check(await page.locator('.overlay').count() === 0, 'Back closes the picker');

// Translation and red letters
await page.click('.topbar .title');
await page.locator('.chip', { hasText: 'Romans 8:28' }).click();
await page.getByRole('button', { name: 'KJV' }).click();
await page.getByRole('button', { name: /^BSB/ }).click();
await page.waitForFunction(() => document.querySelector('[data-v="28"]')?.textContent?.includes('works all things together'));
check(true, 'switching to BSB shows BSB wording');
await page.click('.topbar .title');
await page.getByRole('button', { name: 'New Testament' }).click();
await page.getByRole('button', { name: 'John', exact: true }).click();
await page.locator('.grid button', { hasText: /^3$/ }).click();
await page.getByText('Read the whole chapter').click();
await page.waitForSelector('[data-v="3"] .red');
check(true, 'John 3:3 shows words of Jesus in red (BSB)');
check(await page.locator('.chapter h2').first().isVisible(), 'section heading shown');

// Aa: size, font, dark mode, kept after reload
await page.getByRole('button', { name: 'Aa' }).click();
await page.locator('input[type=range]').fill('24');
await page.getByRole('button', { name: 'Handwritten' }).click();
await page.getByRole('button', { name: 'Royal purple' }).click();
await page.getByRole('button', { name: 'Dark', exact: true }).click();
await shot('5-preferences');
await page.locator('.scrim').click({ position: { x: 15, y: 300 } });
await page.reload();
await page.waitForSelector('.verse');
const style = await page.locator('.chapter').evaluate(el => ({ size: el.style.fontSize, font: el.style.fontFamily }));
check(style.size === '24px', 'text size kept after reload');
check(style.font.includes('Patrick Hand'), 'font kept after reload');
check(await page.evaluate(() => document.documentElement.dataset.scheme) === 'purple-dark', 'purple dark scheme kept after reload');
check(await title() === 'John 3', 'place kept after reload');
check(await page.locator('.topbar .text-btn', { hasText: 'BSB' }).count() === 1, 'translation kept after reload');
await shot('6-dark-purple');

// Online translations open the right page
await page.getByRole('button', { name: 'BSB' }).click();
const niv = await page.locator('a.item', { hasText: 'NIV' }).getAttribute('href');
check(niv === 'https://www.biblegateway.com/passage/?search=John%203&version=NIV', 'NIV link goes to BibleGateway John 3');

check(errors.length === 0, `no script errors${errors.length ? ': ' + errors.join('; ') : ''}`);
await browser.close();
console.log(failed ? `${failed} FAILED` : 'ALL PASSED');
process.exit(failed ? 1 : 0);
