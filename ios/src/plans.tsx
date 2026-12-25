// Reading plans: the Plans tab, a plan's page of days, and the schedule itself. The plans and the
// way their days are worked out are the same as the Android app's (data/Plans.kt), so a plan
// moved between phones by a backup gives the same reading on the same day.
import { useSignal } from '@preact/signals';
import { useEffect, useRef } from 'preact/hooks';
import type { Book, Meta } from './data';
import { closeOverlay, openOverlay, tab } from './nav';
import { info, showInReader } from './reader';
import {
  leavePlan, planProgress, readingFromPlan, readingStreak, setPlanDayDone, setPlanStart, startPlan, today,
  type PlanProgress,
} from './userdata';
import { IconBack, IconNext } from './icons';

interface PlanDef { id: string; title: string; years: number; tracks: number[][]; blurb: string }

const range = (a: number, b: number) => Array.from({ length: b - a + 1 }, (_, i) => a + i);
const OLD = range(1, 39);
const NEW = range(40, 66);
/** For new believers: John, Mark, Matthew, Luke, Acts, Romans to Revelation, Proverbs, Psalms, then Genesis to Malachi. */
const NEW_BELIEVER = [43, 41, 40, 42, 44, ...range(45, 66), 20, 19, ...OLD.filter(b => b !== 19 && b !== 20)];

export const PLANS: PlanDef[] = [
  { id: 'newbeliever1', title: "New believer's path in 1 year", years: 1, tracks: [NEW_BELIEVER],
    blurb: 'For new Christians: John, Mark, Matthew, Luke and Acts first, then Romans to Revelation, Proverbs, Psalms, and Genesis to Malachi. About 85 verses a day.' },
  { id: 'newbeliever2', title: "New believer's path in 2 years", years: 2, tracks: [NEW_BELIEVER],
    blurb: 'The same order at a gentler pace: about 43 verses a day.' },
  { id: 'nt1', title: 'New Testament in 1 year', years: 1, tracks: [NEW], blurb: 'Matthew to Revelation, about 22 verses a day.' },
  { id: 'ot1', title: 'Old Testament in 1 year', years: 1, tracks: [OLD], blurb: 'Genesis to Malachi, two or three chapters a day.' },
  { id: 'ot2', title: 'Old Testament in 2 years', years: 2, tracks: [OLD], blurb: 'Genesis to Malachi, one or two chapters a day.' },
  { id: 'ot3', title: 'Old Testament in 3 years', years: 3, tracks: [OLD], blurb: 'Genesis to Malachi, about 20 verses a day.' },
  { id: 'bible1', title: 'Whole Bible in 1 year', years: 1, tracks: [OLD, NEW],
    blurb: 'An Old Testament and a New Testament reading every day, about 85 verses in all.' },
  { id: 'bible2', title: 'Whole Bible in 2 years', years: 2, tracks: [OLD, NEW],
    blurb: 'An Old Testament and a New Testament reading every day, about 43 verses in all.' },
  { id: 'bible3', title: 'Whole Bible in 3 years', years: 3, tracks: [OLD, NEW],
    blurb: 'An Old Testament and a New Testament reading every day, about 28 verses in all.' },
];

const planDays = (p: PlanDef) => p.years * 365;

/** Part of a chapter, or all of it, to read. */
interface Passage { bookId: number; chapter: number; from: number; to: number; chapterVerses: number }
const size = (p: Passage) => p.to - p.from + 1;
const whole = (p: Passage) => p.from === 1 && p.to === p.chapterVerses;

/** What to read on a day, joined up for display: "Genesis 1–3" or "Psalms 119:1–88". */
export interface ReadingGroup { label: string; bookId: number; chapter: number; verse: number | null }

/** A track needs a reading for every day; when it has fewer chapters, the longest are halved. */
function splitUntil(chapters: Passage[], count: number): Passage[] {
  const units = [...chapters];
  while (units.length < count) {
    let index = 0;
    units.forEach((u, i) => { if (size(u) > size(units[index])) index = i; });
    const unit = units[index];
    const middle = unit.from + Math.floor((size(unit) - 1) / 2);
    units.splice(index, 1, { ...unit, to: middle }, { ...unit, from: middle + 1 });
  }
  return units;
}

/** Deals the readings out in order so that every day has about the same number of verses. */
function spread(units: Passage[], days: number): Passage[][] {
  const total = units.reduce((n, u) => n + size(u), 0);
  const result: Passage[][] = [];
  let next = 0;
  let soFar = 0;
  for (let day = 1; day <= days; day++) {
    const target = total * day / days;
    const first = next;
    const mustLeave = days - day;
    do {
      soFar += size(units[next]);
      next++;
    } while (next < units.length - mustLeave &&
      Math.abs(soFar + size(units[next]) - target) <= Math.abs(soFar - target));
    result.push(units.slice(first, next));
  }
  return result;
}

