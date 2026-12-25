// Memory verses: the list, and practice that hides the verse, shows first letters, or leaves
// gaps. The same as the Android app's MemoryScreen.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { verseText } from './data';
import { closeOverlay } from './nav';
import { placeLabel } from './reader';
import { readingFamily, settings } from './settings';
import { memoryLevelLabel, memoryVerses, reviewMemoryVerse, today, toggleMemoryVerse, type MemoryVerse } from './userdata';
import { IconBack, IconClose } from './icons';

const WORD = /[\p{L}\p{N}]+(['’]\p{L}+)?/gu;

/** "For God so loved" becomes "F__ G__ s_ l____". */
export const firstLetters = (text: string) => text.replace(WORD, w => w[0] + '_'.repeat(w.length - 1));

/** Blanks out every third word, starting with the second. */
export function missingWords(text: string): string {
  let i = 0;
  return text.replace(WORD, w => (i++ % 3 === 1 ? '_'.repeat(Math.max(w.length, 3)) : w));
}

const MODES = ['Hide verse', 'First letters', 'Missing words'];

interface Item { m: MemoryVerse; label: string; text: string }

function parseKey(key: string) {
  const [b, c, v] = key.split(':').map(Number);
  return { bookId: b, chapter: c, verse: v };
}

export function memoryLine(): string {
  const all = memoryVerses.value;
  const due = all.filter(m => m.due <= today()).length;
  if (!all.length) return 'Learn verses by heart with daily practice';
  return due === 0 ? `${all.length} verses, none to review today` : `${all.length} verses, ${due} to review today`;
}

export function MemoryPage() {
  const items = useSignal<Item[] | null>(null);
  const queue = useSignal<Item[]>([]);
  const position = useSignal(0);
  const known = useSignal(0);
  const finished = useSignal<string | null>(null);
  const mode = useSignal(0);
  const revealed = useSignal(false);
  const removing = useSignal<Item | null>(null);
  const t = settings.translation.value;
  const keys = memoryVerses.value.map(m => m.key).join(',');

  useEffect(() => {
    let stale = false;
    Promise.all(memoryVerses.value.map(async m => {
      const { bookId, chapter, verse } = parseKey(m.key);
      return { m, label: placeLabel(bookId, chapter, verse), text: (await verseText(t, bookId, chapter, verse)) ?? '' };
    })).then(list => { if (!stale) items.value = list; });
    return () => { stale = true; };
  }, [keys, t]);

  // Keep each item's level and due date current as practice changes them.
  const byKey = new Map(memoryVerses.value.map(m => [m.key, m]));
  const list = (items.value ?? []).filter(i => byKey.has(i.m.key)).map(i => ({ ...i, m: byKey.get(i.m.key)! }));
  const now = today();
  const due = list.filter(i => i.m.due <= now);
  const practising = queue.value.length > 0;

  const start = (chosen: Item[]) => {
    queue.value = chosen; position.value = 0; known.value = 0; finished.value = null; revealed.value = false;
  };
  const leave = () => { if (practising) queue.value = []; else closeOverlay(); };

  const item = practising ? queue.value[position.value] : null;
  const current = item ? byKey.get(item.m.key) ?? item.m : null;
  const shown = !item ? '' : revealed.value ? item.text
    : mode.value === 1 ? firstLetters(item.text)
    : mode.value === 2 ? missingWords(item.text)
    : 'Say the verse from memory, then tap Show verse to check.';

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={leave} aria-label="Back"><IconBack /></button>
        <div class="page-title">{practising ? `Practice ${position.value + 1} of ${queue.value.length}` : 'Memory verses'}</div>
      </div>
      <div class="body">
        {item && current && (
          <>
            <div class="chips">
              {MODES.map((label, i) => (
                <button class={`chip${mode.value === i ? ' on' : ''}`} onClick={() => { mode.value = i; revealed.value = false; }}>{label}</button>
              ))}
            </div>
            <h2 class="reading-title" style={{ fontFamily: readingFamily() }}>{item.label}</h2>
            <div class="dim small">{memoryLevelLabel(current.level)}</div>
            <div class={`verse-card${revealed.value || mode.value ? '' : ' dim'}`}
              style={{ fontFamily: readingFamily(), fontSize: `${settings.fontSize.value}px`, lineHeight: 1.6, marginTop: '12px' }}>{shown}</div>
            {!revealed.value && <button class="btn filled wide" style={{ marginTop: '16px' }} onClick={() => { revealed.value = true; }}>Show verse</button>}
            {revealed.value && (
              <>
                <div class="verdict">How did you do?</div>
                <div class="button-row">
                  {[false, true].map(knew => (
                    <button class={`btn ${knew ? 'filled' : 'outlined'}`} onClick={() => {
                      reviewMemoryVerse(item.m.key, knew);
                      if (knew) known.value++;
                      revealed.value = false;
                      if (position.value + 1 < queue.value.length) position.value++;
                      else {
                        finished.value = `You knew ${known.value} of ${queue.value.length}.`;
                        queue.value = [];
                      }
                    }}>{knew ? 'I knew it' : 'Not yet'}</button>
                  ))}
                </div>
              </>
            )}
          </>
        )}

        {!practising && (
          <>
            {finished.value && <p class="verdict right">Practice finished. {finished.value}</p>}
            {items.value === null && <p class="loading">Loading…</p>}
            {items.value && (
              <p class="note">{!list.length ? 'No memory verses yet. Tap a verse in the Bible and choose Add to memory verses.'
                : !due.length ? 'Nothing to review today. Well done.'
                : due.length === 1 ? '1 verse to review today' : `${due.length} verses to review today`}</p>
            )}
            {list.length > 0 && (
              <div class="button-row" style={{ marginBottom: '8px' }}>
                <button class="btn filled" disabled={!due.length} onClick={() => start(due)}>Practise now</button>
                <button class="btn outlined" onClick={() => start(list)}>Practise all</button>
              </div>
            )}
            {list.map(i => (
              <div class="row static row-with-action">
                <div>
                  <div class="accent"><strong>{i.label}</strong></div>
                  <div style={{ fontFamily: readingFamily() }} class="clamp2">{i.text}</div>
                  <div class="dim small">{memoryLevelLabel(i.m.level)}  ·  {i.m.due <= now ? 'review today'
                    : 'next review ' + new Date(i.m.due * 86400000).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' })}</div>
                </div>
                <button class="icon-btn" aria-label={`Remove ${i.label}`} onClick={() => { removing.value = i; }}><IconClose /></button>
              </div>
            ))}
          </>
        )}
      </div>
      {removing.value && (
        <>
          <div class="scrim" onClick={() => { removing.value = null; }} />
          <div class="sheet" role="dialog" aria-label={`Remove ${removing.value.label}?`}>
            <h3>Remove {removing.value.label}?</h3>
            <p class="note">It will leave your memory verses and its progress will be forgotten.</p>
            <button class="btn filled wide" onClick={() => { toggleMemoryVerse(removing.value!.m.key); removing.value = null; }}>Remove</button>
            <button class="btn outlined wide" onClick={() => { removing.value = null; }}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}
