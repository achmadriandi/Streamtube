const CATEGORIES = ['All', 'Gaming', 'Music', 'Tech', 'Podcasts', 'Live', 'Coding'];

const PIPED_INSTANCES = [
  'https://pipedapi.kavin.rocks',
  'https://pipedapi.adminforge.de',
  'https://api.piped.private.coffee'
];

const FALLBACK_VIDEOS = [
  {
    id: 'jfKfPfyJRdk',
    title: 'Lofi Hip Hop Radio - Beats to Relax/Study to',
    description: 'Welcome to the lofi hip hop radio stream - live study/relax/sleep beats.',
    thumbnailUrl: 'https://img.youtube.com/vi/jfKfPfyJRdk/hqdefault.jpg',
    channelTitle: 'Lofi Girl',
    publishedAt: 'Live',
    viewCount: '25K watching',
    duration: 'LIVE',
    category: 'Music'
  },
  {
    id: '9bZkp7q19f0',
    title: 'PSY - GANGNAM STYLE(강남스타일) M/V',
    description: 'Official music video for PSY - Gangnam Style.',
    thumbnailUrl: 'https://img.youtube.com/vi/9bZkp7q19f0/hqdefault.jpg',
    channelTitle: 'officialpsy',
    publishedAt: '2012-07-15',
    viewCount: '5.1B views',
    duration: '4:13',
    category: 'Music'
  },
  {
    id: 'kJQP7kiw5Fk',
    title: 'Luis Fonsi - Despacito ft. Daddy Yankee',
    description: 'Official music video by Luis Fonsi featuring Daddy Yankee.',
    thumbnailUrl: 'https://img.youtube.com/vi/kJQP7kiw5Fk/hqdefault.jpg',
    channelTitle: 'Luis Fonsi',
    publishedAt: '2017-01-12',
    viewCount: '8.4B views',
    duration: '4:42',
    category: 'Music'
  },
  {
    id: 'jNQXAC9IVRw',
    title: 'Me at the zoo',
    description: 'The first video on YouTube.',
    thumbnailUrl: 'https://img.youtube.com/vi/jNQXAC9IVRw/hqdefault.jpg',
    channelTitle: 'jawed',
    publishedAt: '2005-04-23',
    viewCount: '310M views',
    duration: '0:19',
    category: 'All'
  },
  {
    id: 'dQw4w9WgXcQ',
    title: 'Rick Astley - Never Gonna Give You Up (Official Music Video)',
    description: 'The official video for Never Gonna Give You Up by Rick Astley.',
    thumbnailUrl: 'https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg',
    channelTitle: 'Rick Astley',
    publishedAt: '2009-10-25',
    viewCount: '1.5B views',
    duration: '3:33',
    category: 'Music'
  }
];

const state = {
  view: 'home',
  category: 'All',
  videos: [],
  knownVideos: loadJson('streamtube_known_videos', {}),
  likedIds: loadJson('streamtube_liked', []),
  savedIds: loadJson('streamtube_saved', []),
  searchHistory: loadJson('streamtube_history', []),
  apiKey: localStorage.getItem('streamtube_api_key') || '',
  libraryTab: 'liked',
  selectedVideo: null,
  playerHost: 'https://www.youtube-nocookie.com',
  suggestions: [],
  comments: [],
  notice: ''
};

FALLBACK_VIDEOS.forEach((v) => {
  state.knownVideos[v.id] = v;
});

function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function saveState() {
  localStorage.setItem('streamtube_known_videos', JSON.stringify(state.knownVideos));
  localStorage.setItem('streamtube_liked', JSON.stringify(state.likedIds));
  localStorage.setItem('streamtube_saved', JSON.stringify(state.savedIds));
  localStorage.setItem('streamtube_history', JSON.stringify(state.searchHistory));
}

function escapeHtml(text) {
  const div = document.createElement('div');
  div.textContent = text || '';
  return div.innerHTML;
}

function isSafeVideoId(id) {
  return typeof id === 'string' && /^[a-zA-Z0-9_-]{11}$/.test(id.trim());
}

