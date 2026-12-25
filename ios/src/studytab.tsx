// The Study tab: a "Did you know?" tip and the ways into each study tool, in the same order as
// the Android app's Study screen.
import { useSignal } from '@preact/signals';
import { BornAgainCard } from './bornagain';
import { useEffect } from 'preact/hooks';
import { dailyData } from './daily';
import { openOverlay, type Overlay } from './nav';
import { memoryLine } from './memory';
import { DEVOTIONALS, settings } from './settings';
import { today } from './userdata';
import { IconNext } from './icons';

/** The day's tip to start with, then the next one each time "Another tip" is tapped. */
const tipIndex = { value: -1 };

function TipCard() {
  const tips = useSignal<string[]>([]);
  const index = useSignal(0);
  useEffect(() => {
    dailyData().then(d => {
      tips.value = d.tips;
      if (tipIndex.value < 0) tipIndex.value = today() % d.tips.length; // a different tip each day, as on Android
      index.value = tipIndex.value;
    });
  }, []);
  if (!tips.value.length) return null;
  return (
    <div class="tip-card">
      <div class="small strong">Did you know?</div>
      <p>{tips.value[index.value % tips.value.length]}</p>
      <button class="text-btn" onClick={() => { tipIndex.value = index.value = (index.value + 1) % tips.value.length; }}>Another tip</button>
    </div>
  );
}

function Row({ title, detail, open }: { title: string; detail: string; open: Overlay }) {
  return (
    <button class="hub-row" onClick={() => openOverlay(open)}>
      <div><strong>{title}</strong><div class="dim small">{detail}</div></div>
      <IconNext />
    </button>
  );
}

export function StudyTab() {
  const source = DEVOTIONALS.find(d => d[0] === settings.devotional.value)!;
  return (
    <div class="screen">
      <div class="body tab-body">
        <h1 class="tab-title">Study</h1>
        <BornAgainCard />
        <TipCard />
        <div class="card">
          <Row title="Daily devotional" open={{ kind: 'devotional' }}
            detail={source[0] === 'DEEP' ? `Today's reading from ${source[1]}` : `A morning and an evening reading: ${source[1]}`} />
          <Row title="Bible overview" detail="A beginner's guide to the whole Bible: its story, authors and books" open={{ kind: 'overview' }} />
          <Row title="What does the Bible say about…" detail="Verses gathered by topic, from anxiety to worship" open={{ kind: 'topics' }} />
          <Row title="Verse of the day" detail="Today's verse, to read or share" open={{ kind: 'today' }} />
          <Row title="Memory verses" detail={memoryLine()} open={{ kind: 'memory' }} />
          <Row title="Bible dictionary" detail="People, places and terms, from Easton's Bible Dictionary" open={{ kind: 'dictionary', query: '' }} />
          <Row title="Christian books" detail="Classics such as The Pilgrim's Progress, and your own PDF books" open={{ kind: 'books' }} />
        </div>
        <p class="note">To study a single verse, tap it while reading and choose Study this verse.</p>
      </div>
    </div>
  );
}