function groups(passages: Passage[], books: Book[]): ReadingGroup[] {
  const joined: Passage[] = [];
  for (const p of passages) {
    const last = joined[joined.length - 1];
    if (last && last.bookId === p.bookId && last.chapter === p.chapter && last.to + 1 === p.from) {
      joined[joined.length - 1] = { ...last, to: p.to };
    } else joined.push(p);
  }
  const result: ReadingGroup[] = [];
  let index = 0;
  while (index < joined.length) {
    const first = joined[index];
    const book = books.find(b => b.id === first.bookId);
    const name = book?.name ?? '?';
    if (!whole(first)) {
      result.push({ label: `${name} ${first.chapter}:${first.from}–${first.to}`, bookId: first.bookId, chapter: first.chapter, verse: first.from });
      index++;
      continue;
    }
    let end = index;
    while (end + 1 < joined.length) {
      const f = joined[end + 1];
      if (!(whole(f) && f.bookId === first.bookId && f.chapter === joined[end].chapter + 1)) break;
      end++;
    }
    const lastChapter = joined[end].chapter;
    const label = book?.chapters === 1 ? name
      : lastChapter === first.chapter ? `${name} ${first.chapter}` : `${name} ${first.chapter}–${lastChapter}`;
    result.push({ label, bookId: first.bookId, chapter: first.chapter, verse: null });
    index = end + 1;
  }
  return result;
}

const built = new Map<string, ReadingGroup[][]>();

/** Every day of a plan, as the groups to read that day. Worked out once and kept. */
export function schedule(plan: PlanDef, m: Meta): ReadingGroup[][] {
  let days = built.get(plan.id);
  if (days) return days;
  const count = planDays(plan);
  const tracks = plan.tracks.map(books => {
    const chapters = books.flatMap(b => (m.verseCounts[b] ?? []).map((verses, i) =>
      ({ bookId: b, chapter: i + 1, from: 1, to: verses, chapterVerses: verses })));
    return spread(splitUntil(chapters, count), count);
  });
  days = Array.from({ length: count }, (_, i) => groups(tracks.flatMap(t => t[i]), m.books));
  built.set(plan.id, days);
  return days;
}

// ---- Where the reader stands ----------------------------------------------------------------

const dayOn = (p: PlanProgress, date: number) => date - p.start + 1;
const firstUnread = (p: PlanProgress, total: number) => {
  for (let d = 1; d <= total; d++) if (!p.done[d]) return d;
  return null;
};
function daysBehind(p: PlanProgress, total: number): number {
  let n = 0;
  const upTo = Math.min(dayOn(p, today()), total + 1);
  for (let d = 1; d < upTo; d++) if (!p.done[d]) n++;
  return n;
}

const DAY_NAMES = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
/** "Thu 24 Dec 2026" for a day counted as today() counts. */
function dateLabel(epochDay: number): string {
  const d = new Date(epochDay * 86400000);
  return `${DAY_NAMES[d.getUTCDay()]} ${d.getUTCDate()} ${MONTHS[d.getUTCMonth()]} ${d.getUTCFullYear()}`;
}

function status(p: PlanProgress, total: number): { text: string; behind: boolean } {
  const behind = daysBehind(p, total);
  if (firstUnread(p, total) == null) return { text: 'Plan completed', behind: false };
  if (behind === 1) return { text: '1 day behind', behind: true };
  if (behind > 1) return { text: `${behind} days behind`, behind: true };
  const d = dayOn(p, today());
  if (d >= 1 && d <= total && p.done[d]) return { text: "Today's reading is done", behind: false };
  return { text: 'On track', behind: false };
}

function streakText(): string {
  const n = readingStreak();
  return n === 0 ? 'No reading streak yet. Tick off a day to start one.'
    : n === 1 ? 'Reading streak: 1 day' : `Reading streak: ${n} days in a row`;
}

/** Opens a plan's passage in the Bible tab, with a way back to the plan. */
function readFromPlan(planId: string, g: ReadingGroup) {
  showInReader(g.bookId, g.chapter, g.verse);
  readingFromPlan.value = planId;
}

/** Back from the Bible tab to the plan the passage came from. */
export function returnToPlan() {
  const id = readingFromPlan.value;
  readingFromPlan.value = null;
  if (!id) return;
  tab.value = 'plans';
  openOverlay({ kind: 'plan', id });
}

// ---- The Plans tab --------------------------------------------------------------------------

