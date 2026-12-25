// The More tab: saved verses, backups, settings, the guide, and about. The same layout as the
// Android app's More screen, without what a web app cannot do (alarms, automatic backups).
import { effect, signal } from '@preact/signals';
import { useRef } from 'preact/hooks';
import { closeOverlay, openOverlay } from './nav';
import { info, placeLabel } from './reader';
import { settings } from './settings';
import { backupFileName, deliverFile, exportBackup, journalText, restoreBackup } from './backup';
import { fullDate } from './journal';
import { PreferenceControls } from './menus';
import { bookmarks, highlights, journal } from './userdata';
import { IconBack, IconNext } from './icons';
import { toast } from './toast';
import { offline, offlineLine, saveForOffline } from './offline';
import { InstallCard } from './install';
import { NARRATOR } from './audio';


const DEVELOPER_NAME = 'Paschal Mwila';
const DEVELOPER_EMAIL = 'pcmwila@gmail.com';

/** When the last backup file was made, to remind the reader to make another. */
/** Whether the "Restore this backup?" question is showing. */
const restoreAsk = signal(false);

const lastBackup = signal<number | null>(Number(localStorage.getItem('deeproot.lastBackup')) || null);

// ---- Keep the screen on -------------------------------------------------------------------------
// The browser's Wake Lock is let go whenever the app goes into the background, so it is asked for
// again each time the app comes back.
type Lock = { release: () => Promise<void> };
let lock: Lock | null = null;
const wakeLock = () => (navigator as Navigator & { wakeLock?: { request: (t: 'screen') => Promise<Lock> } }).wakeLock;
export const canKeepScreenOn = () => !!wakeLock();

async function applyScreenLock() {
  const want = settings.keepScreenOn.value && document.visibilityState === 'visible';
  if (want && !lock) {
    try { lock = await wakeLock()?.request('screen') ?? null; } catch { lock = null; }
  } else if (!want && lock) {
    const l = lock;
    lock = null;
    l.release().catch(() => { /* already let go */ });
  }
}
effect(() => { void settings.keepScreenOn.value; applyScreenLock(); });
document.addEventListener('visibilitychange', () => { lock = null; applyScreenLock(); });

function Row({ title, detail, onClick }: { title: string; detail: string; onClick: () => void }) {
  return (
    <button class="hub-row" onClick={onClick}>
      <div><strong>{title}</strong><div class="dim small">{detail}</div></div>
      <IconNext />
    </button>
  );
}

