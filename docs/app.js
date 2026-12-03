const CATEGORIES = ['All', 'Gaming', 'Music', 'Tech', 'Podcasts', 'Live', 'Coding'];

const PIPED_INSTANCES = [
  'https://pipedapi.kavin.rocks',
  'https://pipedapi.adminforge.de',
  'https://api.piped.private.coffee'
];

const STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'this', 'that', 'from', 'you', 'your',
  'official', 'video', 'music', 'audio', 'lyric', 'lyrics', 'live',
  'full', 'hd', '4k', 'feat', 'ft', 'vs', 'episode', 'part',
  'yang', 'dan', 'untuk', 'dari', 'ini', 'itu', 'dengan', 'pada',
  'resmi', 'terbaru', 'cara', 'lagu', 'podcast'
]);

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
  searchResults: [],
  knownVideos: loadJson('streamtube_known_videos', {}),
  likedIds: loadJson('streamtube_liked', []),
  savedIds: loadJson('streamtube_saved', []),
  searchHistory: loadJson('streamtube_history', []),
  watchStats: loadJson('streamtube_watch_stats', {}),
  autoPlay: localStorage.getItem('streamtube_autoplay') !== 'false',
  apiKey: localStorage.getItem('streamtube_api_key') || '',
  libraryTab: 'liked',
  selectedVideo: null,
  playerHost: 'https://www.youtube-nocookie.com',
  ytPlayer: null,
  ytPlayerHost: '',
  initialUnmuteApplied: false,
  homeDirtyFromWatch: false,
  suggestions: [],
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
  localStorage.setItem('streamtube_watch_stats', JSON.stringify(state.watchStats));
  localStorage.setItem('streamtube_autoplay', String(state.autoPlay));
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

function extractKeywords(title) {
  const words = (title || '')
    .toLowerCase()
    .split(/[^\p{L}\p{N}]+/u)
    .filter((w) => w.length >= 3 && !STOP_WORDS.has(w));
  return [...new Set(words)];
}

function scoreWatchEntry(entry) {
  const likeBonus = state.likedIds.includes(entry.id) ? 3 : 0;
  const saveBonus = state.savedIds.includes(entry.id) ? 1.5 : 0;
  const ageHours = Math.max(0, Date.now() - (entry.lastPlayedAt || 0)) / 3600000;
  const recencyBoost = 2 / (1 + ageHours / 24);
  return (entry.playCount || 1) * 3 + likeBonus + saveBonus + recencyBoost;
}

function recordVideoWatch(video) {
  if (!video || !isSafeVideoId(video.id)) return;
  const prev = state.watchStats[video.id];
  state.watchStats[video.id] = {
    id: video.id,
    title: video.title || 'Untitled',
    channelTitle: video.channelTitle || 'YouTube',
    playCount: (prev?.playCount || 0) + 1,
    lastPlayedAt: Date.now()
  };

  const entries = Object.values(state.watchStats)
    .sort((a, b) => scoreWatchEntry(b) - scoreWatchEntry(a))
    .slice(0, 60);
  const trimmedMap = {};
  entries.forEach((e) => {
    trimmedMap[e.id] = e;
  });
  state.watchStats = trimmedMap;
  state.homeDirtyFromWatch = true;
  if (state.category === 'All' && state.videos.length > 0) {
    state.videos = rankVideosByBehavior(state.videos);
  }
  saveState();
}

function buildBehaviorQueries() {
  const entries = Object.values(state.watchStats).sort((a, b) => scoreWatchEntry(b) - scoreWatchEntry(a));
  if (!entries.length) return [];

  const channelScores = {};
  const keywordScores = {};

  entries.forEach((entry) => {
    const w = scoreWatchEntry(entry);
    const ch = (entry.channelTitle || '').trim();
    if (ch && ch.toLowerCase() !== 'youtube' && ch.toLowerCase() !== 'youtube channel') {
      channelScores[ch] = (channelScores[ch] || 0) + w;
    }
    extractKeywords(entry.title).forEach((kw) => {
      keywordScores[kw] = (keywordScores[kw] || 0) + w;
    });
  });

  const topKeywords = Object.entries(keywordScores)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([k]) => k);
  const topChannel = Object.entries(channelScores).sort((a, b) => b[1] - a[1])[0]?.[0] || '';
  const topicQuery = topKeywords.join(' ').trim();

  const queries = [];
  if (topChannel && topKeywords.length) {
    queries.push(`${topChannel} ${topKeywords[0]}`);
  } else if (topChannel) {
    queries.push(topChannel);
  }
  if (topicQuery && !queries.some((q) => q.toLowerCase() === topicQuery.toLowerCase())) {
    queries.push(topicQuery);
  }
  if (queries.length < 2 && state.searchHistory.length) {
    queries.push(state.searchHistory[0]);
  }
  return [...new Set(queries.map((q) => q.trim()).filter(Boolean))].slice(0, 2);
}

