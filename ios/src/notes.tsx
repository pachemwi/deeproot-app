// Chapter notes (summary, themes and background) and chapter quizzes, as the Android app's
// InsightsScreen and QuizScreen.
import { useSignal } from '@preact/signals';
import { useEffect } from 'preact/hooks';
import { load, verseText } from './data';
import { dailyData } from './daily';
import { closeOverlay, openOverlay } from './nav';
import { bookById, followReference, info, openChapter, showInReader } from './reader';
import { parseRef } from './refs';
import { readingFamily, settings } from './settings';
import { toast } from './toast';
import { addJournalEntry, quizBest, saveQuizResult } from './userdata';
import { IconBack } from './icons';

// ---- Data -----------------------------------------------------------------------------------

export interface ChapterNotes {
  title: string; summary: string; themes: string[]; background: string; keyVerses: string[];
  peoplePlaces: string[]; otLinks: string[]; ntLinks: string[]; otCrossRefs: string[];
}
interface BookIntro {
  author: string; date: string; audience: string; purpose: string; structure: string;
  keyThemes: string[]; interpretationNote: string | null;
}
interface BookNotes { intro: BookIntro; chapters: Record<string, ChapterNotes> }

export async function bookNotes(bookId: number): Promise<BookNotes | null> {
  try { return await load<BookNotes>(`companion/${bookId}.json`); } catch { return null; }
}

export async function chapterNotes(bookId: number, chapter: number): Promise<ChapterNotes | null> {
  return (await bookNotes(bookId))?.chapters[chapter] ?? null;
}

/** [kind, prompt, options, answerIndex, explanation, modelAnswer, keyPoints, reference] */
type Question = ['choice' | 'short' | 'reflection', string, string[], number, string, string, string[], string];
export interface Quiz { title: string; pass: number; questions: Question[] }

export async function chapterQuiz(bookId: number, chapter: number): Promise<Quiz | null> {
  const { quizBooks } = await dailyData();
  if (!quizBooks.includes(bookId)) return null;
  return (await load<Record<string, Quiz>>(`quiz/${bookId}.json`))[chapter] ?? null;
}

async function overviewQuiz(): Promise<Quiz | null> {
  const o = await load<{ quiz: Question[] }>('overview.json');
  return o.quiz.length ? { title: '', pass: 70, questions: o.quiz } : null;
}

// ---- Chapter notes ------------------------------------------------------------------------

export function NotesPage({ bookId, chapter }: { bookId: number; chapter: number }) {
  const data = useSignal<BookNotes | null | undefined>(undefined);
  const open = useSignal(false);
  useEffect(() => {
    let stale = false;
    data.value = undefined;
    bookNotes(bookId).then(d => { if (!stale) data.value = d; });
    return () => { stale = true; };
  }, [bookId]);
  const book = bookById(bookId);
  const notes = data.value?.chapters[chapter];
  const intro = data.value?.intro;
  const size = Math.max(14, settings.fontSize.value - 1);
  const body = { fontFamily: readingFamily(), fontSize: `${size}px`, lineHeight: 1.5 };
  const books = info.value?.books ?? [];

  const Links = ({ heading, links }: { heading: string; links: string[] }) => links.length ? (
    <>
      <div class="fact-label">{heading}</div>
      <div class="chips">
        {links.map(link => {
          const ref = parseRef(link, books);
          return <button class="chip" disabled={!ref} onClick={() => ref && followReference(ref.book.id, ref.chapter, ref.verse)}>{link}</button>;
        })}
      </div>
    </>
  ) : null;

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{book ? (book.chapters === 1 ? book.name : `${book.name} ${chapter}`) : 'Insights'}</div>
      </div>
      <div class="body">
        {data.value === undefined && <p class="loading">Loading…</p>}
        {data.value !== undefined && !notes && <p class="note">There are no notes for this chapter yet.</p>}
        {notes && book && (
          <>
            <h2 class="reading-title" style={{ fontFamily: readingFamily() }}>{notes.title}</h2>
            <div class="fact-label">Summary</div>
            <p style={body}>{notes.summary}</p>
            {notes.themes.length > 0 && (
              <>
                <div class="fact-label">Main themes</div>
                <ul class="bullets" style={body}>{notes.themes.map(t => <li>{t}</li>)}</ul>
              </>
            )}
            <div class="fact-label">Historical and cultural background</div>
            <p style={body}>{notes.background}</p>
            {notes.keyVerses.length > 0 && (
              <>
                <div class="fact-label">Key verses</div>
                <div class="chips">
                  {notes.keyVerses.map(key => {
                    // Written as "3:16" or "9:20-21"; open at the first verse.
                    const v = Number(/:(\d+)/.exec(key)?.[1]) || null;
                    return <button class="chip" onClick={() => showInReader(bookId, chapter, v)}>{book.name} {key}</button>;
                  })}
                </div>
              </>
            )}
            <Links heading="Old Testament links" links={notes.otLinks} />
            <Links heading="New Testament links" links={notes.ntLinks} />
            <Links heading="Related Old Testament passages" links={notes.otCrossRefs} />
            {notes.peoplePlaces.length > 0 && (
              <>
                <div class="fact-label">People and places</div>
                <div class="chips">
                  {notes.peoplePlaces.map(name => (
                    // Look the name up without any bracketed explanation after it.
                    <button class="chip" onClick={() => openOverlay({ kind: 'dictionary', query: name.split('(')[0].trim() })}>{name}</button>
                  ))}
                </div>
              </>
            )}
            {intro && (
              <div class="fold">
                <button class="fold-head" onClick={() => { open.value = !open.value; }} aria-expanded={open.value}>
                  <span>About the book of {book.name}</span><span class="fold-arrow">{open.value ? '▴' : '▾'}</span>
                </button>
                {open.value && (
                  <div class="fold-body">
                    {([['Author', intro.author], ['Date', intro.date], ['First readers', intro.audience], ['Purpose', intro.purpose],
                      ['Structure', intro.structure], ['Key themes', intro.keyThemes.join('; ')], ['How it is read', intro.interpretationNote ?? '']] as const)
                      .filter(([, text]) => text.trim())
                      .map(([label, text]) => <><div class="fact-label">{label}</div><p style={body}>{text}</p></>)}
                  </div>
                )}
              </div>
            )}
            <div style={{ height: '32px' }} />
          </>
        )}
      </div>
    </div>
  );
}

