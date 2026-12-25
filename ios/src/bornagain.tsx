// "Now that you are born again": first steps for a new believer, as the Android app's
// BornAgainScreen. The content is app/src/main/assets/born_again.json, copied by
// tools/build-ios-data.mjs. Bible references open in the app's own Bible.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { load } from './data';
import { closeOverlay, openOverlay } from './nav';
import { info } from './reader';
import { parseRef } from './refs';
import { shareToWhatsApp } from './daily';
import { toast } from './toast';
import { memorySet, planProgress, startPlan, toggleMemoryVerse, verseKey } from './userdata';
import { IconBack, IconNext } from './icons';

interface Point { label: string; text: string }
interface Action { type: 'memory' | 'plan' | 'alarm' | 'journal' | 'read' | 'share'; label: string; ref?: string; id?: string; title?: string }
interface Step {
  title: string; paras: string[]; methods?: { name: string; points: Point[] }[];
  points?: Point[]; after?: string[]; refs: string[]; action?: Action;
}
interface Guide {
  title: string; subtitle: string; intro: string[]; steps: Step[];
  routine: { title: string; intro: string; points: Point[] }; closing: string; share: string;
}

/** Which step is open, kept while the app is open; the first starts open. */
let openStep = 0;

const dash = (ref: string) => ref.replace(/-/g, '–');

function Points({ points, numbered }: { points: Point[]; numbered?: boolean }) {
  return <>{points.map((p, i) => <p class="ba-point"><strong>{numbered ? `${i + 1}. ` : ''}{p.label}:</strong> {p.text}</p>)}</>;
}

export function BornAgainPage() {
  const guide = useSignal<Guide | null>(null);
  const open = useSignal(openStep);
  useEffect(() => { load<Guide>('born-again.json').then(g => { guide.value = g; }); }, []);
  const g = guide.value;
  const books = info.value?.books ?? [];

  const run = (a: Action) => {
    switch (a.type) {
      case 'memory': {
        const p = a.ref ? parseRef(a.ref, books) : null;
        if (!p || p.verse == null) { toast('That verse could not be added'); return; }
        const key = verseKey(p.book.id, p.chapter, p.verse);
        if (!memorySet.value.has(key)) toggleMemoryVerse(key);
        toast(`${a.ref} is in your memory verses`);
        return;
      }
      case 'plan':
        if (!a.id) return;
        if (!planProgress.value[a.id]) startPlan(a.id);
        openOverlay({ kind: 'plan', id: a.id });
        return;
      case 'journal':
        openOverlay({ kind: 'entry', id: null, bookId: null, chapter: null, verse: null, title: a.title ?? '' });
        return;
      case 'read':
        if (a.ref) openOverlay({ kind: 'passage', reference: a.ref });
        return;
      case 'share':
        if (g) shareToWhatsApp(g.share);
        return;
    }
  };

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Born again</div>
      </div>
      <div class="body">
        {!g && <p class="loading">Loading…</p>}
        {g && (
          <>
            <h2 class="reading-title ba-title">{g.title}</h2>
            <div class="dim">{g.subtitle}</div>
            {g.intro.map(p => <p class="ba-para">{p}</p>)}
            <p class="note">Tap a step to read it. Tap a Bible reference to read the verses.</p>
            {g.steps.map((s, i) => {
              const isOpen = open.value === i;
              return (
                <div class="fold">
                  <button class="fold-head ba-head" aria-expanded={isOpen} onClick={() => { open.value = openStep = isOpen ? -1 : i; }}>
                    <span class="ba-number">{i + 1}</span>
                    <span class="ba-step">{s.title}</span>
                    <span class="fold-arrow">{isOpen ? '▴' : '▾'}</span>
                  </button>
                  {isOpen && (
                    <div class="fold-body">
                      {s.paras.map(p => <p class="ba-para">{p}</p>)}
                      {s.points && <Points points={s.points} />}
                      {s.methods?.map(m => (
                        <>
                          <div class="fact-label">{m.name}</div>
                          <Points points={m.points} />
                        </>
                      ))}
                      {s.after?.map(p => <p class="ba-para">{p}</p>)}
                      <div class="fact-label dim-label">Read in the Bible</div>
                      <div class="chips">
                        {s.refs.map(ref => (
                          <button class="chip" disabled={!parseRef(ref, books)} onClick={() => openOverlay({ kind: 'passage', reference: ref })}>{dash(ref)}</button>
                        ))}
                      </div>
                      {/* A web app cannot ring an alarm, so the prayer alarm button is Android only. */}
                      {s.action && s.action.type !== 'alarm' && (
                        <button class="btn filled wide" style={{ marginTop: '14px' }} onClick={() => run(s.action!)}>{s.action.label}</button>
                      )}
                      {s.action?.type === 'alarm' && (
                        <p class="note">Tip: set a daily alarm in your phone's Clock app to remind you to pray.</p>
                      )}
                    </div>
                  )}
                </div>
              );
            })}
            <div class="card pad" style={{ marginTop: '16px' }}>
              <h3 class="ba-subtitle">{g.routine.title}</h3>
              <p class="ba-para">{g.routine.intro}</p>
              <Points points={g.routine.points} numbered />
            </div>
            <div class="tip-card ba-closing"><p>🌱 {g.closing}</p></div>
            <button class="btn outlined wide" onClick={() => shareToWhatsApp(g.share)}>Share these steps on WhatsApp</button>
            <div style={{ height: '24px' }} />
          </>
        )}
      </div>
    </div>
  );
}

/** The way into the page, at the top of the Study tab. */
export function BornAgainCard() {
  return (
    <button class="tip-card ba-card" onClick={() => openOverlay({ kind: 'bornagain' })}>
      <div>
        <strong>Just given your life to Christ?</strong>
        <div>Start here: now that you are born again</div>
      </div>
      <IconNext />
    </button>
  );
}
