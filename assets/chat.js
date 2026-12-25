'use strict';
function compose(s) {
  close();
  input.value = s;
  adjust();
  input.focus();
  input.setSelectionRange(s.length, s.length);
}
function setBusy(on, text = '') {
  busy = on;
  working = text;
  head();
  render();
  api('awake', { on: on || transfer }).catch(() => {});
}
async function prune() {
  let refs = new Set(state.chats.flatMap((c) => c.msgs.flatMap((m) => m.files || [])));
  state.docs = state.docs.filter((d) => d.library || refs.has(d.id));
  await save();
  await api('clean');
}
async function storeDoc(d, library = false) {
  if (!d.data) {
    let old = state.docs.find((o) => o.id === d.id);
    if (old && library) old.library = true;
    return d.id;
  }
  let id = await api('putMedia', { data: d.data }),
    prior = state.docs.find((o) => o.id === id);
  if (prior) {
    if (library) prior.library = true;
  } else {
    let { data, page, ...meta } = d;
    state.docs.push({ ...meta, id, library });
  }
  return id;
}
async function attach(file, library = false) {
  if (busy) throw Error('Wait for the current answer to finish.');
  if (!library && docs.length >= 4) throw Error('Attach up to four items per message.');
  let d = await analyse(file);
  if (library) {
    await storeDoc(d, true);
    await save();
    actions.library();
    toast('Saved in your knowledge library');
    return;
  }
  close();
  addDoc(d);
}
function addDoc(d) {
  if (docs.length >= 4) throw Error('Attach up to four items per message.');
  docs.push(d);
  adjust();
  if (d.kind === 'pdf') {
    openSheet(
      'pdf',
      d.name,
      desc(
        d.text
          ? d.indexed +
              ' of ' +
              d.pages +
              ' pages indexed. Answers use selected excerpts. You can also analyse one page visually.'
          : 'This PDF has no selectable text. Choose one page for the Vision model.',
      ) +
        field('page', 'Page to view as an image', 1, 'number') +
        (d.text ? cta('close', 'Use document text', 'file-text') : '') +
        ghost('pdfPage', 'Use page with Vision', 'scan-eye'),
    );
  } else
    toast(
      d.kind === 'image'
        ? 'Image attached · Vision required'
        : 'Attached ' + d.name + (d.trim ? ' · First 160,000 characters indexed' : ''),
    );
}
const hasPic = (d) => d.kind === 'image' || (d.kind === 'pdf' && (!d.text || d.page));
let runSerial = 0;
function firstAsk(text, names = [], ids = []) {
  let msg = { who: 'me', text, files: ids, fileNames: names, at: Date.now() };
  if (!current.msgs.length)
    current.title = text.replace(/\s+/g, ' ').slice(0, 64) || names[0] || 'New chat';
  current.msgs.push(msg);
  input.value = '';
  adjust();
}
function answer(text, source, links) {
  current.msgs.push({ who: 'ai', text, source, links: links || [], at: Date.now() });
  persist().catch(problem);
  busy = false;
  working = '';
  api('awake', { on: transfer }).catch(() => {});
  render();
  if ((p.read || live) && text) {
    api('speak', { text: plain(text) }).catch((e) => {
      live = false;
      head();
      problem(e);
    });
  }
}
function localPair(q, a, label) {
  if (busy) throw Error('Finish the current answer first.');
  close();
  firstAsk(q);
  answer(a, label);
}
function netPrompt(q = '', wiki = false) {
  if (busy) throw Error('Finish the current answer first.');
  openSheet(
    'network',
    'SK Connect',
    desc(
      'Only the search terms below will be sent to the selected provider. Messages, attachments and memory stay on your phone.',
    ) +
      field('query', 'Search terms', q, 'text', 'Leave blank for top news in India') +
      select(
        'provider',
        'Source',
        ['Google News · current headlines', 'Wikipedia · reference articles'],
        wiki ? 1 : 0,
      ) +
      cta('online', 'Allow one search', 'globe') +
      ghost('externalSearch', 'Open Google in your browser', 'external-link') +
      label('Quick topics') +
      '<div class="actions">' +
      ['India', 'World news', 'Business', 'Technology', 'Bengaluru', 'Current affairs']
        .map((v, i) => cta('topic:' + i, v, '', ''))
        .join('') +
      '</div>' +
      desc('Summaries use headlines and dates. Open a source link to read the full article.'),
  );
}
function warnMissing(pic = false) {
  let title = pic ? 'Set up Vision' : 'Set up offline AI';
  ask(
    title,
    pic
      ? 'Install both Vision files to analyse an image. Your image stays on your phone.'
      : 'Download one local model to start writing and answering questions. Lite needs 397 MB. You can already use the calculator, shift planner and reminders. Your draft will stay here.',
    'Choose model',
    actions.models,
  );
}
function pastDocs() {
  let prev = [...current.msgs].reverse().find((m) => m.files?.length);
  return prev
    ? (prev.files || [])
        .map((id, j) => {
          let d = state.docs.find((d) => id === d.id);
          return d ? { ...d, page: prev.pages?.[j] } : null;
        })
        .filter(Boolean)
    : [];
}
let tempFiles = [];
async function send(opts = {}) {
  if (busy) return;
  let task = opts.task ?? val('input');
  if (!task && docs.length) task = 'Explain this attachment in simple words.';
  if (!task) {
    input.focus();
    return;
  }
  if (task.length > 16000) throw Error('For a longer request, attach a text file or PDF.');
  const mode = p.mode;
  let online = opts.online;
  if (!online && !docs.length && !opts.local) {
    let m = math(task);
    if (m !== null) {
      localPair(task, '**' + m + '**', 'Calculator');
      return;
    }
    if (/^\/(shift|hours)\b/i.test(task)) {
      actions.shift();
      return;
    }
    if (/^\/remind\b|^remind me\b/i.test(task) && !temporary) {
      reminderForm(task.replace(/^\/remind\s*|^remind me (to )?/i, ''));
      return;
    }
    if (/^remember (that )?/i.test(task) && !temporary && !privateMode) {
      actions.editItem('memory', -1, task.replace(/^remember (that )?/i, ''));
      return;
    }
    if (
      /^\/news\b/.test(task) ||
      mode === 5 ||
      (mode === 0 &&
        /\b(news today|world news|latest news|current affairs|current news|breaking news|today.s news)\b/i.test(
          task,
        ))
    ) {
      netPrompt(task.replace(/^\/news\s*/, '').slice(0, 240));
      return;
    }
  }
  let used = docs.slice();
  if (!used.length && !online && !opts.local) used = temporary ? tempFiles : pastDocs();
  if (online) used = [];
  let pic = used.filter(hasPic);
  if (pic.length > 1) throw Error('Please send one picture or scanned page at a time.');
  if (mode === 4 && !pic.length && !online && !opts.local) {
    await actions.vision();
    return;
  }
  models = await api('status');
  let index = pic.length ? 3 : best();
  if (p.auto && !pic.length) {
    let choice =
      mode === 1 || (task.length < 70 && mode === 0) ? 0 : mode === 3 || task.length > 1400 ? 2 : 1;
    if (installed(choice)) index = choice;
  }
  if ((index === undefined || !installed(index)) && !online) {
    warnMissing(!!pic.length);
    return;
  }
  if (opts.override !== undefined) index = opts.override;
  const hot = models.heat >= 3 || (models.battery > 0 && models.battery <= 12);
  const low = models.ram < ([530e6, 1.25e9, 2.7e9, 2.4e9][index] || 0);
  if (index !== undefined && (hot || low) && !opts.overrideOK && !online) {
    let down = p.lower && !pic.length && index > 0 && installed(0);
    ask(
      hot ? 'Device under load' : 'Limited available memory',
      pretty(models.ram) +
        ' RAM available. ' +
        (hot ? 'The phone is warm or low on power.' : 'A large model may run slowly or close the app.') +
        (down ? ' Switch to Lite just for this reply?' : ' Continue with ' + levels[index] + '?'),
      down ? 'Use Lite' : 'Continue',
      () => {
        close();
        return send({ ...opts, override: down ? 0 : index, overrideOK: true });
      },
      down ? ghost('keepModel', 'Keep ' + levels[index]) : '',
    );
    actions.keepModel = () => {
      close();
      return send({ ...opts, override: index, overrideOK: true });
    };
    return;
  }
  if (busy) return;
  let serial = ++runSerial;
  const history = current.msgs.slice(),
    toSend = docs.slice(),
    names = toSend.map((d) => d.name + (d.page ? ' · p. ' + d.page : '')),
    ids = [];
  let submitted = false,
    links = [],
    modeName = modes[mode][0];
  close();
  input.blur();
  setBusy(
    true,
    online
      ? 'Retrieving sources…'
      : pic.length
        ? 'Preparing the image…'
        : index === 0 && models.bundled && !models.unpacked
          ? 'Preparing the included Lite model · first use…'
          : 'Preparing ' + levels[index] + '…',
  );
  try {
    if (!temporary) {
      for (let d of toSend) ids.push(await storeDoc(d));
    } else if (toSend.length) tempFiles = toSend;
    if (online) links = await api('news', { q: online.q, wiki: online.wiki });
    if (serial !== runSerial) return;
    firstAsk(task, names, ids);
    current.msgs[current.msgs.length - 1].pages = toSend.map((d) => d.page || 0);
    submitted = true;
    docs = [];
    adjust();
    render();
    await persist();
    if (online && index === undefined) {
      answer(
        'Here are the results. Install a text model for a plain-language summary.',
        'SK Connect',
        links,
      );
      return;
    }
    let image = pic[0],
      jpegData = image ? await jpeg(image, image.data || (await api('media', { id: image.id }))) : '';
    let ctx = links.length
      ? links
          .map((r, i) => i + 1 + '. ' + r.title + ' (' + r.date + ') ' + (r.snippet || ''))
          .join('\n')
          .slice(0, 4800)
      : relevant(task, used, image ? 1700 : 5100);
    const memory =
      temporary || privateMode
        ? ''
        : [
            state.instructions,
            p.recall && state.memory.length
              ? 'User-approved facts: ' + state.memory.map((r) => r.text).join(' / ')
              : '',
          ]
            .filter(Boolean)
            .join('\n');
    let promptTask = online
      ? 'Explain these ' +
        (online.wiki ? 'sources' : 'news headlines') +
        ' in simple language. State what is known from the titles and what is uncertain. Topic: ' +
        task
      : task;
    if (/ppt|presentation|slide deck/i.test(task))
      promptTask +=
        '\nUse the format "Slide 1: Title" and 2–4 concise bullet points under each heading. Make each slide specific.';
    if (modeName === 'SK Auto')
      modeName = online
        ? 'SK Connect'
        : image
          ? 'SK Vision'
          : /solve|analy[sz]e|brainstorm|explain|reason|compare/i.test(task)
            ? 'SK Think'
            : /email|reply|draft|correct/i.test(task) && task.length < 220
              ? 'SK Flash'
              : 'SK Intelligence';
    if (online) modeName = 'SK Connect';
    if (image) modeName = 'SK Vision';
    const prompt = modelPrompt(p, history, promptTask, ctx, memory, modeName, index);
    const max =
      modeName === 'SK Flash'
        ? 450
        : Math.round(350 + p.detail * 10 + (modeName === 'SK Think' ? 320 : 0));
    let temp = modeName === 'SK Think' || online ? 0.36 : 0.24 + p.creative * 0.005;
    if (/email|teams|grammar|translate|formula|professional reply/i.test(task))
      temp = Math.min(0.4, temp);
    if (image) temp = 0.25;
    if (serial !== runSerial) return;
    let a = $('activity');
    a.textContent =
      index === 0 && models.bundled && !models.unpacked
        ? 'Unpacking Lite and writing your first reply…'
        : modeName + ' · ' + levels[index] + ' is working…';
    let res = await api('run', { prompt, i: index, jpeg: jpegData, max, temp, eco: hot }, (text) => {
      if (serial !== runSerial) return;
      let near = log.scrollHeight - log.scrollTop - log.clientHeight < 100;
      a.className = 'prose usertextstream';
      a.style.whiteSpace = 'pre-wrap';
      a.textContent = text;
      if (near) log.scrollTop = log.scrollHeight;
    });
    if (serial !== runSerial) return;
    let text = res.text.trim();
    if (res.reason === 7) text += '\n\n*Length limit reached. Ask me to continue.*';
    if (res.reason === 6) text += '\n\n*Generation stopped.*';
    answer(
      text || 'No text was returned. Try rephrasing or switching models.',
      modeName +
        ' · ' +
        levels[index] +
        (memory ? ' · Personalised' : '') +
        (ctx && !online ? ' · Attachment' : ''),
      links,
    );
  } catch (e) {
    if (serial !== runSerial) return;
    live = false;
    if (submitted) answer('I couldn’t finish. ' + e.message, 'Local status', links);
    else {
      setBusy(false);
      if (online)
        ask(
          'Search unavailable',
          e.message + ' Open the same query in your browser?',
          'Open browser',
          () => openGoogle(online.q),
        );
      else problem(e);
    }
  } finally {
    if (serial === runSerial && busy) {
      busy = false;
      render();
    }
  }
}
function openGoogle(q) {
  close();
  return api('open', {
    url: 'https://www.google.com/search?q=' + encodeURIComponent(q || 'India news today'),
  });
}
function stop() {
  if (!busy) return;
  runSerial++;
  live = false;
  api('stop');
  let a = $('activity'),
    t = a?.classList.contains('usertextstream') ? a.textContent : '';
  if (current.msgs[current.msgs.length - 1]?.who === 'me')
    answer(t + (t ? '\n\n' : '') + '*Stopped.*', 'Local status');
  else setBusy(false);
}
function reminderForm(text = '', ts = Date.now() + 3600000) {
  if (temporary || privateMode) throw Error('Use a regular chat to save a reminder.');
  let d = new Date(ts);
  d = new Date(d.getTime() - d.getTimezoneOffset() * 60000);
  openSheet(
    'addReminder',
    'New reminder',
    field('note', 'What to remember', text, 'area') +
      field('when', 'Local date & time', d.toISOString().slice(0, 16), 'datetime-local') +
      desc(
        'Android may delay notifications during battery saving. Review the date and time before saving.',
      ) +
      cta('schedule', 'Save reminder', 'bell'),
    'reminders',
  );
}

