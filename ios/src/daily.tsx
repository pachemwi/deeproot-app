// The daily devotional (Deeproot Daily and the two classics), the Today card shown when the app
// opens, and the small box that shows a passage. Mirrors the Android DevotionalScreen and
// VerseOfDayDialog.
import { signal, useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { load } from './data';
import { closeOverlay, openOverlay } from './nav';
import { info, showInReader } from './reader';
import { newJournalEntry } from './journal';
import { InstallCard } from './install';
import { parseRef, passageFor, type Passage } from './refs';
import { DEVOTIONALS, readingFamily, settings } from './settings';
import { shareText } from './toast';
import { devotionalsRead, setDevotionalRead } from './userdata';
import { IconBack, IconNext, IconPrev } from './icons';

// ---- Dates ----------------------------------------------------------------------------------

const dayStart = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate());
const addDays = (d: Date, n: number) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);
const sameDay = (a: Date, b: Date) => a.getTime() === b.getTime();
const isoDate = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
export const longDate = (d: Date) => d.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });

/** Easter Sunday in the Western calendar (the anonymous Gregorian method). */
function easterSunday(year: number): Date {
  const a = year % 19, b = Math.floor(year / 100), c = year % 100, d = Math.floor(b / 4), e = b % 4;
  const f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3), h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31), day = ((h + l - 7 * m + 114) % 31) + 1;
  return new Date(year, month - 1, day);
}

const EASTER_FIRST = 91, EASTER_DAYS = 14, EASTER_LEAD = 12;

/**
 * Which Deeproot reading falls on a date. The readings run in order through the year, except
 * the fourteen Easter readings (days 91 to 104), which move so that day 101, the cross, falls on
 * Good Friday and day 103, the empty tomb, on Easter Sunday. In a leap year 29 February repeats
 * the reading of 28 February. (The same rule as the Android app's DeeprootCalendar.)
 */
