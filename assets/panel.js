'use strict';
let watch,
  transfer = false;
function modelPanel() {
  const m = models;
  const card = (n, i) => {
    let ok = installed(i),
      a = m.items[i],
      chosen = best() === i,
      size = a.size + (i === 3 ? m.items[4].size : 0),
      part = Math.max(0, m.sizes[i]),
      more = i === 3 && m.sizes[3] === -1 && !ok;
    let active = chosen && i !== 3;
    return (
      '<div class="card ' +
      (chosen ? 'active' : '') +
      '"><div class="pair"><b>' +
      n +
      '</b><em class="tiny">' +
      (active ? 'Preferred · ' : '') +
      pretty(size) +
      '</em></div>' +
      '<p class="desc">' +
      [
        'Qwen3 0.6B · Short tasks and basic drafts',
        'Qwen3 1.7B · Everyday writing and learning',
        'Qwen3 4B Instruct · Detailed writing and reasoning',
        'Qwen3 VL 2B + image projector · Photos, screenshots and scanned pages',
      ][i] +
      '</p>' +
      (ok
        ? '<span class="tiny"><i class="status"></i> ' +
          (i === 0 && m.bundled
            ? m.unpacked
              ? 'Included · ready'
              : 'Included · prepares on first use'
            : 'Installed and verified') +
          '</span>'
        : part || more
          ? '<small>' +
            (more ? 'Image projector still needed' : pretty(part) + ' downloaded') +
            '</small>'
          : '') +
      '<div class="bar">' +
      (ok
        ? i === 3
          ? ghost('vision', 'Attach a picture', 'scan-eye')
          : active
            ? ghost('close', 'Selected', 'check')
            : cta('selectModel:' + i, 'Use ' + n, 'check')
        : cta('install:' + i, part || more ? 'Resume' : 'Download', 'download')) +
      (!ok
        ? btn('importModel:' + (more ? 4 : i), 'folder-open', 'Import ' + (more ? 'projector' : 'file'))
        : '') +
      ((ok || part || more) && !(i === 0 && m.bundled && !m.unpacked)
        ? btn('removeModel:' + i, 'trash-2', 'Remove model')
        : '') +
      '</div></div>'
    );
  };
  openSheet(
    'models',
    'AI models',
    desc(
      m.bundled
        ? 'Lite is included. Its first use needs 397 MB of free space. Install more models over Wi-Fi or import a matching GGUF file.'
        : 'Install any combination over Wi-Fi or import a matching GGUF file. Only one model runs at a time.',
    ) +
      '<div class="pair tiny"><span>' +
      pretty(m.ram) +
      ' free RAM of ' +
      pretty(m.total) +
      '</span><span>' +
      pretty(m.disk) +
      ' free storage</span></div>' +
      (m.native ? '' : desc('This device cannot load the native AI engine.')) +
      '<div id="transfer"></div>' +
      levels.map(card).join('') +
      check('auto', 'Select an installed level by task', p.auto) +
      check('lower', 'Offer Lite if the phone is hot or low on power', p.lower) +
      desc(
        'Model files stay on this device and are excluded from backups. Downloads come from Hugging Face. A paused file can resume here.',
      ) +
      row('catalog', 'file-text', 'Exact file names & sources'),
    'settings',
  );
  $('auto').onchange = () => {
    p.auto = tick('auto');
    head();
    save();
  };
  $('lower').onchange = () => {
    p.lower = tick('lower');
    save();
  };
  meter();
}
function meter() {
  clearTimeout(watch);
  if (activePanel !== 'models') return;
  let m = models;
  $('transfer').innerHTML = m.busy
    ? '<div class="card"><div class="pair"><b>' +
      esc(m.progress) +
      '</b><small>' +
      Math.round((m.loaded * 100) / Math.max(m.size, 1)) +
      '%</small></div><progress value="' +
      m.loaded +
      '" max="' +
      Math.max(1, m.size) +
      '"></progress><small>' +
      pretty(m.loaded) +
      ' of ' +
      pretty(m.size) +
      '</small>' +
      ghost('pause', 'Pause download', 'pause') +
      '</div>'
    : '';
  if (m.busy || transfer)
    watch = setTimeout(async () => {
      if (activePanel !== 'models') return;
      models = await api('status');
      if (!models.busy && !transfer) modelPanel();
      else meter();
    }, 600);
}
async function fetchModel(i, file) {
  if (transfer || models.busy) throw Error('A download is already in progress.');
  let ok = false;
  transfer = true;
  try {
    if (!file) await api('awake', { on: true });
    let req = api(file ? 'modelFile' : 'install', { i: +i });
    models.busy = true;
    models.loaded = 0;
    models.progress = 'Preparing';
    models.size = models.items[i].size;
    modelPanel();
    head();
    await req;
    ok = true;
  } finally {
    transfer = false;
    api('awake', { on: false }).catch(() => {});
    models = await api('status').catch(() => models);
    models.busy = false;
    if (+i < 3 && ok) {
      p.level = +i;
      p.auto = false;
      save();
    }
    if (activePanel === 'models') modelPanel();
    head();
  }
  if (ok)
    toast(
      +i === 3 && !installed(3)
        ? 'Now import the matching image projector.'
        : (+i >= 3 ? 'Vision' : levels[i]) + ' is ready',
    );
}
Object.assign(actions, {
  models: async () => {
    models = await api('status');
    modelPanel();
  },
  catalog: () =>
    openSheet(
      'catalog',
      'Model files',
      desc(
        'Imports are checked against this catalog. For Vision, import both files in order. New model types require a catalog and compatibility update.',
      ) +
        models.items
          .map((m, i) =>
            row(
              'modelSource:' + i,
              'external-link',
              m.name,
              pretty(m.size) + ' · Q4_K_M text or F16 projection',
            ),
          )
          .join('') +
        desc(
          'Runtime built with llama.cpp. Lite is bundled. Additional Qwen model files are available from Unsloth on Hugging Face.',
        ),
      'models',
    ),
  modelSource: (i) => external(models.items[i].url.split('/resolve/')[0]),
  selectModel: async (i) => {
    p.level = +i;
    p.auto = false;
    await save();
    head();
    close();
    toast(levels[i] + ' selected');
  },
  install: (i) =>
    ask(
      'Download ' + levels[i] + '?',
      pretty(models.items[i].size + (+i === 3 ? models.items[4].size : 0)) +
        ' from Hugging Face. Your chats stay on this phone. Keep the app open for the transfer.',
      'Download',
      () => fetchModel(i, false),
      '',
      'models',
    ),
  pause: () => api('pause'),
  importModel: (i) =>
    ask(
      'Import a local file?',
      models.items[i].name + ' · ' + pretty(models.items[i].size) + '. A matching copy is required.',
      'Choose GGUF file',
      () => fetchModel(i, true),
      '',
      'models',
    ),
  removeModel: (i) =>
    ask(
      'Remove ' + levels[i] + '?',
      +i === 0 && models.bundled
        ? 'This deletes the working copy. Lite remains in the APK and can unpack again.'
        : 'This removes its model and partial downloads. Chats are kept.',
      'Remove',
      async () => {
        await api('remove', { i: +i });
        await actions.models();
        head();
      },
      '',
      'models',
    ),
});

