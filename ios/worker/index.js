// A small visitor counter for the download page (docs/index.html on GitHub Pages).
// It keeps only totals per day and event: no addresses, cookies or anything about who visited.
//   POST /api/hit?e=view   counted by the page; "new" (first visit on that phone),
//                          "android", "iphone" and "guide" (button taps) the same way
//   GET  /api/stats        a simple table of the totals
//   /audio/...mp3          the audio Bible's recordings, answering requests for part of a file
//                          (Range), which Safari on iPhone needs before it will play audio
// Everything else is the iOS app's own files, served as before.
const EVENTS = {
  view: 'Page views',
  new: 'New visitors (first visit on that phone)',
  android: 'Download for Android taps',
  iphone: 'Open on iPhone taps',
  guide: 'Picture guide taps',
};

const cors = { 'Access-Control-Allow-Origin': '*' };

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === '/api/hit') {
      if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors });
      const event = url.searchParams.get('e');
      if (request.method !== 'POST' || !(event in EVENTS)) return new Response('Bad request', { status: 400, headers: cors });
      const day = new Date().toISOString().slice(0, 10);
      await env.DB.prepare(
        'INSERT INTO hits (day, event, n) VALUES (?1, ?2, 1) ON CONFLICT (day, event) DO UPDATE SET n = n + 1',
      ).bind(day, event).run();
      return new Response(null, { status: 204, headers: cors });
    }

    if (url.pathname === '/api/stats') {
      const { results } = await env.DB.prepare('SELECT day, event, n FROM hits ORDER BY day DESC').all();
      return new Response(statsPage(results), { headers: { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' } });
    }

    if (url.pathname.startsWith('/api/')) return new Response('Not found', { status: 404, headers: cors });
    if (url.pathname.startsWith('/audio/') && url.pathname.endsWith('.mp3')) return recording(request, env);
    return env.ASSETS.fetch(request);
  },
};

/** A recording, or the part of it asked for with a Range header (bytes=start-end). */
async function recording(request, env) {
  const range = /^bytes=(\d*)-(\d*)$/.exec(request.headers.get('Range') ?? '');
  const whole = await env.ASSETS.fetch(new Request(request.url, { method: 'GET' }));
  const headers = {
    'Content-Type': 'audio/mpeg',
    'Accept-Ranges': 'bytes',
    'Cache-Control': 'public, max-age=604800',
    'Access-Control-Allow-Origin': '*',
  };
  if (!whole.ok) return whole;
  if (!range || (!range[1] && !range[2])) {
    const body = request.method === 'HEAD' ? null : whole.body;
    return new Response(body, { status: 200, headers: { ...headers, 'Content-Length': whole.headers.get('Content-Length') ?? '' } });
  }
  const bytes = await whole.arrayBuffer();
  const size = bytes.byteLength;
  let start = range[1] ? Number(range[1]) : Math.max(0, size - Number(range[2]));
  let end = range[1] && range[2] ? Math.min(Number(range[2]), size - 1) : size - 1;
  if (start >= size || start > end) {
    return new Response(null, { status: 416, headers: { ...headers, 'Content-Range': `bytes */${size}` } });
  }
  return new Response(request.method === 'HEAD' ? null : bytes.slice(start, end + 1), {
    status: 206,
    headers: { ...headers, 'Content-Length': String(end - start + 1), 'Content-Range': `bytes ${start}-${end}/${size}` },
  });
}

function statsPage(rows) {
  const total = {};
  const days = new Map();
  for (const { day, event, n } of rows) {
    total[event] = (total[event] ?? 0) + n;
    if (!days.has(day)) days.set(day, {});
    days.get(day)[event] = n;
  }
  const keys = Object.keys(EVENTS);
  const cell = v => `<td>${v ?? 0}</td>`;
  const totals = keys.map(k => `<tr><th>${EVENTS[k]}</th>${cell(total[k])}</tr>`).join('');
  const head = `<tr><th>Day</th>${keys.map(k => `<th>${EVENTS[k].split(' (')[0]}</th>`).join('')}</tr>`;
  const daily = [...days].slice(0, 60).map(([day, e]) => `<tr><td>${day}</td>${keys.map(k => cell(e[k])).join('')}</tr>`).join('');
  return `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Deeproot download page visitors</title>
<style>body{font-family:system-ui,sans-serif;background:#FBF7EF;color:#2B2118;margin:0;padding:20px;max-width:760px}
h1,h2{color:#5B3A1E}table{border-collapse:collapse;margin:8px 0 24px;width:100%}th,td{text-align:left;padding:6px 8px;border-bottom:1px solid #E5D9C5}
td{font-variant-numeric:tabular-nums}.note{color:#6E5E4E;font-size:.9rem}</style></head><body>
<h1>Download page visitors</h1>
<p class="note">For https://pachemwi.github.io/deeproot-app. Counts only, nothing about who visited. Days are in UTC (two hours behind Zambia).</p>
<h2>All time</h2><table>${totals}</table>
<h2>By day</h2><table>${head}${daily || '<tr><td>No visits yet</td></tr>'}</table>
</body></html>`;
}
