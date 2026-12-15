// Windows and Android Auto screens, and the device / area switch. Uses the helpers in next-features.html.
const red = ic('heartOn').replace('i f', 'i f hr');
const mark = z => `<svg viewBox="0 0 100 100" width="${z}" height="${z}" aria-hidden="true"><path d="M22 84C16 52 30 28 54 28C70 28 78 40 78 52C78 68 64 78 48 76" fill="none" stroke="currentColor" stroke-width="9" stroke-linecap="round"/><path d="M80 45L93 52L80 59Z" fill="#C6F432" stroke="#C6F432" stroke-width="4" stroke-linejoin="round"/><circle cx="60" cy="46" r="3.8" fill="#C6F432"/></svg>`;
const item = (i, t, on) => `<div class="it ${t == on ? 'on' : ''}">${ic(i)}${t}</div>`;
const side = on => `<div class="sb"><div class="wm">${mark(26)}<span>myna<span style="color:#7FA600">.</span></span></div>${item('home', 'Home', on)}${item('compass', 'Discover', on)}${item('lib', 'Library', on)}${item('search', 'Search', on)}<span class="sp"></span>${item('gear', 'Settings', on)}</div>`;
const pbar = `<div class="bar"><div style="display:flex;gap:12px;align-items:center"><img class="cv" style="width:56px;height:56px" alt="" src="covers/02.jpg"><div><div class="n">Housewife</div><div class="s">Tate McRae</div></div></div>
<div class="md"><div class="tr"><span class="g0">${ic('shuffle')}</span><span>${ic('prev')}</span><span>${ic('stop')}</span><span class="lime">${ic('pause')}</span><span>${ic('save')}</span><span>${ic('next')}</span><span class="g0">${ic('repeat')}</span></div><div class="sk">1:20<div class="q"><i></i><b></b></div>3:29</div></div>
<div class="rt">${red}${ic('more')}<span style="color:var(--sub)">${ic('lyr')}</span><span class="b sm soft" style="min-height:32px;padding:0 12px">${ic('fade', 16)}Crossfade 6 s</span>${ic('mini')}${ic('queue')}</div></div>`;
const W = (t, on, body, note, over = '', panel = '') => `<section class="w"><h2>${t}</h2><div class="fit"><div class="win"><div class="tb">${mark(16)}MYNA<span class="sp"></span><i>–</i><i>□</i><i>×</i></div><div class="mid">${side(on)}<div class="pg">${body}</div>${panel}</div>${pbar}${over}</div></div><p class="note" style="max-width:820px">${note}</p></section>`;
const wh = (t, r = '', small = '', bk = true) => `<div class="hd">${bk ? `<span class="bk">${ic('back')}</span>` : ''}<div>${small ? `<small>${small}</small>` : ''}${t}</div><span class="sp"></span>${r}</div>`;
const shelf = (t, s, a) => `<div style="display:flex;align-items:center"><div style="flex:1"><div class="sec">${t}${ic('chev', 16)}</div><div class="s" style="padding-left:4px">${s}</div></div><span class="bk lime" style="border-radius:50%">${ic('play', 16)}</span></div><div class="sh">${a.map(x => `<div class="ti">${cv(x[0], 'big')}<div class="n">${x[1]}</div><div class="s">${x[2]}</div></div>`).join('')}</div>`;
const clock = `<div class="t"><div class="s">When you listen</div><div class="n" style="margin-bottom:8px">Most at 9 pm · 52 plays</div><div class="bars" style="height:128px">${hrs.map((h, i) => `<i class="${i == 21 ? 'hi' : ''}" style="height:${h / 52 * 100}%" title="${i}:00 · ${h} plays"></i>`).join('')}</div><div class="ax"><span>12 am</span><span>6 am</span><span>12 pm</span><span>6 pm</span><span>11 pm</span></div></div>`;
const calT = `<div class="t"><div class="s" style="margin-bottom:8px">December</div><div class="cal">${cal.map((v, i) => `<i style="background:var(--h${v});color:var(--${v > 2 ? 'tile' : 'ink'})" title="${i + 1} December · ${v * 22} min">${i + 1}</i>`).join('')}</div></div>`;
const months = `<div class="t"><div class="s" style="margin-bottom:8px">By month</div><div style="display:flex;gap:10px;height:120px">${[['Jul', 640], ['Aug', 910], ['Sep', 720], ['Oct', 1105], ['Nov', 1088], ['Dec', 1284]].map((m, i) => `<div style="flex:1;display:flex;flex-direction:column;justify-content:flex-end;align-items:center"><span class="s">${m[1]}</span><i style="width:100%;height:${m[1] / 1284 * 70}%;border-radius:8px;background:var(--${i == 5 ? 'lime' : 'ink'})"></i><span class="s">${m[0]}</span></div>`).join('')}</div></div>`;
const tops = a => sg(...a.map((x, i) => `<div class="r"><span class="n" style="width:26px;text-align:center">${i + 1}</span>${cv(x[0])}<div class="m"><div class="n">${x[1]}</div><div class="s">${x[2]}</div></div><span class="n">${x[3]}</span></div>`));
const tabs = i => chips(['Songs', 'Albums', 'Artists', 'Playlists', 'Folders', 'Tags'], i);
const find = `<span class="bk">${ic('search')}</span>`;
const spaces = [['Off', 'As it was recorded'], ['Studio', 'A small, close room'], ['Stage', 'Live, in front of the stage'], ['Big Hall', 'A large concert hall'], ['Headset', 'Wide surround in headphones']];
const mixes = [[3, 'Mix 1', 'Arijit Singh, Pritam'], [2, 'Mix 2', 'Tate McRae, Dua Lipa'], [16, 'Mix 3', 'The Weeknd, Drake'], [7, 'Mix 4', 'Kishore Kumar, Lata'], [19, 'Mix 5', 'Karan Aujla, Shubh']];
const hub = a => g(...a.map(x => R(x[1] + (x[3] ? ' <span class="new">New</span>' : ''), '', `<span class="s">${x[2]}</span>` + ic('chev', 16), `<span class="bk" style="background:var(--tray);width:36px;height:36px">${ic(x[0], 18)}</span>`)));

