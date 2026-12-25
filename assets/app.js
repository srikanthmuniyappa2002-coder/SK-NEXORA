'use strict';
const initial = {
  name: 'Srikanth',
  mode: 0,
  level: 0,
  auto: false,
  lower: true,
  bright: 96,
  warm: 0,
  intensity: 76,
  theme: 0,
  size: 16,
  weight: 400,
  leading: 1.62,
  track: 0,
  pace: 8,
  animation: true,
  spell: true,
  creative: 100,
  detail: 100,
  formal: 100,
  friend: 100,
  emojis: 33,
  persona: 'Personal assistant',
  recall: true,
  read: false,
  days: 7,
  include: { chats: true, star: true, media: true, memory: true, settings: true, instructions: true },
};
const modes = [
  ['SK Auto', 'sparkles', 'Route writing, maths, pictures and live queries'],
  ['SK Flash', 'zap', 'Fast, short replies'],
  ['SK Intelligence', 'brain-circuit', 'Emails, quotes, learning and explanations'],
  ['SK Think', 'brain', 'Detailed analysis and brainstorming'],
  ['SK Vision', 'scan-eye', 'Discuss a photo or a scanned page'],
  ['SK Connect', 'globe', 'News and reference search with your approval'],
];
const levels = ['Lite', 'Balanced', 'Advanced', 'Vision'],
  themes = [
    ['Cosmic', '#7e22ce', '#4338ca', '#be185d'],
    ['Aurora', '#4338ca', '#0891b2', '#7c3aed'],
    ['Emerald', '#065f46', '#0d9488', '#164e63'],
    ['Midnight blue', '#1d4ed8', '#0369a1', '#312e81'],
    ['AMOLED black', '#000', '#000', '#000'],
  ];
let state,
  p,
  current,
  temporary = false,
  privateMode = false,
  docs = [],
  busy = false,
  working = '',
  listen = false,
  live = false,
  seq = 0,
  waits = {},
  sec = {},
  models,
  activePanel = '',
  lastSheet = '',
  confirmAction = null,
  toastTimer,
  ready = false,
  activeMsg = null;
const actions = {},
  input = $('input'),
  log = $('log');
const icon = (i, c = '') =>
  '<svg class="' +
  c +
  '" aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">' +
  (icons[i] || icons.sparkles) +
  '</svg>';