export function deeprootDay(date: Date): number {
  const d = dayStart(date);
  const start = addDays(easterSunday(d.getFullYear()), -EASTER_LEAD);
  const end = addDays(start, EASTER_DAYS - 1);
  const between = (a: Date, b: Date) => Math.round((Date.UTC(b.getFullYear(), b.getMonth(), b.getDate()) - Date.UTC(a.getFullYear(), a.getMonth(), a.getDate())) / 86400000);
  if (d >= start && d <= end) return EASTER_FIRST + between(start, d);
  const year = d.getFullYear();
  const leap = (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
  let slot = between(new Date(year, 0, 1), d);
  if (leap && d.getMonth() > 1) slot -= 1;
  if (leap && d.getMonth() === 1 && d.getDate() === 29) slot -= 1;
  if (d > end) slot -= EASTER_DAYS;
  const day = slot + 1;
  return day < EASTER_FIRST ? day : day + EASTER_DAYS;
}

// ---- Readings -------------------------------------------------------------------------------

export interface DailyReading {
  day: number; unit: string; title: string; scripture: string; bigIdea: string;
  story: string[]; reflection: string[]; think: string; declarations: string[]; prayer: string;
}

export async function deeprootReading(date: Date): Promise<DailyReading | null> {
  const all = await load<DailyReading[]>('deeproot-devotional.json');
  const day = deeprootDay(date);
  return all.find(r => r.day === day) ?? null;
}

/** The reading laid out for WhatsApp, where *stars* make bold and _lines_ make italics. */
export function readingShareText(r: DailyReading): string {
  return [
    `*${r.title}*\n_${r.scripture}_\n\n*Big idea:* ${r.bigIdea}\n\n`,
    ...r.story.map(p => p + '\n\n'),
    ...r.reflection.map(p => p + '\n\n'),
    `*Think about it:* ${r.think}\n\n*Declarations*\n`,
    ...r.declarations.map(d => `• ${d}\n`),
    `\n*Prayer*\n${r.prayer}\n\nDeeproot Daily, day ${r.day} · Deeproot Bible App`,
  ].join('');
}

/** Opens WhatsApp with the text ready to send (on an iPhone this goes straight to the app). */
export function shareToWhatsApp(text: string) {
  window.open(`https://wa.me/?text=${encodeURIComponent(text)}`, '_blank', 'noopener');
}

interface ClassicEntry { verse: string; refs: string; body: string }

async function classicEntry(source: string, date: Date, evening: boolean): Promise<ClassicEntry | null> {
  const rows = await load<[string, string, string, string, string][]>(`devotional/${source}.json`);
  const key = `${String(date.getMonth() + 1).padStart(2, '0')}.${String(date.getDate()).padStart(2, '0')}`;
  const row = rows.find(r => r[0] === key && r[1] === (evening ? 'pm' : 'am'));
  return row ? { verse: row[2], refs: row[3], body: row[4] } : null;
}

// ---- Verse of the day ----------------------------------------------------------------------

interface Daily { votd: string[]; tips: string[]; quizBooks: number[] }
export const dailyData = () => load<Daily>('daily.json');

/** Each day takes the next verse in the list (by days since 1970, as on Android). */
export async function verseOfDay(date: Date): Promise<string> {
  const { votd } = await dailyData();
  const epochDay = Math.floor(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86400000);
  return votd[((epochDay % votd.length) + votd.length) % votd.length];
}

// ---- The passage box -------------------------------------------------------------------------

export function PassageSheet({ reference }: { reference: string }) {
  const found = useSignal<Passage | null | undefined>(undefined);
  const t = settings.translation.value;
  useEffect(() => {
    let stale = false;
    found.value = undefined;
    passageFor(reference, t).then(p => { if (!stale) found.value = p; });
    return () => { stale = true; };
  }, [reference, t]);
  const p = found.value;
  return (
    <>
      <div class="scrim" onClick={closeOverlay} />
      <div class="sheet" role="dialog" aria-label={reference}>
        <div class="grabber" />
        <h3 style={{ fontFamily: readingFamily() }}>{reference}</h3>
        {p === undefined && <p class="loading">Loading…</p>}
        {p === null && <p class="note">This passage could not be found.</p>}
        {p && (
          <>
            {p.text
              ? <div class="passage-text" style={{ fontFamily: readingFamily() }}>{p.text}</div>
              : <p class="note">This chapter is long. Open it in the Bible to read it.</p>}
            <button class="btn filled wide" onClick={() => showInReader(p.bookId, p.chapter, p.verse)}>Open in the Bible</button>
          </>
        )}
        <button class="btn outlined wide" onClick={closeOverlay}>Close</button>
      </div>
    </>
  );
}

// ---- The Today card --------------------------------------------------------------------------

export function TodaySheet() {
  const verse = useSignal<{ label: string; p: Passage } | null>(null);
  const reading = useSignal<DailyReading | null>(null);
  const t = settings.translation.value;
  const now = new Date();
  useEffect(() => {
    let stale = false;
    verseOfDay(now).then(ref => passageFor(ref, t).then(p => { if (!stale && p) verse.value = { label: ref, p }; }));
    deeprootReading(now).then(r => { if (!stale) reading.value = r; });
    return () => { stale = true; };
  }, [t]);
  const v = verse.value;
  const r = reading.value;
  return (
    <>
      <div class="scrim" onClick={closeOverlay} />
      <div class="sheet" role="dialog" aria-label="Today">
        <div class="grabber" />
        <InstallCard />
        <h3>Today</h3>
        <div class="dim small">{longDate(now)}</div>
        {!v && <p class="loading">Loading…</p>}
        {v && (
          <>
            <div class="passage-text big" style={{ fontFamily: readingFamily() }}>{v.p.text}</div>
            <div class="accent strong">{v.label}  ({t})</div>
            <div class="button-row">
              <button class="btn tonal" onClick={() => showInReader(v.p.bookId, v.p.chapter, v.p.verse)}>Read the chapter</button>
              <button class="btn outlined" onClick={() => shareText(`${v.p.text}\n${v.label} (${t})`, v.label)}>Share</button>
            </div>
          </>
        )}
        {r && (
          <>
            <hr />
            <div class="dim small">Today’s devotional · day {r.day}</div>
            <div class="today-title">{r.title}</div>
            <p style={{ fontFamily: readingFamily(), fontSize: '17px', lineHeight: 1.5, margin: '6px 0 12px' }}>{r.bigIdea}</p>
            <button class="btn filled wide" onClick={() => {
              devotionalDate.value = dayStart(new Date());
              settings.devotional.value = 'DEEP';
              closeOverlay();
              setTimeout(() => openOverlay({ kind: 'devotional' }), 0);
            }}>Read devotional</button>
            <button class="btn outlined wide" onClick={() => shareToWhatsApp(readingShareText(r))}>Share to WhatsApp</button>
          </>
        )}
        <button class="btn wide" onClick={closeOverlay}>Close</button>
      </div>
    </>
  );
}

// ---- The devotional page ------------------------------------------------------------------

/** The day shown on the devotional page; kept while the app is open, like Android's. */
export const devotionalDate = signal(dayStart(new Date()));
const devotionalEvening = signal(new Date().getHours() >= 15);

export function DevotionalPage() {
  const source = settings.devotional.value;
  const date = devotionalDate.value;
  const evening = devotionalEvening.value;
  const today = dayStart(new Date());
  const reading = useSignal<DailyReading | null | undefined>(undefined);
  const entry = useSignal<ClassicEntry | null | undefined>(undefined);
  useEffect(() => {
    let stale = false;
    reading.value = undefined; entry.value = undefined;
    if (source === 'DEEP') deeprootReading(date).then(r => { if (!stale) reading.value = r; });
    else classicEntry(source, date, evening).then(e => { if (!stale) entry.value = e; });
    return () => { stale = true; };
  }, [source, date.getTime(), evening]);

  const readKey = `${source}/${isoDate(date)}/${source === 'DEEP' ? 'am' : evening ? 'pm' : 'am'}`;
  const read = !!devotionalsRead.value[readKey];
  const size = settings.fontSize.value;
  const body = { fontFamily: readingFamily(), fontSize: `${size}px`, lineHeight: 1.55 };
  const passage = (ref: string) => openOverlay({ kind: 'passage', reference: ref });
  /** A new journal entry about the reading's passage, as Android's journalFromDevotional. */
  const note = (ref: string | undefined) => {
    const p = ref && info.value ? parseRef(ref, info.value.books) : null;
    newJournalEntry(p?.book.id ?? null, p?.chapter ?? null, p?.verse ?? null);
  };
  const [, title, byline] = DEVOTIONALS.find(d => d[0] === source)!;

  const ReadButton = () => read
    ? <button class="btn outlined wide" style={{ marginTop: '24px' }} onClick={() => setDevotionalRead(readKey, false)}>Read. Tap to undo</button>
    : <button class="btn filled wide" style={{ marginTop: '24px' }} onClick={() => setDevotionalRead(readKey, true)}>Mark as read</button>;

  const r = reading.value;
  const e = entry.value;
  const refs = e ? e.refs.split(';').map(s => s.trim()).filter(Boolean) : [];
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Daily devotional</div>
      </div>
      <div class="body">
        <div class="chips">
          {DEVOTIONALS.map(([key, name]) => (
            <button class={`chip${source === key ? ' on' : ''}`} onClick={() => { settings.devotional.value = key; }}>{name}</button>
          ))}
        </div>
        <div class="dim small" style={{ marginTop: '6px' }}>{byline}</div>
        <div class="date-row">
          <button class="icon-btn" aria-label="Previous day" onClick={() => { devotionalDate.value = addDays(date, -1); }}><IconPrev /></button>
          <div>
            <div class="date-label">{longDate(date)}</div>
            {!sameDay(date, today) && <button class="text-btn" onClick={() => { devotionalDate.value = today; }}>Go to today</button>}
          </div>
          <button class="icon-btn" aria-label="Next day" onClick={() => { devotionalDate.value = addDays(date, 1); }}><IconNext /></button>
        </div>
        {source !== 'DEEP' && (
          <div class="chips">
            <button class={`chip${!evening ? ' on' : ''}`} onClick={() => { devotionalEvening.value = false; }}>Morning</button>
            <button class={`chip${evening ? ' on' : ''}`} onClick={() => { devotionalEvening.value = true; }}>Evening</button>
          </div>
        )}

        {source === 'DEEP' && r === undefined && <p class="loading">Loading…</p>}
        {source === 'DEEP' && r === null && <p class="note">There is no reading for this day.</p>}
        {source === 'DEEP' && r && (
          <>
            <div class="dim small" style={{ marginTop: '16px' }}>Day {r.day} · {r.unit}</div>
            <h2 class="reading-title" style={{ fontFamily: readingFamily(), fontSize: `${size + 6}px` }}>{r.title}</h2>
            <button class="chip" onClick={() => passage(r.scripture)}>Read {r.scripture}</button>
            <p class="big-idea" style={{ ...body, fontSize: `${size + 2}px` }}>{r.bigIdea}</p>
            {r.story.length > 0 && <div class="fact-label">Story</div>}
            {r.story.map(p => <p style={body}>{p}</p>)}
            <div class="fact-label">Reflection</div>
            {r.reflection.map(p => <p style={body}>{p}</p>)}
            <div class="fact-label">Think about it</div>
            <p style={body}>{r.think}</p>
            <div class="fact-label">Declarations</div>
            {r.declarations.map(d => <p style={{ ...body, margin: '4px 0' }}>•  {d}</p>)}
            <div class="fact-label">Prayer</div>
            <p style={body}>{r.prayer}</p>
            <ReadButton />
            <button class="btn filled wide" onClick={() => shareToWhatsApp(readingShareText(r))}>Share to WhatsApp</button>
            <button class="btn outlined wide" onClick={() => shareText(readingShareText(r), r.title)}>Share elsewhere</button>
            <button class="btn outlined wide" style={{ marginBottom: '24px' }} onClick={() => note(r.scripture)}>Journal note</button>
          </>
        )}

        {source !== 'DEEP' && e === undefined && <p class="loading">Loading…</p>}
        {source !== 'DEEP' && e === null && <p class="note">There is no reading for this day.</p>}
        {source !== 'DEEP' && e && (
          <>
            <p class="big-idea" style={{ ...body, fontSize: `${size + 3}px` }}>{e.verse}</p>
            {refs[0] && <button class="chip" onClick={() => passage(refs[0])}>{refs[0]}</button>}
            {e.body.split(/\n+/).map(p => <p style={body}>{p}</p>)}
            {refs.length > 1 && (
              <>
                <div class="fact-label">Verses in this reading</div>
                <div class="chips">
                  {refs.slice(1).map(ref => <button class="chip" onClick={() => passage(ref)}>{ref}</button>)}
                </div>
              </>
            )}
            <ReadButton />
            <div class="button-row" style={{ marginBottom: '24px' }}>
              <button class="btn outlined" onClick={() => note(refs[0])}>Journal note</button>
              <button class="btn outlined"
                onClick={() => shareText(`${e.verse}\n${e.refs}\n\n${e.body}\n\n${title}, ${byline}`, title)}>Share</button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
