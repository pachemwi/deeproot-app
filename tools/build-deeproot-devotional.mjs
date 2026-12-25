// Builds app/src/main/assets/deeproot-devotional.json from the Markdown files in content/devotional.
//
// Each file holds one unit:
//   ## Unit 1 — Begin Again: New Life in Christ
//   ### Day 1: What Does It Mean to Be Born Again?
//   **Scripture:** John 3:1–8
//   **Big idea:** ...
//   **Story**            (paragraphs)
//   **Reflection**       (paragraphs)
//   **Think about it:** ...
//   **Declarations**     (lines starting "- ")
//   **Prayer**           (paragraph)
//
// Usage: node tools/build-deeproot-devotional.mjs
import fs from 'node:fs';
import path from 'node:path';

import { fileURLToPath } from 'node:url';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const folder = path.join(root, 'content', 'devotional');
const out = path.join(root, 'app', 'src', 'main', 'assets', 'deeproot-devotional.json');

const readings = [];
const problems = [];

for (const file of fs.readdirSync(folder).filter((f) => f.endsWith('.md')).sort()) {
  const text = fs.readFileSync(path.join(folder, file), 'utf8').replace(/\r\n/g, '\n');
  const unitMatch = text.match(/^## (.+)$/m);
  const unit = unitMatch ? unitMatch[1].replace(/^Unit \d+ — /, '').replace(/^Final 12 Days — /, '').trim() : '';
  const parts = text.split(/^### /m).slice(1);
  for (const part of parts) {
    const head = part.match(/^Day (\d+): (.+)$/m);
    if (!head) { problems.push(`${file}: heading not understood: ${part.slice(0, 60)}`); continue; }
    const day = Number(head[1]);
    const field = (label) => (part.match(new RegExp(`^\\*\\*${label}:\\*\\*\\s*(.+)$`, 'm')) || [])[1]?.trim() ?? '';
    const block = (label) => {
      const m = part.match(new RegExp(`^\\*\\*${label}\\*\\*\\s*\\n([\\s\\S]*?)(?=^\\*\\*|$(?![\\s\\S]))`, 'm'));
      if (!m) return [];
      return m[1].split(/\n\s*\n/).map((p) => p.replace(/\s*\n\s*/g, ' ').trim()).filter(Boolean);
    };
    const declarations = (part.match(/^\*\*Declarations\*\*\s*\n([\s\S]*?)(?=^\*\*)/m) || [])[1]
      ?.split('\n').map((l) => l.trim()).filter((l) => l.startsWith('- ')).map((l) => l.slice(2).trim()) ?? [];
    const reading = {
      day,
      unit,
      title: head[2].trim(),
      scripture: field('Scripture'),
      bigIdea: field('Big idea'),
      story: block('Story'),
      reflection: block('Reflection'),
      think: field('Think about it'),
      declarations,
      prayer: block('Prayer').join(' '),
    };
    for (const key of ['title', 'scripture', 'bigIdea', 'think', 'prayer']) {
      if (!reading[key]) problems.push(`Day ${day}: missing ${key}`);
    }
    if (!reading.story.length) problems.push(`Day ${day}: missing story`);
    if (!reading.reflection.length) problems.push(`Day ${day}: missing reflection`);
    if (reading.declarations.length !== 3) problems.push(`Day ${day}: ${reading.declarations.length} declarations`);
    readings.push(reading);
  }
}

readings.sort((a, b) => a.day - b.day);
const days = new Set(readings.map((r) => r.day));
for (let d = 1; d <= 365; d++) if (!days.has(d)) problems.push(`Day ${d}: not written`);
if (days.size !== readings.length) problems.push('Some days are written twice');

const words = (r) => [r.title, r.bigIdea, ...r.story, ...r.reflection, r.think, ...r.declarations, r.prayer]
  .join(' ').split(/\s+/).filter(Boolean).length;
const counts = readings.map(words);
if (counts.length) {
  const short = readings.filter((r, i) => counts[i] < 220).map((r) => r.day);
  const long = readings.filter((r, i) => counts[i] > 400).map((r) => r.day);
  console.log(`${readings.length} readings; words min ${Math.min(...counts)}, max ${Math.max(...counts)}, average ${Math.round(counts.reduce((a, b) => a + b, 0) / counts.length)}`);
  if (short.length) console.log('Short (<220 words):', short.join(' '));
  if (long.length) console.log('Long (>400 words):', long.join(' '));
}

if (problems.length) {
  console.log(problems.slice(0, 40).join('\n'));
  if (problems.length > 40) console.log(`...and ${problems.length - 40} more`);
}
fs.writeFileSync(out, JSON.stringify(readings));
console.log(`Wrote ${out} (${fs.statSync(out).size} bytes)`);