function api(action, params = {}, cb) {
  return new Promise((resolve, reject) => {
    let id = ++seq;
    waits[id] = { resolve, reject, cb };
    Nexora.call(id, action, JSON.stringify(params));
  });
}
window.nx = (type, id, value) => {
  if (id && waits[id]) {
    const w = waits[id];
    if (type === 'token') {
      if (w.cb) w.cb(value);
      return;
    }
    delete waits[id];
    type === 'ok' ? w.resolve(value) : w.reject(Error(value));
    return;
  }
  if (type === 'back') {
    if (activePanel) close();
    else if (live) execute('endLive');
    else api('home');
  }
  if (
    type === 'quick' &&
    ['ask', 'new', 'voice', 'vision', 'news', 'history', 'modes', 'reminders'].includes(value)
  )
    execute(value);
  if (type === 'shared') {
    if (!busy) {
      fresh();
      input.value = value;
      adjust();
      execute('anywhere');
    }
  }
  if (type === 'attachment') attach(value).catch(problem);
  if (type === 'notice') toast(value);
  if (type === 'background') {
    live = false;
    if (privateMode) {
      if (busy) stop();
      close();
      fresh();
    } else if (activePanel === 'private') close();
  }
  if (type === 'spoken') {
    if (live && !busy) execute('mic');
  }
};
function toast(s) {
  if (!s || s === 'Cancelled') return;
  clearTimeout(toastTimer);
  $('snack').textContent = s;
  $('snack').hidden = false;
  toastTimer = setTimeout(() => ($('snack').hidden = true), 3600);
}
function problem(e) {
  toast(e.message || String(e));
}
window.addEventListener('unhandledrejection', (e) => problem(e.reason));
function init(o) {
  state = Object.assign(
    { version: 1, chats: [], docs: [], memory: [], prompts: [], instructions: '', reminders: [] },
    o,
  );
  p = state.prefs = Object.assign(clone(initial), state.prefs || {});
}
async function save() {
  if (!ready) throw Error('Storage is unavailable');
  await api('save', state);
}
const btn = (cmd, i, title, cl = 'round') =>
    '<button class="' +
    cl +
    '" data-go="' +
    cmd +
    '" title="' +
    esc(title) +
    '" aria-label="' +
    esc(title) +
    '">' +
    icon(i) +
    '</button>',
  row = (cmd, i, t, d = '', cl = '', arrow = 'chevron-right') =>
    '<button data-go="' +
    cmd +
    '" class="row ' +
    cl +
    '">' +
    icon(i) +
    '<span class="grow">' +
    esc(t) +
    (d ? '<small>' + esc(d) + '</small>' : '') +
    '</span>' +
    (arrow ? icon(arrow, 'trail') : '') +
    '</button>',
  cta = (cmd, title, i = '', cl = 'solid') =>
    '<button class="' + cl + '" data-go="' + cmd + '">' + (i ? icon(i) : '') + esc(title) + '</button>',
  ghost = (cmd, title, i) => cta(cmd, title, i, 'ghost'),
  label = (t) => '<div class="label">' + esc(t) + '</div>',
  desc = (t) => '<p class="desc">' + esc(t).replace(/SK NEXORA/g, '<b>SK NEXORA</b>') + '</p>',
  field = (name, t, value = '', type = 'text', ph = '') =>
    '<label class="field">' +
    esc(t) +
    (type === 'area'
      ? '<textarea rows="4" id="' +
        name +
        '" placeholder="' +
        esc(ph) +
        '">' +
        esc(value) +
        '</textarea>'
      : '<input type="' +
        type +
        '" id="' +
        name +
        '" autocomplete="off" value="' +
        esc(value) +
        '" placeholder="' +
        esc(ph) +
        '" ' +
        (type === 'password' && /pin/i.test(name) ? 'inputmode="numeric"' : '') +
        '>') +
    '</label>',
  check = (id, t, on) =>
    '<label class="check">' +
    esc(t) +
    '<input type="checkbox" id="' +
    id +
    '" ' +
    (on ? 'checked' : '') +
    '></label>',
  select = (id, t, options, value) =>
    '<label class="field">' +
    esc(t) +
    '<select id="' +
    id +
    '">' +
    options
      .map(
        (o, i) =>
          '<option value="' + i + '" ' + (i === value ? 'selected' : '') + '>' + esc(o) + '</option>',
      )
      .join('') +
    '</select></label>',
  val = (id) => $(id).value.trim(),
  tick = (id) => $(id).checked,
  seg = (cmd, opts, active) =>
    '<div class="seg">' +
    opts.map((x, i) => cta(cmd + ':' + i, x, '', i === active ? 'active' : '')).join('') +
    '</div>',
  pairs = (a, b) => '<div class="bar">' + a + b + '</div>';