function sanitizeHttpsUrl(rawUrl, fallback = '') {
  if (!rawUrl || typeof rawUrl !== 'string') return fallback;
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol === 'https:') {
      return parsed.href;
    }
  } catch {
    // invalid URL
  }
  return fallback;
}

function extractYouTubeVideoId(input) {
  const trimmed = (input || '').trim();
  if (/^[a-zA-Z0-9_-]{11}$/.test(trimmed)) return trimmed;
  try {
    const u = new URL(trimmed);
    if (u.hostname.includes('youtu.be')) {
      const id = u.pathname.replace('/', '').slice(0, 11);
      if (/^[a-zA-Z0-9_-]{11}$/.test(id)) return id;
    }
    if (u.searchParams.has('v')) {
      const id = (u.searchParams.get('v') || '').slice(0, 11);
      if (/^[a-zA-Z0-9_-]{11}$/.test(id)) return id;
    }
    const parts = u.pathname.split('/').filter(Boolean);
    const markerIdx = parts.findIndex((p) => p === 'shorts' || p === 'live' || p === 'embed');
    if (markerIdx >= 0 && parts[markerIdx + 1]) {
      const id = parts[markerIdx + 1].slice(0, 11);
      if (/^[a-zA-Z0-9_-]{11}$/.test(id)) return id;
    }
  } catch {
    // not a URL
  }
  return null;
}

function formatDurationSec(sec) {
  if (!sec || sec <= 0) return '';
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  return `${m}:${String(s).padStart(2, '0')}`;
}

function formatIsoDuration(iso) {
  const match = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(iso || '');
  if (!match) return '';
  const h = Number(match[1] || 0);
  const m = Number(match[2] || 0);
  const s = Number(match[3] || 0);
  return formatDurationSec(h * 3600 + m * 60 + s);
}

function formatCount(val) {
  const n = Number(val);
  if (!Number.isFinite(n)) return 'YouTube';
  if (n >= 1e9) return `${(n / 1e9).toFixed(1)}B views`;
  if (n >= 1e6) return `${(n / 1e6).toFixed(1)}M views`;
  if (n >= 1e3) return `${(n / 1e3).toFixed(1)}K views`;
  return `${n} views`;
}

async function fetchJsonWithTimeout(url, timeoutMs = 4500) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(url, { signal: ctrl.signal });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function fetchFromYouTubeApi(query) {
  const key = encodeURIComponent(state.apiKey);
  if (!query) {
    const data = await fetchJsonWithTimeout(
      `https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&chart=mostPopular&maxResults=24&regionCode=ID&key=${key}`,
      7000
    );
    return (data.items || []).map((it) => ({
      id: it.id,
      title: it.snippet?.title || 'Untitled',
      description: it.snippet?.description || '',
      thumbnailUrl: it.snippet?.thumbnails?.high?.url || `https://img.youtube.com/vi/${it.id}/hqdefault.jpg`,
      channelTitle: it.snippet?.channelTitle || 'YouTube',
      publishedAt: (it.snippet?.publishedAt || '').slice(0, 10),
      viewCount: formatCount(it.statistics?.viewCount),
      duration: formatIsoDuration(it.contentDetails?.duration)
    }));
  }

  const searchData = await fetchJsonWithTimeout(
    `https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=24&q=${encodeURIComponent(query)}&key=${key}`,
    7000
  );
  const ids = (searchData.items || []).map((i) => i.id?.videoId).filter(Boolean);
  if (!ids.length) return [];

  const detailsData = await fetchJsonWithTimeout(
    `https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=${encodeURIComponent(ids.join(','))}&key=${key}`,
    7000
  );
  return (detailsData.items || []).map((it) => ({
    id: it.id,
    title: it.snippet?.title || 'Untitled',
    description: it.snippet?.description || '',
    thumbnailUrl: it.snippet?.thumbnails?.high?.url || `https://img.youtube.com/vi/${it.id}/hqdefault.jpg`,
    channelTitle: it.snippet?.channelTitle || 'YouTube',
    publishedAt: (it.snippet?.publishedAt || '').slice(0, 10),
    viewCount: formatCount(it.statistics?.viewCount),
    duration: formatIsoDuration(it.contentDetails?.duration)
  }));
}