const win = {
  Stats: [
    W('Your stats', 'Settings', wh('Your stats', btn('Rewind 2026', 'play', 'lime sm') + btn('Share', 'share', 'sm')) + chips(['This month', 'Last month', '2026', 'All time', 'Dates…']) +
      `<div class="t blk" style="padding:16px 18px"><div class="s">Minutes listened</div><div class="mm" style="font-size:40px;line-height:1.2;font-weight:800;color:var(--lime)">1,284</div><div class="s">412 plays · 96 different songs · 18% more than last month</div></div>
      <div class="g2"><div class="t"><div class="s">Top artist</div><div class="n">Arijit Singh</div><div class="s">74 plays</div></div><div class="t soft"><div class="s">Top song</div><div class="n">Housewife</div><div class="s">41 plays</div></div></div>
      <div class="g2">${clock}${calT}</div>
      <div class="g2"><div><div class="sec" style="margin-bottom:8px">Top songs</div>${tops([[2, 'Housewife', 'Tate McRae', 41], [3, 'Tum Hi Ho', 'Arijit Singh', 36], [5, 'Levitating', 'Dua Lipa', 29]])}</div><div><div class="sec" style="margin-bottom:8px">Top artists</div>${tops([[13, 'Arijit Singh', '14 songs', 74], [2, 'Tate McRae', '9 songs', 65], [16, 'The Weeknd', '6 songs', 31]])}</div></div>${months}`,
      'The black tile, Top artist, Top song and the By month chart stay. New around them: date chips, When you listen, the calendar and longer top lists. Scroll inside the window to see them.'),
    W('Rewind', 'Settings', wh('Rewind 2026', btn('Share picture', 'share', 'lime sm')) +
      `<div class="row" style="height:440px">${[['Minutes', '11,940', 'More than 8 days of music', 5, 'blk'], ['Top artist', 'Arijit Singh', '214 plays · 14 hours', 13, 'soft'], ['Top song', 'Housewife', '88 plays', 2, ''], ['Busiest day', '14 June', '6 hours of music', 7, 'lav'], ['Your hour', '9 pm', 'One play in eight', 16, 'blk']].map(x => `<div class="t ${x[4]}" style="display:flex;flex-direction:column;gap:10px"><div class="s">${x[0]}</div>${cv(x[3], 'big')}<span class="sp"></span><div style="font-size:24px;font-weight:800;line-height:1.1">${x[1]}</div><div class="s">${x[2]}</div></div>`).join('')}</div>`,
      'The phone shows these five one at a time. A wide window fits them side by side, so there is nothing to click through.')],
  Sound: [
    W('Sound', 'Settings', wh('Sound') + sec('Space') + `<div class="g2">${spaces.map((x, i) => `<div class="t ${i == 2 ? 'lime' : ''}" style="padding:10px 14px"><div class="n">${x[0]}</div><div class="s">${x[1]}</div></div>`).join('')}</div>
      <div class="t"><div class="n">Equaliser</div><div class="s" style="margin-bottom:8px">Drag a band to make your own curve</div>${seg(['Flat', 'Bass', 'Vocal', 'Bright', 'Warm', 'My curve'], 5)}<div class="eq" style="height:180px;margin-top:14px">${eq.map(([f, v]) => `<div style="font-size:12px"><span>${v > 0 ? '+' : ''}${v}</span><div class="tr"><i style="${v >= 0 ? `bottom:50%;height:${v / 12 * 50}%` : `top:50%;height:${-v / 12 * 50}%`}"></i><b style="top:${50 - v / 12 * 50}%"></b></div><span>${f}</span></div>`).join('')}</div></div>` +
      sl('Clear Bass', '+3', 30, 'Deeper bass without muddying the voice.') +
      g(R('Headphones', 'Corrects how your pair sounds', '<span class="s">Sony WH-1000XM4</span>' + ic('chev')), R('Even volume', 'Quiet and loud songs play at the same level', sw(1)), R('Skip silence', 'Cuts silent gaps at the start and end', sw(0))) +
      `<div class="g2">${sl('Speed', '1.0×', 33, '0.5× to 2×')}${sl('Pitch', '0', 50, 'Up or down 6 semitones')}</div>`,
      'Same page, same order: Space, Equaliser, Clear Bass. The equaliser keeps its strip, gains “My curve”, and shows its ten bands right there because the window has room. New rows come last; scroll to see them.'),
    W('Headphones', 'Settings', wh('Headphones') + `<div class="t" style="display:flex;gap:10px;align-items:center">${ic('search')}<span class="s" style="font-size:15px">Search your headphones</span></div>` + g(R('Correct the sound', 'Off: hear them as they are', sw(1))) + sec('Yours') + sg(R('Sony WH-1000XM4', 'Over-ear', ic('check'), `<span class="bk" style="background:var(--tray)">${ic('head')}</span>`)) + sec('Popular') +
      `<div class="g2">${['Apple AirPods Pro 2', 'boAt Rockerz 450', 'OnePlus Buds 3', 'Sennheiser HD 560S', 'Samsung Galaxy Buds3', 'Sony WF-1000XM5'].map(x => sg(R(x, '', ic('plus'), `<span class="bk" style="background:var(--tray)">${ic('head')}</span>`))).join('')}</div>`,
      'Corrects MYNA only, never other sounds on the PC.')],
  Discovery: [
    W('Discover', 'Discover', wh('Discover', `<span class="bk">${ic('mic')}</span><span style="width:44px;display:grid;place-items:center">${ic('ref')}</span>`, 'From what you play', false) + shelf('Made for you today', 'Five mixes, new every morning', mixes) +
      shelf('New from your artists', 'Out in the last month', [[8, 'Dhurandhar', 'Arijit Singh · 2 days'], [12, 'SO CLOSE TO…', 'Tate McRae · album'], [18, 'Hurry Up…', 'The Weeknd · album'], [5, 'New single', 'Harry Styles'], [20, 'New album', 'Lil Baby']]) +
      shelf('Because you play Tate McRae', 'Songs by and like Tate McRae', [[14, 'Levitating', 'Dua Lipa'], [17, 'Style', 'Taylor Swift'], [10, 'boy x', 'Tate McRae']]),
      'Your shelves keep their look. Mixes take the place of the single “Your mix”, New from your artists is added, and the other shelves and charts stay below.'),
    W('What song is this?', 'Discover', wh('Discover', `<span class="bk lime">${ic('mic')}</span>`, 'From what you play', false) + shelf('Made for you today', 'Five mixes, new every morning', mixes),
      'Opens as a MYNA dialog, the same shape as New playlist. It uses the PC’s microphone, only while it is open. The free service behind it is unofficial and can stop working.',
      `<div class="ov"><div class="dlg"><div style="font-size:20px;font-weight:800">What song is this?</div><div style="display:grid;place-items:center;height:170px"><div style="width:120px;height:120px;border-radius:50%;background:var(--lime);color:#111;display:grid;place-items:center;box-shadow:0 0 0 22px var(--soft)">${ic('mic', 44)}</div></div><div class="s" style="text-align:center">Found it</div>${sg(song(16, 'Blinding Lights', 'The Weeknd · 3:20', ''))}<div class="row">${btn('Add to queue', '')}${btn('Play', 'play', 'lime')}</div></div></div>`)],
  Library: [
    W('Playlists', 'Library', wh('Library', find, '3 playlists · 4 auto', false) + tabs(3) + `<div class="row">${btn('New playlist', 'plus', 'lime')}${btn('New smart playlist', 'spark')}</div>` + sec('Made for you') +
      `<div class="sh">${[[red, 'Liked songs', '112 songs', ''], [ic('spark'), 'Recently added', '25 songs', 'soft'], [ic('repeat'), 'On repeat', '10 songs', 'blk'], [ic('clock'), 'Not played in a while', '40 songs', 'lav']].map(x => `<div style="width:192px">${sq(...x)}</div>`).join('')}</div>` + sec('Your playlists') +
      sg(R('Road trips', 'Folder · 3 playlists', ic('chev'), `<span class="bk soft">${ic('folder')}</span>`), R('Arijit, not worn out', 'Smart · 38 songs', ic('more') + ic('grip'), `<span class="bk lime">${ic('spark')}</span>`), R('Gym', '42 songs', ic('more') + ic('grip'), cv(19)), R('Late night', '28 songs', ic('more') + ic('grip'), cv(13))),
      'Everything in this tab today stays. New: smart playlists, playlist folders, a ⋯ menu with Rename, Move to folder and Delete, and a handle to drag them into order.'),
    W('New smart playlist', 'Library', wh('New smart playlist') + `<div class="t"><div class="s">Name</div><div class="n" style="font-size:18px">Arijit, not worn out</div></div>` + sec('Songs that match all of these') +
      g(...[['Artist', ['is', 'is not'], 'Arijit Singh'], ['Plays', ['fewer than', 'more than'], '10'], ['Liked', ['yes', 'no'], '']].map(x => R(x[0], '', seg(x[1], 0) + `<span class="n" style="width:200px">${x[2]}</span>` + ic('x')))) + btn('Add a rule', 'plus') +
      g(R('Sort by', '', '<span class="s">Least recently played</span>' + ic('chev')), R('At most', '', '<span class="s">50 songs</span>' + ic('chev'))) + `<div class="row"><div class="t soft"><div class="n">38 songs match now</div></div>${btn('Save', 'check', 'lime')}</div>`,
      'On the phone each rule opens its choices in a dialog. Here they sit on the row.'),
    W('Select many songs', 'Library', wh('Library', find, '1,204 songs · 78 hr', false) + tabs(0) + `<div class="t blk" style="display:flex;align-items:center;gap:8px;padding:6px 14px"><span class="n" style="flex:1">3 selected</span>${['Play next', 'Add to queue', 'Add to playlist…', 'Tag…', 'Remove'].map(x => `<span class="c" style="color:var(--ink)">${x}</span>`).join('')}${ic('x')}</div>` +
      sg(...[[2, 'Housewife', 'Tate McRae · 3:29', 1], [3, 'Tum Hi Ho', 'Arijit Singh · 4:22', 1], [5, 'Levitating', 'Dua Lipa · 3:23', 0], [8, 'greedy', 'Tate McRae · 2:11', 1], [16, 'Blinding Lights', 'The Weeknd · 3:20', 0]].map(x => R(x[1], x[2], x[3] ? `<span class="bk lime" style="width:32px;height:32px">${ic('check', 18)}</span>` : ic('more'), cv(x[0])))),
      'The PC way: Ctrl-click adds a song, Shift-click takes a whole run, Ctrl+A takes all, Esc clears. The black bar takes the place of Play all and Shuffle while songs are selected.'),
    W('Find duplicates', 'Settings', wh('Library') + g(R('Songs on this PC', 'Off: MYNA plays streamed music only', sw(1)), R('Hide short clips', 'Leaves out recordings under 30 seconds', sw(1)), R('Merge duplicates', 'The same song in two places shows once', sw(1)), R('Find duplicates', 'In your library and playlists', '<span class="s">2 found</span>' + ic('down'))) +
      sg(R('Channa Mereya', 'In your library 2 times', btn('Keep one', '', 'lime'), cv(12)), R('Blinding Lights', 'In Gym 2 times', btn('Keep one', '', 'lime'), cv(16))) + sec('Music folders') + g(R('Music', '100 songs', sw(1), `<span class="bk" style="background:var(--tray)">${ic('folder')}</span>`)),
      'One new row under Merge duplicates, which you already have. It only takes the extra entry out of MYNA and never deletes a file.')],
  Accounts: [
    W('Settings', 'Settings', wh('Settings', '', '', false) + `<div class="t soft" style="display:flex;gap:12px;align-items:center"><span class="bk" style="background:#111;color:#fff">${mark(32)}</span><div><div class="n">MYNA</div><div class="s">1,204 songs · 112 liked · up to date</div></div></div>` +
      hub([['fade', 'Playback', 'Crossfade 6 s'], ['sliders', 'Sound', 'Stage · My curve'], ['folder', 'Library', '1 folder']]) +
      hub([['image', 'Appearance', 'Bento · Light'], ['moon', 'Sleep timer', 'Fade 30 s'], ['compass', 'Region', 'India'], ['plus', 'Add-ons', 'None'], ['refresh', 'Accounts', 'Not connected', 1], ['heart', 'Liked songs', '112']]) + hub([['chart', 'Your stats', '412 plays'], ['info', 'About', '1.5.0']]),
      'One new row, Accounts. Everything else is as it is now.'),
    W('Accounts', 'Settings', wh('Accounts') + sec('Spotify') + `<div class="g2"><div class="t"><div class="n">One playlist</div><div class="s" style="margin:4px 0 12px">Paste a public playlist link</div><div style="display:flex;gap:8px"><div class="b" style="flex:1;min-height:38px;background:var(--tray);justify-content:flex-start;font-weight:600;font-size:13px;color:var(--sub)">open.spotify.com/playlist/…</div>${btn('Find songs', '', 'lime sm')}</div></div>
      <div class="t"><div class="n">Everything</div><div class="s" style="margin:4px 0 12px">Ask for your data on spotify.com › Account › Privacy</div><div class="b soft" style="min-height:38px;font-size:13px">${ic('folder')}Choose the ZIP</div></div></div><div class="t soft"><div class="n">Found 1,204 of 1,239 songs</div><div class="s">35 were not found. See the list</div></div>` + sec('YouTube Music') +
      `<div class="t lav"><div class="n">Before you sign in</div><div class="s" style="color:inherit;margin-top:4px">Google gives apps no official way to do this. It can stop working, and Google could act on the account. Use a spare account.</div></div>` + g(R('Playlists and liked songs', 'Both ways', sw(0))) + btn('Open Google sign-in', ''),
      'Both fit on one page here. YouTube Music is still your call; my advice is to leave it out.')],
  Widget: [`<section class="w"><h2>Mini player (you already have it)</h2><div class="light" style="width:300px;height:300px;position:relative;border-radius:4px;overflow:hidden;color:#fff;font-family:'Segoe UI',system-ui"><img alt="" src="covers/02.jpg" style="width:300px;height:300px;display:block"><div style="position:absolute;inset:0;background:#0000008c;padding:12px;display:flex;flex-direction:column;align-items:center"><span style="align-self:flex-end">${ic('expand')}</span><span class="sp"></span><div class="n">Housewife</div><div class="s" style="color:#ffffffc0">Tate McRae</div><div style="display:flex;gap:22px;align-items:center;margin-top:10px">${ic('prev')}<span class="bk lime" style="width:52px;height:52px;border-radius:50%">${ic('pause')}</span>${ic('next')}</div><div style="height:3px;width:100%;margin-top:12px;border-radius:3px;background:linear-gradient(90deg,var(--lime) 38%,#fff4 38%)"></div></div></div><p class="note" style="max-width:640px">The Android widget has no match on a Windows desktop. The mini player already does that job: it stays on top and you can drag it anywhere. I would leave it unchanged.</p></section>`],
  Basics: [W('Song menu and queue (built)', 'Library', wh('Library', find, '1,204 songs · 78 hr', false) + tabs(0) + `<div class="row">${btn('Play all', 'play', 'lime')}${btn('Shuffle', 'shuffle')}</div>` + sg(song(2, 'Housewife', 'Tate McRae · 3:29'), song(3, 'Tum Hi Ho', 'Arijit Singh · 4:22'), song(5, 'Levitating', 'Dua Lipa · 3:23'), song(8, 'greedy', 'Tate McRae · 2:11')),
    'Already in the test build: the first two menu items, the queue that comes back after closing, and similar songs joining at the end.',
    `<div class="pop" style="left:600px;top:262px">${['Play next', 'Add to queue', 'Like', 'Add to library', 'Add to playlist…', 'Go to album', 'Go to artist'].map((x, i) => `<div class="r" style="min-height:40px;border:0;font-size:14px">${x}<span class="sp"></span>${i < 2 ? '<span class="new">New</span>' : ''}</div>`).join('')}</div>`,
    `<div class="pn"><div style="display:flex"><div style="flex:1"><div style="font-size:18px;font-weight:800">Queue</div><div class="s">21 songs · 1 hr 7 min</div></div>${ic('x')}</div>${sec('Now playing')}<div class="sg"><div class="r blk" style="background:var(--block)">${cv(2)}<div class="m"><div class="n">Housewife</div><div class="s">Tate McRae</div></div>3:29</div></div>${sec('Up next')}${sg(...[[12, 'want that too', 'Tate McRae · 3:10'], [16, 'I Can’t Stop Me', 'Sabrina Carpenter · 3:42'], [17, 'Style', 'Taylor Swift · 3:51']].map(x => R(x[1], x[2], ic('x') + ic('grip'), cv(x[0]))))}</div>`)],
};