export function MoreTab() {
  const picker = useRef<HTMLInputElement>(null);
  const pending = useRef<string | null>(null);
  const confirm = restoreAsk;
  const marks = bookmarks.value.length + Object.keys(highlights.value).length;

  const backUp = async () => {
    const result = await deliverFile(backupFileName(), exportBackup(), 'application/json');
    if (result === 'cancelled') return;
    const now = Date.now();
    lastBackup.value = now;
    localStorage.setItem('deeproot.lastBackup', String(now));
    toast(result === 'shared' ? 'Backup ready' : 'Backup saved to Downloads');
  };

  const chooseRestore = async (file: File | undefined) => {
    if (!file) return;
    pending.current = await file.text();
    confirm.value = true;
  };

  return (
    <div class="screen">
      <div class="body tab-body">
        <h1 class="tab-title">More</h1>
        <InstallCard />

        <div class="section-label">Your data</div>
        <div class="card">
          <Row title="Saved verses" detail={marks ? `Your bookmarks and highlights (${marks})` : 'Your bookmarks and highlights'}
            onClick={() => openOverlay({ kind: 'saved' })} />
          <Row title="Back up to a file" detail="Save one backup now, to Files, iCloud Drive, WhatsApp or email" onClick={backUp} />
          <Row title="Restore from a backup file" detail="Replaces what is in the app now" onClick={() => picker.current?.click()} />
          <Row title="Export journal as text" detail="A file you can read, print or email" onClick={() => {
            if (!journal.value.length) { toast('Your journal is empty'); return; }
            const label = (e: { bookId: number | null; chapter: number | null; verse: number | null }) =>
              e.bookId != null && e.chapter != null ? placeLabel(e.bookId, e.chapter, e.verse) : '';
            deliverFile('deeproot-journal.txt', journalText(label, fullDate), 'text/plain').then(r => {
              if (r !== 'cancelled') toast('Journal exported');
            });
          }} />
        </div>
        <input ref={picker} type="file" accept="application/json,.json" hidden
          onChange={e => { const input = e.target as HTMLInputElement; chooseRestore(input.files?.[0]); input.value = ''; }} />
        <p class="note">
          {lastBackup.value ? `Last backup: ${fullDate(lastBackup.value)}. ` : 'No backup made yet. '}
          A backup holds your journal, bookmarks, highlights, memory verses, quiz scores, devotionals read, your place in
          each book, reading-plan progress and preferences. Make one now and then and keep it somewhere safe: if this app
          is removed from the Home Screen, what is stored in it goes too. A backup from the Android app restores here as well.
        </p>

        <div class="section-label">Use without internet</div>
        <div class="card pad">
          <p style={{ margin: 0 }}>{offlineLine(offline.value)}</p>
          {offline.value.status === 'saving' && (
            <span class="progress" style={{ display: 'block', marginTop: '8px' }}>
              <span style={{ width: `${offline.value.done * 100 / Math.max(offline.value.total, 1)}%` }} />
            </span>
          )}
          {(offline.value.status === 'paused' || offline.value.status === 'ready') && (
            <button class="btn outlined" style={{ marginTop: '10px' }} onClick={() => saveForOffline()}>
              {offline.value.status === 'paused' ? 'Try again now' : 'Check for new content'}
            </button>
          )}
        </div>

        <div class="section-label">Settings and help</div>
        <div class="card">
          <Row title="Audio Bible" detail={`The New Testament read by ${NARRATOR}; save books to listen offline`} onClick={() => openOverlay({ kind: 'audio' })} />
          <Row title="Settings" detail="Translation, text size, font, colours and reading options" onClick={() => openOverlay({ kind: 'settings' })} />
          <Row title="How to use the app" detail="A short guide to every part of the app" onClick={() => openOverlay({ kind: 'help' })} />
        </div>

        <div class="section-label">About</div>
        <div class="card pad">
          <div class="reading-title" style={{ margin: 0 }}>Deeproot Bible App</div>
          <div class="dim small">Web version</div>
          <div class="contact"><span class="dim small">Developed by</span><span>{DEVELOPER_NAME}</span></div>
          <a class="contact" href={`mailto:${DEVELOPER_EMAIL}?subject=${encodeURIComponent('Deeproot Bible App')}`}>
            <span class="dim small">Email</span><span class="accent">{DEVELOPER_EMAIL}</span>
          </a>
        </div>

        <div class="section-label">Sources</div>
        <p class="note sources">
          King James Version, Berean Standard Bible, World English Bible and Bible in Basic English: all in the public
          domain, from eBible.org. Words of Jesus in red as marked in the King James and World English Bible files; in the
          other translations they are worked out from the King James and a few mixed verses stay black. Section titles:
          Berean Standard Bible (public domain).{'\n\n'}
          Strong's numbers and lexicon: Open Scriptures (CC BY-SA). Cross-references: OpenBible.info (CC BY), from the
          Treasury of Scripture Knowledge. Topics: OpenBible.info (CC BY) and Nave's Topical Bible (public domain). Barnes'
          Notes on the New Testament, Jamieson-Fausset-Brown and Easton's Bible Dictionary: public domain, from the
          CrossWire Bible Society.{'\n\n'}
          NIV, NLT, MSG, TPT, ILL15, NRSVUE, AMPC and NKJV are not held in the app: their links open BibleGateway or
          YouVersion, where their publishers make them available.{'\n\n'}
          Audio Bible: the World English Bible New Testament read by Winfred W. Henson, from eBible.org, free to copy and
          share.{'\n\n'}
          Devotionals: Deeproot Daily, written for this app; Scripture quoted in it is from the Berean Standard Bible
          (public domain). Morning and Evening by C. H. Spurgeon and Daily Light on the Daily Path, both public domain,
          from the CrossWire Bible Society.{'\n\n'}
          Christian books: public-domain editions from the CrossWire Bible Society. PDF pages are drawn with PDF.js
          (Apache 2.0).{'\n\n'}
          Fonts: Lora, Nunito, Comic Neue, Patrick Hand, Fredoka and Dancing Script, from Google Fonts under the SIL Open
          Font License.
        </p>
      </div>

      {confirm.value && (
        <>
          <div class="scrim" onClick={() => { confirm.value = false; }} />
          <div class="sheet" role="dialog" aria-label="Restore this backup?">
            <h3>Restore this backup?</h3>
            <p class="note">Your journal, bookmarks, highlights, reading-plan progress and preferences in the app now will be
              replaced by those in the backup.</p>
            <button class="btn filled wide" onClick={() => {
              confirm.value = false;
              try {
                restoreBackup(pending.current ?? '');
                toast('Backup restored');
              } catch (e) {
                toast(`Nothing was changed. ${(e as Error).message}`);
              }
              pending.current = null;
            }}>Restore</button>
            <button class="btn outlined wide" onClick={() => { confirm.value = false; pending.current = null; }}>Cancel</button>
          </div>
        </>
      )}
    </div>
  );
}


// ---- Settings ---------------------------------------------------------------------------------

export function SettingsPage() {
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">Settings</div>
      </div>
      <div class="body">
        <div class="section-label">Translation</div>
        <div class="chips">
          {info.value?.translations.map(([code, name]) => (
            <button class={`chip${settings.translation.value === code ? ' on' : ''}`} title={name}
              onClick={() => { settings.translation.value = code; }}>{code}</button>
          ))}
        </div>
        <div class="dim small">{info.value?.translations.find(t => t[0] === settings.translation.value)?.[1]}</div>
        <PreferenceControls />
        <div class="section-label">Screen</div>
        <label class="switch-row">Keep the screen on while the app is open
          <input type="checkbox" checked={settings.keepScreenOn.value}
            onChange={e => { settings.keepScreenOn.value = e.currentTarget.checked; }} />
        </label>
        {!canKeepScreenOn() && <p class="note">This browser cannot keep the screen on. On an iPhone it works from iOS 18.4, when the app is opened from the Home Screen.</p>}
      </div>
    </div>
  );
}