async function fetchFromPiped(query) {
  for (const base of PIPED_INSTANCES) {
    try {
      const endpoint = query
        ? `${base}/search?q=${encodeURIComponent(query)}&filter=videos`
        : `${base}/trending?region=ID`;
      const data = await fetchJsonWithTimeout(endpoint, 4500);
      const rawItems = Array.isArray(data) ? data : (data.items || []);
      const mapped = rawItems
        .filter((it) => (it.url || '').includes('/watch?v='))
        .map((it) => {
          const id = (it.url || '').split('v=')[1]?.slice(0, 11);
          if (!isSafeVideoId(id)) return null;
          return {
            id,
            title: it.title || 'Untitled',
            description: it.shortDescription || '',
            thumbnailUrl: sanitizeHttpsUrl(it.thumbnail, `https://img.youtube.com/vi/${id}/hqdefault.jpg`),
            channelTitle: it.uploaderName || 'YouTube Channel',
            publishedAt: it.uploadedDate || 'Recently',
            viewCount: it.views ? formatCount(it.views) : 'YouTube',
            duration: it.duration > 0 ? formatDurationSec(it.duration) : (it.isShort ? 'SHORT' : '')
          };
        })
        .filter(Boolean);
      if (mapped.length > 0) return mapped;
    } catch {
      // try next public instance
    }
  }
  return [];
}

async function resolveVideoById(videoId) {
  try {
    const info = await fetchJsonWithTimeout(
      `https://noembed.com/embed?url=${encodeURIComponent(`https://www.youtube.com/watch?v=${videoId}`)}`,
      4500
    );
    return {
      id: videoId,
      title: info.title || `YouTube Video (${videoId})`,
      description: `Dimuat langsung dari tautan YouTube: https://youtu.be/${videoId}`,
      thumbnailUrl: info.thumbnail_url || `https://img.youtube.com/vi/${videoId}/hqdefault.jpg`,
      channelTitle: info.author_name || 'YouTube',
      publishedAt: 'Direct Link',
      viewCount: 'YouTube',
      duration: ''
    };
  } catch {
    return {
      id: videoId,
      title: `YouTube Video (${videoId})`,
      description: `Dimuat langsung dari tautan YouTube: https://youtu.be/${videoId}`,
      thumbnailUrl: `https://img.youtube.com/vi/${videoId}/hqdefault.jpg`,
      channelTitle: 'YouTube',
      publishedAt: 'Direct Link',
      viewCount: 'YouTube',
      duration: ''
    };
  }
}

function registerVideos(list) {
  list.forEach((v) => {
    state.knownVideos[v.id] = v;
  });
  saveState();
}

async function loadFeed(queryOverride = null) {
  const query = queryOverride !== null
    ? queryOverride
    : (state.category === 'All' ? '' : `${state.category} youtube`);

  state.notice = 'Memuat video...';
  renderHome();

  try {
    let results = [];
    if (state.apiKey) {
      results = await fetchFromYouTubeApi(query);
      state.notice = '';
    } else {
      results = await fetchFromPiped(query);
      if (results.length > 0) {
        state.notice = '';
      } else {
        results = FALLBACK_VIDEOS;
        state.notice = 'Server pencarian publik sedang sibuk. Anda dapat menempel link video YouTube langsung di kotak pencarian atau menambahkan YouTube Data API v3 Key di Settings.';
      }
    }
    state.videos = results;
    registerVideos(results);
  } catch (err) {
    state.videos = FALLBACK_VIDEOS;
    state.notice = `Gagal memuat feed (${err.message}). Menampilkan daftar bawaan.`;
  }
  renderHome();
}