export function PlansTab() {
  const m = info.value;
  const progress = planProgress.value;
  const joined = PLANS.filter(p => progress[p.id]);
  const others = PLANS.filter(p => !progress[p.id]);
  return (
    <div class="screen">
      <div class="body tab-body">
        <h1 class="tab-title">Reading plans</h1>
        <p class="note">{streakText()}</p>
        {joined.length > 0 && <div class="section-label">Your plans</div>}
        {joined.map(plan => {
          const p = progress[plan.id];
          const total = planDays(plan);
          const read = Object.keys(p.done).length;
          const s = status(p, total);
          const next = firstUnread(p, total);
          const labels = next && m ? schedule(plan, m)[next - 1].map(g => g.label).join(', ') : '';
          return (
            <button class="plan-card" onClick={() => openOverlay({ kind: 'plan', id: plan.id })}>
              <div>
                <strong>{plan.title}</strong>
                <div class="small">{read} of {total} days read  ·  {Math.floor(read * 100 / total)}%</div>
                <div class="progress"><span style={{ width: `${read * 100 / total}%` }} /></div>
                <div class={`small${s.behind ? ' error-text' : ' dim'}`}>{s.text}</div>
                {next && <div class="small">Next: Day {next}  ·  {labels}</div>}
              </div>
              <IconNext />
            </button>
          );
        })}
        <div class="section-label">{joined.length ? 'Start another plan' : 'Choose a plan'}</div>
        {others.map(plan => (
          <div class="plan-card static">
            <div>
              <strong>{plan.title}</strong>
              <div class="small dim">{plan.blurb}</div>
              <button class="btn tonal" style={{ marginTop: '10px' }} onClick={() => {
                startPlan(plan.id);
                openOverlay({ kind: 'plan', id: plan.id });
              }}>Start today</button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

// ---- One plan's page ------------------------------------------------------------------------

export function PlanPage({ id }: { id: string }) {
  const plan = PLANS.find(p => p.id === id);
  const confirm = useSignal<'leave' | 'restart' | null>(null);
  const menu = useSignal(false);
  const list = useRef<HTMLDivElement>(null);
  const p = planProgress.value[id];
  const m = info.value;
  const total = plan ? planDays(plan) : 0;
  const days = plan && m ? schedule(plan, m) : null;
  const first = p ? firstUnread(p, total) : null;

  // Open the list a little above the first day not yet read. Near the start the top of the page,
  // with the plan's status, stays in view.
  useEffect(() => {
    if (!first || first <= 3) return;
    list.current?.querySelector<HTMLElement>(`[data-day="${first - 2}"]`)?.scrollIntoView({ block: 'start' });
  }, [days != null]);

  if (!plan) return null;
  if (!p) {
    // Left or never started: nothing to show.
    return (
      <div class="overlay">
        <div class="topbar">
          <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
          <div class="page-title">{plan.title}</div>
        </div>
      </div>
    );
  }
  const now = today();
  const todayDay = dayOn(p, now);
  const s = status(p, total);
  const behind = daysBehind(p, total);

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{plan.title}</div>
        <button class="text-btn" aria-label="Plan options" onClick={() => { menu.value = true; }}>⋮</button>
      </div>
      <div class="body" ref={list}>
        <p class={`strong${s.behind ? ' error-text' : ''}`} style={{ margin: '4px 0 0' }}>{s.text}</p>
        <p class="note" style={{ marginTop: '2px' }}>{streakText()}</p>
        {behind > 0 && first != null && (
          <div class="card pad">
            <p style={{ margin: '0 0 10px' }}>
              You can read the missed days and tick them off, or move the schedule so that Day {first} becomes today's reading.
            </p>
            <button class="btn filled" onClick={() => setPlanStart(id, now - (first - 1))}>Move schedule to today</button>
          </div>
        )}
        {!days && <p class="loading">Loading…</p>}
        {days?.map((g, i) => {
          const day = i + 1;
          const date = p.start + i;
          const done = !!p.done[day];
          const missed = !done && day < todayDay;
          return (
            <div class={`plan-day${day === todayDay ? ' today' : ''}`} data-day={day}>
              <div class="plan-day-main">
                <div class="small">
                  <strong>Day {day}</strong>  ·  {day === todayDay ? 'Today' : dateLabel(date)}
                  {missed && <span class="error-text">  ·  missed</span>}
                </div>
                <div class="chips">
                  {g.map(r => <button class="chip" onClick={() => readFromPlan(id, r)}>{r.label}</button>)}
                </div>
              </div>
              <input type="checkbox" class="tick" checked={done} aria-label={`Day ${day} read`}
                onChange={e => setPlanDayDone(id, day, (e.target as HTMLInputElement).checked)} />
            </div>
          );
        })}
      </div>

      {menu.value && (
        <>
          <div class="scrim" onClick={() => { menu.value = false; }} />
          <div class="menu" role="menu">
            <button class="item" onClick={() => { menu.value = false; confirm.value = 'restart'; }}>Restart from Day 1</button>
            <button class="item" onClick={() => { menu.value = false; confirm.value = 'leave'; }}>Leave this plan</button>
          </div>
        </>
      )}
      {confirm.value && (
        <>
          <div class="scrim" onClick={() => { confirm.value = null; }} />
          <div class="sheet" role="dialog" aria-label={confirm.value === 'leave' ? 'Leave this plan?' : 'Restart this plan?'}>
            <h3>{confirm.value === 'leave' ? 'Leave this plan?' : 'Restart this plan?'}</h3>
            <p class="note">{confirm.value === 'leave' ? `Your progress in “${plan.title}” will be deleted.`
              : 'Your progress will be cleared and Day 1 will be today.'}</p>
            <button class="btn filled wide" onClick={() => {
              if (confirm.value === 'leave') { leavePlan(id); confirm.value = null; closeOverlay(); }
              else { startPlan(id); confirm.value = null; }
            }}>{confirm.value === 'leave' ? 'Leave plan' : 'Restart'}</button>
            <button class="btn outlined wide" onClick={() => { confirm.value = null; }}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}