// ---- How to use the app -------------------------------------------------------------------------
// The Android guide, with the parts a web app does not have (alarms, audio, automatic backups) left out.

const GUIDE: [string, string[]][] = [
  ['Finding a passage', [
    'On the Bible tab, tap the book name at the top left, choose a book, a chapter, then a verse. Or tap Read the whole chapter.',
    'The passages you opened lately are listed at the top, under Recently opened. Tap one to go back to it.',
    'Or tap the magnifying glass and type a reference such as John 3:16.',
    'Previous and Next at the bottom of a chapter move one chapter at a time.',
    'Tap KJV at the top right to change translation, or to open the chapter online in NIV, NLT and others.',
  ]],
  ['Changing how the text looks', [
    'Tap Aa at the top of the Bible tab.',
    'Drag the slider for text size, pick a font, and choose a colour scheme.',
    'Words of Jesus in red and section titles can be switched off there too, or under More, Settings.',
  ]],
  ['Doing more with a verse', [
    'Tap any verse to open its menu.',
    'Highlight it, bookmark it, copy it or share it.',
    'Compare translations shows it in every translation.',
    'Add to memory verses puts it in your list to learn by heart.',
    'Write a journal note starts a journal entry about it.',
  ]],
  ['Studying a verse', [
    'Tap a verse and choose Study this verse.',
    'Words shows the Hebrew or Greek word behind each part; tap one for its meaning.',
    'Cross-references lists related passages; tap one to open it, then Back to return.',
    'Commentary gives notes from Barnes and from Jamieson, Fausset and Brown.',
    'Next verse and Previous verse at the bottom move through the chapter.',
  ]],
  ['Chapter notes and quizzes', [
    'Tap Summary, themes and background at the top of a chapter for its notes.',
    'At the end of a New Testament chapter, tap Chapter quiz to test what you read.',
    'Your best score is kept for each chapter. The pass mark is 70%.',
  ]],
  ['Listening to the Bible', [
    'In any New Testament chapter, tap the ▶ button at the bottom right of the Bible tab.',
    'A real person reads it: Winfred W. Henson, in the World English Bible. It carries on into the next chapter.',
    'Use the bar that appears to pause, move chapter, change speed or set a sleep timer.',
    'To listen without internet, save books first under More, Audio Bible.',
  ]],
  ['The Study tab', [
    'Daily devotional: Deeproot Daily, a short reading for every day of the year, with the classics Morning and Evening and Daily Light as other choices.',
    'Bible overview: a beginner\'s guide to the whole Bible.',
    'What does the Bible say about: verses gathered by topic.',
    'Memory verses: practise the verses you are learning.',
    'Bible dictionary: people, places and terms.',
    'Christian books: classics stored in the app, and your own PDF books.',
  ]],
  ['Reading plans', [
    'On the Plans tab, tap a plan and then Start today.',
    'Each day, tap the reading, read it, and tick the day as read. Back to reading plan, at the bottom of the chapter, takes you back.',
    'If you fall behind, tap Move schedule to today. Nothing you have read is lost.',
  ]],
  ['Journal and saved verses', [
    'The Journal tab holds your notes, prayers and reflections. Tap New entry to write one; it is kept as you type.',
    'Saved verses, under More, lists your bookmarks and highlights.',
    'Export journal as text, under More, gives you a file to print or email.',
  ]],
  ['Putting the app on your Home Screen', [
    'On an iPhone, open the app\'s link in Safari, tap the Share button, then Add to Home Screen.',
    'Open it from its new icon: it then fills the screen like any other app.',
    'The first time, it saves the whole Bible, notes, commentaries and books on the phone (about 77 MB). Do this on Wi-Fi if you can.',
    'After that it works without internet. Under More, Use without internet shows how far the saving has gone.',
  ]],
  ['Keeping your data safe', [
    'Open More and tap Back up to a file. Save it to iCloud Drive or Files, or send it to yourself on WhatsApp or by email.',
    'Restore from a backup file brings everything back, for example on a new phone. A backup from the Android app works too.',
    'Everything is kept inside this app on this phone. If you remove the app from the Home Screen, it goes with it, so back up now and then.',
  ]],
];

export function HelpPage() {
  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">How to use the app</div>
      </div>
      <div class="body">
        {GUIDE.map(([title, points]) => (
          <div class="card pad help-topic">
            <h3>{title}</h3>
            <ul class="bullets">{points.map(p => <li>{p}</li>)}</ul>
          </div>
        ))}
        <p class="note">Questions or ideas? Email the developer at the address under More, About.</p>
      </div>
    </div>
  );
}