function library() {
  openSheet(
    'library',
    'Knowledge library',
    desc(
      'Add reference files once. Tap a result to attach it for local questions. Only selected files go into the conversation.',
    ) +
      cta('libAdd', 'Add a document', 'file-up') +
      '<input class="find" id="findDoc" placeholder="Search contents or filename"><div id="libList"></div>',
    'drawer',
  );
  $('findDoc').oninput = () => {
    let q = val('findDoc').toLowerCase();
    $('libList').innerHTML =
      state.docs
        .map((d, i) => {
          if (!d.library) return '';
          let loc = d.text.toLowerCase().indexOf(q);
          if (loc < 0 && !d.name.toLowerCase().includes(q)) return '';
          return (
            '<div class="pair"><button class="row grow" data-go="attachDoc:' +
            i +
            '">' +
            icon(d.kind === 'image' ? 'image' : 'file-text') +
            '<span class="grow">' +
            esc(d.name) +
            '<small>' +
            esc(
              q && loc >= 0
                ? d.text.slice(Math.max(0, loc - 25), loc + 80)
                : pretty(d.size) + (d.pages ? ' · ' + d.pages + ' pages' : ''),
            ) +
            '</small></span></button>' +
            btn('unlib:' + i, 'trash-2', 'Remove') +
            '</div>'
          );
        })
        .join('') || desc(q ? 'No matching references.' : 'Your saved files will appear here.');
  };
  $('findDoc').oninput();
}
const prompts = [
  [
    'Professional email',
    'Draft a clear, professional email with a subject line. Here is the situation:\n',
  ],
  ['Teams reply', 'Write a concise, natural Teams reply to this message:\n'],
  ['Correct English', 'Correct my spelling and grammar. Return just the corrected sentence:\n'],
  ['English quote', 'Write three original English quotes. Mood and context: '],
  ['ಕನ್ನಡ ಉಲ್ಲೇಖ', 'Write three original quotes in natural Kannada script only. Mood and context: '],
  [
    'Presentation',
    'Create an original 6-slide presentation with an opening hook, examples and a takeaway on ',
  ],
  ['Study help', 'Teach me in simple words with an example, then ask me three viva questions on '],
  ['Excel', 'Give me an Excel formula and explain the cell references for '],
  ['Brainstorm', 'Brainstorm five varied ideas and explain the tradeoffs for '],
  ['Daily plan', 'Plan my day around these tasks and times: '],
  ['Translate', 'Translate into Kannada, keeping the meaning natural:\n'],
  ['Communication coach', 'Practise a workplace conversation with me one turn at a time. Situation: '],
];
function toolsPanel() {
  openSheet(
    'tools',
    'All tools',
    row('shift', 'clock', 'Shift hours', 'Daily, weekly and overnight totals') +
      row('calc', 'calculator', 'Calculator') +
      row('reminders', 'bell', 'Reminders') +
      row('live', 'audio-lines', 'NEXORA Live', 'Hands-free voice chat with offline speech packs') +
      row('news', 'newspaper', 'News & current affairs') +
      row('prompts', 'bookmark', 'Saved prompts') +
      row('bridge', 'network', 'Bridge') +
      label('Writing & learning') +
      prompts
        .map((a, i) =>
          row(
            'starter:' + i,
            [
              'mail',
              'messages-square',
              'check',
              'quote',
              'languages',
              'presentation',
              'book-open',
              'file-spreadsheet',
              'lightbulb',
              'calendar',
              'languages',
              'speech',
            ][i],
            a[0],
            '',
            'slim',
            'arrow-up-right',
          ),
        )
        .join(''),
    'drawer',
  );
}
Object.assign(actions, {
  send: () => (busy ? stop() : send()),
  plus: () =>
    openSheet(
      'plus',
      'Add to chat',
      row(
        'attach',
        'paperclip',
        'Attach a file',
        'Image, PDF, TXT, CSV, JSON or Markdown · 12 MB each',
      ) +
        row('library', 'library', 'Knowledge library') +
        row('prompts', 'bookmark', 'Saved prompts') +
        row('shift', 'clock', 'Shift calculator') +
        row('tools', 'layers', 'All tools'),
    ),
  vision: async () => {
    close();
    await actions.attach();
  },
  attach: async () => {
    let file = await api('attach');
    await attach(file);
  },
  pdfPage: () => {
    let n = +val('page'),
      d = docs[docs.length - 1];
    if (!Number.isInteger(n) || n < 1 || n > d.pages) throw Error('Select a page in this PDF');
    d.page = n;
    close();
    adjust();
  },
  library,
  libAdd: async () => attach(await api('attach'), true),
  attachDoc: (i) => {
    close();
    addDoc({ ...state.docs[i] });
  },
  unlib: (i) =>
    ask(
      'Remove reference?',
      'Copies used in saved conversations stay attached to those chats.',
      'Remove',
      async () => {
        state.docs[i].library = false;
        await prune();
        library();
      },
    ),
  tools: toolsPanel,
  starter: (i) => compose(prompts[i][1] + input.value),
  voice: () => actions.mic(),
  mic: async () => {
    if (listen || busy) return;
    if (live && activePanel === 'live') {
      close();
    }
    listen = true;
    head();
    toast('Listening…');
    try {
      let s = await api('mic');
      input.value = (input.value.trim() + ' ' + s).trim();
      adjust();
      if (live) await send();
    } catch (e) {
      live = false;
      problem(e);
    } finally {
      listen = false;
      head();
    }
  },
  live: () =>
    ask(
      'Start voice chat?',
      'Dictation uses Android on-device speech. Spoken turns send automatically to your installed model. Say one message at a time. Tap End voice chat to stop.',
      'Start listening',
      () => {
        if (best() === undefined) return warnMissing();
        close();
        live = true;
        return actions.mic();
      },
    ),
  endLive: () => {
    live = false;
    api('quiet');
    head();
    toast('Voice chat ended');
  },
  speak: async (i) => {
    await api('speak', { text: plain(current.msgs[i].text) });
    toast('Reading aloud · Stop from More');
  },
  web: () => netPrompt(input.value.slice(0, 240)),
  news: () => netPrompt(''),
  topic: (i) => {
    $('query').value = ['India', 'World news', 'Business', 'Technology', 'Bengaluru', 'Current affairs'][
      i
    ];
  },
  online: () => {
    let q = val('query'),
      wiki = $('provider').value === '1';
    if (wiki && !q) throw Error('Enter a topic to search.');
    if (docs.length) throw Error('Remove pending attachments before starting a web search.');
    return send({ task: q || 'Top headlines in India', online: { q, wiki } });
  },
  externalSearch: () => openGoogle(val('query')),
  reminders: () =>
    openSheet(
      'reminders',
      'Reminders',
      cta('addRem', 'New reminder', 'plus') +
        state.reminders
          .map(
            (r, i) =>
              '<div class="pair"><div class="row grow">' +
              icon(r.at < Date.now() ? 'check' : 'clock') +
              '<span class="grow">' +
              esc(r.text) +
              '<small>' +
              esc(daystamp(r.at) + ' · ' + formatTime(r.at)) +
              '</small></span></div>' +
              btn('delRem:' + i, 'trash-2', 'Delete reminder') +
              '</div>',
          )
          .join(''),
      'tools',
    ),
  delRem: async (i) => {
    await api('reminder', { id: state.reminders[i].id, at: 0 });
    state.reminders.splice(+i, 1);
    await save();
    actions.reminders();
  },
  addRem: () => reminderForm(),
  schedule: async () => {
    let at = new Date(val('when')).getTime(),
      text = val('note');
    if (!text || !(at > Date.now())) throw Error('Add a note and a future time.');
    let r = { text, at, id: Math.floor(Math.random() * 1900000000) + 1 };
    await api('reminder', r);
    state.reminders.unshift(r);
    await save();
    actions.reminders();
    toast('Reminder scheduled');
  },
  shift: () =>
    openSheet(
      'shift',
      'Shift hours',
      desc(
        'Enter productive time for this shift only. Exclude breaks and yesterday’s carryover. Targets are 8 hours daily and 40 weekly.',
      ) +
        pairs(field('pre', 'Before midnight', '0:00'), field('post', 'After midnight', '0:00')) +
        field('weekly', 'Earlier shifts this week', '0:00') +
        field(
          'clock',
          'Continue working at',
          pad(new Date().getHours()) + ':' + pad(new Date().getMinutes()),
          'time',
        ) +
        cta('shiftRun', 'Calculate finish time', 'clock'),
      'tools',
    ),
  shiftRun: () => {
    let date = new Date(),
      [h, m] = val('clock').split(':').map(Number);
    if (!Number.isFinite(h + m)) throw Error('Choose the start time.');
    date.setHours(h, m, 0, 0);
    let a = shift(val('pre'), val('post'), val('weekly'), date);
    localPair(
      'My shift · ' + val('pre') + ' + ' + val('post') + ' · Earlier this week ' + val('weekly'),
      a,
      'Shift calculator',
    );
  },
  calc: () =>
    openSheet(
      'calc',
      'Calculator',
      field('exp', 'Expression', input.value, 'text', '(1200 + 350) × 2') +
        desc(
          'Examples include 18% of 3500, 8:00 − 6:41 and 6:50 + 1:10. You can type these directly in chat.',
        ) +
        cta('calculate', 'Calculate', 'equal'),
      'tools',
    ),
  calculate: () => {
    let q = val('exp'),
      m = math(q);
    if (m === null) throw Error('Enter a calculation.');
    localPair(q, '**' + m + '**', 'Calculator');
  },
});