const displayControls = [
  ['intensity', 'Gradient intensity', 0, 100, 1, '%'],
  ['bright', 'Text brightness', 60, 100, 1, '%'],
  ['warm', 'Colour warmth', 0, 100, 1, '%'],
  ['size', 'Response text', 13, 24, 1, ' px'],
  ['weight', 'Response weight', 300, 700, 100, ''],
  ['leading', 'Line spacing', 1.2, 2, 0.1, ''],
  ['track', 'Letter spacing', 0, 1.5, 0.1, ' px'],
  ['pace', 'Animation cycle', 4, 20, 1, ' sec'],
];
const personality = [
  'Personal assistant',
  'Corporate coach',
  'Teacher',
  'Friend',
  'Creative partner',
  'Productivity assistant',
];
const personalControls = [
  ['creative', 'Creativity'],
  ['detail', 'Response detail'],
  ['formal', 'Professionalism'],
  ['friend', 'Emotional warmth'],
  ['emojis', 'Emoji usage'],
];
function sliders(arr) {
  return arr
    .map(
      ([key, n, lo = 0, hi = 100, step = 1, u = '%']) =>
        '<label class="field">' +
        esc(n) +
        '<output id="value' +
        key +
        '">' +
        p[key] +
        u +
        '</output><input type="range" id="set' +
        key +
        '" min="' +
        lo +
        '" max="' +
        hi +
        '" step="' +
        step +
        '" value="' +
        p[key] +
        '"></label>',
    )
    .join('');
}
function adjustSliders(arr) {
  for (let [k, n, l, h, s, u = '%'] of arr) {
    let e = $('set' + k);
    e.oninput = () => {
      p[k] = +e.value;
      $('value' + k).textContent = p[k] + u;
      style();
    };
    e.onchange = () => save();
  }
}
const optionsDelay = [0, 30, 60, 300, 900],
  schedules = [1, 7, 30],
  inc = [
    ['chats', 'Regular chats'],
    ['star', 'Pinned and favourite chats'],
    ['media', 'Attachments and knowledge library'],
    ['memory', 'Approved memories'],
    ['instructions', 'Custom instructions'],
    ['settings', 'Preferences and saved prompts'],
  ];