function fetchSuggestionsJsonp(query) {
  const q = (query || '').trim().slice(0, 120);
  if (!q) {
    state.suggestions = [];
    renderSuggestions();
    return;
  }
  const cbName = `ytSuggest_${Date.now()}_${Math.floor(Math.random() * 100000)}`;
  const script = document.createElement('script');
  let finished = false;
  const cleanup = () => {
    if (finished) return;
    finished = true;
    delete window[cbName];
    script.remove();
  };
  const timeout = setTimeout(cleanup, 5000);
  window[cbName] = (payload) => {
    clearTimeout(timeout);
    try {
      const items = Array.isArray(payload?.[1])
        ? payload[1].map((entry) => (Array.isArray(entry) ? String(entry[0]) : String(entry))).filter(Boolean)
        : [];
      state.suggestions = items.slice(0, 8);
      renderSuggestions();
    } finally {
      cleanup();
    }
  };
  script.src = `https://suggestqueries.google.com/complete/search?client=youtube&ds=yt&q=${encodeURIComponent(q)}&callback=${cbName}`;
  script.onerror = () => {
    clearTimeout(timeout);
    cleanup();
  };
  document.body.appendChild(script);
}

function renderSuggestions() {
  const box = document.getElementById('suggestionsBox');
  const input = document.getElementById('searchInput');
  const q = input.value.trim();
  const matchingHistory = state.searchHistory.filter((h) => !q || h.toLowerCase().includes(q.toLowerCase()));
  const combined = [...new Set([...matchingHistory, ...state.suggestions])].slice(0, 8);

  if (document.activeElement !== input || combined.length === 0) {
    box.classList.add('hidden');
    box.innerHTML = '';
    return;
  }

  box.classList.remove('hidden');
  box.innerHTML = combined
    .map((item) => `
      <button type="button" class="suggestion-item" data-query="${escapeHtml(item)}">
        <span>🔍</span>
        <span>${escapeHtml(item)}</span>
      </button>
    `)
    .join('');

  box.querySelectorAll('.suggestion-item').forEach((btn) => {
    btn.addEventListener('mousedown', (e) => {
      e.preventDefault();
      const val = btn.getAttribute('data-query');
      input.value = val;
      document.getElementById('clearSearchBtn').classList.remove('hidden');
      box.classList.add('hidden');
      executeSearch(val);
    });
  });
}

async function executeSearch(rawInput) {
  const q = (rawInput || '').trim();
  if (!q) return;

  const directId = extractYouTubeVideoId(q);
  if (directId) {
    const video = await resolveVideoById(directId);
    state.knownVideos[video.id] = video;
    saveState();
    openPlayer(video);
    return;
  }

  state.searchHistory = [q, ...state.searchHistory.filter((item) => item.toLowerCase() !== q.toLowerCase())].slice(0, 12);
  saveState();
  setView('home');
  await loadFeed(q);
}

function renderVideoCards(container, list) {
  if (!list.length) {
    container.innerHTML = '<div class="empty-state">Tidak ada video untuk ditampilkan.</div>';
    return;
  }

  container.innerHTML = list
    .filter((video) => isSafeVideoId(video?.id))
    .map((video) => {
      const safeThumb = sanitizeHttpsUrl(
        video.thumbnailUrl,
        `https://img.youtube.com/vi/${encodeURIComponent(video.id)}/hqdefault.jpg`
      );
      return `
      <article class="video-card" tabindex="0" data-video-id="${escapeHtml(video.id)}">
        <div class="thumb-wrap">
          <img src="${escapeHtml(safeThumb)}" alt="${escapeHtml(video.title)}" loading="lazy" />
          ${video.duration ? `<span class="duration-badge">${escapeHtml(video.duration)}</span>` : ''}
        </div>
        <div class="card-meta">
          <div class="avatar-circle">${escapeHtml((video.channelTitle || 'Y').slice(0, 1).toUpperCase())}</div>
          <div style="min-width:0;flex:1;">
            <div class="card-title">${escapeHtml(video.title)}</div>
            <div class="card-sub">${escapeHtml(video.channelTitle)} • ${escapeHtml(video.viewCount)}</div>
          </div>
        </div>
      </article>
    `;
    })
    .join('');

  container.querySelectorAll('.video-card').forEach((card) => {
    const open = () => {
      const id = card.getAttribute('data-video-id');
      const v = state.knownVideos[id] || list.find((item) => item.id === id);
      if (v) openPlayer(v);
    };
    card.addEventListener('click', open);
    card.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        open();
      }
    });
  });
}