// ---------------------------------------------------------------- Android Auto
const pic = n => `covers/${String(n).padStart(2, '0')}.jpg`;
const rail = `<div class="rail">${ic('home', 30)}${ic('compass', 30)}<span style="color:#F4F4F5">${ic('play', 30)}</span>${ic('phone', 30)}<span class="clock">4:32</span></div>`;
const C = (t, b, n) => `<section class="w"><h2>${t}</h2><div class="fit"><div class="car">${rail}<div class="cm">${b}</div></div></div><p class="note" style="max-width:820px">${n}</p></section>`;
const cmini = `<div class="cmini"><img alt="" src="${pic(2)}"><div style="flex:1">Housewife<div class="z">Tate McRae</div></div>${ic('pause', 28)}</div>`;
const chead = (t, x = '') => `<div class="ct"><span style="color:#F4F4F5;background:#111;border-radius:10px;width:34px;height:34px;display:grid;place-items:center">${mark(24)}</span>${t}<span class="sp"></span>${x}</div>`;
const cr = (n, t, a, r = '') => `<div class="cr"><img alt="" src="${pic(n)}"><div style="flex:1">${t}<div class="z">${a}</div></div>${r}</div>`;
const shelves = {
  Home: [[2, 'Continue', 'Housewife · 21 songs'], [3, 'Mix 1', 'Arijit Singh, Pritam'], [5, 'Mix 2', 'Tate McRae, Dua Lipa'], [16, 'Mix 3', 'The Weeknd, Drake'], [19, 'Recently played', '25 songs']],
  Discover: [[8, 'New releases', 'From your artists'], [12, 'Because you play…', 'Tate McRae'], [17, 'Top 50 India', 'Chart'], [18, 'Top 50 Global', 'Chart'], [14, 'Top 100 Global', 'Chart']],
  Liked: [[2, 'Housewife', 'Tate McRae'], [3, 'Tum Hi Ho', 'Arijit Singh'], [5, 'Levitating', 'Dua Lipa'], [8, 'greedy', 'Tate McRae'], [16, 'Blinding Lights', 'The Weeknd']],
  Playlists: [[7, 'Road trips', 'Folder · 3 playlists'], [13, 'Arijit, not worn out', 'Smart · 38 songs'], [19, 'Gym', '42 songs'], [20, 'Late night', '28 songs'], [10, 'On repeat', '10 songs']],
};
const car = [
  C('Now Playing with lyrics', chead('MYNA', `<span class="k">${ic('queue', 24)}</span>`) + `<div class="cnp"><img alt="" src="${pic(2)}"><div style="flex:1;min-width:0"><div class="cl" id="cl"></div><div class="ca" id="ca"></div><div class="cb"></div><div class="cc">${ic('heartOn', 32).replace('i f', 'i f hr')}${ic('prev', 34)}<span class="pl">${ic('pause', 36)}</span>${ic('next', 34)}<button id="lyb" aria-label="Lyrics">${ic('lyr', 32)}</button></div></div></div>`,
    'The line being sung takes the title’s place, one line at a time, never scrolling. Click the lyrics button to turn it off. The sample line is made up.'),
  C('Browse (click the tabs)', chead('MYNA', `<span class="k">${ic('search', 24)}</span>`) + `<div class="tabs" id="ctabs">${Object.keys(shelves).map(k => `<button>${k}</button>`).join('')}</div><div class="cg" id="cg"></div>` + cmini,
    'The new parts reach the car too: Continue and Mixes in Home, new releases in Discover, smart playlists and folders in Playlists. Four tabs is the most Android Auto shows.'),
  C('Queue', chead('Queue') + cr(2, 'Housewife', 'Tate McRae · playing', ic('pause', 26)) + cr(12, 'want that too', 'Tate McRae') + cr(16, 'I Can’t Stop Me', 'Sabrina Carpenter') + cr(17, 'Style', 'Taylor Swift') + cr(5, 'Levitating', 'Dua Lipa'),
    'Tap a song to jump to it. When the queue ends, similar songs follow, as on the phone.'),
  C('Voice: “Play Arijit Singh on MYNA”', chead('Arijit Singh') + cr(13, 'Arijit Singh', 'Artist · play all', ic('play', 26)) + cr(3, 'Tum Hi Ho', 'Song') + cr(12, 'Channa Mereya', 'Song') + cr(7, 'Arijit, not worn out', 'Your smart playlist') + cmini,
    'Works from the car’s microphone button and starts the best match by itself.'),
  `<section class="col"><h2>On the phone</h2><div class="ph" style="height:520px">${hd('Android Auto') + g(R('Lyrics in the car', 'One line, in place of the title', sw(0)))}<div class="t soft"><div class="n">Do this once</div><div style="margin-top:8px;font-size:13px;line-height:1.6">1. Open Android Auto’s settings<br>2. Tap Version until Developer settings unlocks<br>3. Turn on Unknown sources</div></div></div><p class="note">A new Settings row, phone only. The one-time step is there because MYNA is not from the Play Store. Stats, Sound and Accounts stay off the car screen.</p></section>`];

