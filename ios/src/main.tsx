import { render } from 'preact';
import { closeAllOverlays, openOverlay, overlays, tab, type Tab } from './nav';
import { BornAgainPage } from './bornagain';
import { AudioPage } from './audio';
import { Reader } from './reader';
import { Picker } from './picker';
import { StudyPage, VerseSheet, WordVersesPage } from './study';
import { DevotionalPage, PassageSheet, TodaySheet } from './daily';
import { NotesPage, QuizPage } from './notes';
import { ArticlePage, DictionaryPage, TopicPage, TopicsPage } from './topics';
import { MemoryPage } from './memory';
import { SearchPage } from './search';
import { OverviewPage } from './overview';
import { StudyTab } from './studytab';
import { PlanPage, PlansTab } from './plans';
import { EntryPage, JournalTab } from './journal';
import { SavedPage } from './saved';
import { BookPage, BooksPage, PdfPage, SectionPage } from './books';
import { HelpPage, MoreTab, SettingsPage } from './more';
import { settings } from './settings';
import { Toast } from './toast';
import { offline, startOffline } from './offline';
import { IconBook, IconCalendar, IconHome, IconList, IconMenu } from './icons';
import './style.css';

import './theme';

// ---- Tabs ------------------------------------------------------------------------------------
// The Android app's fourth tab is Alarms. A web app on an iPhone cannot ring an alarm, so the
// Journal takes its place here.
const TABS: [Tab, string, () => preact.JSX.Element][] = [
  ['bible', 'Bible', IconHome],
  ['plans', 'Plans', IconCalendar],
  ['study', 'Study', IconList],
  ['journal', 'Journal', IconBook],
  ['more', 'More', IconMenu],
];

function App() {
  const top = overlays.value[overlays.value.length - 1];
  return (
    <div class="shell">
      {tab.value === 'bible' ? <Reader /> : tab.value === 'plans' ? <PlansTab /> : tab.value === 'study' ? <StudyTab />
        : tab.value === 'journal' ? <JournalTab /> : <MoreTab />}
      {offline.value.status === 'saving' && (
        <div class="saving-bar" role="status">
          <span>Saving the Bible for use without internet… {Math.floor(offline.value.done * 100 / Math.max(offline.value.total, 1))}%</span>
          <span class="progress"><span style={{ width: `${offline.value.done * 100 / Math.max(offline.value.total, 1)}%` }} /></span>
        </div>
      )}
      <nav class="tabs">
        {TABS.map(([key, label, Icon]) => (
          <button class={tab.value === key ? 'on' : ''} onClick={() => {
            closeAllOverlays();
            tab.value = key;
          }}>
            <span class="pill"><Icon /></span>{label}
          </button>
        ))}
      </nav>
      {overlays.value.map(o => {
        switch (o.kind) {
          case 'picker': return <Picker />;
          case 'study': return <StudyPage {...o} />;
          case 'wordVerses': return <WordVersesPage id={o.id} />;
          case 'notes': return <NotesPage bookId={o.bookId} chapter={o.chapter} />;
          case 'quiz': return <QuizPage bookId={o.bookId} chapter={o.chapter} />;
          case 'devotional': return <DevotionalPage />;
          case 'overview': return <OverviewPage />;
          case 'topics': return <TopicsPage />;
          case 'topic': return <TopicPage id={o.id} />;
          case 'dictionary': return <DictionaryPage query={o.query} />;
          case 'article': return <ArticlePage term={o.term} />;
          case 'memory': return <MemoryPage />;
          case 'search': return <SearchPage query={o.query} />;
          case 'plan': return <PlanPage id={o.id} />;
          case 'entry': return <EntryPage key={o.id ?? 'new'} {...o} />;
          case 'saved': return <SavedPage />;
          case 'books': return <BooksPage />;
          case 'book': return <BookPage id={o.id} />;
          case 'section': return <SectionPage id={o.id} seq={o.seq} />;
          case 'pdf': return <PdfPage id={o.id} />;
          case 'settings': return <SettingsPage />;
          case 'help': return <HelpPage />;
          case 'bornagain': return <BornAgainPage />;
          case 'audio': return <AudioPage />;
          default: return null;
        }
      })}
      {top?.kind === 'verse' && <VerseSheet {...top} />}
      {top?.kind === 'passage' && <PassageSheet reference={top.reference} />}
      {top?.kind === 'today' && <TodaySheet />}
      <Toast />
    </div>
  );
}

render(<App />, document.getElementById('app')!);
startOffline();

// The Today card (verse of the day and devotional) greets the reader each time the app opens.
if (settings.verseOfDay.value) openOverlay({ kind: 'today' });