function renderHome() {
  const chipsContainer = document.getElementById('categoryChips');
  chipsContainer.innerHTML = CATEGORIES.map((cat) => `
    <button type="button" class="chip ${cat === state.category ? 'active' : ''}" data-cat="${cat}">${cat}</button>
  `).join('');

  chipsContainer.querySelectorAll('.chip').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.category = btn.getAttribute('data-cat');
      loadFeed();
    });
  });

  const noticeEl = document.getElementById('feedNotice');
  if (state.notice) {
    noticeEl.textContent = state.notice;
    noticeEl.classList.remove('hidden');
  } else {
    noticeEl.classList.add('hidden');
  }

  renderVideoCards(document.getElementById('homeGrid'), state.videos);
}

async function fetchVideoComments(videoId) {
  if (!state.apiKey) return [];
  try {
    const data = await fetchJsonWithTimeout(
      `https://www.googleapis.com/youtube/v3/commentThreads?part=snippet&videoId=${encodeURIComponent(videoId)}&maxResults=15&key=${encodeURIComponent(state.apiKey)}`,
      6000
    );
    return (data.items || []).map((t) => {
      const s = t.snippet?.topLevelComment?.snippet;
      return {
        author: s?.authorDisplayName || 'User',
        avatar: s?.authorProfileImageUrl || '',
        text: s?.textOriginal || s?.textDisplay || '',
        date: (s?.publishedAt || '').slice(0, 10)
      };
    });
  } catch {
    return [];
  }
}

async function openPlayer(video) {
  if (!video || !isSafeVideoId(video.id)) return;
  state.selectedVideo = video;
  state.comments = [];
  window.location.hash = `watch=${encodeURIComponent(video.id)}`;
  setView('player');
  renderPlayer();
  state.comments = await fetchVideoComments(video.id);
  if (state.view === 'player' && state.selectedVideo?.id === video.id) {
    renderPlayerComments();
  }
}