// ---------------------------------------------------------------- device and area switch
const sets = { phone: pages, windows: win, car: { Car: car } }, names = { phone: 'Phone', windows: 'Windows', car: 'Android Auto' };
const $ = id => document.getElementById(id), nav = $('nav'), plat = $('plat'), main = $('main');
let dark = false, pf = 'phone', ar = 'Stats', ly = true;
main.className = 'light';
main.innerHTML = Object.entries(sets).map(([p, s]) => Object.entries(s).map(([k, v]) => `<div class="page" data-id="${p}-${k}">${v.join('')}</div>`).join('')).join('');
function fit() {
  const a = document.body.clientWidth - 48;
  document.querySelectorAll('.win').forEach(e => e.style.zoom = Math.max(.55, Math.min(1, a / 1284)));
  document.querySelectorAll('.car').forEach(e => e.style.zoom = Math.max(.55, Math.min(1, a / 1104)));
}
function show(p, k) {
  pf = p; ar = k;
  const id = p == 'car' ? 'car-Car' : p + '-' + k;
  document.querySelectorAll('.page').forEach(e => e.classList.toggle('on', e.dataset.id == id));
  plat.innerHTML = Object.keys(sets).map(x => `<button data-p="${x}" aria-pressed="${x == p}">${names[x]}</button>`).join('');
  nav.innerHTML = Object.keys(pages).map(x => `<button data-k="${x}" aria-pressed="${x == k}">${x}</button>`).join('') + `<button class="mode">${dark ? 'Light' : 'Dark'}</button>`;
  nav.style.display = p == 'car' ? 'none' : '';
  try { history.replaceState(0, '', '#' + id); } catch (e) {}
}
plat.onclick = e => { const b = e.target.closest('button'); if (b) show(b.dataset.p, ar); };
nav.onclick = e => {
  const b = e.target.closest('button');
  if (!b) return;
  if (!b.dataset.k) { dark = !dark; main.className = dark ? 'dark' : 'light'; }
  show(pf, b.dataset.k || ar);
};
const lyrics = () => { $('cl').textContent = ly ? 'the streetlights hum a song I almost know' : 'Housewife'; $('ca').textContent = ly ? 'Housewife · Tate McRae' : 'Tate McRae'; $('lyb').style.color = ly ? '#C6F432' : '#F4F4F5'; };
$('lyb').onclick = () => { ly = !ly; lyrics(); };
lyrics();
const browse = k => {
  $('cg').innerHTML = shelves[k].map(x => `<div><img alt="" src="${pic(x[0])}"><div class="a">${x[1]}</div><div class="z">${x[2]}</div></div>`).join('');
  $('ctabs').querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', b.textContent == k));
};
$('ctabs').onclick = e => { const b = e.target.closest('button'); if (b) browse(b.textContent); };
browse('Home');
const route = () => { const [p, k] = location.hash.slice(1).split('-'); show(sets[p] ? p : 'phone', pages[k] ? k : pages[p] ? p : 'Stats'); };
onhashchange = route;
onresize = fit;
route();
fit();