const styles = [
  'Professional',
  'Shorter',
  'Confident',
  'Friendly',
  'Kannada',
  'Simpler English',
  'Fix spelling and grammar',
];
let shareJob;
const exportTypes = {
  pdf: 'application/pdf',
  txt: 'text/plain',
  json: 'application/json',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
};
function shareDialog(c, idx) {
  const one = idx !== undefined;
  let messages = one ? [c.msgs[idx]] : c.msgs;
  let content = messages
    .map(
      (m) =>
        (one ? '' : m.who === 'me' ? 'You\n' : 'SK NEXORA\n') +
        m.text +
        (m.links || []).map((a) => '\n' + a.title + '\n' + a.url).join(''),
    )
    .join('\n\n');
  shareJob = { title: c.title, content, messages };
  openSheet(
    'share',
    one ? 'Share response' : 'Share conversation',
    desc('Preview · Messages and source links only. The copy you share or export will be unencrypted.') +
      '<div class="card read">' +
      esc(content) +
      '</div>' +
      pairs(cta('shareOut', 'Share', 'share-2'), ghost('copyOut', 'Copy', 'copy')) +
      label('Save a file') +
      '<div class="actions">' +
      Object.keys(exportTypes)
        .map((x) => cta('export:' + x, x.toUpperCase(), 'download', ''))
        .join('') +
      '</div>' +
      desc(
        'For best results, export slide headings to PPTX and Markdown tables to Excel. Files are basic editable layouts.',
      ) +
      (one ? ghost('whole', 'Share entire conversation') : ''),
  );
}
Object.assign(actions, {
  more: (i) =>
    openSheet(
      'more',
      'Response options',
      row('studio:' + i, 'wand-sparkles', 'Rewrite in Studio') +
        row('regen:' + i, 'refresh-cw', 'Try another answer', 'Continue in a new branch') +
        row('saveResponse:' + i, 'bookmark-plus', 'Save as prompt') +
        (!temporary && !privateMode
          ? row('remember:' + i, 'brain', 'Save to Recall') +
            row('remResponse:' + i, 'bell', 'Create reminder')
          : '') +
        row('share:' + i, 'file-down', 'Save response as a file') +
        row('whole', 'share-2', 'Share entire conversation') +
        row('quiet', 'volume-x', 'Stop reading'),
    ),
  quiet: async () => {
    close();
    live = false;
    head();
    await api('quiet');
  },
  saveResponse: (i) => actions.editItem('prompts', -1, current.msgs[i].text),
  remember: (i) => actions.editItem('memory', -1, current.msgs[i].text),
  remResponse: (i) => reminderForm(current.msgs[i].text.slice(0, 200)),
  studio: (i) =>
    openSheet(
      'studio',
      'NEXORA Studio',
      field('edit', 'Review or edit the response', current.msgs[i].text, 'area') +
        pairs(ghost('copyEdit', 'Copy', 'copy'), ghost('saveEdit:' + i, 'Save edit', 'check')) +
        label('Generate another version') +
        '<div class="actions">' +
        styles.map((s, j) => cta('rewrite:' + j, s, '', '')).join('') +
        '</div>' +
        desc('A rewrite adds a new message and keeps the original answer.'),
    ),
  copyEdit: async () => {
    await api('copy', { text: val('edit') });
    toast('Copied');
  },
  saveEdit: async (i) => {
    if (!val('edit')) return;
    current.msgs[i].text = val('edit');
    current.msgs[i].source = 'Edited locally';
    close();
    render(false);
    await persist();
  },
  rewrite: (i) => {
    let txt = val('edit');
    close();
    return send({
      local: true,
      task:
        'Rewrite this text in the following style or language. Return only the result. ' +
        styles[i] +
        '\n\n' +
        txt,
    });
  },
  regen: (i) => {
    let q = current.msgs[i - 1];
    if (!q || busy) return;
    let c = clone(current),
      tmp = temporary;
    c.id = uid();
    c.msgs = c.msgs.slice(0, +i - 1);
    c.title = 'Branch · ' + c.title;
    let used = (q.files || []).map((key) => state.docs.find((d) => d.id === key)).filter(Boolean);
    navigate(c);
    temporary = tmp;
    docs = used;
    input.value = q.text;
    adjust();
    return send();
  },
  anywhere: () =>
    openSheet(
      'anywhere',
      'NEXORA Anywhere',
      desc('Review the text in your composer, then choose a task. Nothing is sent automatically.') +
        ['Draft a reply', 'Explain simply', 'Translate to Kannada', 'Improve grammar', 'Summarise']
          .map((t, i) =>
            row('outside:' + i, ['reply', 'book-open', 'languages', 'type', 'text-search'][i], t),
          )
          .join('') +
        ghost('close', 'Keep as text'),
    ),
  outside: (i) =>
    compose(
      [
        'Write a professional reply to this:\n',
        'Explain in simple English:\n',
        'Translate to Kannada:\n',
        'Improve the grammar:\n',
        'Summarise:\n',
      ][i] + input.value,
    ),
  share: (i) => shareDialog(current, i),
  whole: () => shareDialog(current),
  shareAll: (i) => shareDialog(state.chats[+i]),
  shareOut: () => api('share', { text: shareJob.content }),
  copyOut: async () => {
    await api('copy', { text: shareJob.content });
    toast('Copied');
  },
  export: async (type) => {
    let job = shareJob;
    let data =
      type === 'pdf'
        ? ''
        : type === 'txt'
          ? encode(utf(job.content))
          : type === 'json'
            ? encode(
                utf(
                  JSON.stringify(
                    {
                      title: job.title,
                      messages: job.messages.map(({ text, at, who, source, links }) => ({
                        text,
                        at,
                        who,
                        source,
                        links,
                      })),
                    },
                    null,
                    2,
                  ),
                ),
              )
            : encode(office(type, job.title, job.content));
    await api('export', {
      name: 'SK-NEXORA-' + new Date().toISOString().slice(0, 10) + '.' + type,
      mime: exportTypes[type],
      text: type === 'pdf' ? plain(job.content) : '',
      data,
    });
    toast(type.toUpperCase() + ' saved');
  },
});
boot();