function renderPlayer() {
  const video = state.selectedVideo;
  if (!video || !isSafeVideoId(video.id)) return;
  const isLiked = state.likedIds.includes(video.id);
  const isSaved = state.savedIds.includes(video.id);
  const safeHost = state.playerHost === 'https://www.youtube.com'
    ? 'https://www.youtube.com'
    : 'https://www.youtube-nocookie.com';
  const embedSrc = `${safeHost}/embed/${encodeURIComponent(video.id)}?autoplay=1&rel=0&modestbranding=1&playsinline=1`;

  const container = document.getElementById('view-player');
  container.innerHTML = `
    <div style="margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap;">
      <button type="button" class="btn btn-outline" id="playerBackBtn">← Kembali</button>
      <div style="display: flex; gap: 8px; flex-wrap: wrap;">
        <button type="button" class="btn" id="switchPlayerHostBtn">
          ${state.playerHost.includes('nocookie') ? 'Mode: NoCookie Embed' : 'Mode: YouTube Embed'}
        </button>
        <a class="btn btn-outline" href="https://www.youtube.com/watch?v=${escapeHtml(video.id)}" target="_blank" rel="noopener noreferrer">
          Buka di YouTube ↗
        </a>
      </div>
    </div>

    <div class="player-layout">
      <div>
        <div class="player-frame-wrap">
          <iframe
            src="${embedSrc}"
            title="${escapeHtml(video.title)}"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
            allowfullscreen
          ></iframe>
        </div>
        <div class="player-actions-bar">
          <button type="button" class="btn ${isLiked ? 'btn-primary' : ''}" id="likeVideoBtn">
            ${isLiked ? '♥ Liked' : '♡ Like'}
          </button>
          <button type="button" class="btn ${isSaved ? 'btn-primary' : ''}" id="saveVideoBtn">
            ${isSaved ? '✓ Tersimpan' : '+ Watch Later'}
          </button>
          <button type="button" class="btn" id="shareVideoBtn">Bagikan</button>
        </div>
      </div>

      <div>
        <div class="panel-card">
          <h2 style="font-size: 1.1rem; line-height: 1.4;">${escapeHtml(video.title)}</h2>
          <p class="card-sub" style="margin-top: 6px;">${escapeHtml(video.viewCount)} • ${escapeHtml(video.publishedAt)}</p>
          <div style="display: flex; align-items: center; gap: 10px; margin-top: 14px;">
            <div class="avatar-circle primary">${escapeHtml((video.channelTitle || 'Y').slice(0, 1).toUpperCase())}</div>
            <div>
              <div style="font-weight: 600;">${escapeHtml(video.channelTitle)}</div>
              <div class="card-sub">YouTube Channel</div>
            </div>
          </div>
          <p style="margin-top: 14px; font-size: 0.9rem; color: var(--text-muted); white-space: pre-line; line-height: 1.5;">
            ${escapeHtml(video.description || 'Tidak ada deskripsi.')}
          </p>
        </div>

        <div class="panel-card">
          <h3 style="font-size: 1rem; margin-bottom: 8px;">Komentar</h3>
          <div id="playerCommentsBox"></div>
        </div>
      </div>
    </div>
  `;

  document.getElementById('playerBackBtn').addEventListener('click', () => {
    history.replaceState(null, '', window.location.pathname);
    setView('home');
  });

  document.getElementById('switchPlayerHostBtn').addEventListener('click', () => {
    state.playerHost = state.playerHost.includes('nocookie')
      ? 'https://www.youtube.com'
      : 'https://www.youtube-nocookie.com';
    renderPlayer();
    renderPlayerComments();
  });

  document.getElementById('likeVideoBtn').addEventListener('click', () => {
    if (state.likedIds.includes(video.id)) {
      state.likedIds = state.likedIds.filter((id) => id !== video.id);
    } else {
      state.likedIds = [video.id, ...state.likedIds];
    }
    saveState();
    renderPlayer();
    renderPlayerComments();
  });

  document.getElementById('saveVideoBtn').addEventListener('click', () => {
    if (state.savedIds.includes(video.id)) {
      state.savedIds = state.savedIds.filter((id) => id !== video.id);
    } else {
      state.savedIds = [video.id, ...state.savedIds];
    }
    saveState();
    renderPlayer();
    renderPlayerComments();
  });

  document.getElementById('shareVideoBtn').addEventListener('click', async () => {
    const shareUrl = `${window.location.origin}${window.location.pathname}#watch=${video.id}`;
    if (navigator.share) {
      try {
        await navigator.share({ title: video.title, url: shareUrl });
        return;
      } catch {
        // fallback copy
      }
    }
    await navigator.clipboard?.writeText(shareUrl);
    alert('Link video disalin ke clipboard!');
  });

  renderPlayerComments();
}

function renderPlayerComments() {
  const box = document.getElementById('playerCommentsBox');
  if (!box) return;
  if (!state.apiKey) {
    box.innerHTML = '<p class="card-sub">Tambahkan YouTube Data API v3 Key di Settings untuk memuat komentar live.</p>';
    return;
  }
  if (!state.comments.length) {
    box.innerHTML = '<p class="card-sub">Memuat komentar atau belum ada komentar.</p>';
    return;
  }
  box.innerHTML = state.comments
    .map((c) => {
      const safeAvatar = sanitizeHttpsUrl(c.avatar, './icon.svg');
      return `
      <div class="comment-row">
        <img class="comment-avatar" src="${escapeHtml(safeAvatar)}" alt="${escapeHtml(c.author)}" />
        <div>
          <div style="font-size: 0.84rem; font-weight: 600;">${escapeHtml(c.author)} <span class="card-sub">${escapeHtml(c.date)}</span></div>
          <div style="font-size: 0.88rem; margin-top: 3px; line-height: 1.4;">${escapeHtml(c.text)}</div>
        </div>
      </div>
    `;
    })
    .join('');
}