// ---- Quizzes ----------------------------------------------------------------------------------

/** A chapter quiz (bookId set) or the quiz on the Bible overview (bookId null). */
export function QuizPage({ bookId, chapter }: { bookId: number | null; chapter: number }) {
  const quiz = useSignal<Quiz | null | undefined>(undefined);
  const index = useSignal(0);
  const score = useSignal(0);
  const done = useSignal(false);
  const chosen = useSignal<number | null>(null);
  const answer = useSignal('');
  const shown = useSignal(false);
  const passage = useSignal<{ label: string; text: string } | null>(null);
  useEffect(() => {
    let stale = false;
    (bookId == null ? overviewQuiz() : chapterQuiz(bookId, chapter)).then(q => { if (!stale) quiz.value = q; });
    return () => { stale = true; };
  }, [bookId, chapter]);

  const book = bookId == null ? undefined : bookById(bookId);
  const heading = !book ? 'Bible overview' : book.chapters === 1 ? book.name : `${book.name} ${chapter}`;
  const q = quiz.value;
  const marked = q ? q.questions.filter(x => x[0] !== 'reflection').length : 0;

  const reset = () => { chosen.value = null; answer.value = ''; shown.value = false; passage.value = null; };
  const next = (right: boolean) => {
    if (!q) return;
    if (right) score.value++;
    reset();
    if (index.value + 1 < q.questions.length) index.value++;
    else {
      const percent = marked === 0 ? 0 : Math.floor(score.value * 100 / marked);
      if (bookId != null) saveQuizResult(bookId, chapter, percent);
      done.value = true;
    }
  };

  // The verses an answer comes from: the first "chapter:verse" or "chapter:verse-verse".
  const showPassage = async (reference: string) => {
    if (bookId == null || !book) return;
    const m = /(\d+):(\d+)(?:-(\d+))?(?![:\d])/.exec(reference);
    const c = m ? Number(m[1]) : chapter;
    const first = m ? Number(m[2]) : 1;
    const last = Math.min(Math.max(m?.[3] ? Number(m[3]) : first, first), first + 30);
    const parts: string[] = [];
    for (let v = first; v <= last; v++) {
      const t = await verseText(settings.translation.value, bookId, c, v);
      if (t != null) parts.push(first === last ? t : `${v}  ${t}`);
    }
    if (parts.length) passage.value = { label: `${book.name} ${c}:${first}${last > first ? `–${last}` : ''}`, text: parts.join('\n\n') };
  };

  const Explanation = ({ text, reference }: { text: string; reference: string }) => (
    <>
      {text.trim() && <p class="quiz-text">{text}</p>}
      {reference.trim() && bookId != null && (
        <button class="text-btn" onClick={() => showPassage(reference)}>
          See {(heading.includes(' ') ? heading.slice(0, heading.lastIndexOf(' ')) : heading)} {reference}
        </button>
      )}
      {passage.value && (
        <div class="verse-card" style={{ fontFamily: readingFamily(), marginTop: '8px' }}>
          <strong>{passage.value.label}</strong>
          <div class="passage-text">{passage.value.text}</div>
        </div>
      )}
    </>
  );

  const question = q && !done.value ? q.questions[index.value] : null;
  const percent = marked === 0 ? 0 : Math.floor(score.value * 100 / marked);
  const passed = q ? percent >= q.pass : false;
  const hasNext = book && bookId != null && (chapter < book.chapters || bookId < 66);

  return (
    <div class="overlay">
      <div class="topbar">
        <button class="icon-btn" onClick={closeOverlay} aria-label="Back"><IconBack /></button>
        <div class="page-title">{heading} quiz</div>
      </div>
      <div class="body">
        {q === undefined && <p class="loading">Loading…</p>}
        {q === null && <p class="note">There is no quiz for this chapter.</p>}
        {q && done.value && (
          <>
            <h2 class={`quiz-score ${passed ? 'right' : ''}`}>{percent}%  ·  {passed ? 'Passed' : `Pass mark is ${q.pass}%`}</h2>
            <p class="quiz-text">{!passed ? `Read the ${book ? 'chapter' : 'overview'} again and have another go.`
              : book ? 'Well done. Your best score for this chapter is kept.' : 'Well done.'}</p>
            <button class="btn outlined wide" onClick={() => { index.value = 0; score.value = 0; done.value = false; reset(); }}>Try again</button>
            {hasNext && (
              <button class="btn outlined wide" onClick={() => {
                const [b, c] = chapter < book!.chapters ? [bookId!, chapter + 1] : [bookId! + 1, 1];
                closeOverlay();
                openChapter(b, c, null, false);
              }}>Next chapter</button>
            )}
          </>
        )}
        {q && question && (
          <>
            <progress class="quiz-progress" value={index.value + 1} max={q.questions.length} />
            <div class="dim small">Question {index.value + 1} of {q.questions.length}</div>
            <p class="quiz-prompt">{question[1]}</p>

            {question[0] === 'choice' && (
              <>
                {question[2].map((option, i) => {
                  const picked = chosen.value;
                  const isAnswer = i === question[3];
                  const state = picked == null ? '' : isAnswer ? ' right' : i === picked ? ' wrong' : '';
                  return (
                    <button class={`option${state}`} disabled={picked != null} onClick={() => { chosen.value = i; }}>
                      <span>{option}</span>
                      {picked != null && isAnswer && <span class="option-tag">Correct answer</span>}
                      {picked != null && i === picked && !isAnswer && <span class="option-tag">Your answer</span>}
                    </button>
                  );
                })}
                {chosen.value != null && (
                  <>
                    <div class={`verdict ${chosen.value === question[3] ? 'right' : 'wrong'}`}>
                      {chosen.value === question[3] ? 'Correct' : 'Not quite'}
                    </div>
                    <Explanation text={question[4]} reference={question[7]} />
                    <button class="btn filled wide" style={{ marginTop: '16px' }} onClick={() => next(chosen.value === question[3])}>Next</button>
                  </>
                )}
              </>
            )}

            {question[0] === 'short' && (
              <>
                <textarea class="field" rows={3} placeholder="Your answer (optional)" value={answer.value}
                  onInput={e => { answer.value = (e.target as HTMLTextAreaElement).value; }} />
                {!shown.value && <button class="btn filled wide" style={{ marginTop: '16px' }} onClick={() => { shown.value = true; }}>Show a model answer</button>}
                {shown.value && (
                  <>
                    <div class="verdict">A model answer</div>
                    <p class="quiz-text">{question[5]}</p>
                    {question[6].length > 0 && (
                      <>
                        <div class="fact-label">Points to look for</div>
                        <ul class="bullets">{question[6].map(p => <li>{p}</li>)}</ul>
                      </>
                    )}
                    <Explanation text="" reference={question[7]} />
                    <div class="verdict">Did your answer cover these?</div>
                    <div class="button-row">
                      <button class="btn outlined" onClick={() => next(false)}>Not really</button>
                      <button class="btn filled" onClick={() => next(true)}>Yes, mostly</button>
                    </div>
                  </>
                )}
              </>
            )}

            {question[0] === 'reflection' && (
              <>
                <div class="dim small" style={{ marginBottom: '8px' }}>For reflection. This one is not marked.</div>
                <textarea class="field" rows={4} placeholder="Your thoughts" value={answer.value}
                  onInput={e => { answer.value = (e.target as HTMLTextAreaElement).value; }} />
                <div class="button-row">
                  <button class="btn outlined" onClick={() => next(false)}>Skip</button>
                  <button class="btn filled" disabled={!answer.value.trim()} onClick={() => {
                    if (bookId != null) {
                      const v = Number(/\d+:(\d+)/.exec(question[7])?.[1]) || null;
                      addJournalEntry({ title: `Reflection on ${heading}`, body: `${question[1]}\n\n${answer.value.trim()}`, bookId, chapter, verse: v });
                    }
                    toast('Saved to your journal');
                    next(false);
                  }}>Save to journal</button>
                </div>
              </>
            )}
          </>
        )}
      </div>
    </div>
  );
}

/** What the quiz button under a chapter says, from the best score so far. */
export function quizDetail(bookId: number, chapter: number, pass: number): string {
  const best = quizBest.value[`${bookId}:${chapter}`];
  if (best == null) return 'Tap to test what you have read';
  return best >= pass ? `Passed. Your best score is ${best}%` : `Your best score is ${best}%. Tap to try again`;
}
