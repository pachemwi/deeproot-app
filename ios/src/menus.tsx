// The menus behind "Aa" (text size, font, colours) and the translation button.
import type { Book } from './data';
import { FONTS, PALETTES, settings, THEME_MODES } from './settings';
import { info } from './reader';

function Menu({ onClose, children }: { onClose: () => void; children: preact.ComponentChildren }) {
  return (
    <>
      <div class="scrim" onClick={onClose} />
      <div class="menu" role="menu">{children}</div>
    </>
  );
}

export function PreferencesMenu({ onClose }: { onClose: () => void }) {
  return (
    <Menu onClose={onClose}>
      <div class="pad"><PreferenceControls /></div>
    </Menu>
  );
}

/** Text size, font, colours and reading switches: in the Aa menu and on the Settings page. */
export function PreferenceControls() {
  const fontFamily = FONTS.find(f => f[0] === settings.readingFont.value)?.[2];
  return (
    <>
        <div class="section-label">Text size</div>
        <div class="size-row">
          <span style={{ fontFamily, fontSize: '14px' }}>A</span>
          <input
            type="range" min={14} max={30} step={1} value={settings.fontSize.value}
            aria-label="Text size"
            onInput={e => { settings.fontSize.value = +e.currentTarget.value; }}
          />
          <span style={{ fontFamily, fontSize: '26px' }}>A</span>
        </div>

        <div class="section-label">Font</div>
        <div class="chips">
          {FONTS.map(([key, label, family]) => (
            <button class={`chip${settings.readingFont.value === key ? ' on' : ''}`} style={{ fontFamily: family, fontSize: '16px' }}
              onClick={() => { settings.readingFont.value = key; }}>{label}</button>
          ))}
        </div>

        <div class="section-label">Colour scheme</div>
        <div class="chips">
          {PALETTES.map(([key, label]) => (
            <button class={`chip${settings.palette.value === key ? ' on' : ''}`}
              onClick={() => { settings.palette.value = key; }}>{label}</button>
          ))}
        </div>
        <div class="chips" style={{ marginTop: '8px' }}>
          {THEME_MODES.map(([key, label]) => (
            <button class={`chip${settings.themeMode.value === key ? ' on' : ''}`}
              onClick={() => { settings.themeMode.value = key; }}>{label}</button>
          ))}
        </div>

        <div class="section-label">Reading</div>
        <label class="switch-row">Words of Jesus in red
          <input type="checkbox" checked={settings.redLetters.value}
            onChange={e => { settings.redLetters.value = e.currentTarget.checked; }} />
        </label>
        <label class="switch-row">Section titles
          <input type="checkbox" checked={settings.sectionTitles.value}
            onChange={e => { settings.sectionTitles.value = e.currentTarget.checked; }} />
        </label>
        <label class="switch-row">Verse of the day when the app opens
          <input type="checkbox" checked={settings.verseOfDay.value}
            onChange={e => { settings.verseOfDay.value = e.currentTarget.checked; }} />
        </label>
    </>
  );
}

/**
 * Copyrighted translations the app does not hold but can open on the web, at the chapter being
 * read. Same list as the Android app (data/OnlineBibles.kt).
 */
const ONLINE: [code: string, name: string, youVersionId?: number][] = [
  ['NIV', 'New International Version'],
  ['NLT', 'New Living Translation'],
  ['MSG', 'The Message'],
  ['TPT', 'The Passion Translation', 1849],
  ['ILL15', 'Ishiwi Lyakwa Lesa 2015 (Bemba)', 1097],
  ['NRSVUE', 'New Revised Standard Version, Updated Edition'],
  ['AMPC', 'Amplified Bible, Classic Edition'],
  ['NKJV', 'New King James Version'],
];

export function onlineUrl(code: string, book: Book, chapter: number, verse?: number): string {
  const yv = ONLINE.find(o => o[0] === code)?.[2];
  if (yv) return `https://www.bible.com/bible/${yv}/${book.code}.${chapter}${verse ? `.${verse}` : ''}.${code}`;
  const passage = `${book.name} ${chapter}${verse ? `:${verse}` : ''}`;
  return `https://www.biblegateway.com/passage/?search=${encodeURIComponent(passage)}&version=${code}`;
}

export function TranslationMenu({ book, chapter, onClose }: { book: Book; chapter: number; onClose: () => void }) {
  return (
    <Menu onClose={onClose}>
      {info.value?.translations.map(([code, name]) => (
        <button class={`item${settings.translation.value === code ? ' on' : ''}`}
          onClick={() => { settings.translation.value = code; onClose(); }}>{code}  ·  {name}</button>
      ))}
      <hr />
      <div class="note">Read this chapter online</div>
      {ONLINE.map(([code, name]) => (
        <a class="item" href={onlineUrl(code, book, chapter)} target="_blank" rel="noopener"
          style={{ color: 'inherit', textDecoration: 'none' }} onClick={onClose}>{code}  ·  {name}</a>
      ))}
    </Menu>
  );
}