function renderLibrary() {
  const likedBtn = document.getElementById('tabLikedBtn');
  const savedBtn = document.getElementById('tabSavedBtn');
  likedBtn.textContent = `Liked (${state.likedIds.length})`;
  savedBtn.textContent = `Watch Later (${state.savedIds.length})`;
  likedBtn.classList.toggle('active', state.libraryTab === 'liked');
  savedBtn.classList.toggle('active', state.libraryTab === 'saved');

  const ids = state.libraryTab === 'liked' ? state.likedIds : state.savedIds;
  const list = ids.map((id) => state.knownVideos[id]).filter(Boolean);
  renderVideoCards(document.getElementById('libraryGrid'), list);
}

function setView(viewName) {
  state.view = viewName;
  ['home', 'player', 'library', 'settings'].forEach((name) => {
    document.getElementById(`view-${name}`).classList.toggle('hidden', name !== viewName);
  });
  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.classList.toggle('active', btn.getAttribute('data-view') === viewName);
  });
  if (viewName === 'library') renderLibrary();
}

function initEvents() {
  document.getElementById('brandHomeBtn').addEventListener('click', () => {
    history.replaceState(null, '', window.location.pathname);
    setView('home');
  });

  document.getElementById('refreshBtn').addEventListener('click', () => loadFeed());

  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.addEventListener('click', () => {
      history.replaceState(null, '', window.location.pathname);
      setView(btn.getAttribute('data-view'));
    });
  });

  const searchInput = document.getElementById('searchInput');
  const clearBtn = document.getElementById('clearSearchBtn');
  const suggestionsBox = document.getElementById('suggestionsBox');
  let debounceTimer = null;

  searchInput.addEventListener('input', () => {
    clearBtn.classList.toggle('hidden', !searchInput.value);
    clearTimeout(debounceTimer);
    debounceTimer = setTimeout(() => fetchSuggestionsJsonp(searchInput.value), 260);
  });

  searchInput.addEventListener('focus', () => renderSuggestions());
  searchInput.addEventListener('blur', () => {
    setTimeout(() => suggestionsBox.classList.add('hidden'), 150);
  });

  clearBtn.addEventListener('click', () => {
    searchInput.value = '';
    clearBtn.classList.add('hidden');
    state.suggestions = [];
    renderSuggestions();
    searchInput.focus();
  });

  document.getElementById('searchForm').addEventListener('submit', (e) => {
    e.preventDefault();
    suggestionsBox.classList.add('hidden');
    executeSearch(searchInput.value);
  });

  document.getElementById('tabLikedBtn').addEventListener('click', () => {
    state.libraryTab = 'liked';
    renderLibrary();
  });
  document.getElementById('tabSavedBtn').addEventListener('click', () => {
    state.libraryTab = 'saved';
    renderLibrary();
  });

  const apiKeyInput = document.getElementById('apiKeyInput');
  const apiKeyStatus = document.getElementById('apiKeyStatus');
  apiKeyInput.value = state.apiKey;

  document.getElementById('saveApiKeyBtn').addEventListener('click', () => {
    state.apiKey = apiKeyInput.value.trim();
    localStorage.setItem('streamtube_api_key', state.apiKey);
    apiKeyStatus.textContent = state.apiKey ? 'API Key tersimpan! Feed diperbarui.' : 'API Key kosong.';
    loadFeed();
  });

  document.getElementById('clearApiKeyBtn').addEventListener('click', () => {
    state.apiKey = '';
    apiKeyInput.value = '';
    localStorage.removeItem('streamtube_api_key');
    apiKeyStatus.textContent = 'API Key dihapus.';
    loadFeed();
  });

  document.getElementById('copyWebUrlBtn').addEventListener('click', async () => {
    const url = window.location.origin + window.location.pathname;
    await navigator.clipboard?.writeText(url);
    document.getElementById('copyUrlStatus').textContent = `Link disalin: ${url}`;
  });
}

async function boot() {
  initEvents();
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
  const hash = window.location.hash || '';
  if (hash.startsWith('#watch=')) {
    const id = extractYouTubeVideoId(decodeURIComponent(hash.slice(7)));
    if (id) {
      const video = state.knownVideos[id] || (await resolveVideoById(id));
      state.knownVideos[video.id] = video;
      saveState();
      openPlayer(video);
      loadFeed();
      return;
    }
  }
  await loadFeed();
}

boot();