function settings() {
  openSheet(
    'settings',
    'Settings',
    '<div class="row"><img class="mini" src="logo.webp"><span><b>SK NEXORA</b><small>Version 1.1 · ' +
      esc(p.name) +
      '</small></span></div>' +
      row(
        'models',
        'cpu',
        'AI models',
        levels[best() ?? p.level] + ' · ' + (p.auto ? 'Auto' : 'Selected'),
      ) +
      row('personality', 'sliders-horizontal', 'Command Centre', 'Personality, name and instructions') +
      row('memory', 'brain', 'Recall', state.memory.length + ' approved memories') +
      row('appearance', 'palette', 'Appearance', 'Cosmic, text and motion') +
      row(
        'security',
        'lock-keyhole',
        'Privacy & security',
        sec.lock ? 'App lock enabled' : 'Set a PIN or use biometrics',
      ) +
      row(
        'backup',
        'database-backup',
        'Backup & restore',
        sec.last ? 'Last saved ' + daystamp(sec.last) : 'Create a portable encrypted copy',
      ) +
      row('bridge', 'network', 'Bridge', 'Connect through your own exports') +
      row('about', 'info', 'About & licences') +
      '<div class="line"></div>' +
      check('spell', 'Spelling help while typing', p.spell) +
      desc(
        'Fix common English typos as you type a space. Press Backspace right away to undo. Other suggestions depend on your keyboard.',
      ) +
      check('read', 'Read replies aloud', p.read) +
      desc('Requires a compatible offline voice. Online search always asks first.'),
    'drawer',
  );
  for (let k of ['read', 'spell'])
    $(k).onchange = () => {
      p[k] = tick(k);
      style();
      save();
    };
}
function backupSettings() {
  openSheet(
    'backup',
    'Backup & restore',
    desc(
      sec.last
        ? 'Last saved ' + daystamp(sec.last) + ' at ' + formatTime(sec.last)
        : 'No backups yet. Keep a copy outside this phone before you uninstall.',
    ) +
      (sec.backupError ? desc('Last scheduled backup failed. Select a writable folder again.') : '') +
      ghost('restore', 'Restore a backup', 'upload') +
      label('Include in new backups') +
      inc.map(([k, n]) => check('in' + k, n, p.include[k])).join('') +
      desc(
        'Reminders are included. Temporary chats, PINs, device keys and model files stay out. Private chats follow the chat selections.',
      ) +
      field('backupPw', 'Backup password', '', 'password', 'At least 8 characters') +
      field('backupPw2', 'Repeat password', '', 'password') +
      desc('You will need this password to restore. It cannot be recovered.') +
      cta('backupNow', 'Create encrypted backup', 'download') +
      label('Scheduled copies') +
      desc(
        sec.backup
          ? 'Enabled · every ' +
              sec.backup +
              ' day(s). Choose the folder again to update your selections.'
          : 'Android schedules recurring copies in a folder you choose. Timing may vary. The password is encrypted on this phone for scheduled copies.',
      ) +
      select(
        'frequency',
        'Repeat',
        ['Daily', 'Weekly', 'Every 30 days'],
        schedules.indexOf(sec.backup || p.days),
      ) +
      ghost('autoBackup', 'Choose folder & enable', 'folder') +
      (sec.backup ? ghost('disableSchedule', 'Turn off scheduled copies', 'pause') : '') +
      ghost('backupReminder', 'Remind me to save a copy', 'bell'),
    'settings',
  );
}
async function backup(folder) {
  let password = $('backupPw').value;
  if (password.length < 8 || password !== $('backupPw2').value)
    throw Error('Enter matching passwords of 8 characters or more.');
  for (const [k] of inc) p.include[k] = tick('in' + k);
  p.days = schedules[+$('frequency').value];
  await save();
  const options = {
    password,
    include: p.include,
    days: p.days,
    name: 'SK-NEXORA-' + new Date().toISOString().slice(0, 10) + '.nexora',
  };
  $('backupPw').value = $('backupPw2').value = '';
  await api(folder ? 'folder' : 'backup', options);
  await actions.backup();
  toast(folder ? 'Scheduled backup enabled' : 'Encrypted backup saved');
}
async function restore() {
  const password = $('restorePw').value;
  if (!password) throw Error('Enter the password you created with the backup.');
  if (busy) throw Error('Stop the current answer first.');
  const replace = +$('restoreKind').value === 1;
  $('restorePw').value = '';
  let other = await api('restore', { password });
  let count = other.chats.length;
  if (other.chats.some((c) => c.private) && !sec.lock)
    throw Error('Set an app PIN first to protect the restored private chats.');
  ask(
    replace ? 'Replace the data on this phone?' : 'Merge into your library?',
    count +
      ' chats and ' +
      (other.docs || []).length +
      ' attachments verified. ' +
      (replace
        ? 'This removes current chats, reminders and memories.'
        : 'Matching chat IDs keep their newest copy. Included settings come from the backup.'),
    replace ? 'Replace data' : 'Merge backup',
    async () => {
      let old = state,
        updated = mergeBackup(old, other, replace);
      await api('save', updated);
      init(updated);
      style();
      fresh();
      let skipped = false;
      for (let r of old.reminders)
        if (!state.reminders.some((x) => r.id === x.id))
          await api('reminder', { id: r.id, at: 0 }).catch(() => {});
      for (let r of state.reminders)
        if (r.at > Date.now())
          await api('reminder', r).catch(() => {
            skipped = true;
          });
      await api('clean');
      drawer();
      toast(skipped ? 'Restored. Check notification permissions for reminders.' : 'Backup restored');
    },
    '',
    'backup',
  );
}
function security() {
  openSheet(
    'security',
    'Privacy & security',
    desc(
      'Chats, memories and saved files are encrypted locally. The PIN locks access to the app. A lost PIN cannot unlock this device’s data.',
    ) +
      (sec.lock
        ? cta('lock', 'Lock now', 'lock') + field('oldpin', 'Current PIN', '', 'password')
        : '') +
      field(
        'nextpin',
        sec.lock ? 'New PIN to change it' : 'Choose a PIN',
        '',
        'password',
        '6–12 digits',
      ) +
      field('matchpin', 'Confirm PIN', '', 'password') +
      ghost('setpin', sec.lock ? 'Change PIN' : 'Enable app lock', 'key-round') +
      (sec.lock ? ghost('unpin', 'Disable PIN lock') : '') +
      label('Protection') +
      (sec.lock
        ? check('bio', 'Allow biometric unlock', sec.bio) +
          select(
            'timeout',
            'Lock after leaving the app',
            ['Immediately', '30 seconds', '1 minute', '5 minutes', '15 minutes'],
            optionsDelay.indexOf(sec.timeout),
          )
        : '') +
      check('screens', 'Block screenshots and recording', sec.screens) +
      check('hide', 'Hide notification text', sec.hide) +
      desc(
        'When app lock is on, reminder text stays hidden. Screenshots depend on Android support.' +
          (sec.lock ? ' Enter your current PIN above to save changes.' : ''),
      ) +
      cta('savePrivacy', 'Save protection settings', 'shield-check'),
    'settings',
  );
}
function pinGate(fn) {
  if (!sec.lock)
    return ask(
      'Set a PIN first',
      'Private chats require your app PIN each time you open the private list.',
      'Set up app lock',
      actions.security,
    );
  ask(
    'Private chats',
    'Enter your app PIN to continue.',
    'Unlock',
    async () => {
      await api('verify', { pin: val('gatepin') });
      fn();
    },
    field('gatepin', 'App PIN', '', 'password'),
  );
}
function collection(key, title, info, back) {
  openSheet(
    key,
    title,
    desc(info) +
      (key === 'memory' ? check('recall', 'Use approved details in normal chats', p.recall) : '') +
      cta('editItem:' + key + ':-1', key === 'memory' ? 'Add a memory' : 'Save a prompt', 'plus') +
      state[key]
        .map(
          (o, i) =>
            '<div class="pair"><button data-go="' +
            (key === 'memory' ? 'editItem:memory:' : 'usePrompt:') +
            i +
            '" class="row grow">' +
            icon(key === 'memory' ? 'brain' : 'bookmark') +
            '<span class="grow">' +
            esc(o.text.slice(0, 120)) +
            '</span></button>' +
            btn('editItem:' + key + ':' + i, 'pen', 'Edit') +
            btn('removeItem:' + key + ':' + i, 'trash-2', 'Delete') +
            '</div>',
        )
        .join(''),
    back,
  );
  if (key === 'memory')
    $('recall').onchange = () => {
      p.recall = tick('recall');
      save();
    };
}
const apps = ['SK Shift', 'SK Life OS', 'SK Vault', 'SK Speak'];
Object.assign(actions, {
  settings,
  appearance: () => {
    openSheet(
      'appearance',
      'Appearance',
      select(
        'colors',
        'Gradient',
        themes.map((t) => t[0]),
        p.theme,
      ) +
        '<div style="border-radius:18px;padding:19px;background:radial-gradient(ellipse at 20% 10%,var(--a),transparent 75%),radial-gradient(ellipse at 90% 10%,var(--b),transparent 80%),radial-gradient(ellipse at 55% 80%,var(--c),transparent 85%),#050508"><b>SK NEXORA</b><div class="prose">A little progress, every day.</div></div>' +
        sliders(displayControls) +
        check('animation', 'Gentle animation', p.animation) +
        ghost('resetAppearance', 'Reset to Cosmic · 76%', 'rotate-ccw'),
      'settings',
    );
    adjustSliders(displayControls);
    $('colors').onchange = () => {
      p.theme = +$('colors').value;
      style();
      save();
    };
    $('animation').onchange = () => {
      p.animation = tick('animation');
      style();
      save();
    };
  },
  resetAppearance: () => {
    for (let key of [...displayControls.map((a) => a[0]), 'animation', 'theme']) p[key] = initial[key];
    style();
    save();
    actions.appearance();
  },
  personality: () => {
    openSheet(
      'personality',
      'Command Centre',
      field('name', 'Your name', p.name) +
        select('persona', 'Personality', personality, personality.indexOf(p.persona)) +
        field(
          'instructions',
          'Custom instructions',
          state.instructions,
          'area',
          'What should I keep in mind?',
        ) +
        cta('saveProfile', 'Save profile', 'check') +
        label('Response style') +
        desc('Sliders save as you adjust them. They guide the local model, so the result can vary.') +
        sliders(personalControls),
      'settings',
    );
    adjustSliders(personalControls);
  },
  saveProfile: () => {
    p.name = val('name').slice(0, 32) || 'Srikanth';
    p.persona = personality[+$('persona').value];
    state.instructions = val('instructions').slice(0, 1200);
    greet();
    save();
    toast('Profile saved');
  },
  memory: () =>
    collection(
      'memory',
      'NEXORA Recall',
      'Only details you save here are used. Temporary and private chats skip Recall. The most recent entries are prioritised.',
      'settings',
    ),
  prompts: () =>
    collection('prompts', 'Saved prompts', 'Tap a saved prompt to place it in the composer.', 'tools'),
  editItem: (key, i, starter = '') =>
    ask(
      key === 'memory' ? 'Personal memory' : 'Saved prompt',
      '',
      'Save',
      () => {
        let text = val('item');
        if (!text) throw Error('Enter some text');
        if (+i < 0) state[key].unshift({ id: uid(), text });
        else state[key][i].text = text;
        save();
        actions[key]();
      },
      field('item', 'Text', state[key][i]?.text || starter, 'area'),
      key,
    ),
  removeItem: (k, i) =>
    ask(
      'Delete entry?',
      'This removes it from your device.',
      'Delete',
      () => {
        state[k].splice(+i, 1);
        save();
        actions[k]();
      },
      '',
      k,
    ),
  usePrompt: (i) => compose(state.prompts[i].text),
  bridge: () =>
    openSheet(
      'bridge',
      'NEXORA Bridge',
      desc(
        'Open an SK app and export a snapshot. Return here to attach it. Only information you share is used. There is no live sync.',
      ) +
        cta('attach', 'Choose an export', 'file-up') +
        desc(
          'Supports SK Shift v1 JSON summaries, plain JSON, CSV, notes, pictures and PDFs. For private entries, share only selected text. Locked backup archives stay with their original app.',
        ) +
        apps
          .map((a, i) =>
            row(
              'launch:' + i,
              ['clock', 'activity', 'lock', 'speech'][i],
              a,
              'Open installed app',
              '',
              'external-link',
            ),
          )
          .join(''),
      'settings',
    ),
  launch: (i) => api('app', { i: +i }),
  security: async () => {
    sec = await api('security');
    security();
  },
  setpin: async () => {
    let pin = val('nextpin');
    if (!/^\d{6,12}$/.test(pin) || pin !== val('matchpin'))
      throw Error('Enter two matching PINs with 6–12 digits.');
    sec = await api('pin', { pin, old: sec.lock ? val('oldpin') : '' });
    security();
    toast('PIN saved');
  },
  unpin: async () => {
    if (state.chats.some((c) => c.private))
      throw Error('Remove private chats before disabling the PIN.');
    sec = await api('pin', { pin: '', old: val('oldpin') });
    security();
  },
  savePrivacy: async () => {
    sec = await api('config', {
      screens: tick('screens'),
      hide: tick('hide'),
      bio: sec.lock && tick('bio'),
      timeout: sec.lock ? optionsDelay[+$('timeout').value] : 0,
      pin: sec.lock ? val('oldpin') : '',
    });
    security();
    toast('Privacy settings saved');
  },
  private: () =>
    pinGate(() =>
      openSheet(
        'private',
        'Private chats',
        cta('newPrivate', 'New private chat', 'lock') +
          state.chats
            .map((c, i) =>
              c.private
                ? '<div class="pair">' +
                  row('chat:' + i, 'lock', c.title, '', 'grow', '') +
                  btn('chatMenu:' + i, 'ellipsis', 'Chat options') +
                  '</div>'
                : '',
            )
            .join('') +
          desc(
            'Private conversations stay out of the regular history and search. Encrypted backups include them. Leaving the app closes the private view.',
          ),
        'drawer',
      ),
    ),
  newPrivate: () => fresh(false, true),
  backup: async () => {
    sec = await api('security');
    backupSettings();
  },
  backupNow: () => backup(false),
  autoBackup: () => backup(true),
  disableSchedule: async () => {
    await api('unschedule');
    actions.backup();
  },
  backupReminder: () =>
    reminderForm('Save a fresh encrypted SK NEXORA backup', Date.now() + 7 * 86400000),
  restore: () =>
    openSheet(
      'restore',
      'Restore backup',
      desc(
        'Choose a .nexora backup after entering its password. The app will verify it before you confirm any changes.',
      ) +
        field('restorePw', 'Backup password', '', 'password') +
        select(
          'restoreKind',
          'Restore method',
          ['Merge with existing data', 'Replace existing data'],
          0,
        ) +
        cta('pickRestore', 'Choose backup', 'upload'),
      'backup',
    ),
  pickRestore: restore,
  about: () =>
    openSheet(
      'about',
      'About',
      desc(
        'SK NEXORA 1.1 runs locally with llama.cpp. No subscription, ads, account or app expiry. Downloads and online searches use the internet. Check AI answers before relying on them. The app uses system fonts and language packs.',
      ) +
        desc(
          'Offline models have a 4,096-token context. Long chats and documents are sampled. English and Kannada quality varies with the model. Temporary chats are excluded from history.',
        ) +
        row('catalog', 'cpu', 'Model catalog') +
        ['llama.cpp', 'marked', 'fflate', 'purify', 'pdfjs', 'lucide', 'Qwen']
          .map((x, i) => row('licence:' + i, 'file-text', x))
          .join(''),
      'settings',
    ),
  licence: async (i) => {
    let n = ['llama.cpp', 'marked', 'fflate', 'purify', 'pdfjs', 'lucide', 'Qwen'][i],
      s = await (await fetch('licenses/' + n + '.txt')).text();
    openSheet('licence', n, '<div class="read">' + esc(s) + '</div>', 'about');
  },
});
