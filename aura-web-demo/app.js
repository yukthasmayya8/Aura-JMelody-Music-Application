/* AURA - local-first music companion demo
   Everything runs in the browser. No uploads, no backend. */
(() => {
  'use strict';

  // ---------- Utilities ----------
  const $ = (s, r=document) => r.querySelector(s);
  const $$ = (s, r=document) => Array.from(r.querySelectorAll(s));
  const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
  const clamp = (n,a,b) => Math.max(a, Math.min(b,n));
  const fmtTime = (sec) => {
    if (!isFinite(sec) || sec < 0) return '0:00';
    sec = Math.floor(sec);
    const m = Math.floor(sec/60);
    const s = sec % 60;
    return m + ':' + String(s).padStart(2,'0');
  };
  const todayKey = () => new Date().toISOString().slice(0,10);
  const nowStr = () => new Date().toLocaleString([], {month:'short', day:'numeric', hour:'2-digit', minute:'2-digit'});
  const escapeHtml = (s='') => String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const pick = (arr) => arr[Math.floor(Math.random()*arr.length)];

  function toast(msg) {
    const t = $('#toast');
    t.textContent = msg;
    t.classList.add('show');
    clearTimeout(toast._tm);
    toast._tm = setTimeout(() => t.classList.remove('show'), 2400);
  }

  // ---------- Persistence ----------
  const STORE_KEY = 'aura_v1';
  const loadState = () => {
    try {
      const raw = localStorage.getItem(STORE_KEY);
      if (!raw) return null;
      return JSON.parse(raw);
    } catch { return null; }
  };
  const saveState = () => {
    try {
      const data = {
        version: 1,
        settings: state.settings,
        notes: state.notes,
        tasks: state.tasks,
        vocab: state.vocab,
        playlists: state.playlists.map(p => ({...p, trackIds: p.trackIds})),
        recentIds: state.recentIds,
        focus: state.focus,
        quickNote: state.quickNote,
        favorites: Array.from(state.favorites),
        lastMood: state.lastMood,
      };
      localStorage.setItem(STORE_KEY, JSON.stringify(data));
    } catch (e) { console.warn('save failed', e); }
  };

  // ---------- Demo tracks (generated) ----------
  const DEMO_TRACKS = [
    { id:'demo-calm-1',   title:'Midnight Drift',    artist:'AURA Original', mood:'Calm',     lang:'Instrumental', duration:154, color:'#7c6cff', freq:220, type:'sine',   bpm:72,  tags:['calm','night'] },
    { id:'demo-focus-1',  title:'Deep Focus',        artist:'AURA Original', mood:'Focus',    lang:'Instrumental', duration:180, color:'#5ee6c4', freq:165, type:'triangle',bpm:90,  tags:['focus','study'] },
    { id:'demo-energy-1', title:'Neon Run',          artist:'AURA Original', mood:'Energetic',lang:'Instrumental', duration:142, color:'#ff7ab6', freq:330, type:'sawtooth',bpm:128, tags:['energy'] },
    { id:'demo-happy-1',  title:'Golden Morning',    artist:'AURA Original', mood:'Happy',    lang:'Instrumental', duration:136, color:'#ffd36a', freq:262, type:'triangle',bpm:110, tags:['happy'] },
    { id:'demo-sleep-1',  title:'Slow Tide',         artist:'AURA Original', mood:'Sleep',    lang:'Instrumental', duration:210, color:'#8aa4ff', freq:174, type:'sine',   bpm:60,  tags:['sleep','calm'] },
    { id:'demo-create-1', title:'Purple Sketch',     artist:'AURA Original', mood:'Creative', lang:'Instrumental', duration:160, color:'#c084fc', freq:196, type:'triangle',bpm:96,  tags:['creative'] },
    { id:'demo-focus-2',  title:'Library Rain',      artist:'AURA Original', mood:'Focus',    lang:'Instrumental', duration:195, color:'#6ee7d2', freq:147, type:'sine',   bpm:84,  tags:['focus','rain'] },
    { id:'demo-calm-2',   title:'Soft Aurora',       artist:'AURA Original', mood:'Calm',     lang:'Instrumental', duration:168, color:'#a78bfa', freq:233, type:'sine',   bpm:76,  tags:['calm'] },
  ];

  // ---------- State ----------
  const persisted = loadState() || {};
  const state = {
    tracks: [],                // {id,title,artist,mood,lang,duration,source:'file'|'demo',url?,demo?}
    queue: [],
    queueIndex: -1,
    playing: false,
    shuffle: false,
    repeat: 'off', // off | all | one
    currentTime: 0,
    duration: 0,
    volume: 0.8,
    filterMood: '',
    search: '',
    notes: persisted.notes || [],
    tasks: persisted.tasks || [],
    vocab: persisted.vocab || [],
    playlists: persisted.playlists || [
      { id: uid(), name: 'Favourites', trackIds: [] },
      { id: uid(), name: 'Late Night', trackIds: [] },
    ],
    activePlaylistId: null,
    recentIds: persisted.recentIds || [],
    favorites: new Set(persisted.favorites || []),
    focus: Object.assign({ sessions:0, minutes:0 }, persisted.focus || {}),
    quickNote: persisted.quickNote || '',
    settings: Object.assign({ accent:'#a78bfa', reducedMotion:false, fontSize:'100' }, persisted.settings || {}),
    lastMood: persisted.lastMood || 'Calm',
    // runtime
    audio: new Audio(),
    demo: { active:false, ctx:null, master:null, analyser:null, nodes:[], timer:null, startedAt:0, pausedAt:0, duration:0, track:null },
    analyser: null,
    audioCtx: null,
    vizAnim: null,
  };
  state.audio.preload = 'metadata';
  // state.audio.crossOrigin not needed for local/blob files
  // ---------- Audio / Visualizer ----------
  function ensureAudioCtx() {
    if (!state.audioCtx) {
      const Ctx = window.AudioContext || window.webkitAudioContext;
      state.audioCtx = new Ctx();
    }
    if (state.audioCtx.state === 'suspended') state.audioCtx.resume().catch(()=>{});
    return state.audioCtx;
  }

  function ensureAnalyserForFileAudio() {
    const ctx = ensureAudioCtx();
    if (!state._fileSource) {
      try {
        state._fileSource = ctx.createMediaElementSource(state.audio);
      } catch (e) {
        // already created or not supported
        return null;
      }
      state._fileGain = ctx.createGain();
      state.analyser = ctx.createAnalyser();
      state.analyser.fftSize = 256;
      state._fileSource.connect(state._fileGain);
      state._fileGain.connect(state.analyser);
      state.analyser.connect(ctx.destination);
    }
    if (state._fileGain) state._fileGain.gain.value = state.volume;
    return state.analyser;
  }

  function getAnalyser() {
    if (state.demo.active && state.demo.analyser) return state.demo.analyser;
    return state.analyser;
  }

  function setVolume(v) {
    state.volume = clamp(v, 0, 1);
    state.audio.volume = state.volume;
    if (state._fileGain) state._fileGain.gain.value = state.volume;
    if (state.demo.master) state.demo.master.gain.value = state.volume * 0.6;
    $('#npVol').value = Math.round(state.volume * 100);
    $('#npVolVal').textContent = Math.round(state.volume * 100) + '%';
    $('#simpleVol').value = Math.round(state.volume * 100);
  }

  // ---------- Demo synth playback ----------
  function stopDemo() {
    if (state.demo.timer) { clearInterval(state.demo.timer); state.demo.timer = null; }
    state.demo.nodes.forEach(n => { try { n.stop && n.stop(); } catch {} try { n.disconnect && n.disconnect(); } catch {} });
    state.demo.nodes = [];
    if (state.demo.master) { try { state.demo.master.disconnect(); } catch {} state.demo.master = null; }
    state.demo.active = false;
    state.demo.track = null;
    state.demo.startedAt = 0;
    state.demo.pausedAt = 0;
  }

  function playDemoTrack(track, seekSec=0) {
    stopFileAudio();
    stopDemo();
    const ctx = ensureAudioCtx();
    const master = ctx.createGain();
    const analyser = ctx.createAnalyser();
    analyser.fftSize = 256;
    master.gain.value = state.volume * 0.6;
    master.connect(analyser);
    analyser.connect(ctx.destination);

    // Build a gentle layered pattern based on track properties
    const base = track.freq || 220;
    const scale = [1, 9/8, 5/4, 4/3, 3/2, 5/3, 15/8, 2]; // major-ish
    const notes = [0,2,4,5,7,4,2,0, 0,3,4,5,7,5,4,2]; // simple melody pattern
    const tempo = track.bpm || 90;
    const step = 60 / tempo / 2; // 8th notes
    const total = track.duration || 150;

    // pad
    const pad = ctx.createOscillator();
    const padGain = ctx.createGain();
    const padFilter = ctx.createBiquadFilter();
    pad.type = 'sine';
    pad.frequency.value = base / 2;
    padFilter.type = 'lowpass';
    padFilter.frequency.value = 1200;
    padGain.gain.value = 0.08;
    pad.connect(padFilter); padFilter.connect(padGain); padGain.connect(master);
    pad.start();

    // melody
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    const filter = ctx.createBiquadFilter();
    osc.type = track.type || 'sine';
    filter.type = 'lowpass';
    filter.frequency.value = 2200;
    gain.gain.value = 0.0001;
    osc.connect(filter); filter.connect(gain); gain.connect(master);
    osc.start();

    // slow LFO for filter movement
    const lfo = ctx.createOscillator();
    const lfoGain = ctx.createGain();
    lfo.type = 'sine';
    lfo.frequency.value = 0.12;
    lfoGain.gain.value = 500;
    lfo.connect(lfoGain); lfoGain.connect(filter.frequency);
    lfo.start();

    state.demo.active = true;
    state.demo.master = master;
    state.demo.analyser = analyser;
    state.demo.nodes = [pad, padGain, padFilter, osc, gain, filter, lfo, lfoGain];
    state.demo.track = track;
    state.demo.duration = total;
    state.demo.startedAt = ctx.currentTime - seekSec;
    state.demo.pausedAt = 0;

    let stepIndex = Math.floor(seekSec / step) % notes.length;
    const schedule = () => {
      if (!state.demo.active) return;
      const elapsed = ctx.currentTime - state.demo.startedAt;
      if (elapsed >= total) {
        handleTrackEnded();
        return;
      }
      state.currentTime = elapsed;
      state.duration = total;
      // update melody note
      const idx = Math.floor(elapsed / step) % notes.length;
      if (idx !== stepIndex) {
        stepIndex = idx;
        const deg = notes[idx];
        const freq = base * scale[deg % scale.length] * (deg >= 7 ? 2 : 1);
        osc.frequency.setTargetAtTime(freq, ctx.currentTime, 0.03);
      }
      // gentle pluck envelope per step
      const stepPos = (elapsed % step) / step;
      const env = stepPos < 0.1 ? (stepPos/0.1) : (1 - ((stepPos-0.1)/0.9) * 0.75);
      gain.gain.setTargetAtTime(0.06 + env * 0.07, ctx.currentTime, 0.04);
      syncNowPlayingUI();
    };
    schedule();
    state.demo.timer = setInterval(schedule, 200);
    state.playing = true;
    syncPlayButtons();
    startVisualizer();
  }

  function pauseDemo() {
    if (!state.demo.active) return;
    const ctx = ensureAudioCtx();
    state.demo.pausedAt = ctx.currentTime - state.demo.startedAt;
    if (state.demo.timer) { clearInterval(state.demo.timer); state.demo.timer = null; }
    if (state.demo.master) state.demo.master.gain.value = 0;
    state.playing = false;
    syncPlayButtons();
  }

  function resumeDemo() {
    if (!state.demo.active || !state.demo.track) return;
    const track = state.demo.track;
    const seek = state.demo.pausedAt || 0;
    // restart simply
    playDemoTrack(track, seek);
  }

  function seekDemo(sec) {
    if (!state.demo.active || !state.demo.track) return;
    playDemoTrack(state.demo.track, clamp(sec, 0, state.demo.duration));
  }

  function stopFileAudio() {
    state.audio.pause();
    state.audio.removeAttribute('src');
    state.audio.load();
  }
  // ---------- Playback control ----------
  function getCurrentTrack() {
    if (state.queueIndex < 0 || state.queueIndex >= state.queue.length) return null;
    return state.queue[state.queueIndex];
  }

  function playTrackAt(index) {
    if (index < 0 || index >= state.queue.length) return;
    state.queueIndex = index;
    const track = state.queue[index];
    if (!track) return;

    addToRecent(track.id);
    if (track.source === 'demo') {
      playDemoTrack(track, 0);
    } else {
      stopDemo();
      ensureAnalyserForFileAudio();
      state.audio.src = track.url;
      state.audio.currentTime = 0;
      state.audio.volume = state.volume;
      state.audio.play().then(() => {
        state.playing = true;
        syncPlayButtons();
        startVisualizer();
      }).catch(err => {
        console.warn(err);
        toast('Could not play this file. Try importing it again.');
        state.playing = false;
        syncPlayButtons();
      });
    }
    renderQueue();
    syncNowPlayingUI();
    saveState();
  }

  function playTrackById(id, makeQueueIfNeeded=true) {
    let idx = state.queue.findIndex(t => t.id === id);
    if (idx === -1 && makeQueueIfNeeded) {
      // build queue from visible library or all tracks
      const pool = getFilteredLibrary();
      const list = pool.length ? pool : state.tracks.slice();
      if (!list.find(t => t.id === id)) return;
      state.queue = list.slice();
      idx = state.queue.findIndex(t => t.id === id);
    }
    if (idx !== -1) playTrackAt(idx);
  }

  function togglePlay() {
    const track = getCurrentTrack();
    if (!track) {
      // play first available
      if (state.queue.length) { playTrackAt(0); return; }
      if (state.tracks.length) { state.queue = state.tracks.slice(); playTrackAt(0); return; }
      toast('Add some music first using "Add Music".');
      return;
    }
    if (state.playing) {
      if (track.source === 'demo') pauseDemo();
      else state.audio.pause();
      state.playing = false;
      syncPlayButtons();
    } else {
      if (track.source === 'demo') {
        if (state.demo.active && state.demo.track && state.demo.track.id === track.id) resumeDemo();
        else playDemoTrack(track, state.currentTime || 0);
      } else {
        ensureAnalyserForFileAudio();
        state.audio.play().then(()=>{ state.playing = true; syncPlayButtons(); startVisualizer(); }).catch(()=>toast('Playback could not start.'));
      }
    }
  }

  function nextTrack(auto=false) {
    if (!state.queue.length) return;
    if (state.repeat === 'one' && auto) { playTrackAt(state.queueIndex); return; }
    let next;
    if (state.shuffle) {
      if (state.queue.length === 1) next = 0;
      else {
        do { next = Math.floor(Math.random() * state.queue.length); } while (next === state.queueIndex);
      }
    } else {
      next = state.queueIndex + 1;
      if (next >= state.queue.length) {
        if (state.repeat === 'all') next = 0;
        else { stopPlayback(); toast('End of queue.'); return; }
      }
    }
    playTrackAt(next);
  }

  function prevTrack() {
    if (!state.queue.length) return;
    const t = getCurrentTrack();
    const cur = t && t.source === 'demo' ? state.currentTime : state.audio.currentTime;
    if (cur > 3) { seekTo(0); return; }
    let prev = state.queueIndex - 1;
    if (prev < 0) prev = state.repeat === 'all' ? state.queue.length - 1 : 0;
    playTrackAt(prev);
  }

  function stopPlayback() {
    stopDemo();
    state.audio.pause();
    state.playing = false;
    state.currentTime = 0;
    syncPlayButtons();
    syncNowPlayingUI();
  }

  function seekTo(sec) {
    const track = getCurrentTrack();
    if (!track) return;
    if (track.source === 'demo') seekDemo(sec);
    else { state.audio.currentTime = sec; state.currentTime = sec; syncNowPlayingUI(); }
  }

  function handleTrackEnded() {
    nextTrack(true);
  }

  // file audio events
  state.audio.addEventListener('timeupdate', () => {
    if (state.demo.active) return;
    state.currentTime = state.audio.currentTime || 0;
    state.duration = state.audio.duration || 0;
    syncNowPlayingUI();
  });
  state.audio.addEventListener('loadedmetadata', () => {
    if (state.demo.active) return;
    state.duration = state.audio.duration || 0;
    syncNowPlayingUI();
  });
  state.audio.addEventListener('ended', () => { if (!state.demo.active) handleTrackEnded(); });
  state.audio.addEventListener('play', () => { if (!state.demo.active) { state.playing = true; syncPlayButtons(); } });
  state.audio.addEventListener('pause', () => { if (!state.demo.active) { state.playing = false; syncPlayButtons(); } });
  state.audio.addEventListener('error', () => {
    if (state.demo.active) return;
    if (state.audio.src) toast('This audio file could not be played.');
  });
  // ---------- UI sync ----------
  function syncPlayButtons() {
    const label = state.playing ? '⏸' : '▶';
    $('#btnPlay').textContent = label;
    $('#heroPlay').textContent = state.playing ? '⏸ Pause' : '▶ Play something';
    $('#simplePlay').innerHTML = `<span class="simple-ic">${state.playing ? '⏸' : '▶'}</span><span>${state.playing ? 'Pause' : 'Play / Pause'}</span>`;
    $('#liveDot').classList.toggle('on', state.playing);
    $('#btnShuffle').classList.toggle('active', state.shuffle);
    $('#btnRepeat').classList.toggle('active', state.repeat !== 'off');
    $('#btnRepeat').textContent = state.repeat === 'one' ? '①' : '↻';
    const vinyl = $('.vinyl');
    if (vinyl) vinyl.classList.toggle('spinning', state.playing);
  }

  function syncNowPlayingUI() {
    const t = getCurrentTrack();
    const title = t ? t.title : 'Nothing playing yet';
    const artist = t ? (t.artist + (t.mood ? ' · ' + t.mood : '')) : 'Import music or play a demo track';
    $('#heroTrack').textContent = t ? t.title : 'Nothing playing yet';
    $('#heroArtist').textContent = t ? artist : 'Import music or play a demo track';
    $('#npTitle').textContent = t ? t.title : 'No track';
    $('#npArtist').textContent = t ? artist : 'Pick something to play';
    $('#simpleNow').textContent = t ? (t.title + ' — ' + t.artist) : 'Nothing playing';

    const dur = (t && t.source === 'demo') ? state.demo.duration : (state.audio.duration || state.duration || (t ? t.duration : 0) || 0);
    const cur = (t && t.source === 'demo') ? state.currentTime : (state.audio.currentTime || 0);
    state.duration = dur;
    $('#npCur').textContent = fmtTime(cur);
    $('#npDur').textContent = fmtTime(dur);
    const pct = dur > 0 ? clamp(cur / dur, 0, 1) : 0;
    $('#npSeek').value = Math.round(pct * 1000);
    $('#heroFill').style.width = (pct * 100) + '%';

    // hero art color
    const art = $('#heroArt');
    if (t && t.color) {
      art.style.background = `linear-gradient(135deg, ${t.color}55, ${t.color})`;
    } else {
      art.style.background = '';
    }
    const npArt = $('#npArt');
    if (t && t.color) {
      npArt.style.background = `linear-gradient(135deg, ${t.color}55, ${t.color}cc)`;
    } else {
      npArt.style.background = '';
    }
  }

  function syncStats() {
    $('#statTracks').textContent = state.tracks.length;
    $('#statNotes').textContent = state.notes.length;
    $('#statMinutes').textContent = state.focus.minutes || 0;
    $('#focusSessions').textContent = state.focus.sessions || 0;
    $('#focusMinutes').textContent = state.focus.minutes || 0;
  }
  // ---------- Rendering ----------
  function getFilteredLibrary() {
    let list = state.tracks.slice();
    if (state.filterMood) list = list.filter(t => t.mood === state.filterMood);
    const q = state.search.trim().toLowerCase();
    if (q) {
      list = list.filter(t =>
        (t.title||'').toLowerCase().includes(q) ||
        (t.artist||'').toLowerCase().includes(q) ||
        (t.mood||'').toLowerCase().includes(q) ||
        (t.lang||'').toLowerCase().includes(q)
      );
    }
    return list;
  }

  function trackRowHTML(t, opts={}) {
    const playing = getCurrentTrack() && getCurrentTrack().id === t.id;
    const fav = state.favorites.has(t.id);
    const showAdd = opts.showAddToPlaylist;
    return `
      <li class="track-row ${playing ? 'playing' : ''}" data-id="${t.id}">
        <div class="t-art">${t.source === 'demo' ? '◈' : '♫'}</div>
        <div class="t-meta">
          <div class="t-title" title="${escapeHtml(t.title)}">${escapeHtml(t.title)}</div>
          <div class="t-artist">${escapeHtml(t.artist || 'Unknown')} ${t.lang ? '· ' + escapeHtml(t.lang) : ''}</div>
        </div>
        <div class="t-mood">${escapeHtml(t.mood || '—')}</div>
        <div class="t-actions">
          <button class="icon-btn ${fav ? 'active' : ''}" data-action="fav" data-id="${t.id}" title="Favourite">${fav ? '♥' : '♡'}</button>
          ${showAdd ? `<button class="icon-btn" data-action="addpl" data-id="${t.id}" title="Add to playlist">+</button>` : ''}
          <button class="icon-btn" data-action="play" data-id="${t.id}" title="Play">▶</button>
          ${t.source === 'file' ? `<button class="icon-btn danger" data-action="remove" data-id="${t.id}" title="Remove from library">✕</button>` : ''}
        </div>
      </li>`;
  }

  function renderLibrary() {
    const list = getFilteredLibrary();
    const el = $('#libraryList');
    if (!list.length) {
      el.innerHTML = `<li class="empty">${state.tracks.length ? 'No tracks match this filter.' : 'No tracks yet. Click "Add Music" to import your own files, or try the demo tracks below.'}</li>`;
      return;
    }
    el.innerHTML = list.map(t => trackRowHTML(t, {showAddToPlaylist:true})).join('');
  }

  function renderDemoGrid() {
    const el = $('#demoGrid');
    el.innerHTML = DEMO_TRACKS.map(t => `
      <div class="demo-card" data-demo-id="${t.id}">
        <div class="demo-top">
          <div class="demo-icon" style="background:${t.color}22;color:${t.color};border:1px solid ${t.color}44">♫</div>
          <div class="demo-play">▶</div>
        </div>
        <div class="demo-title">${escapeHtml(t.title)}</div>
        <div class="demo-meta">${escapeHtml(t.mood)} · ${fmtTime(t.duration)}</div>
      </div>
    `).join('');
  }

  function renderQueue() {
    const el = $('#queueList');
    $('#queueCount').textContent = state.queue.length + ' track' + (state.queue.length === 1 ? '' : 's');
    if (!state.queue.length) { el.innerHTML = '<li class="empty">Your queue is empty.</li>'; return; }
    el.innerHTML = state.queue.map((t, i) => `
      <li class="queue-item ${i === state.queueIndex ? 'active' : ''}" data-q="${i}">
        <div class="q-art">${t.source === 'demo' ? '◈' : '♫'}</div>
        <div class="q-meta">
          <div class="q-title">${escapeHtml(t.title)}</div>
          <div class="q-sub">${escapeHtml(t.artist || '')}</div>
        </div>
        <div class="q-time">${fmtTime(t.duration || 0)}</div>
      </li>
    `).join('');
  }

  function renderRecent() {
    const el = $('#recentList');
    const items = state.recentIds.map(id => state.tracks.find(t => t.id === id)).filter(Boolean).slice(0, 6);
    if (!items.length) { el.innerHTML = '<li class="empty">No plays yet. Your history will show up here.</li>'; return; }
    el.innerHTML = items.map(t => trackRowHTML(t)).join('');
  }

  function addToRecent(id) {
    state.recentIds = [id, ...state.recentIds.filter(x => x !== id)].slice(0, 20);
    saveState();
    renderRecent();
  }
  function renderPlaylists() {
    const el = $('#playlistList');
    if (!state.playlists.length) { el.innerHTML = '<li class="empty">No playlists yet. Create one above.</li>'; return; }
    el.innerHTML = state.playlists.map(p => `
      <li class="playlist-item ${p.id === state.activePlaylistId ? 'active' : ''}" data-pl="${p.id}">
        <div>
          <div class="pl-name">${escapeHtml(p.name)}</div>
          <div class="pl-count">${p.trackIds.length} track${p.trackIds.length===1?'':'s'}</div>
        </div>
        <button class="icon-btn danger" data-action="delpl" data-pl="${p.id}" title="Delete">✕</button>
      </li>
    `).join('');
    renderActivePlaylist();
  }

  function renderActivePlaylist() {
    const p = state.playlists.find(x => x.id === state.activePlaylistId);
    const title = $('#playlistTitle');
    const meta = $('#playlistMeta');
    const list = $('#playlistTracks');
    if (!p) { title.textContent = 'Select a playlist'; meta.textContent=''; list.innerHTML = '<li class="empty">Pick a playlist to see its tracks.</li>'; return; }
    title.textContent = p.name;
    meta.textContent = p.trackIds.length + ' tracks';
    const tracks = p.trackIds.map(id => state.tracks.find(t => t.id === id)).filter(Boolean);
    if (!tracks.length) { list.innerHTML = '<li class="empty">This playlist is empty. Add songs from My Library using the + button.</li>'; return; }
    list.innerHTML = tracks.map(t => `
      <li class="track-row ${getCurrentTrack() && getCurrentTrack().id===t.id ? 'playing':''}" data-id="${t.id}">
        <div class="t-art">${t.source==='demo'?'◈':'♫'}</div>
        <div class="t-meta"><div class="t-title">${escapeHtml(t.title)}</div><div class="t-artist">${escapeHtml(t.artist||'')}</div></div>
        <div class="t-mood">${escapeHtml(t.mood||'—')}</div>
        <div class="t-actions">
          <button class="icon-btn" data-action="play" data-id="${t.id}" title="Play">▶</button>
          <button class="icon-btn danger" data-action="plremove" data-id="${t.id}" data-pl="${p.id}" title="Remove from playlist">✕</button>
        </div>
      </li>
    `).join('');
  }

  function renderNotes() {
    const q = ($('#noteSearch').value || '').trim().toLowerCase();
    let notes = state.notes.slice().sort((a,b) => (b.pinned?1:0)-(a.pinned?1:0) || b.ts-a.ts);
    if (q) notes = notes.filter(n => (n.text||'').toLowerCase().includes(q) || (n.tag||'').toLowerCase().includes(q));
    const el = $('#noteList');
    if (!notes.length) { el.innerHTML = '<li class="empty">No notes yet. Capture a thought above.</li>'; return; }
    el.innerHTML = notes.map(n => `
      <li class="note-item">
        <div class="note-top">
          <span class="note-tag">${escapeHtml(n.tag||'Note')}</span>
          <div class="note-actions">
            <button class="icon-btn ${n.pinned?'active':''}" data-action="pinNote" data-note="${n.id}" title="Pin">${n.pinned?'★':'☆'}</button>
            <button class="icon-btn danger" data-action="delNote" data-note="${n.id}" title="Delete">✕</button>
          </div>
        </div>
        <div class="note-text">${escapeHtml(n.text)}</div>
        <div class="note-meta">${escapeHtml(n.when||'')}</div>
      </li>
    `).join('');
    syncStats();
  }

  function renderTasks() {
    const el = $('#taskList');
    if (!state.tasks.length) { el.innerHTML = '<li class="empty">No tasks. Add one above.</li>'; return; }
    el.innerHTML = state.tasks.map(t => `
      <li class="task-item ${t.done?'done':''}">
        <button class="task-check ${t.done?'checked':''}" data-action="toggleTask" data-task="${t.id}"></button>
        <div class="task-text">${escapeHtml(t.text)}</div>
        <button class="icon-btn danger" data-action="delTask" data-task="${t.id}" title="Delete">✕</button>
      </li>
    `).join('');
  }

  function renderVocab() {
    const el = $('#vocabList');
    const total = state.vocab.length;
    const due = state.vocab.filter(v => (v.due||0) <= Date.now()).length;
    const mastered = state.vocab.filter(v => (v.box||0) >= 4).length;
    $('#vocabStats').textContent = `${total} words saved · ${due} due for review · ${mastered} well learned`;
    if (!total) { el.innerHTML = '<li class="empty">No words saved yet.</li>'; return; }
    el.innerHTML = state.vocab.slice().sort((a,b)=> (a.due||0)-(b.due||0)).map(v => `
      <li class="vocab-item">
        <div>
          <div class="vocab-word">${escapeHtml(v.word)}</div>
          <div class="vocab-meaning">${escapeHtml(v.meaning)}</div>
          <div class="vocab-meta">${escapeHtml(v.lang||'')} ${v.example ? '· "'+escapeHtml(v.example)+'"' : ''}</div>
        </div>
        <button class="icon-btn danger" data-action="delVocab" data-vocab="${v.id}" title="Delete">✕</button>
      </li>
    `).join('');
  }
  // ---------- Navigation / Greeting ----------
  function showPage(name) {
    $$('.page').forEach(p => p.classList.toggle('active', p.id === 'page-' + name));
    $$('.nav-item').forEach(n => n.classList.toggle('active', n.dataset.page === name));
    // stop sequencer when leaving create? keep it simple
    if (name === 'focus') renderNotes();
    if (name === 'library') renderLibrary();
    if (name === 'playlists') renderPlaylists();
    if (name === 'learn') { renderVocab(); pickFlashcard(); }
    if (name === 'home') { renderRecent(); syncStats(); }
  }

  function setGreeting() {
    const h = new Date().getHours();
    const g = h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening';
    $('#greeting').textContent = g;
  }

  // ---------- Import ----------
  function importFiles(files) {
    const arr = Array.from(files || []);
    if (!arr.length) return;
    let added = 0;
    arr.forEach(file => {
      if (!file.type.startsWith('audio/') && !file.name.match(/\.(mp3|wav|ogg|m4a|aac|flac)$/i)) return;
      const url = URL.createObjectURL(file);
      const title = file.name.replace(/\.[^.]+$/, '').replace(/[-_]+/g,' ').trim();
      const track = {
        id: uid(),
        title: title || 'Imported track',
        artist: 'My music',
        mood: guessMood(title),
        lang: 'Local',
        duration: 0,
        source: 'file',
        url,
        fileName: file.name,
      };
      // read duration
      const tmp = new Audio();
      tmp.preload = 'metadata';
      tmp.src = url;
      tmp.addEventListener('loadedmetadata', () => {
        track.duration = tmp.duration || 0;
        renderLibrary(); renderQueue(); renderRecent(); renderActivePlaylist();
      });
      state.tracks.push(track);
      added++;
    });
    if (added) {
      toast(`Added ${added} track${added===1?'':'s'} to your library.`);
      saveState();
      renderLibrary();
      renderDemoGrid();
      syncStats();
    } else {
      toast('No audio files were selected.');
    }
  }

  function guessMood(name) {
    const n = name.toLowerCase();
    if (n.match(/sleep|night|lullaby|calm|peace|soft|rain/)) return 'Calm';
    if (n.match(/focus|study|work|lofi|concentrat/)) return 'Focus';
    if (n.match(/party|dance|energy|pump|run|workout|hype/)) return 'Energetic';
    if (n.match(/happy|joy|sun|good|bright/)) return 'Happy';
    if (n.match(/sad|blue|melancholy|slow/)) return 'Calm';
    return pick(['Calm','Focus','Happy','Creative']);
  }

  function ensureDemoTracksInLibrary() {
    // Add demo tracks to library list as playable entries (not duplicated)
    DEMO_TRACKS.forEach(d => {
      if (!state.tracks.find(t => t.id === d.id)) {
        state.tracks.push({ ...d, source:'demo' });
      }
    });
  }
  // ---------- Fit the Time ----------
  function fitTheTime(minutes) {
    const targetSec = clamp(Math.round(minutes * 60), 60, 6*3600);
    const candidates = state.tracks.filter(t => (t.duration||0) >= 30 && (t.duration||0) <= targetSec + 300);
    const pool = candidates.length ? candidates : state.tracks.filter(t => (t.duration||0) > 0);
    if (!pool.length) {
      $('#fitResult').textContent = 'No tracks with known durations yet. Import some music or use the demo tracks, then try again.';
      toast('No tracks available for Fit the Time.');
      return;
    }
    // cap pool for performance
    const list = pool.slice().sort((a,b)=> (b.duration||0)-(a.duration||0)).slice(0, 200);
    // DP over seconds (scaled to 5-second units for speed)
    const scale = 5;
    const T = Math.ceil(targetSec / scale);
    const W = list.map(t => Math.max(1, Math.round((t.duration||0) / scale)));
    // dp[i] = best score sum (just use duration weight), track bit not stored fully; use parent pointers
    const best = new Int16Array(T+1).fill(-1);
    const prev = new Int16Array(T+1).fill(-1);
    const used = new Int16Array(T+1).fill(-1);
    best[0] = 0;
    for (let i=0;i<list.length;i++){
      const w = W[i];
      for (let s=T; s>=w; s--) {
        if (best[s-w] !== -1) {
          const val = best[s-w] + w;
          if (val > best[s]) { best[s]=val; prev[s]=s-w; used[s]=i; }
        }
      }
    }
    // find best s <= T closest to T
    let bestS = 0;
    for (let s=0;s<=T;s++) if (best[s] !== -1) bestS = s;
    // reconstruct
    const chosen = [];
    let cur = bestS;
    const guard = new Set();
    while (cur > 0 && used[cur] !== -1 && !guard.has(cur)) {
      guard.add(cur);
      const i = used[cur];
      chosen.push(list[i]);
      cur = prev[cur];
    }
    chosen.reverse();
    if (!chosen.length) {
      // fallback: smallest track
      const smallest = list.slice().sort((a,b)=>(a.duration||0)-(b.duration||0))[0];
      chosen.push(smallest);
    }
    const total = chosen.reduce((a,t)=>a+(t.duration||0),0);
    const diff = Math.round((targetSec - total)/60);
    const diffSec = targetSec - total;
    const sign = diffSec >= 0 ? `${Math.abs(Math.round(diffSec/60))} min ${Math.abs(diffSec%60)}s under` : `${Math.abs(Math.round(diffSec/60))} min ${Math.abs(diffSec%60)}s over`;
    state.queue = chosen.slice();
    state.queueIndex = -1;
    renderQueue();
    $('#fitResult').innerHTML = `
      <b>${chosen.length} tracks</b> · total <b>${fmtTime(total)}</b> for a ${minutes}-minute slot (${sign}).
      <br><span class="muted">Queue is ready — press play to start. You can also edit by playing from your library.</span>
    `;
    toast('Fit-the-Time queue is ready.');
    // auto start
    playTrackAt(0);
  }
  // ---------- Mood Journey ----------
  function moodReason(track, mood) {
    const reasons = [];
    if (track.mood === mood) reasons.push(`matches your ${mood.toLowerCase()} mood`);
    const moodMap = {
      Calm:['Calm','Sleep'], Relaxed:['Calm','Sleep','Happy'], Focus:['Focus','Calm'],
      Energetic:['Energetic','Happy'], Happy:['Happy','Energetic','Creative'],
      Sleep:['Sleep','Calm'], Creative:['Creative','Happy','Focus']
    };
    const ok = moodMap[mood] || [mood];
    if (track.mood && ok.includes(track.mood) && track.mood !== mood) reasons.push(`nearby vibe (${track.mood.toLowerCase()})`);
    if (track.lang && track.lang !== 'Local') reasons.push(track.lang);
    if (track.bpm) reasons.push(`${track.bpm} BPM`);
    if (!reasons.length) reasons.push('from your library');
    return reasons.join(' · ');
  }

  function buildMoodMix(mood, lang='') {
    const okMap = {
      Calm:['Calm','Sleep'], Relaxed:['Calm','Sleep','Happy'], Focus:['Focus','Calm'],
      Energetic:['Energetic','Happy'], Happy:['Happy','Energetic','Creative'],
      Sleep:['Sleep','Calm'], Creative:['Creative','Happy','Focus']
    };
    const ok = okMap[mood] || [mood];
    let list = state.tracks.filter(t => ok.includes(t.mood));
    if (lang) list = list.filter(t => (t.lang||'').toLowerCase() === lang.toLowerCase() || (lang==='Instrumental' && (t.lang||'').toLowerCase()==='instrumental'));
    if (!list.length) list = state.tracks.filter(t => !lang || (t.lang||'').toLowerCase() === lang.toLowerCase());
    if (!list.length) list = state.tracks.slice();
    // sort by closeness
    list.sort((a,b) => (a.mood===mood?0:1) - (b.mood===mood?0:1));
    const picks = list.slice(0, 12);
    const el = $('#mjList');
    if (!picks.length) {
      el.innerHTML = '<li class="empty">No tracks in your library yet. Import music or use the demo tracks.</li>';
      return [];
    }
    el.innerHTML = picks.map(t => `
      <li class="track-row ${getCurrentTrack() && getCurrentTrack().id===t.id ? 'playing':''}" data-id="${t.id}">
        <div class="t-art">${t.source==='demo'?'◈':'♫'}</div>
        <div class="t-meta">
          <div class="t-title">${escapeHtml(t.title)}</div>
          <div class="t-artist">${escapeHtml(moodReason(t, mood))}</div>
        </div>
        <div class="t-mood">${escapeHtml(t.mood||'—')}</div>
        <div class="t-actions">
          <button class="icon-btn" data-action="play" data-id="${t.id}" title="Play">▶</button>
        </div>
      </li>
    `).join('');
    $('#mjExplain').textContent = `Showing ${picks.length} track${picks.length===1?'':'s'} for "${mood}"${lang?` in ${lang}`:''}. Each pick is based on real track metadata.`;
    state.lastMood = mood;
    saveState();
    return picks;
  }
  // ---------- Focus Timer ----------
  const timer = {
    total: 25*60,
    remaining: 25*60,
    running: false,
    breakMode: false,
    breakTotal: 5*60,
    interval: null,
    focusPreset: 25,
  };

  function setTimerPreset(min) {
    timer.focusPreset = min;
    const breakMin = min >= 45 ? 10 : min >= 25 ? 5 : 3;
    timer.breakTotal = breakMin * 60;
    timer.total = min * 60;
    timer.remaining = min * 60;
    timer.breakMode = false;
    timer.running = false;
    clearInterval(timer.interval); timer.interval = null;
    updateTimerUI();
    $$('#page-focus .timer-presets .chip').forEach(c => c.classList.toggle('active', Number(c.dataset.timer)===min));
  }

  function updateTimerUI() {
    $('#timerTime').textContent = fmtTime(timer.remaining);
    const label = timer.running ? (timer.breakMode ? 'Break time — breathe' : 'Focus mode') : (timer.breakMode ? 'Break ready' : 'Ready to focus');
    $('#timerLabel').textContent = label;
    $('#timerModeLabel').textContent = timer.breakMode ? 'Break' : 'Pomodoro';
    const total = timer.breakMode ? timer.breakTotal : timer.total;
    const pct = total > 0 ? (1 - timer.remaining / total) : 0;
    const circ = 2 * Math.PI * 54;
    $('#timerRing').style.strokeDasharray = String(circ);
    $('#timerRing').style.strokeDashoffset = String(circ * (1 - pct));
  }

  function startTimer() {
    if (timer.running) return;
    timer.running = true;
    clearInterval(timer.interval);
    timer.interval = setInterval(() => {
      timer.remaining--;
      if (timer.remaining <= 0) {
        clearInterval(timer.interval); timer.interval = null;
        timer.running = false;
        if (!timer.breakMode) {
          // finished focus
          state.focus.sessions = (state.focus.sessions||0) + 1;
          state.focus.minutes = (state.focus.minutes||0) + Math.round(timer.total/60);
          saveState(); syncStats();
          toast('Focus session complete. Take a break.');
          timer.breakMode = true;
          timer.remaining = timer.breakTotal;
        } else {
          toast('Break over. Ready for another round?');
          timer.breakMode = false;
          timer.remaining = timer.total;
        }
        updateTimerUI();
        return;
      }
      updateTimerUI();
    }, 1000);
    updateTimerUI();
  }
  function pauseTimer() {
    timer.running = false;
    clearInterval(timer.interval); timer.interval = null;
    updateTimerUI();
  }
  function resetTimer() {
    timer.running = false;
    clearInterval(timer.interval); timer.interval = null;
    timer.breakMode = false;
    timer.remaining = timer.total;
    updateTimerUI();
  }

  // ---------- Breathing ----------
  const breath = {
    running: false,
    pattern: [4,4], // inhale, exhale or inhale,hold,exhale,hold
    labels: ['Breathe in', 'Breathe out'],
    phase: 0,
    phaseRemaining: 4,
    interval: null,
  };
  function setBreathPattern(str) {
    if (str === 'off') { stopBreathing(true); return; }
    const parts = str.split('-').map(Number);
    if (parts.length === 2) { breath.pattern = parts; breath.labels = ['Breathe in','Breathe out']; }
    else if (parts.length === 4) { breath.pattern = parts; breath.labels = ['Breathe in','Hold','Breathe out','Hold']; }
    breath.phase = 0;
    breath.phaseRemaining = breath.pattern[0];
    $$('#page-relax .breath-presets .chip').forEach(c => c.classList.toggle('active', c.dataset.breath === str));
  }
  function updateBreathUI() {
    $('#sceneOverlayText').textContent = breath.running ? `${breath.labels[breath.phase]}... ${breath.phaseRemaining}` : 'Breathe in...';
    $('#btnBreathToggle').textContent = breath.running ? 'Pause breathing' : 'Start breathing';
  }
  function startBreathing() {
    if (breath.running) { stopBreathing(false); return; }
    if (breath.pattern.length === 0) setBreathPattern('4-4');
    breath.running = true;
    breath.phase = 0;
    breath.phaseRemaining = breath.pattern[0];
    clearInterval(breath.interval);
    updateBreathUI();
    breath.interval = setInterval(() => {
      breath.phaseRemaining--;
      if (breath.phaseRemaining <= 0) {
        breath.phase = (breath.phase + 1) % breath.pattern.length;
        breath.phaseRemaining = breath.pattern[breath.phase];
      }
      updateBreathUI();
    }, 1000);
  }
  function stopBreathing(resetLabel) {
    breath.running = false;
    clearInterval(breath.interval); breath.interval = null;
    if (resetLabel) $('#sceneOverlayText').textContent = 'A calm space for you';
    updateBreathUI();
  }
  // ---------- Wind-down ----------
  const winddown = { endAt: null, interval: null, totalMs: 0 };
  function setWinddown(minutes) {
    clearInterval(winddown.interval); winddown.interval = null;
    if (!minutes || minutes <= 0) {
      winddown.endAt = null; winddown.totalMs = 0;
      $('#winddownStatus').textContent = 'No wind-down timer set.';
      $$('#page-relax .winddown-row .chip').forEach(c => c.classList.toggle('active', c.dataset.wind==='0'));
      return;
    }
    winddown.totalMs = minutes * 60 * 1000;
    winddown.endAt = Date.now() + winddown.totalMs;
    $$('#page-relax .winddown-row .chip').forEach(c => c.classList.toggle('active', Number(c.dataset.wind)===minutes));
    tickWinddown();
    winddown.interval = setInterval(tickWinddown, 1000);
    toast(`Wind-down set for ${minutes} minutes.`);
  }
  function tickWinddown() {
    if (!winddown.endAt) return;
    const left = winddown.endAt - Date.now();
    if (left <= 0) {
      clearInterval(winddown.interval); winddown.interval = null;
      winddown.endAt = null;
      $('#winddownStatus').textContent = 'Wind-down complete. Music paused gently.';
      // gentle fade
      const startVol = state.volume;
      let steps = 10;
      const iv = setInterval(() => {
        steps--;
        setVolume(Math.max(0, startVol * (steps/10)));
        if (steps <= 0) { clearInterval(iv); if (state.playing) togglePlay(); setVolume(startVol || 0.6); }
      }, 300);
      return;
    }
    const m = Math.floor(left/60000);
    const s = Math.floor((left%60000)/1000);
    $('#winddownStatus').textContent = `Winding down in ${m}:${String(s).padStart(2,'0')} — music will fade and pause.`;
    // start fading in last 20s
    if (left < 20000 && state.playing) {
      const factor = Math.max(0.1, left/20000);
      if (state._fileGain) state._fileGain.gain.value = state.volume * factor;
      if (state.demo.master) state.demo.master.gain.value = state.volume * 0.6 * factor;
    }
  }

  // ---------- Eye rest ----------
  let eyeTimer = null;
  function startEyeRest() {
    clearInterval(eyeTimer);
    let left = 20;
    $('#eyeStatus').textContent = `Rest your eyes... ${left}s`;
    eyeTimer = setInterval(() => {
      left--;
      if (left <= 0) { clearInterval(eyeTimer); eyeTimer=null; $('#eyeStatus').textContent = 'Nice. Blink a few times and relax your shoulders.'; return; }
      $('#eyeStatus').textContent = `Rest your eyes... ${left}s`;
    }, 1000);
  }

  // ---------- Visualizer ----------
  function startVisualizer() {
    if (state.vizAnim) return;
    const canvas = $('#vizCanvas');
    const ctx2 = canvas.getContext('2d');
    const heroCanvas = null; // we draw only on right panel
    const draw = () => {
      state.vizAnim = requestAnimationFrame(draw);
      const w = canvas.width, h = canvas.height;
      ctx2.clearRect(0,0,w,h);
      // background glow
      const t = getCurrentTrack();
      const g = ctx2.createLinearGradient(0,0,w,h);
      const base = (t && t.color) ? t.color : '#7c5cff';
      g.addColorStop(0, base + 'cc');
      g.addColorStop(1, '#1a1438cc');
      ctx2.fillStyle = g;
      ctx2.fillRect(0,0,w,h);

      const analyser = getAnalyser();
      if (analyser && state.playing) {
        const buf = new Uint8Array(analyser.frequencyBinCount);
        analyser.getByteFrequencyData(buf);
        const bars = 48;
        const step = Math.floor(buf.length / bars);
        const bw = w / bars;
        for (let i=0;i<bars;i++) {
          const v = buf[i*step] / 255;
          const bh = Math.max(4, v * (h*0.75));
          const x = i*bw;
          const y = h - bh - 10;
          const grad = ctx2.createLinearGradient(0,y,0,h);
          grad.addColorStop(0,'rgba(255,255,255,0.95)');
          grad.addColorStop(1, base);
          ctx2.fillStyle = grad;
          roundRect(ctx2, x+2, y, bw-4, bh, 4);
          ctx2.fill();
        }
      } else {
        // idle waveform
        const mid = h/2;
        ctx2.beginPath();
        for (let x=0;x<w;x++) {
          const y = mid + Math.sin((x/28) + performance.now()/700) * 14 + Math.sin((x/9))*4;
          if (x===0) ctx2.moveTo(x,y); else ctx2.lineTo(x,y);
        }
        ctx2.strokeStyle = 'rgba(255,255,255,0.45)';
        ctx2.lineWidth = 2;
        ctx2.stroke();
      }
      // subtle overlay
      ctx2.fillStyle = 'rgba(10,8,18,0.12)';
      ctx2.fillRect(0,0,w,h);
    };
    draw();
  }
  function roundRect(ctx,x,y,w,h,r){
    ctx.beginPath();
    ctx.moveTo(x+r,y); ctx.arcTo(x+w,y,x+w,y+h,r); ctx.arcTo(x+w,y+h,x,y+h,r); ctx.arcTo(x,y+h,x,y,r); ctx.arcTo(x,y,x+w,y,r);
    ctx.closePath();
  }
  // ---------- Ambient scene ----------
  const scene = { name:'aurora', anim:null, t:0 };
  function startScene() {
    if (scene.anim) return;
    const canvas = $('#sceneCanvas');
    const ctx = canvas.getContext('2d');
    const resize = () => {
      const r = canvas.getBoundingClientRect();
      const dpr = window.devicePixelRatio || 1;
      canvas.width = Math.floor(r.width * dpr);
      canvas.height = Math.floor(r.height * dpr);
      ctx.setTransform(dpr,0,0,dpr,0,0);
    };
    resize();
    window.addEventListener('resize', resize);
    const stars = Array.from({length: 120}, () => ({x:Math.random(), y:Math.random()*0.8, r:Math.random()*1.8+0.2, a:Math.random()}));
    const drops = Array.from({length: 140}, () => ({x:Math.random(), y:Math.random(), l:Math.random()*18+10, s:Math.random()*2+2}));
    const particles = Array.from({length: 50}, () => ({x:Math.random(), y:Math.random(), r:Math.random()*2+0.5, vx:(Math.random()-0.5)*0.2}));
    const draw = () => {
      scene.anim = requestAnimationFrame(draw);
      scene.t += 0.008;
      const w = canvas.getBoundingClientRect().width;
      const h = canvas.getBoundingClientRect().height;
      ctx.clearRect(0,0,w,h);

      // base
      const bg = ctx.createLinearGradient(0,0,0,h);
      if (scene.name === 'aurora') { bg.addColorStop(0,'#0a0820'); bg.addColorStop(1,'#140f2e'); }
      else if (scene.name === 'rain') { bg.addColorStop(0,'#0a101a'); bg.addColorStop(1,'#141c28'); }
      else if (scene.name === 'ocean') { bg.addColorStop(0,'#071426'); bg.addColorStop(1,'#0f2340'); }
      else { bg.addColorStop(0,'#05040f'); bg.addColorStop(1,'#15102a'); }
      ctx.fillStyle = bg; ctx.fillRect(0,0,w,h);

      if (scene.name === 'aurora') {
        for (let i=0;i<4;i++) {
          ctx.beginPath();
          const yBase = h*0.25 + i*30;
          for (let x=0;x<=w;x+=10) {
            const y = yBase + Math.sin(x*0.008 + scene.t + i)*40 + Math.sin(x*0.02 + scene.t*0.6)*18;
            if (x===0) ctx.moveTo(x,y); else ctx.lineTo(x,y);
          }
          ctx.strokeStyle = `hsla(${260 + i*25}, 80%, 70%, ${0.18 - i*0.02})`;
          ctx.lineWidth = 28 - i*4;
          ctx.lineCap = 'round';
          ctx.stroke();
        }
        // glow
        const glow = ctx.createRadialGradient(w*0.6,h*0.3,20,w*0.6,h*0.3,w*0.5);
        glow.addColorStop(0,'rgba(167,139,250,0.25)'); glow.addColorStop(1,'rgba(167,139,250,0)');
        ctx.fillStyle = glow; ctx.fillRect(0,0,w,h);
      } else if (scene.name === 'rain') {
        ctx.strokeStyle = 'rgba(160,190,255,0.25)';
        ctx.lineWidth = 1;
        drops.forEach(d => {
          d.y += d.s * 0.0035;
          d.x += 0.0003;
          if (d.y > 1.1) { d.y = -0.1; d.x = Math.random(); }
          const x = d.x * w, y = d.y * h;
          ctx.beginPath(); ctx.moveTo(x,y); ctx.lineTo(x+1, y+d.l); ctx.stroke();
        });
        // mist
        const mist = ctx.createLinearGradient(0,h*0.6,0,h);
        mist.addColorStop(0,'rgba(120,150,200,0)'); mist.addColorStop(1,'rgba(120,150,200,0.10)');
        ctx.fillStyle = mist; ctx.fillRect(0,h*0.6,w,h*0.4);
      } else if (scene.name === 'ocean') {
        for (let i=0;i<5;i++) {
          ctx.beginPath();
          const baseY = h*0.45 + i*28;
          for (let x=0;x<=w;x+=8) {
            const y = baseY + Math.sin(x*0.01 + scene.t*0.8 + i)*18 + Math.sin(x*0.02 - scene.t*0.4)*8;
            if (x===0) ctx.moveTo(x,y); else ctx.lineTo(x,y);
          }
          ctx.lineTo(w,h); ctx.lineTo(0,h); ctx.closePath();
          ctx.fillStyle = `rgba(${40+i*10}, ${120+i*15}, ${200-i*10}, ${0.10 + i*0.04})`;
          ctx.fill();
        }
        // moon
        ctx.beginPath(); ctx.arc(w*0.78, h*0.22, 28, 0, Math.PI*2);
        ctx.fillStyle = 'rgba(255,245,220,0.85)'; ctx.fill();
      } else { // stars
        stars.forEach(s => {
          const tw = 0.5 + (Math.sin(scene.t*2 + s.a*10)+1)/2*0.5;
          ctx.beginPath(); ctx.arc(s.x*w, s.y*h, s.r, 0, Math.PI*2);
          ctx.fillStyle = `rgba(255,255,255,${0.25 + tw*0.6})`; ctx.fill();
        });
        // shooting star
        const sx = ((scene.t*40) % (w+200)) - 100;
        const sy = h*0.15 + Math.sin(scene.t)*20;
        const sg = ctx.createLinearGradient(sx,sy,sx+120,sy+30);
        sg.addColorStop(0,'rgba(255,255,255,0)'); sg.addColorStop(1,'rgba(200,180,255,0.8)');
        ctx.strokeStyle = sg; ctx.lineWidth = 2;
        ctx.beginPath(); ctx.moveTo(sx,sy); ctx.lineTo(sx+120,sy+30); ctx.stroke();
        // horizon glow
        const hg = ctx.createRadialGradient(w*0.5,h*0.95,10,w*0.5,h*0.95,w*0.6);
        hg.addColorStop(0,'rgba(167,139,250,0.22)'); hg.addColorStop(1,'rgba(167,139,250,0)');
        ctx.fillStyle = hg; ctx.fillRect(0,0,w,h);
      }

      // floating particles
      particles.forEach(p => {
        p.x += p.vx * 0.001;
        p.y += Math.sin(scene.t + p.x*10) * 0.0003;
        if (p.x < 0) p.x = 1; if (p.x > 1) p.x = 0;
        ctx.beginPath(); ctx.arc(p.x*w, p.y*h, p.r, 0, Math.PI*2);
        ctx.fillStyle = 'rgba(255,255,255,0.12)'; ctx.fill();
      });
    };
    draw();
  }
  // ---------- Flashcards ----------
  let currentCard = null;
  let cardFlipped = false;
  function pickFlashcard() {
    if (!state.vocab.length) { currentCard = null; renderCard(); return; }
    const due = state.vocab.filter(v => (v.due||0) <= Date.now()).sort((a,b)=>(a.due||0)-(b.due||0));
    const pool = due.length ? due : state.vocab.slice().sort((a,b)=>(a.due||0)-(b.due||0));
    currentCard = pool[0];
    cardFlipped = false;
    renderCard();
  }
  function renderCard() {
    if (!currentCard) {
      $('#fcLang').textContent = 'Add a word to start';
      $('#fcWord').textContent = 'Your word will appear here';
      $('#fcMeaning').textContent = 'Meaning hidden — flip to reveal.';
      $('#fcExample').textContent = '';
      $('#reviewStatus').textContent = 'Review uses your own answers to schedule practice.';
      return;
    }
    $('#fcLang').textContent = currentCard.lang || 'Word';
    $('#fcWord').textContent = currentCard.word;
    $('#fcMeaning').textContent = cardFlipped ? (currentCard.meaning || '(no meaning)') : 'Meaning hidden — flip to reveal.';
    $('#fcExample').textContent = cardFlipped && currentCard.example ? `"${currentCard.example}"` : '';
    const dueCount = state.vocab.filter(v => (v.due||0) <= Date.now()).length;
    $('#reviewStatus').textContent = dueCount > 0 ? `${dueCount} word(s) due for review.` : 'All caught up for now. Nice work.';
  }
  function reviewCard(knew) {
    if (!currentCard) return;
    const v = state.vocab.find(x => x.id === currentCard.id);
    if (!v) return;
    if (knew) { v.box = Math.min(5, (v.box||0) + 1); }
    else { v.box = Math.max(0, (v.box||0) - 1); }
    const gaps = [1, 10, 60*24, 60*24*3, 60*24*7, 60*24*14]; // minutes
    const min = gaps[v.box] || 1;
    v.due = Date.now() + min * 60 * 1000;
    v.last = Date.now();
    saveState();
    renderVocab();
    // next
    const others = state.vocab.filter(x => x.id !== v.id);
    const due = others.filter(x => (x.due||0) <= Date.now());
    currentCard = (due[0] || others[0] || v);
    cardFlipped = false;
    renderCard();
    toast(knew ? 'Marked as known. See you later!' : 'Marked for practice. We’ll show it again soon.');
  }

  // ---------- Sequencer ----------
  const seq = {
    rows: [
      { name:'C5', freq:523.25 },
      { name:'A4', freq:440.00 },
      { name:'G4', freq:392.00 },
      { name:'E4', freq:329.63 },
      { name:'D4', freq:293.66 },
      { name:'C4', freq:261.63 },
      { name:'A3', freq:220.00 },
      { name:'G3', freq:196.00 },
    ],
    steps: 16,
    grid: [], // [row][step] bool
    playing: false,
    timer: null,
    stepIndex: 0,
  };
  function initSeq() {
    seq.grid = seq.rows.map(() => Array(seq.steps).fill(false));
    // default pattern
    [ [5,0],[5,4],[5,8],[5,12],[3,2],[3,6],[3,10],[3,14],[1,4],[1,12],[0,7],[0,15] ].forEach(([r,c])=>{ if(seq.grid[r]) seq.grid[r][c]=true; });
    renderSeq();
  }
  function renderSeq() {
    const el = $('#sequencer');
    el.innerHTML = seq.rows.map((row, r) => `
      <div class="seq-row">
        <div class="seq-label">${row.name}</div>
        <div class="seq-cells">
          ${Array.from({length:seq.steps}).map((_,c)=>`<button class="seq-cell ${seq.grid[r][c]?'on':''}" data-r="${r}" data-c="${c}" aria-label="${row.name} step ${c+1}"></button>`).join('')}
        </div>
      </div>
    `).join('');
  }
  function playSeq() {
    if (seq.playing) return;
    ensureAudioCtx();
    seq.playing = true;
    seq.stepIndex = 0;
    const tick = () => {
      if (!seq.playing) return;
      const bpm = Number($('#seqTempo').value) || 100;
      const interval = (60 / bpm) / 4 * 1000; // 16th notes
      // highlight
      $$('.seq-cell', $('#sequencer')).forEach(cell => {
        cell.classList.toggle('playing-col', Number(cell.dataset.c) === seq.stepIndex);
      });
      // play notes
      seq.rows.forEach((row, r) => {
        if (seq.grid[r][seq.stepIndex]) beep(row.freq, 0.18);
      });
      seq.stepIndex = (seq.stepIndex + 1) % seq.steps;
      seq.timer = setTimeout(tick, interval);
    };
    tick();
    $('#seqStatus').textContent = 'Playing your loop. Click pads to change it live.';
  }
  function stopSeq() {
    seq.playing = false;
    clearTimeout(seq.timer); seq.timer = null;
    $$('.seq-cell', $('#sequencer')).forEach(cell => cell.classList.remove('playing-col'));
    $('#seqStatus').textContent = 'Stopped.';
  }
  function beep(freq, dur=0.15) {
    const ctx = ensureAudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.value = freq;
    gain.gain.setValueAtTime(0.0001, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.25, ctx.currentTime + 0.01);
    gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + dur);
    osc.connect(gain); gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + dur + 0.02);
  }
  // ---------- Events / wiring ----------
  function wire() {
    // nav
    $$('.nav-item').forEach(btn => btn.addEventListener('click', () => showPage(btn.dataset.page)));
    $$('[data-goto]').forEach(btn => btn.addEventListener('click', () => showPage(btn.dataset.goto)));

    // import
    $('#btnImport').addEventListener('click', () => $('#fileInput').click());
    $('#btnImport2').addEventListener('click', () => $('#fileInput').click());
    $('#fileInput').addEventListener('change', (e) => { importFiles(e.target.files); e.target.value=''; });

    // hero
    $('#heroPlay').addEventListener('click', togglePlay);
    $('#heroFocus').addEventListener('click', () => { showPage('focus'); startTimer(); });

    // player
    $('#btnPlay').addEventListener('click', togglePlay);
    $('#btnNext').addEventListener('click', () => nextTrack(false));
    $('#btnPrev').addEventListener('click', prevTrack);
    $('#btnShuffle').addEventListener('click', () => { state.shuffle = !state.shuffle; syncPlayButtons(); toast(state.shuffle?'Shuffle on':'Shuffle off'); });
    $('#btnRepeat').addEventListener('click', () => { state.repeat = state.repeat==='off'?'all':state.repeat==='all'?'one':'off'; syncPlayButtons(); toast('Repeat: ' + state.repeat); });
    $('#npSeek').addEventListener('input', (e) => {
      const t = getCurrentTrack(); if (!t) return;
      const dur = (t.source==='demo') ? state.demo.duration : (state.audio.duration||0);
      if (dur>0) seekTo((Number(e.target.value)/1000) * dur);
    });
    $('#npVol').addEventListener('input', (e) => setVolume(Number(e.target.value)/100));

    // global search
    $('#globalSearch').addEventListener('input', (e) => {
      state.search = e.target.value;
      const q = state.search.trim().toLowerCase();
      // if searching notes, also filter notes
      if ($('#page-library').classList.contains('active')) renderLibrary();
      else if (q) { showPage('library'); renderLibrary(); }
    });
    $('#filterMood').addEventListener('change', (e) => { state.filterMood = e.target.value; renderLibrary(); });

    // library actions
    $('#libraryList').addEventListener('click', onTrackListClick);
    $('#recentList').addEventListener('click', onTrackListClick);
    $('#playlistTracks').addEventListener('click', onTrackListClick);
    $('#mjList').addEventListener('click', onTrackListClick);
    $('#demoGrid').addEventListener('click', (e) => {
      const card = e.target.closest('[data-demo-id]');
      if (!card) return;
      const id = card.dataset.demoId;
      playTrackById(id, true);
    });
    // queue click
    $('#queueList').addEventListener('click', (e) => {
      const item = e.target.closest('[data-q]');
      if (!item) return;
      playTrackAt(Number(item.dataset.q));
    });

    // mood cards (home)
    $$('#page-home .mood-card').forEach(card => card.addEventListener('click', () => {
      const mood = card.dataset.mood;
      state.lastMood = mood; saveState();
      const picks = buildMoodMix(mood, '');
      if (picks.length) { state.queue = picks.slice(); state.queueIndex = -1; renderQueue(); playTrackAt(0); toast(`${mood} mix ready.`); }
      showPage('mood');
      // sync chip
      $$('#mjMoods .chip').forEach(c => c.classList.toggle('active', c.dataset.mood === mood));
    }));

    // mood journey controls
    $$('#mjMoods .chip').forEach(chip => chip.addEventListener('click', () => {
      $$('#mjMoods .chip').forEach(c=>c.classList.remove('active'));
      chip.classList.add('active');
    }));
    $('#btnMoodMix').addEventListener('click', () => {
      const active = $('#mjMoods .chip.active');
      const mood = active ? active.dataset.mood : 'Calm';
      const lang = $('#mjLang').value;
      const picks = buildMoodMix(mood, lang);
      if (picks.length) { state.queue = picks.slice(); state.queueIndex = -1; renderQueue(); }
    });

    // fit the time
    $('#btnFit').addEventListener('click', () => fitTheTime(Number($('#fitMinutes').value || 17)));
    $$('.fit-presets .chip').forEach(c => c.addEventListener('click', () => { $('#fitMinutes').value = c.dataset.fit; fitTheTime(Number(c.dataset.fit)); }));

    // playlists
    $('#btnCreatePlaylist').addEventListener('click', () => {
      const name = $('#newPlaylistName').value.trim();
      if (!name) { toast('Give your playlist a name.'); return; }
      const p = { id: uid(), name, trackIds: [] };
      state.playlists.push(p);
      state.activePlaylistId = p.id;
      $('#newPlaylistName').value = '';
      saveState(); renderPlaylists();
      toast('Playlist created.');
    });
    $('#playlistList').addEventListener('click', (e) => {
      const del = e.target.closest('[data-action="delpl"]');
      if (del) {
        e.stopPropagation();
        const id = del.dataset.pl;
        state.playlists = state.playlists.filter(p => p.id !== id);
        if (state.activePlaylistId === id) state.activePlaylistId = state.playlists[0]?.id || null;
        saveState(); renderPlaylists();
        return;
      }
      const item = e.target.closest('[data-pl]');
      if (item) { state.activePlaylistId = item.dataset.pl; renderPlaylists(); }
    });

    // notes
    $('#btnAddNote').addEventListener('click', addNoteFromInput);
    $('#noteInput').addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); addNoteFromInput(); } });
    $('#noteSearch').addEventListener('input', renderNotes);
    $('#noteList').addEventListener('click', (e) => {
      const pin = e.target.closest('[data-action="pinNote"]');
      const del = e.target.closest('[data-action="delNote"]');
      if (pin) { const n = state.notes.find(x=>x.id===pin.dataset.note); if(n){n.pinned=!n.pinned; saveState(); renderNotes();} }
      if (del) { state.notes = state.notes.filter(x=>x.id!==del.dataset.note); saveState(); renderNotes(); }
    });
    $('#btnExportNotes').addEventListener('click', exportNotes);

    // quick note
    $('#quickNote').value = state.quickNote || '';
    $('#btnSaveQuickNote').addEventListener('click', () => {
      state.quickNote = $('#quickNote').value;
      saveState();
      $('#quickNoteStatus').textContent = 'Saved ' + new Date().toLocaleTimeString([], {hour:'2-digit', minute:'2-digit'});
      toast('Quick note saved.');
    });
    $('#quickNote').addEventListener('input', () => {
      state.quickNote = $('#quickNote').value;
      // debounce save
      clearTimeout(wire._qn);
      wire._qn = setTimeout(()=>{ saveState(); $('#quickNoteStatus').textContent = 'Saved locally'; }, 600);
    });

    // tasks
    $('#btnAddTask').addEventListener('click', addTaskFromInput);
    $('#taskInput').addEventListener('keydown', (e) => { if (e.key==='Enter') { e.preventDefault(); addTaskFromInput(); } });
    $('#taskList').addEventListener('click', (e) => {
      const tog = e.target.closest('[data-action="toggleTask"]');
      const del = e.target.closest('[data-action="delTask"]');
      if (tog) { const t = state.tasks.find(x=>x.id===tog.dataset.task); if(t){t.done=!t.done; saveState(); renderTasks();} }
      if (del) { state.tasks = state.tasks.filter(x=>x.id!==del.dataset.task); saveState(); renderTasks(); }
    });
    $('#btnClearDone').addEventListener('click', () => { state.tasks = state.tasks.filter(t=>!t.done); saveState(); renderTasks(); });

    // timer
    $('#timerStart').addEventListener('click', startTimer);
    $('#timerPause').addEventListener('click', pauseTimer);
    $('#timerReset').addEventListener('click', resetTimer);
    $$('#page-focus .timer-presets .chip').forEach(c => c.addEventListener('click', () => setTimerPreset(Number(c.dataset.timer))));

    // relax
    $$('#page-relax .breath-presets .chip').forEach(c => c.addEventListener('click', () => setBreathPattern(c.dataset.breath)));
    $('#btnBreathToggle').addEventListener('click', startBreathing);
    $$('#page-relax .winddown-row .chip').forEach(c => c.addEventListener('click', () => setWinddown(Number(c.dataset.wind))));
    $('#btnEyeRest').addEventListener('click', startEyeRest);
    $('#sceneSelect').addEventListener('change', (e) => { scene.name = e.target.value; $('#sceneLabel').textContent = e.target.options[e.target.selectedIndex].text; });

    // learn
    $('#btnAddVocab').addEventListener('click', addVocab);
    $('#btnFlip').addEventListener('click', () => { cardFlipped = !cardFlipped; renderCard(); });
    $('#btnKnew').addEventListener('click', () => reviewCard(true));
    $('#btnMissed').addEventListener('click', () => reviewCard(false));

    // sequencer
    $('#sequencer').addEventListener('click', (e) => {
      const cell = e.target.closest('.seq-cell'); if (!cell) return;
      const r = Number(cell.dataset.r), c = Number(cell.dataset.c);
      seq.grid[r][c] = !seq.grid[r][c];
      cell.classList.toggle('on', seq.grid[r][c]);
    });
    $('#btnSeqPlay').addEventListener('click', playSeq);
    $('#btnSeqStop').addEventListener('click', stopSeq);
    $('#btnSeqClear').addEventListener('click', () => { seq.grid.forEach(row => row.fill(false)); renderSeq(); });
    $('#seqTempo').addEventListener('input', (e) => { $('#seqTempoVal').textContent = e.target.value + ' BPM'; });

    // settings
    $$('#accentSwatches .swatch').forEach(sw => sw.addEventListener('click', () => {
      $$('#accentSwatches .swatch').forEach(s=>s.classList.remove('active'));
      sw.classList.add('active');
      applyAccent(sw.dataset.accent);
    }));
    $('#toggleMotion').addEventListener('change', (e) => {
      state.settings.reducedMotion = e.target.checked;
      document.body.classList.toggle('reduced-motion', e.target.checked);
      saveState();
    });
    $('#fontSize').addEventListener('change', (e) => {
      state.settings.fontSize = e.target.value;
      document.documentElement.style.fontSize = (16 * (Number(e.target.value)/100)) + 'px';
      saveState();
    });
    $('#btnExportData').addEventListener('click', exportData);
    $('#btnResetData').addEventListener('click', resetData);

    // simple mode
    $('#btnSimpleMode').addEventListener('click', () => $('#simpleMode').classList.add('show'));
    $('#btnExitSimple').addEventListener('click', () => $('#simpleMode').classList.remove('show'));
    $('#simplePlay').addEventListener('click', togglePlay);
    $('#simpleNext').addEventListener('click', () => nextTrack(false));
    $('#simpleFav').addEventListener('click', () => {
      const favs = state.tracks.filter(t => state.favorites.has(t.id));
      if (!favs.length) { toast('No favourites yet. Tap the heart on songs you love.'); return; }
      state.queue = favs; state.queueIndex = -1; renderQueue(); playTrackAt(0);
    });
    $('#simpleLibrary').addEventListener('click', () => { $('#simpleMode').classList.remove('show'); showPage('library'); });
    $('#simpleRelax').addEventListener('click', () => { $('#simpleMode').classList.remove('show'); showPage('relax'); });
    $('#simpleVol').addEventListener('input', (e) => setVolume(Number(e.target.value)/100));

    // keyboard
    document.addEventListener('keydown', (e) => {
      if (e.target.matches('input,textarea,select')) return;
      if (e.code === 'Space') { e.preventDefault(); togglePlay(); }
      if (e.key === 'ArrowRight' && !e.ctrlKey) seekTo((getCurrentTrack()?.source==='demo'?state.currentTime:state.audio.currentTime) + 5);
      if (e.key === 'ArrowLeft' && !e.ctrlKey) seekTo((getCurrentTrack()?.source==='demo'?state.currentTime:state.audio.currentTime) - 5);
      if (e.ctrlKey && e.key === 'ArrowRight') nextTrack(false);
      if (e.ctrlKey && e.key === 'ArrowLeft') prevTrack();
    });
  }
  function onTrackListClick(e) {
    const fav = e.target.closest('[data-action="fav"]');
    const play = e.target.closest('[data-action="play"]');
    const remove = e.target.closest('[data-action="remove"]');
    const addpl = e.target.closest('[data-action="addpl"]');
    const plremove = e.target.closest('[data-action="plremove"]');
    if (fav) {
      const id = fav.dataset.id;
      if (state.favorites.has(id)) state.favorites.delete(id); else state.favorites.add(id);
      // sync favorites playlist
      const favPl = state.playlists.find(p => p.name.toLowerCase() === 'favourites');
      if (favPl) favPl.trackIds = Array.from(state.favorites);
      saveState(); renderLibrary(); renderRecent(); renderActivePlaylist();
      return;
    }
    if (addpl) {
      const id = addpl.dataset.id;
      let p = state.playlists.find(x => x.id === state.activePlaylistId) || state.playlists[0];
      if (!p) { p = {id:uid(), name:'My Playlist', trackIds:[]}; state.playlists.push(p); state.activePlaylistId=p.id; }
      if (!p.trackIds.includes(id)) { p.trackIds.push(id); toast(`Added to "${p.name}".`); }
      else toast(`Already in "${p.name}".`);
      saveState(); renderPlaylists();
      return;
    }
    if (plremove) {
      const p = state.playlists.find(x => x.id === plremove.dataset.pl);
      if (p) { p.trackIds = p.trackIds.filter(x => x !== plremove.dataset.id); saveState(); renderPlaylists(); }
      return;
    }
    if (remove) {
      const id = remove.dataset.id;
      const t = state.tracks.find(x=>x.id===id);
      if (t && t.source === 'file') {
        if (t.url) try { URL.revokeObjectURL(t.url); } catch {}
        state.tracks = state.tracks.filter(x=>x.id!==id);
        state.queue = state.queue.filter(x=>x.id!==id);
        state.playlists.forEach(p => p.trackIds = p.trackIds.filter(x=>x!==id));
        state.recentIds = state.recentIds.filter(x=>x!==id);
        saveState(); renderLibrary(); renderQueue(); renderRecent(); renderPlaylists(); syncStats();
        toast('Removed from library.');
      }
      return;
    }
    if (play) { playTrackById(play.dataset.id, true); return; }
    // row click
    const row = e.target.closest('.track-row[data-id]');
    if (row) playTrackById(row.dataset.id, true);
  }

  function addNoteFromInput() {
    const text = $('#noteInput').value.trim();
    if (!text) return;
    const t = getCurrentTrack();
    state.notes.unshift({
      id: uid(),
      text,
      tag: $('#noteTag').value,
      ts: Date.now(),
      when: nowStr() + (t ? ` · ${t.title}` : ''),
      pinned: false,
    });
    $('#noteInput').value = '';
    saveState(); renderNotes(); syncStats();
    toast('Note saved.');
  }

  function addTaskFromInput() {
    const text = $('#taskInput').value.trim();
    if (!text) return;
    state.tasks.unshift({ id: uid(), text, done:false, ts: Date.now() });
    $('#taskInput').value='';
    saveState(); renderTasks();
  }

  function addVocab() {
    const word = $('#vocabWord').value.trim();
    const meaning = $('#vocabMeaning').value.trim();
    if (!word || !meaning) { toast('Add a word and its meaning.'); return; }
    state.vocab.unshift({
      id: uid(),
      word,
      meaning,
      example: $('#vocabExample').value.trim(),
      lang: $('#vocabLang').value,
      box: 0,
      due: Date.now(),
      created: Date.now(),
    });
    $('#vocabWord').value=''; $('#vocabMeaning').value=''; $('#vocabExample').value='';
    saveState(); renderVocab(); pickFlashcard();
    toast('Word saved to your vocabulary.');
  }

  function exportNotes() {
    if (!state.notes.length) { toast('No notes to export.'); return; }
    const lines = ['# AURA Notes', '', ...state.notes.map(n => `## ${n.tag} — ${n.when}\n${n.text}\n`)];
    downloadBlob(new Blob([lines.join('\n')], {type:'text/markdown'}), 'aura-notes.md');
    toast('Notes exported.');
  }

  function exportData() {
    const data = {
      exportedAt: new Date().toISOString(),
      app: 'AURA',
      settings: state.settings,
      notes: state.notes,
      tasks: state.tasks,
      vocab: state.vocab,
      playlists: state.playlists,
      favorites: Array.from(state.favorites),
      focus: state.focus,
    };
    downloadBlob(new Blob([JSON.stringify(data, null, 2)], {type:'application/json'}), 'aura-data.json');
    toast('Data exported.');
  }

  function resetData() {
    if (!confirm('Reset all AURA local data (notes, tasks, vocabulary, playlists, settings)? This cannot be undone.')) return;
    localStorage.removeItem(STORE_KEY);
    location.reload();
  }

  function downloadBlob(blob, filename) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 500);
  }

  function applyAccent(color) {
    state.settings.accent = color;
    document.documentElement.style.setProperty('--accent', color);
    // derive a slightly darker accent2
    document.documentElement.style.setProperty('--accent2', color);
    document.documentElement.style.setProperty('--accent-glow', color + '55');
    saveState();
  }
  // ---------- Init ----------
  function init() {
    setGreeting();
    ensureDemoTracksInLibrary();

    // restore favorites playlist sync
    const favPl = state.playlists.find(p => p.name.toLowerCase() === 'favourites');
    if (favPl) favPl.trackIds = Array.from(state.favorites);

    state.activePlaylistId = state.playlists[0]?.id || null;
    state.queue = state.tracks.slice(0, 8);
    state.queueIndex = -1;

    // apply settings
    applyAccent(state.settings.accent || '#a78bfa');
    // mark active swatch
    $$('#accentSwatches .swatch').forEach(s => s.classList.toggle('active', s.dataset.accent.toLowerCase() === (state.settings.accent||'').toLowerCase()));
    if (state.settings.reducedMotion) {
      $('#toggleMotion').checked = true;
      document.body.classList.add('reduced-motion');
    }
    if (state.settings.fontSize) {
      $('#fontSize').value = state.settings.fontSize;
      document.documentElement.style.fontSize = (16 * (Number(state.settings.fontSize)/100)) + 'px';
    }

    wire();
    renderDemoGrid();
    renderLibrary();
    renderQueue();
    renderRecent();
    renderPlaylists();
    renderNotes();
    renderTasks();
    renderVocab();
    pickFlashcard();
    initSeq();
    setTimerPreset(25);
    setBreathPattern('4-4');
    startScene();
    syncNowPlayingUI();
    syncPlayButtons();
    syncStats();
    updateBreathUI();
    setVolume(0.8);

    // set initial mood chips
    $$('#mjMoods .chip').forEach(c => c.classList.toggle('active', c.dataset.mood === state.lastMood));

    // default: show home
    showPage('home');

    // preload a nice now-playing preview (no autoplay)
    if (state.queue.length) {
      state.queueIndex = 0;
      syncNowPlayingUI();
      renderQueue();
    }

    // greeting time update
    setInterval(setGreeting, 60000);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();

})();