function openSheet(name, title, html, back = '') {
  activePanel = name;
  $('drawer').hidden = true;
  $('shade').hidden = false;
  $('sheet').hidden = false;
  $('sheet').innerHTML =
    '<div class="head">' +
    (back ? btn(back, 'chevron-left', 'Back') : '') +
    '<strong>' +
    esc(title) +
    '</strong>' +
    btn('close', 'x', 'Close') +
    '</div><div class="inside">' +
    html +
    '</div>';
}
function close() {
  activePanel = '';
  $('sheet').hidden = $('drawer').hidden = $('shade').hidden = true;
  $('sheet').textContent = $('drawer').textContent = '';
  confirmAction = null;
}
function ask(title, text, ok, fn, extra = '', back = '') {
  openSheet('ask', title, desc(text) + extra + cta('confirm', ok) + ghost(back || 'close', 'Cancel'));
  confirmAction = fn;
}
async function execute(code, element) {
  let [k, ...args] = code.split(':');
  try {
    if (actions[k]) await actions[k](...args);
    else if (code === 'close') close();
  } catch (e) {
    problem(e);
  }
}
document.addEventListener('click', (e) => {
  const b = e.target.closest('button[data-go]'),
    a = e.target.closest('a');
  if (a) {
    e.preventDefault();
    if (/^https:\/\//i.test(a.getAttribute('href'))) external(a.href);
    return;
  }
  if (b && !b.disabled) execute(b.dataset.go, b);
  if (e.target === $('shade')) close();
});
function style() {
  const r = document.documentElement.style;
  let colors = themes[p.theme] || themes[0];
  ['a', 'b', 'c'].forEach((n, i) => r.setProperty('--' + n, colors[i + 1]));
  Object.entries({
    amount: p.intensity / 100,
    fg: 'hsl(260,30%,' + p.bright + '%)',
    warm: p.warm * 0.004,
    size: p.size + 'px',
    weight: p.weight,
    leading: p.leading,
    track: p.track + 'px',
    speed: p.pace + 's',
  }).forEach(([k, v]) => r.setProperty('--' + k, v));
  document.body.classList.toggle('quiet', !p.animation);
  input.spellcheck = p.spell;
  input.setAttribute('autocorrect', p.spell ? 'on' : 'off');
}
function installed(i) {
  return models && models.sizes[i] === -1 && (i !== 3 || models.sizes[4] === -1);
}
function best() {
  return [p.level, 1, 0, 2].find((i) => installed(i));
}
function greet() {
  let h = new Date().getHours();
  $('salute').textContent =
    'Good ' +
    (h >= 5 && h < 12
      ? 'Morning'
      : h >= 12 && h < 17
        ? 'Afternoon'
        : h >= 17 && h < 22
          ? 'Evening'
          : 'Night') +
    ', ' +
    p.name +
    '.';
}
function head() {
  $('badge').innerHTML = modes[p.mode][0] + icon('chevron-down');
  greet();
  $('mark').hidden = false;
  let missing = best() === undefined,
    level = levels[best() ?? p.level];
  $('setup').hidden = !missing;
  $('setup').innerHTML =
    icon('download') + (models.busy ? 'View download' : 'Set up offline AI') + icon('chevron-right');
  $('foot').innerHTML = live
    ? cta('endLive', 'End voice chat', 'mic-off', '')
    : temporary
      ? cta('temporary', 'Temporary chat · History off', 'message-circle-dashed', '')
      : privateMode
        ? cta('private', 'Private chat · Lock', 'lock', '')
        : '<button data-go="models"><i class="status ' +
          (missing ? 'wait' : '') +
          '"></i>' +
          (missing ? 'Local tools ready' : (p.auto ? 'Auto · ' : level + ' · ') + 'On device') +
          '</button>';
  document.querySelector('[data-go="temporary"]').classList.toggle('on', temporary);
  $('screen').classList.toggle('talking', !!current.msgs.length || busy);
  $('welcome').hidden = !!current.msgs.length || busy;
  log.hidden = !$('welcome').hidden;
  $('send').innerHTML = icon(busy ? 'square' : 'arrow-up');
  $('send').title = busy ? 'Stop' : 'Send';
  document.querySelector('[data-go="mic"]').classList.toggle('on', listen || live);
}
function fresh(temp = false, priv = false) {
  if (busy) throw Error('Stop the current answer first.');
  if (live) {
    live = false;
    api('quiet');
  }
  current = { id: uid(), title: 'New chat', msgs: [], updated: Date.now(), private: priv };
  temporary = temp;
  privateMode = priv;
  tempFiles = [];
  docs = [];
  input.value = '';
  working = '';
  close();
  render();
  adjust();
}
function persist() {
  if (temporary || !current.msgs.length) return Promise.resolve();
  current.updated = Date.now();
  if (!state.chats.includes(current)) state.chats.unshift(current);
  return save();
}
function navigate(c) {
  if (busy) throw Error('Stop the current answer first.');
  close();
  current = c;
  temporary = false;
  tempFiles = [];
  privateMode = !!current.private;
  input.value = '';
  docs = [];
  render();
  adjust();
}
function adjust() {
  input.style.height = 'auto';
  input.style.height = Math.max(46, Math.min(146, input.scrollHeight)) + 'px';
  $('files').innerHTML = docs
    .map(
      (d, i) =>
        '<button class="chip" data-go="drop:' +
        i +
        '">' +
        icon(d.kind === 'image' ? 'image' : 'file-text') +
        '<span>' +
        esc(d.name) +
        (d.page ? ' · p' + d.page : '') +
        '</span>' +
        icon('x') +
        '</button>',
    )
    .join('');
}
// A small local dictionary supplements the keyboard on devices without autocorrect.
// Only correct words when typed with a trailing space. Leave pasted material and identifiers alone.
const fixes = Object.freeze({
  teh: 'the',
  thier: 'their',
  recieve: 'receive',
  recieved: 'received',
  recieving: 'receiving',
  adress: 'address',
  attachement: 'attachment',
  attachemnt: 'attachment',
  attahed: 'attached',
  tommorow: 'tomorrow',
  tommorrow: 'tomorrow',
  tommorow: 'tomorrow',
  yesturday: 'yesterday',
  mesage: 'message',
  emial: 'email',
  emali: 'email',
  inovice: 'invoice',
  invioce: 'invoice',
  pleae: 'please',
  plese: 'please',
  peasee: 'please',
  pleasr: 'please',
  thnaks: 'thanks',
  maneger: 'manager',
  regads: 'regards',
  reagrds: 'regards',
  reguarding: 'regarding',
  seperate: 'separate',
  seperately: 'separately',
  definately: 'definitely',
  appriciate: 'appreciate',
  availabe: 'available',
  presenation: 'presentation',
  presntation: 'presentation',
  calcuate: 'calculate',
  quesiton: 'question',
  writting: 'writing',
  trainig: 'training',
  procesing: 'processing',
  sentance: 'sentence',
  meetng: 'meeting',
  proffesional: 'professional',
  shfit: 'shift',
  buisness: 'business',
  confim: 'confirm',
  becuase: 'because',
  langauge: 'language',
  freind: 'friend',
  kannnda: 'kannada',
  mangerment: 'management',
  acheive: 'achieve',
  perfomance: 'performance',
  desciption: 'description',
  descirption: 'description',
  caluclate: 'calculate',
});
let undoCorrection = null;
input.onbeforeinput = (e) => {
  if (!undoCorrection || e.isComposing || e.inputType !== 'deleteContentBackward' || !e.cancelable)
    return;
  let { end, from, word, expected } = undoCorrection;
  if (input.selectionStart !== end || input.selectionEnd !== end || input.value !== expected) return;
  e.preventDefault();
  input.setRangeText(word + ' ', from, end, 'end');
  undoCorrection = null;
  adjust();
};
input.oninput = (e) => {
  undoCorrection = null;
  if (
    p.spell &&
    !e.isComposing &&
    e.inputType === 'insertText' &&
    e.data === ' ' &&
    input.selectionStart === input.selectionEnd
  ) {
    let end = input.selectionStart,
      before = input.value.slice(0, end),
      match = before.match(/(?:^|\s)([a-zA-Z]{3,18}) $/);
    if (match && !before.includes('`')) {
      let word = match[1],
        next = fixes[word.toLowerCase()];
      if (typeof next === 'string' && /^[A-Za-z][a-z]+$/.test(word)) {
        if (/^[A-Z]/.test(word)) next = next[0].toUpperCase() + next.slice(1);
        let from = end - 1 - word.length;
        input.setRangeText(next + ' ', from, end, 'end');
        undoCorrection = { end: input.selectionEnd, from, word, expected: input.value };
      }
    }
  }
  adjust();
};
input.onkeydown = (e) => {
  if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
    e.preventDefault();
    execute('send');
  }
};
function markdown(text) {
  let m = DOMPurify.sanitize(marked.parse(text || '', { breaks: true, gfm: true }), {
    ALLOWED_TAGS: [
      'a',
      'strong',
      'em',
      'b',
      'i',
      'del',
      'p',
      'br',
      'code',
      'pre',
      'blockquote',
      'hr',
      'h1',
      'h2',
      'h3',
      'h4',
      'ul',
      'ol',
      'li',
      'table',
      'thead',
      'tbody',
      'tr',
      'th',
      'td',
    ],
    ALLOWED_ATTR: ['href'],
  });
  return m.replace(/SK NEXORA/g, '<b>SK NEXORA</b>');
}
function render(jump = true) {
  head();
  log.innerHTML =
    current.msgs
      .map((m, i) =>
        m.who === 'me'
          ? '<div class="user">' +
            (m.fileNames || [])
              .map((n) => '<div><span class="chip">' + icon('paperclip') + esc(n) + '</span></div>')
              .join('') +
            '<span class="usertext">' +
            esc(m.text) +
            '</span></div>'
          : '<article class="answer"><div class="origin"><img class="mini" src="logo.webp" alt=""><b>SK NEXORA</b> · ' +
            esc(m.source) +
            '</div><div class="prose">' +
            markdown(m.text) +
            '</div>' +
            (m.links || [])
              .map(
                (a, j) =>
                  '<button class="src" data-go="link:' +
                  i +
                  ':' +
                  j +
                  '">' +
                  (j + 1) +
                  '. ' +
                  esc(a.title) +
                  '<small>' +
                  esc(a.date) +
                  '</small></button>',
              )
              .join('') +
            '<div class="act">' +
            btn('copy:' + i, 'copy', 'Copy') +
            btn('studio:' + i, 'wand-sparkles', 'Rewrite') +
            btn('speak:' + i, 'volume-2', 'Read aloud') +
            btn('share:' + i, 'share-2', 'Share or export') +
            btn('branch:' + i, 'git-branch', 'Branch chat') +
            btn('more:' + i, 'ellipsis', 'More') +
            '</div></article>',
      )
      .join('') + (busy ? '<div id="activity" class="busy">' + esc(working) + '</div>' : '');
  if (jump) log.scrollTop = log.scrollHeight;
}
function recents(filter = '', tab = 0) {
  const q = filter.toLowerCase();
  let html = state.chats
    .map((c, i) => [c, i])
    .filter(
      ([c]) =>
        !c.private &&
        ((!tab && !c.archived) || (tab === 1 && c.star) || (tab === 2 && c.archived)) &&
        (!q ||
          c.title.toLowerCase().includes(q) ||
          c.msgs.some((m) => m.text.toLowerCase().includes(q))),
    )
    .sort(([a], [b]) => Number(!!b.pin) - Number(!!a.pin) || b.updated - a.updated)
    .map(
      ([c, i]) =>
        '<div class="pair"><button class="row grow slim ' +
        (c.id === current.id ? 'active' : '') +
        '" data-go="chat:' +
        i +
        '">' +
        icon(c.pin ? 'pin' : c.star ? 'star' : 'message-square') +
        '<span class="grow clip">' +
        esc(c.title) +
        '</span></button>' +
        btn('chatMenu:' + i, 'ellipsis', 'Chat options') +
        '</div>',
    )
    .join('');
  $('recents').innerHTML = html || desc(q ? 'No matching chats.' : 'No conversations here yet.');
}
function drawer(tab = 0) {
  close();
  activePanel = 'drawer';
  $('shade').hidden = $('drawer').hidden = false;
  $('drawer').innerHTML =
    '<div class="head"><img class="mini" src="logo.webp"><strong>SK NEXORA</strong>' +
    btn('close', 'x', 'Close') +
    '</div><div class="inside">' +
    row('new', 'square-pen', 'New chat', '', 'active', '') +
    row(
      'models',
      'cpu',
      'AI models',
      best() === undefined ? 'Choose a model' : levels[best()] + ' ready',
    ) +
    row('library', 'library', 'Knowledge library', '', 'slim', '') +
    row('tools', 'layers', 'All tools', '', 'slim', '') +
    row('private', 'lock-keyhole', 'Private chats', '', 'slim', '') +
    '<div class="line"></div><input class="find" id="search" placeholder="Search conversations" type="search">' +
    seg('drawer', ['Recent', 'Favourites', 'Archive'], tab) +
    '<div id="recents"></div></div><div class="head">' +
    row('settings', 'settings', 'Settings', '', '', '') +
    (sec.lock ? btn('lock', 'lock', 'Lock now') : '') +
    '</div>';
  recents('', tab);
  $('search').oninput = (e) => recents(e.target.value, tab);
}
function editChat(c, fn) {
  fn(c);
  save();
  if (c.private) actions.private();
  else drawer();
}
function chatmenu(i) {
  let c = state.chats[i];
  openSheet(
    'chatMenu',
    c.title,
    row('rename:' + i, 'pen', 'Rename') +
      row('pin:' + i, c.pin ? 'pin-off' : 'pin', c.pin ? 'Unpin' : 'Pin') +
      row('fav:' + i, 'star', c.star ? 'Remove from favourites' : 'Add to favourites') +
      row('archive:' + i, 'archive', c.archived ? 'Unarchive' : 'Archive') +
      row('shareAll:' + i, 'share-2', 'Share or export chat') +
      row('delChat:' + i, 'trash-2', 'Delete chat', '', 'danger'),
    'drawer',
  );
}
function external(url) {
  if (!/^https:\/\//.test(url)) return;
  ask('Open in browser?', url, 'Open link', () => {
    close();
    return api('open', { url });
  });
}
Object.assign(actions, {
  confirm: () => confirmAction && confirmAction(),
  drawer: (i) => drawer(+i || 0),
  history: () => drawer(),
  ask: () => {
    close();
    input.focus();
  },
  new: () => fresh(),
  chat: (i) => navigate(state.chats[i]),
  chatMenu: chatmenu,
  link: (i, j) => external(current.msgs[i].links[j].url),
  rename: (i) =>
    ask(
      'Rename chat',
      '',
      'Save',
      () => {
        if (val('title')) editChat(state.chats[i], (c) => (c.title = val('title').slice(0, 110)));
      },
      field('title', 'Title', state.chats[i].title),
    ),
  pin: (i) => editChat(state.chats[i], (c) => (c.pin = !c.pin)),
  fav: (i) => editChat(state.chats[i], (c) => (c.star = !c.star)),
  archive: (i) => editChat(state.chats[i], (c) => (c.archived = !c.archived)),
  delChat: (i) =>
    ask(
      'Delete this chat?',
      'This will remove it from this phone. Existing backups are separate.',
      'Delete',
      async () => {
        if (busy) throw Error('Stop the answer first');
        if (current === state.chats[i]) fresh();
        state.chats.splice(+i, 1);
        await prune();
        drawer();
      },
    ),
  drop: (i) => {
    docs.splice(+i, 1);
    adjust();
  },
  lock: () => {
    close();
    return api('lock');
  },
  temporary: () =>
    temporary
      ? ask('Leave temporary chat?', 'These messages will be discarded.', 'Leave', () => fresh())
      : ask(
          'Start a temporary chat?',
          'This chat stays out of history, backups and personal memory. Files are kept only for this session.',
          'Start temporary chat',
          () => fresh(true),
        ),
  branch: (i) => {
    let c = clone(current);
    c.msgs = c.msgs.slice(0, +i + 1);
    c.id = uid();
    c.title = 'Branch · ' + current.title;
    let temp = temporary;
    navigate(c);
    temporary = temp;
    head();
    persist();
    toast('Continue in this branch');
  },
  copy: async (i) => {
    await api('copy', { text: current.msgs[i].text });
    toast('Copied');
  },
  modes: () =>
    openSheet(
      'modes',
      'Intelligence',
      modes
        .map(([n, i, d], j) =>
          row('mode:' + j, i, n, d, p.mode === j ? 'active' : '', p.mode === j ? 'check' : ''),
        )
        .join('') +
        '<div class="line"></div>' +
        row('models', 'cpu', 'Local model', levels[best() ?? p.level] + (p.auto ? ' · Automatic' : '')),
    ),
  mode: async (i) => {
    p.mode = +i;
    head();
    close();
    await save();
  },
});
async function boot() {
  document.querySelector('[data-go="drawer"]').innerHTML =
    '<svg viewBox="0 0 24 24" stroke="currentColor" fill="none" stroke-width="1.8" stroke-linecap="round"><path d="M3 8h18M3 16h12"/></svg>';
  document.querySelector('[data-go="new"]').innerHTML = icon('square-pen');
  ['plus', 'globe', 'message-circle-dashed', 'mic'].forEach(
    (n, i) => ($('tools').querySelectorAll('button')[i].innerHTML = icon(n)),
  );
  try {
    let [s, c, m] = await Promise.all([api('get'), api('security'), api('status')]);
    sec = c;
    models = m;
    init(s);
    ready = true;
    style();
    fresh();
    if (!s.version) await save();
    await api('ready');
    setInterval(greet, 45000);
  } catch (e) {
    $('salute').textContent = 'Could not open your local data';
    $('setup').textContent = 'Retry';
    $('setup').dataset.go = 'retry';
    problem(e);
  }
}
actions.retry = () => location.reload();
