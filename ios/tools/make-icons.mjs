// Makes the Home Screen icons from the Android app's launcher icon (res/drawable/
// ic_launcher_foreground.xml on the brown icon_background): an open book with a cross above it.
//   node tools/make-icons.mjs
import { webkit } from 'playwright';
import { writeFileSync } from 'node:fs';

const shapes = `
  <path fill="#FBF7EF" d="M30,50 C38,46 46,46 53,50 L53,76 C46,72 38,72 30,76 Z"/>
  <path fill="#F0E6D2" d="M78,50 C70,46 62,46 55,50 L55,76 C62,72 70,72 78,76 Z"/>
  <path fill="#E8B95A" d="M52,28 L56,28 L56,34 L62,34 L62,38 L56,38 L56,46 L52,46 L52,38 L46,38 L46,34 L52,34 Z"/>`;
/** [viewBox] decides how much of the square the drawing fills. */
const svg = viewBox => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${viewBox}"><rect x="-50" y="-50" width="250" height="250" fill="#5B3A1E"/>${shapes}</svg>`;
const normal = svg('18 16 72 72');    // the book and cross fill about two thirds
const maskable = svg('6 4 96 96');    // smaller, inside the safe circle Android cuts icons to

writeFileSync('public/icons/icon.svg', normal);
const browser = await webkit.launch();
const page = await browser.newPage();
for (const [name, image, size] of [
  ['apple-touch-icon.png', normal, 180],
  ['icon-192.png', normal, 192],
  ['icon-512.png', normal, 512],
  ['icon-maskable-512.png', maskable, 512],
]) {
  await page.setViewportSize({ width: size, height: size });
  await page.setContent(`<style>html,body{margin:0}svg{display:block;width:${size}px;height:${size}px}</style>${image}`);
  await page.screenshot({ path: `public/icons/${name}` });
  console.log(name, size);
}
await browser.close();