function rankVideosByBehavior(candidates) {
  const entries = Object.values(state.watchStats);
  if (!entries.length || !candidates.length) return candidates;

  const channelWeights = {};
  const keywordWeights = {};
  let lastWatchedId = '';
  let latestTs = -1;

  entries.forEach((entry) => {
    const w = scoreWatchEntry(entry);
    const chKey = (entry.channelTitle || '').trim().toLowerCase();
    if (chKey) channelWeights[chKey] = (channelWeights[chKey] || 0) + w;
    extractKeywords(entry.title).forEach((kw) => {
      keywordWeights[kw] = (keywordWeights[kw] || 0) + w;
    });
    if ((entry.lastPlayedAt || 0) > latestTs) {
      latestTs = entry.lastPlayedAt || 0;
      lastWatchedId = entry.id;
    }
  });

  return candidates
    .map((video, idx) => {
      const chKey = (video.channelTitle || '').trim().toLowerCase();
      const chScore = (channelWeights[chKey] || 0) * 1.4;
      const kwScore = extractKeywords(video.title).reduce((sum, kw) => sum + (keywordWeights[kw] || 0), 0) * 0.45;
      const rewatchBonus = (state.watchStats[video.id]?.playCount || 0) * 0.5;
      const recentPenalty = video.id === lastWatchedId ? -2.5 : 0;
      const orderTie = (candidates.length - idx) * 0.05;
      return { video, score: chScore + kwScore + rewatchBonus + recentPenalty + orderTie };
    })
    .sort((a, b) => b.score - a.score)
    .map((item) => item.video);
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
      thumbnailUrl: sanitizeHttpsUrl(
        it.snippet?.thumbnails?.high?.url,
        `https://img.youtube.com/vi/${encodeURIComponent(it.id)}/hqdefault.jpg`
      ),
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
  const ids = (searchData.items || []).map((i) => i.id?.videoId).filter(isSafeVideoId);
  if (!ids.length) return [];

  const detailsData = await fetchJsonWithTimeout(
    `https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=${encodeURIComponent(ids.join(','))}&key=${key}`,
    7000
  );
  return (detailsData.items || []).map((it) => ({
    id: it.id,
    title: it.snippet?.title || 'Untitled',
    description: it.snippet?.description || '',
    thumbnailUrl: sanitizeHttpsUrl(
      it.snippet?.thumbnails?.high?.url,
      `https://img.youtube.com/vi/${encodeURIComponent(it.id)}/hqdefault.jpg`
    ),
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

async function fetchVideosByQuery(query) {
  if (state.apiKey) {
    return fetchFromYouTubeApi(query);
  }
  return fetchFromPiped(query);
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
      thumbnailUrl: sanitizeHttpsUrl(info.thumbnail_url, `https://img.youtube.com/vi/${videoId}/hqdefault.jpg`),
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
  const isManualQuery = queryOverride !== null;
  const query = isManualQuery
    ? queryOverride
    : (state.category === 'All' ? '' : `${state.category} youtube`);

  state.notice = 'Memuat video...';
  state.homeDirtyFromWatch = false;
  renderHome();

  try {
    let results = [];
    if (!isManualQuery && state.category === 'All') {
      const behaviorQueries = buildBehaviorQueries();
      if (behaviorQueries.length > 0) {
        const settled = await Promise.allSettled([
          fetchVideosByQuery(behaviorQueries[0]),
          behaviorQueries[1] ? fetchVideosByQuery(behaviorQueries[1]) : Promise.resolve([]),
          fetchVideosByQuery('')
        ]);
        const mergedMap = new Map();
        settled.forEach((res) => {
          if (res.status === 'fulfilled' && Array.isArray(res.value)) {
            res.value.forEach((v) => {
              if (isSafeVideoId(v?.id) && !mergedMap.has(v.id)) {
                mergedMap.set(v.id, v);
              }
            });
          }
        });
        results = Array.from(mergedMap.values());
      } else {
        results = await fetchVideosByQuery('');
      }
    } else {
      results = await fetchVideosByQuery(query);
    }

    if (isManualQuery) {
      state.searchResults = results;
    }

    if (results.length > 0) {
      state.notice = '';
      results = rankVideosByBehavior(results);
    } else {
      results = rankVideosByBehavior(FALLBACK_VIDEOS);
      state.notice = 'Server pencarian publik sedang sibuk. Anda dapat menempel link video YouTube langsung di kotak pencarian atau menambahkan YouTube Data API v3 Key di Settings.';
    }

    state.videos = results;
    registerVideos(results);
  } catch (err) {
    state.videos = rankVideosByBehavior(FALLBACK_VIDEOS);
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

  const personalBar = document.getElementById('personalizationBar');
  const behaviorQueries = state.category === 'All' ? buildBehaviorQueries() : [];
  if (behaviorQueries.length > 0) {
    personalBar.textContent = `✨ Dipersonalisasi dari tontonan Anda: ${behaviorQueries[0]}`;
    personalBar.classList.remove('hidden');
  } else {
    personalBar.classList.add('hidden');
  }

  const noticeEl = document.getElementById('feedNotice');
  if (state.notice) {
    noticeEl.textContent = state.notice;
    noticeEl.classList.remove('hidden');
  } else {
    noticeEl.classList.add('hidden');
  }

  renderVideoCards(document.getElementById('homeGrid'), state.videos);
}

function getUpNextQueue(currentVideo) {
  if (!currentVideo) return [];
  const activeList = state.searchResults.some((v) => v.id === currentVideo.id)
    ? state.searchResults
    : state.videos;

  const map = new Map();
  const idx = activeList.findIndex((v) => v.id === currentVideo.id);
  if (idx >= 0) {
    activeList.slice(idx + 1).forEach((v) => map.set(v.id, v));
    activeList.slice(0, idx).forEach((v) => map.set(v.id, v));
  } else {
    activeList.forEach((v) => map.set(v.id, v));
  }
  state.videos.forEach((v) => {
    if (!map.has(v.id)) map.set(v.id, v);
  });
  Object.values(state.knownVideos).forEach((v) => {
    if (!map.has(v.id)) map.set(v.id, v);
  });
  map.delete(currentVideo.id);

  return Array.from(map.values()).filter((v) => isSafeVideoId(v?.id)).slice(0, 15);
}

function ensureYouTubeIframeApi() {
  if (window.YT && typeof window.YT.Player === 'function') {
    return Promise.resolve(window.YT);
  }
  if (window.__ytApiPromise) return window.__ytApiPromise;

  window.__ytApiPromise = new Promise((resolve) => {
    const prevReady = window.onYouTubeIframeAPIReady;
    const timeout = setTimeout(() => resolve(null), 5000);
    window.onYouTubeIframeAPIReady = () => {
      clearTimeout(timeout);
      if (typeof prevReady === 'function') prevReady();
      resolve(window.YT || null);
    };
    const script = document.createElement('script');
    script.src = 'https://www.youtube.com/iframe_api';
    script.async = true;
    script.onerror = () => {
      clearTimeout(timeout);
      resolve(null);
    };
    document.head.appendChild(script);
  });
  return window.__ytApiPromise;
}

function destroyYtPlayer() {
  if (state.ytPlayer && typeof state.ytPlayer.destroy === 'function') {
    try {
      state.ytPlayer.destroy();
    } catch {
      // ignore
    }
  }
  state.ytPlayer = null;
  state.ytPlayerHost = '';
}

function playNextVideo() {
  const queue = getUpNextQueue(state.selectedVideo);
  if (!queue.length) return;
  openPlayer(queue[0], { reusePlayer: true });
}

async function openPlayer(video, options = {}) {
  if (!video || !isSafeVideoId(video.id)) return;
  state.selectedVideo = video;
  state.initialUnmuteApplied = false;
  recordVideoWatch(video);
  window.location.hash = `watch=${encodeURIComponent(video.id)}`;

  const wasInPlayer = state.view === 'player';
  setView('player');

  if (options.reusePlayer && wasInPlayer && state.ytPlayer && typeof state.ytPlayer.loadVideoById === 'function') {
    renderPlayerDetails();
    try {
      state.ytPlayer.loadVideoById(video.id);
      if (typeof state.ytPlayer.unMute === 'function') state.ytPlayer.unMute();
      if (typeof state.ytPlayer.setVolume === 'function') state.ytPlayer.setVolume(100);
      return;
    } catch {
      // fallback to full player mount
    }
  }

  await mountFullPlayer();
}

async function mountFullPlayer() {
  const video = state.selectedVideo;
  if (!video || !isSafeVideoId(video.id)) return;

  destroyYtPlayer();
  const safeHost = state.playerHost === 'https://www.youtube.com'
    ? 'https://www.youtube.com'
    : 'https://www.youtube-nocookie.com';

  const container = document.getElementById('view-player');
  container.innerHTML = `
    <div style="margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap;">
      <button type="button" class="btn btn-outline" id="playerBackBtn">← Kembali</button>
      <div style="display: flex; gap: 8px; flex-wrap: wrap;">
        <button type="button" class="btn" id="nextVideoTopBtn">Selanjutnya ⏭</button>
        <button type="button" class="btn" id="switchPlayerHostBtn">
          ${safeHost.includes('nocookie') ? 'Mode: NoCookie Embed' : 'Mode: YouTube Embed'}
        </button>
        <a class="btn btn-outline" id="openExternalYouTubeLink" href="https://www.youtube.com/watch?v=${escapeHtml(video.id)}" target="_blank" rel="noopener noreferrer">
          Buka di YouTube ↗
        </a>
      </div>
    </div>

    <div class="player-layout">
      <div>
        <div class="player-frame-wrap">
          <div id="ytPlayerContainer" style="width:100%;height:100%;"></div>
        </div>
        <div class="player-actions-bar" id="playerActionsBar"></div>
      </div>

      <div id="playerSidebar"></div>
    </div>
  `;

  document.getElementById('playerBackBtn').addEventListener('click', () => {
    destroyYtPlayer();
    history.replaceState(null, '', window.location.pathname);
    setView('home');
  });

  document.getElementById('nextVideoTopBtn').addEventListener('click', () => {
    playNextVideo();
  });

  document.getElementById('switchPlayerHostBtn').addEventListener('click', () => {
    state.playerHost = state.playerHost.includes('nocookie')
      ? 'https://www.youtube.com'
      : 'https://www.youtube-nocookie.com';
    mountFullPlayer();
  });

  renderPlayerDetails();

  const YT = await ensureYouTubeIframeApi();
  if (state.view !== 'player' || state.selectedVideo?.id !== video.id) return;

  const targetEl = document.getElementById('ytPlayerContainer');
  if (!targetEl) return;

  if (YT && typeof YT.Player === 'function') {
    state.ytPlayerHost = safeHost;
    state.ytPlayer = new YT.Player('ytPlayerContainer', {
      host: safeHost,
      videoId: video.id,
      playerVars: {
        autoplay: 1,
        mute: 0,
        playsinline: 1,
        rel: 0,
        modestbranding: 1,
        origin: window.location.origin
      },
      events: {
        onReady: (event) => {
          try {
            if (typeof event.target.unMute === 'function') event.target.unMute();
            if (typeof event.target.setVolume === 'function') event.target.setVolume(100);
            event.target.playVideo();
          } catch {
            // ignore
          }
        },
        onStateChange: (event) => {
          if (event.data === 1 && !state.initialUnmuteApplied) {
            state.initialUnmuteApplied = true;
            try {
              if (typeof event.target.isMuted === 'function' && event.target.isMuted()) {
                event.target.unMute();
              }
              if (typeof event.target.getVolume === 'function' && event.target.getVolume() === 0) {
                event.target.setVolume(100);
              }
            } catch {
              // ignore
            }
          } else if (event.data === 0 && state.autoPlay) {
            playNextVideo();
          }
        }
      }
    });
  } else {
    const embedSrc = `${safeHost}/embed/${encodeURIComponent(video.id)}?autoplay=1&mute=0&rel=0&modestbranding=1&playsinline=1&enablejsapi=1`;
    targetEl.innerHTML = `
      <iframe
        src="${embedSrc}"
        title="${escapeHtml(video.title)}"
        allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
        allowfullscreen
      ></iframe>
    `;
  }
}

function renderPlayerDetails() {
  const video = state.selectedVideo;
  if (!video || !isSafeVideoId(video.id)) return;

  const externalLink = document.getElementById('openExternalYouTubeLink');
  if (externalLink) {
    externalLink.href = `https://www.youtube.com/watch?v=${encodeURIComponent(video.id)}`;
  }

  const isLiked = state.likedIds.includes(video.id);
  const isSaved = state.savedIds.includes(video.id);
  const upNext = getUpNextQueue(video);

  const actionsBar = document.getElementById('playerActionsBar');
  if (actionsBar) {
    actionsBar.innerHTML = `
      <button type="button" class="btn ${isLiked ? 'btn-primary' : ''}" id="likeVideoBtn">
        ${isLiked ? '♥ Liked' : '♡ Like'}
      </button>
      <button type="button" class="btn ${isSaved ? 'btn-primary' : ''}" id="saveVideoBtn">
        ${isSaved ? '✓ Tersimpan' : '+ Watch Later'}
      </button>
      <button type="button" class="btn" id="shareVideoBtn">Bagikan</button>
    `;

    document.getElementById('likeVideoBtn').addEventListener('click', () => {
      if (state.likedIds.includes(video.id)) {
        state.likedIds = state.likedIds.filter((id) => id !== video.id);
      } else {
        state.likedIds = [video.id, ...state.likedIds];
      }
      saveState();
      renderPlayerDetails();
    });

    document.getElementById('saveVideoBtn').addEventListener('click', () => {
      if (state.savedIds.includes(video.id)) {
        state.savedIds = state.savedIds.filter((id) => id !== video.id);
      } else {
        state.savedIds = [video.id, ...state.savedIds];
      }
      saveState();
      renderPlayerDetails();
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
  }

  const sidebar = document.getElementById('playerSidebar');
  if (!sidebar) return;

  const upNextHtml = upNext.length
    ? upNext.map((item) => {
        const safeThumb = sanitizeHttpsUrl(
          item.thumbnailUrl,
          `https://img.youtube.com/vi/${encodeURIComponent(item.id)}/hqdefault.jpg`
        );
        return `
          <button type="button" class="up-next-item" data-next-id="${escapeHtml(item.id)}">
            <div class="up-next-thumb">
              <img src="${escapeHtml(safeThumb)}" alt="${escapeHtml(item.title)}" loading="lazy" />
              ${item.duration ? `<span class="duration-badge">${escapeHtml(item.duration)}</span>` : ''}
            </div>
            <div style="min-width:0;flex:1;">
              <div class="card-title">${escapeHtml(item.title)}</div>
              <div class="card-sub">${escapeHtml(item.channelTitle)} • ${escapeHtml(item.viewCount)}</div>
            </div>
          </button>
        `;
      }).join('')
    : '<p class="card-sub">Belum ada video selanjutnya di antrean.</p>';

  sidebar.innerHTML = `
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
      <div class="up-next-header">
        <h3 style="font-size: 1rem;">Video Selanjutnya</h3>
        <label class="autoplay-toggle">
          <input type="checkbox" id="autoPlayCheckbox" ${state.autoPlay ? 'checked' : ''} />
          <span>Putar Otomatis</span>
        </label>
      </div>
      <div class="up-next-list">
        ${upNextHtml}
      </div>
    </div>
  `;

  document.getElementById('autoPlayCheckbox')?.addEventListener('change', (e) => {
    state.autoPlay = Boolean(e.target.checked);
    saveState();
  });

  sidebar.querySelectorAll('.up-next-item').forEach((btn) => {
    btn.addEventListener('click', () => {
      const id = btn.getAttribute('data-next-id');
      const nextVideo = state.knownVideos[id] || upNext.find((v) => v.id === id);
      if (nextVideo) openPlayer(nextVideo, { reusePlayer: true });
    });
  });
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
  if (state.view === 'player' && viewName !== 'player') {
    destroyYtPlayer();
  }
  state.view = viewName;
  ['home', 'player', 'library', 'settings'].forEach((name) => {
    document.getElementById(`view-${name}`).classList.toggle('hidden', name !== viewName);
  });
  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.classList.toggle('active', btn.getAttribute('data-view') === viewName);
  });
  if (viewName === 'library') renderLibrary();
  if (viewName === 'home' && state.homeDirtyFromWatch && state.category === 'All') {
    loadFeed();
  }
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
      await openPlayer(video);
      loadFeed();
      return;
    }
  }
  await loadFeed();
}

boot();
