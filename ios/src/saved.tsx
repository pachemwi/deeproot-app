// Saved verses: bookmarks and highlights in one list each, the same as the Android app.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { verseText } from './data';
import { closeOverlay } from './nav';
import { placeLabel, showInReader } from './reader';
import { readingFamily, settings } from './settings';
import { bookmarks, highlights, HIGHLIGHTERS, setHighlight, toggleBookmark } from './userdata';
import { isDark } from './theme';
import { IconBack, IconClose } from './icons';

const parse = (key: string) => key.split(':').map(Number) as [number, number, number];

export function SavedPage() {
  const show = useSignal<'bookmarks' | 'highlights'>('bookmarks');
  const texts = useSignal<Record<string, string>>({});
  const t = settings.translation.value;
  const marks = bookmarks.value.map(b => b.key);
  // Highlights in Bible order.
  const lit = Object.keys(highlights.value).sort((a, b) => {
    const x = parse(a), y = parse(b);
    return x[0] - y[0] || x[1] - y[1] || x[2] - y[2];
  });
  const keys = show.value === 'bookmarks' ? marks : lit;

  useEffect(() => {
    let stale = false;
    const missing = keys.filter(k => !(k in texts.value));
    Promise.all(missing.map(async k => [k, (await verseText(t, ...parse(k))) ?? ''] as const)).then(found => {
      if (!stale && found.length) texts.value = { ...texts.value, ...Object.fromEntries(found) };
    });
    return () => { stale = true; };
  }, [keys.join(','), t]);

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Saved verses</div>
      </div>
      <div class="body">
        <div class="chips">
          <button class={`chip${show.value === 'bookmarks' ? ' on' : ''}`} onClick={() => { show.value = 'bookmarks'; }}>Bookmarks ({marks.length})</button>
          <button class={`chip${show.value === 'highlights' ? ' on' : ''}`} onClick={() => { show.value = 'highlights'; }}>Highlights ({lit.length})</button>
        </div>
        {!keys.length && (
          <p class="note">{show.value === 'bookmarks' ? 'No bookmarks yet. Tap any verse while reading and choose Bookmark.'
            : 'No highlights yet. Tap any verse while reading and choose a colour.'}</p>
        )}
        {keys.map(k => {
          const [b, c, v] = parse(k);
          const label = placeLabel(b, c, v);
          const colour = show.value === 'highlights' ? HIGHLIGHTERS[highlights.value[k]]?.[isDark.value ? 1 : 0] : undefined;
          return (
            <div class="row static row-with-action">
              {colour && <span class="colour-bar" style={{ background: colour }} />}
              <div role="button" tabIndex={0} onClick={() => showInReader(b, c, v)} style={{ cursor: 'pointer' }}>
                <div class="accent"><strong>{label}</strong></div>
                <div style={{ fontFamily: readingFamily() }} class="clamp2">{texts.value[k] ?? ''}</div>
              </div>
              <button class="icon-btn" aria-label={`Remove ${label}`}
                onClick={() => (show.value === 'bookmarks' ? toggleBookmark(k) : setHighlight(k, null))}><IconClose /></button>
            </div>
          );
        })}
      </div>
    </div>
  );
}
