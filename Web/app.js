(() => {
  "use strict";

  const STORAGE_KEYS = {
    SERVER_URL: "airmedia.serverUrl",
    FAVORITES: "airmedia.favorites",
    RECENT: "airmedia.recentlyPlayed",
    RESUME: "airmedia.resumePositions"
  };

  // Security note: sessionToken and mediaTicket live strictly in JS memory,
  // never persisted in ordinary localStorage.
  const state = {
    baseUrl: "",
    sessionToken: null,
    mediaTicket: null,
    clientId: null,
    ticketExpiresAtMs: 0,
    ticketRefreshTimer: null,
    section: "dashboard",
    searchQuery: "",
    sort: "date",
    order: "desc",
    page: 1,
    limit: 36,
    totalPages: 1,
    currentList: [],
    videoList: [],
    videoIndex: -1,
    photoList: [],
    photoIndex: -1,
    photoZoom: 1,
    audioQueue: [],
    audioIndex: -1,
    shuffle: false,
    repeatMode: "off", // off | all | one
    favorites: loadJson(STORAGE_KEYS.FAVORITES, []),
    recent: loadJson(STORAGE_KEYS.RECENT, []),
    resumeMap: loadJson(STORAGE_KEYS.RESUME, {}),
    searchTimer: null
  };

  const els = {
    sidebar: document.getElementById("sidebar"),
    btnMobileMenu: document.getElementById("btnMobileMenu"),
    navItems: Array.from(document.querySelectorAll(".nav-item")),
    searchInput: document.getElementById("searchInput"),
    sidebarStatusDot: document.getElementById("sidebarStatusDot"),
    sidebarStatusText: document.getElementById("sidebarStatusText"),
    btnSidebarDisconnect: document.getElementById("btnSidebarDisconnect"),
    topStatusDot: document.getElementById("topStatusDot"),
    topStatusText: document.getElementById("topStatusText"),
    btnReconnect: document.getElementById("btnReconnect"),

    connectView: document.getElementById("connectView"),
    connectForm: document.getElementById("connectForm"),
    serverUrlInput: document.getElementById("serverUrlInput"),
    pinInput: document.getElementById("pinInput"),
    connectFeedback: document.getElementById("connectFeedback"),
    btnTestConnection: document.getElementById("btnTestConnection"),
    btnConnectSubmit: document.getElementById("btnConnectSubmit"),

    workspaceView: document.getElementById("workspaceView"),
    viewTitle: document.getElementById("viewTitle"),
    viewSubtitle: document.getElementById("viewSubtitle"),
    libraryControls: document.getElementById("libraryControls"),
    sortSelect: document.getElementById("sortSelect"),
    btnSortOrder: document.getElementById("btnSortOrder"),
    btnRefreshLibrary: document.getElementById("btnRefreshLibrary"),

    dashboardContainer: document.getElementById("dashboardContainer"),
    statVideos: document.getElementById("statVideos"),
    statImages: document.getElementById("statImages"),
    statAudio: document.getElementById("statAudio"),
    statConn: document.getElementById("statConn"),
    recentAddedGrid: document.getElementById("recentAddedGrid"),
    recentPlayedDashGrid: document.getElementById("recentPlayedDashGrid"),

    mediaContainer: document.getElementById("mediaContainer"),
    mediaGrid: document.getElementById("mediaGrid"),
    paginationBar: document.getElementById("paginationBar"),
    btnPrevPage: document.getElementById("btnPrevPage"),
    btnNextPage: document.getElementById("btnNextPage"),
    pageIndicator: document.getElementById("pageIndicator"),

    settingsContainer: document.getElementById("settingsContainer"),
    settingsServerUrl: document.getElementById("settingsServerUrl"),
    btnSettingsTest: document.getElementById("btnSettingsTest"),
    btnSettingsSaveUrl: document.getElementById("btnSettingsSaveUrl"),
    btnSettingsDisconnect: document.getElementById("btnSettingsDisconnect"),
    settingsServerInfo: document.getElementById("settingsServerInfo"),
    btnClearHistory: document.getElementById("btnClearHistory"),
    btnClearFavorites: document.getElementById("btnClearFavorites"),

    videoModal: document.getElementById("videoModal"),
    videoTitle: document.getElementById("videoTitle"),
    videoMeta: document.getElementById("videoMeta"),
    videoElement: document.getElementById("videoElement"),
    videoErrorBanner: document.getElementById("videoErrorBanner"),
    btnVideoFav: document.getElementById("btnVideoFav"),
    btnCloseVideo: document.getElementById("btnCloseVideo"),
    btnPrevVideo: document.getElementById("btnPrevVideo"),
    btnNextVideo: document.getElementById("btnNextVideo"),
    videoSpeedSelect: document.getElementById("videoSpeedSelect"),
    btnVideoPip: document.getElementById("btnVideoPip"),
    btnVideoFullscreen: document.getElementById("btnVideoFullscreen"),

    photoModal: document.getElementById("photoModal"),
    photoTitle: document.getElementById("photoTitle"),
    photoMeta: document.getElementById("photoMeta"),
    photoElement: document.getElementById("photoElement"),
    photoLoading: document.getElementById("photoLoading"),
    btnPhotoFav: document.getElementById("btnPhotoFav"),
    btnZoomOut: document.getElementById("btnZoomOut"),
    btnZoomReset: document.getElementById("btnZoomReset"),
    btnZoomIn: document.getElementById("btnZoomIn"),
    btnClosePhoto: document.getElementById("btnClosePhoto"),
    btnPrevPhoto: document.getElementById("btnPrevPhoto"),
    btnNextPhoto: document.getElementById("btnNextPhoto"),

    musicDock: document.getElementById("musicDock"),
    audioElement: document.getElementById("audioElement"),
    musicArtwork: document.getElementById("musicArtwork"),
    musicArtFallback: document.getElementById("musicArtFallback"),
    musicTitle: document.getElementById("musicTitle"),
    musicArtist: document.getElementById("musicArtist"),
    btnMusicFav: document.getElementById("btnMusicFav"),
    btnShuffle: document.getElementById("btnShuffle"),
    btnPrevTrack: document.getElementById("btnPrevTrack"),
    btnPlayPause: document.getElementById("btnPlayPause"),
    btnNextTrack: document.getElementById("btnNextTrack"),
    btnRepeat: document.getElementById("btnRepeat"),
    musicCurrentTime: document.getElementById("musicCurrentTime"),
    musicSeek: document.getElementById("musicSeek"),
    musicDuration: document.getElementById("musicDuration"),
    btnMuteAudio: document.getElementById("btnMuteAudio"),
    musicVolume: document.getElementById("musicVolume"),
    btnToggleQueue: document.getElementById("btnToggleQueue"),
    btnCloseMusic: document.getElementById("btnCloseMusic"),
    queueDrawer: document.getElementById("queueDrawer"),
    btnCloseQueue: document.getElementById("btnCloseQueue"),
    queueList: document.getElementById("queueList"),
    toastStack: document.getElementById("toastStack")
  };

  function loadJson(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      return raw ? JSON.parse(raw) : fallback;
    } catch {
      return fallback;
    }
  }

  function saveJson(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch {
      // Ignore quota errors
    }
  }

  function normalizeBaseUrl(raw) {
    const cleaned = (raw || "").trim().replace(/\/+$/, "");
    if (!cleaned) return "";
    if (!/^https?:\/\//i.test(cleaned)) {
      return `http://${cleaned}`;
    }
    return cleaned;
  }

  function detectInitialServerUrl() {
    const saved = localStorage.getItem(STORAGE_KEYS.SERVER_URL);
    if (location.protocol === "http:" && !location.hostname.endsWith(".github.io")) {
      return location.origin;
    }
    if (saved) return normalizeBaseUrl(saved);
    return "";
  }

  function toast(message, kind = "info") {
    const node = document.createElement("div");
    node.className = `toast ${kind}`;
    node.textContent = message;
    els.toastStack.appendChild(node);
    setTimeout(() => node.remove(), 3600);
  }

  function setConnectionStatus(kind, label) {
    const cls = kind === "connected" ? "connected" : kind === "connecting" ? "connecting" : kind === "error" ? "error" : "";
    [els.sidebarStatusDot, els.topStatusDot].forEach((dot) => {
      dot.className = `status-dot ${cls}`;
    });
    els.sidebarStatusText.textContent = label;
    els.topStatusText.textContent = label;
    els.statConn.textContent = label;
    els.btnSidebarDisconnect.hidden = kind !== "connected";
  }

  function showConnectFeedback(message, ok) {
    els.connectFeedback.hidden = false;
    els.connectFeedback.className = `connect-status-box ${ok ? "ok" : "err"}`;
    els.connectFeedback.textContent = message;
  }

  async function apiFetch(path, options = {}, requiresAuth = true) {
    const base = normalizeBaseUrl(state.baseUrl);
    if (!base) throw new Error("Please configure an Android Server URL first.");

    const headers = Object.assign({}, options.headers || {});
    if (requiresAuth && state.sessionToken) {
      headers.Authorization = `Bearer ${state.sessionToken}`;
    }
    if (options.body && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }

    const res = await fetch(`${base}${path}`, Object.assign({}, options, { headers }));
    let payload = null;
    try {
      payload = await res.json();
    } catch {
      payload = { success: false, message: `Server responded with HTTP ${res.status}` };
    }

    if (res.status === 401 && requiresAuth) {
      clearSession();
      showConnectView("Session expired or revoked. Please pair again.");
      throw new Error(payload.message || "Authentication required.");
    }

    if (!res.ok || !payload.success) {
      throw new Error(payload.message || `Request failed (${res.status})`);
    }
    return payload;
  }

  function buildMediaUrl(relativePath) {
    const base = normalizeBaseUrl(state.baseUrl);
    if (!state.mediaTicket) return `${base}${relativePath}`;
    const sep = relativePath.includes("?") ? "&" : "?";
    return `${base}${relativePath}${sep}mt=${encodeURIComponent(state.mediaTicket)}`;
  }

  async function testConnection(targetUrl) {
    const url = normalizeBaseUrl(targetUrl);
    if (!url) throw new Error("Enter your phone's server URL, e.g. http://192.168.1.100:8765");
    setConnectionStatus("connecting", "Connecting…");
    const res = await fetch(`${url}/api/status`, { method: "GET" });
    if (!res.ok) throw new Error(`Server returned HTTP ${res.status}`);
    const payload = await res.json();
    if (!payload.success) throw new Error(payload.message || "Unexpected response.");
    return payload.data;
  }

  async function pairWithServer(targetUrl, { token = null, pin = null } = {}) {
    const url = normalizeBaseUrl(targetUrl);
    if (!url) throw new Error("Enter your phone's server URL.");
    state.baseUrl = url;
    localStorage.setItem(STORAGE_KEYS.SERVER_URL, url);

    setConnectionStatus("connecting", "Pairing…");
    const body = {};
    if (token) body.token = token;
    if (pin) body.pin = pin.replace(/\s+/g, "");

    const payload = await apiFetch("/api/pair", {
      method: "POST",
      body: JSON.stringify(body)
    }, false);

    state.sessionToken = payload.data.sessionToken;
    state.mediaTicket = payload.data.mediaTicket;
    state.clientId = payload.data.clientId;
    state.ticketExpiresAtMs = payload.data.ticketExpiresAtMs || 0;
    scheduleTicketRefresh();

    els.settingsServerUrl.value = state.baseUrl;
    setConnectionStatus("connected", "Connected");
    showWorkspaceView();
    toast("Connected to AirMedia Server", "ok");
    await loadCurrentSection();
  }

  function scheduleTicketRefresh() {
    if (state.ticketRefreshTimer) clearInterval(state.ticketRefreshTimer);
    state.ticketRefreshTimer = setInterval(async () => {
      if (!state.sessionToken) return;
      try {
        const res = await apiFetch("/api/refresh-ticket", { method: "POST" });
        state.mediaTicket = res.data.mediaTicket;
        state.ticketExpiresAtMs = res.data.ticketExpiresAtMs || 0;
      } catch {
        // Handled by apiFetch 401 path if revoked
      }
    }, 60 * 60 * 1000); // Hourly refresh for 2-hour stream tickets
  }

  function clearSession() {
    if (state.ticketRefreshTimer) clearInterval(state.ticketRefreshTimer);
    state.ticketRefreshTimer = null;
    state.sessionToken = null;
    state.mediaTicket = null;
    state.clientId = null;
    state.ticketExpiresAtMs = 0;
    setConnectionStatus("disconnected", "Disconnected");
  }

  async function disconnect() {
    if (state.sessionToken) {
      try {
        await apiFetch("/api/revoke", {
          method: "POST",
          body: JSON.stringify({ clientId: state.clientId })
        });
      } catch {
        // Ignore network errors while disconnecting
      }
    }
    closeVideoModal();
    closePhotoModal();
    stopAudio();
    clearSession();
    showConnectView();
    toast("Disconnected from phone server");
  }

  function showConnectView(errorMsg = "") {
    els.connectView.hidden = false;
    els.workspaceView.hidden = true;
    els.serverUrlInput.value = state.baseUrl || detectInitialServerUrl();
    if (errorMsg) showConnectFeedback(errorMsg, false);
    else els.connectFeedback.hidden = true;
  }

  function showWorkspaceView() {
    els.connectView.hidden = true;
    els.workspaceView.hidden = false;
  }

  async function setSection(section) {
    state.section = section;
    state.page = 1;
    els.sidebar.classList.remove("open");
    els.navItems.forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.section === section);
    });
    if (!state.sessionToken) return;
    await loadCurrentSection();
  }

  async function loadCurrentSection() {
    const s = state.section;
    els.dashboardContainer.hidden = s !== "dashboard";
    els.mediaContainer.hidden = (s === "dashboard" || s === "settings");
    els.settingsContainer.hidden = s !== "settings";
    els.libraryControls.hidden = (s === "dashboard" || s === "settings" || s === "favorites" || s === "recent");

    const titles = {
      dashboard: ["Dashboard", `Streaming from ${state.baseUrl}`],
      all: ["All Media", "Videos, photos, and music from Android MediaStore"],
      video: ["Videos", "Direct HTTP byte-range streaming with instant seeking"],
      image: ["Photos", "Lazy-loaded gallery previews and full-resolution lightbox"],
      audio: ["Music", "Queue, shuffle, repeat, and album artwork playback"],
      favorites: ["Favorites", "Saved locally in this browser"],
      recent: ["Recently Played", "Resume videos or replay recent tracks"],
      settings: ["Settings", "Manage connection URL, history, and shortcuts"]
    };
    const [t, sub] = titles[s] || titles.all;
    els.viewTitle.textContent = t;
    els.viewSubtitle.textContent = sub;

    if (s === "dashboard") {
      await loadDashboard();
    } else if (s === "settings") {
      await loadSettingsInfo();
    } else if (s === "favorites") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.favorites), "No favorites yet. Tap the heart icon on any item.");
      els.paginationBar.hidden = true;
    } else if (s === "recent") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.recent), "No recently played items yet.");
      els.paginationBar.hidden = true;
    } else {
      await loadRemoteMediaPage(s === "all" ? "" : s);
    }
  }

  function filterLocalItems(items) {
    const q = state.searchQuery.trim().toLowerCase();
    if (!q) return items;
    return items.filter((it) =>
      (it.name || "").toLowerCase().includes(q) ||
      (it.artist || "").toLowerCase().includes(q) ||
      (it.album || "").toLowerCase().includes(q) ||
      (it.category || "").toLowerCase().includes(q)
    );
  }

  async function loadDashboard() {
    renderSkeletons(els.recentAddedGrid, 4);
    try {
      const [statsRes, addedRes] = await Promise.all([
        apiFetch("/api/stats"),
        apiFetch("/api/media?sort=date&order=desc&page=1&limit=8")
      ]);
      els.statVideos.textContent = String(statsRes.data.totalVideos);
      els.statImages.textContent = String(statsRes.data.totalImages);
      els.statAudio.textContent = String(statsRes.data.totalAudio);
      renderMediaGrid(els.recentAddedGrid, addedRes.data, "No media found on your phone yet.");
      renderMediaGrid(els.recentPlayedDashGrid, state.recent.slice(0, 4), "Play any video, photo, or song to see it here.");
    } catch (err) {
      toast(err.message, "err");
    }
  }

  async function loadRemoteMediaPage(typeFilter) {
    renderSkeletons(els.mediaGrid, 8);
    const params = new URLSearchParams({
      sort: state.sort,
      order: state.order,
      page: String(state.page),
      limit: String(state.limit)
    });
    if (typeFilter) params.set("type", typeFilter);
    if (state.searchQuery.trim()) params.set("q", state.searchQuery.trim());

    try {
      const res = await apiFetch(`/api/media?${params.toString()}`);
      state.currentList = res.data || [];
      if (typeFilter === "video") state.videoList = state.currentList;
      if (typeFilter === "image") state.photoList = state.currentList;
      if (typeFilter === "audio") state.audioQueue = state.currentList;

      renderMediaGrid(
        els.mediaGrid,
        state.currentList,
        state.searchQuery ? "No media matched your search." : "No media files found in this category."
      );

      const p = res.pagination;
      if (p && p.totalPages > 1) {
        els.paginationBar.hidden = false;
        state.totalPages = p.totalPages;
        els.pageIndicator.textContent = `Page ${p.page} of ${p.totalPages} (${p.totalItems} items)`;
        els.btnPrevPage.disabled = !p.hasPrev;
        els.btnNextPage.disabled = !p.hasNext;
      } else {
        els.paginationBar.hidden = true;
      }
    } catch (err) {
      renderMediaGrid(els.mediaGrid, [], err.message);
      els.paginationBar.hidden = true;
    }
  }

  async function loadSettingsInfo() {
    els.settingsServerUrl.value = state.baseUrl;
    try {
      const status = await testConnection(state.baseUrl);
      setConnectionStatus("connected", "Connected");
      els.settingsServerInfo.textContent =
        `Connected • ${status.deviceModel || "Android"} • AirMedia v${status.version} • Uptime ${formatDuration(status.uptimeSeconds * 1000)}`;
    } catch (err) {
      els.settingsServerInfo.textContent = `Unavailable: ${err.message}`;
      setConnectionStatus("error", "Unavailable");
    }
  }

  function renderSkeletons(container, count) {
    container.textContent = "";
    for (let i = 0; i < count; i++) {
      const sk = document.createElement("div");
      sk.className = "skeleton";
      container.appendChild(sk);
    }
  }

  function isFavorite(id) {
    return state.favorites.some((item) => item.id === id);
  }

  function toggleFavorite(item) {
    const exists = isFavorite(item.id);
    if (exists) {
      state.favorites = state.favorites.filter((it) => it.id !== item.id);
      toast("Removed from Favorites");
    } else {
      state.favorites = [item, ...state.favorites.filter((it) => it.id !== item.id)].slice(0, 200);
      toast("Added to Favorites", "ok");
    }
    saveJson(STORAGE_KEYS.FAVORITES, state.favorites);
    if (state.section === "favorites") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.favorites), "No favorites yet.");
    }
    return !exists;
  }

  function recordRecent(item) {
    state.recent = [item, ...state.recent.filter((it) => it.id !== item.id)].slice(0, 50);
    saveJson(STORAGE_KEYS.RECENT, state.recent);
  }

  function renderMediaGrid(container, items, emptyMessage) {
    container.textContent = "";
    if (!items || items.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent = emptyMessage;
      container.appendChild(empty);
      return;
    }

    const fragment = document.createDocumentFragment();
    for (const item of items) {
      const card = document.createElement("div");
      card.className = "media-card";

      const thumbWrap = document.createElement("div");
      thumbWrap.className = "card-thumb-wrap";

      const fallback = document.createElement("div");
      fallback.className = "thumb-placeholder";
      fallback.textContent = item.category === "video" ? "▶" : item.category === "audio" ? "♪" : "▢";
      thumbWrap.appendChild(fallback);

      const img = document.createElement("img");
      img.loading = "lazy";
      img.alt = item.name;
      img.src = buildMediaUrl(item.thumbnailUrl);
      img.style.position = "absolute";
      img.style.inset = "0";
      img.onload = () => { fallback.style.display = "none"; };
      img.onerror = () => { img.remove(); };
      thumbWrap.appendChild(img);

      const typeChip = document.createElement("span");
      typeChip.className = "card-type-chip";
      typeChip.textContent = item.category;
      thumbWrap.appendChild(typeChip);

      const favBtn = document.createElement("button");
      favBtn.className = `card-fav-btn ${isFavorite(item.id) ? "active" : ""}`;
      favBtn.title = "Toggle favorite";
      favBtn.textContent = isFavorite(item.id) ? "♥" : "♡";
      favBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        const active = toggleFavorite(item);
        favBtn.classList.toggle("active", active);
        favBtn.textContent = active ? "♥" : "♡";
      });
      thumbWrap.appendChild(favBtn);

      if (item.durationMs > 0) {
        const badge = document.createElement("span");
        badge.className = "card-badge";
        badge.textContent = formatDuration(item.durationMs);
        thumbWrap.appendChild(badge);
      } else if (item.width > 0 && item.height > 0) {
        const badge = document.createElement("span");
        badge.className = "card-badge";
        badge.textContent = `${item.width}×${item.height}`;
        thumbWrap.appendChild(badge);
      }

      const body = document.createElement("div");
      body.className = "card-body";

      const title = document.createElement("div");
      title.className = "card-title";
      title.textContent = item.name;

      const meta = document.createElement("div");
      meta.className = "card-meta";
      const subParts = [formatBytes(item.size)];
      if (item.artist) subParts.unshift(item.artist);
      else if (item.album) subParts.unshift(item.album);
      meta.textContent = subParts.join(" • ");

      body.appendChild(title);
      body.appendChild(meta);
      card.appendChild(thumbWrap);
      card.appendChild(body);

      card.addEventListener("click", () => openMediaItem(item, items));
      fragment.appendChild(card);
    }
    container.appendChild(fragment);
  }

  function openMediaItem(item, siblingList) {
    recordRecent(item);
    if (item.category === "video") {
      state.videoList = siblingList.filter((it) => it.category === "video");
      state.videoIndex = state.videoList.findIndex((it) => it.id === item.id);
      openVideoModal(item);
    } else if (item.category === "image") {
      state.photoList = siblingList.filter((it) => it.category === "image");
      state.photoIndex = state.photoList.findIndex((it) => it.id === item.id);
      openPhotoModal(item);
    } else if (item.category === "audio") {
      state.audioQueue = siblingList.filter((it) => it.category === "audio");
      state.audioIndex = state.audioQueue.findIndex((it) => it.id === item.id);
      playAudioItem(item);
    }
  }

  // Video Player
  function openVideoModal(item) {
    els.audioElement.pause();
    els.videoErrorBanner.hidden = true;
    els.videoTitle.textContent = item.name;
    els.videoMeta.textContent = `${item.mimeType} • ${formatBytes(item.size)}${item.durationMs > 0 ? " • " + formatDuration(item.durationMs) : ""}`;
    els.btnVideoFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnVideoFav.classList.toggle("active", isFavorite(item.id));
    els.videoModal.hidden = false;

    const savedTime = Number(state.resumeMap[item.id] || 0);
    els.videoElement.src = buildMediaUrl(item.streamUrl);
    els.videoElement.playbackRate = Number(els.videoSpeedSelect.value || 1);

    els.videoElement.onloadedmetadata = () => {
      if (savedTime > 5 && savedTime < els.videoElement.duration - 5) {
        els.videoElement.currentTime = savedTime;
        toast(`Resumed at ${formatDuration(savedTime * 1000)}`);
      }
      els.videoElement.play().catch(() => {});
    };

    els.videoElement.ontimeupdate = () => {
      if (els.videoElement.currentTime > 3) {
        state.resumeMap[item.id] = Math.floor(els.videoElement.currentTime);
        saveJson(STORAGE_KEYS.RESUME, state.resumeMap);
      }
    };

    els.videoElement.onerror = () => {
      els.videoErrorBanner.hidden = false;
      els.videoErrorBanner.textContent =
        `Unable to play "${item.name}". Your browser may not support this video codec (${item.mimeType}) or the phone server became unreachable.`;
    };

    els.btnPrevVideo.disabled = state.videoIndex <= 0;
    els.btnNextVideo.disabled = state.videoIndex < 0 || state.videoIndex >= state.videoList.length - 1;
  }

  function closeVideoModal() {
    els.videoElement.pause();
    els.videoElement.removeAttribute("src");
    els.videoElement.load();
    els.videoModal.hidden = true;
  }

  // Photo Viewer
  function openPhotoModal(item) {
    state.photoZoom = 1;
    els.photoElement.style.transform = "scale(1)";
    els.photoTitle.textContent = item.name;
    els.photoMeta.textContent = `${item.width && item.height ? `${item.width}×${item.height} • ` : ""}${formatBytes(item.size)} • ${item.mimeType}`;
    els.btnPhotoFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnPhotoFav.classList.toggle("active", isFavorite(item.id));
    els.photoLoading.hidden = false;
    els.photoModal.hidden = false;

    els.photoElement.onload = () => { els.photoLoading.hidden = true; };
    els.photoElement.onerror = () => {
      els.photoLoading.hidden = false;
      els.photoLoading.textContent = "Could not load original photo.";
    };
    els.photoElement.src = buildMediaUrl(item.streamUrl);

    els.btnPrevPhoto.disabled = state.photoIndex <= 0;
    els.btnNextPhoto.disabled = state.photoIndex < 0 || state.photoIndex >= state.photoList.length - 1;
  }

  function closePhotoModal() {
    els.photoModal.hidden = true;
    els.photoElement.removeAttribute("src");
  }

  function adjustPhotoZoom(delta) {
    state.photoZoom = Math.min(4, Math.max(0.5, state.photoZoom + delta));
    els.photoElement.style.transform = `scale(${state.photoZoom})`;
  }

  // Music Player
  function playAudioItem(item) {
    els.musicDock.hidden = false;
    els.musicTitle.textContent = item.name;
    els.musicArtist.textContent = [item.artist, item.album].filter(Boolean).join(" • ") || item.mimeType;
    els.btnMusicFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnMusicFav.classList.toggle("active", isFavorite(item.id));

    els.musicArtFallback.hidden = false;
    els.musicArtwork.hidden = true;
    els.musicArtwork.onload = () => {
      els.musicArtwork.hidden = false;
      els.musicArtFallback.hidden = true;
    };
    els.musicArtwork.src = buildMediaUrl(item.thumbnailUrl);

    els.audioElement.src = buildMediaUrl(item.streamUrl);
    els.audioElement.volume = Number(els.musicVolume.value);
    els.audioElement.play().then(() => {
      els.btnPlayPause.textContent = "❚❚";
    }).catch(() => {
      els.btnPlayPause.textContent = "▶";
    });

    if ("mediaSession" in navigator) {
      try {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: item.name,
          artist: item.artist || "AirMedia Server",
          album: item.album || ""
        });
      } catch {
        // Ignore if unsupported
      }
    }
    renderQueue();
  }

  function playNextTrack() {
    if (state.audioQueue.length === 0) return;
    if (state.repeatMode === "one") {
      els.audioElement.currentTime = 0;
      els.audioElement.play().catch(() => {});
      return;
    }
    if (state.shuffle && state.audioQueue.length > 1) {
      let next = state.audioIndex;
      while (next === state.audioIndex) {
        next = Math.floor(Math.random() * state.audioQueue.length);
      }
      state.audioIndex = next;
    } else {
      state.audioIndex += 1;
      if (state.audioIndex >= state.audioQueue.length) {
        if (state.repeatMode === "all") state.audioIndex = 0;
        else return;
      }
    }
    const track = state.audioQueue[state.audioIndex];
    recordRecent(track);
    playAudioItem(track);
  }

  function playPrevTrack() {
    if (state.audioQueue.length === 0) return;
    if (els.audioElement.currentTime > 4) {
      els.audioElement.currentTime = 0;
      return;
    }
    state.audioIndex = (state.audioIndex - 1 + state.audioQueue.length) % state.audioQueue.length;
    const track = state.audioQueue[state.audioIndex];
    recordRecent(track);
    playAudioItem(track);
  }

  function stopAudio() {
    els.audioElement.pause();
    els.audioElement.removeAttribute("src");
    els.audioElement.load();
    els.musicDock.hidden = true;
    els.queueDrawer.hidden = true;
  }

  function renderQueue() {
    els.queueList.textContent = "";
    state.audioQueue.forEach((track, idx) => {
      const btn = document.createElement("button");
      btn.className = `queue-item ${idx === state.audioIndex ? "active" : ""}`;
      const title = document.createElement("div");
      title.textContent = track.name;
      const sub = document.createElement("div");
      sub.className = "queue-item-sub";
      sub.textContent = [track.artist || "Unknown artist", formatDuration(track.durationMs)].join(" • ");
      btn.appendChild(title);
      btn.appendChild(sub);
      btn.addEventListener("click", () => {
        state.audioIndex = idx;
        playAudioItem(track);
      });
      els.queueList.appendChild(btn);
    });
  }

  // Formatters
  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "0 B";
    const units = ["B", "KB", "MB", "GB", "TB"];
    const i = Math.min(units.length - 1, Math.floor(Math.log(bytes) / Math.log(1024)));
    return `${(bytes / Math.pow(1024, i)).toFixed(i === 0 ? 0 : 1)} ${units[i]}`;
  }

  function formatDuration(ms) {
    if (!ms || ms <= 0) return "0:00";
    const totalSec = Math.floor(ms / 1000);
    const h = Math.floor(totalSec / 3600);
    const m = Math.floor((totalSec % 3600) / 60);
    const s = totalSec % 60;
    return h > 0
      ? `${h}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`
      : `${m}:${String(s).padStart(2, "0")}`;
  }

  // Bind Events
  els.btnMobileMenu.addEventListener("click", () => els.sidebar.classList.toggle("open"));

  els.navItems.forEach((btn) => {
    btn.addEventListener("click", () => setSection(btn.dataset.section));
  });

  document.querySelectorAll("[data-jump]").forEach((el) => {
    el.addEventListener("click", () => setSection(el.dataset.jump));
  });

  els.btnSidebarDisconnect.addEventListener("click", disconnect);
  els.btnSettingsDisconnect.addEventListener("click", disconnect);

  els.btnReconnect.addEventListener("click", async () => {
    if (!state.sessionToken) {
      showConnectView();
      return;
    }
    try {
      await testConnection(state.baseUrl);
      setConnectionStatus("connected", "Connected");
      toast("Connection verified", "ok");
      await loadCurrentSection();
    } catch (err) {
      setConnectionStatus("error", "Unavailable");
      toast(err.message, "err");
    }
  });

  els.btnTestConnection.addEventListener("click", async () => {
    try {
      const info = await testConnection(els.serverUrlInput.value);
      setConnectionStatus("disconnected", "Reachable");
      showConnectFeedback(`Reachable! Found AirMedia v${info.version} on ${info.deviceModel || "Android"}. Enter your 6-digit PIN to pair.`, true);
    } catch (err) {
      setConnectionStatus("error", "Unavailable");
      showConnectFeedback(err.message, false);
    }
  });

  els.connectForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const url = els.serverUrlInput.value.trim();
    const pin = els.pinInput.value.trim();
    if (!url || !pin) {
      showConnectFeedback("Enter both the server URL and the 6-digit pairing PIN.", false);
      return;
    }
    els.btnConnectSubmit.disabled = true;
    try {
      await pairWithServer(url, { pin });
      els.pinInput.value = "";
    } catch (err) {
      setConnectionStatus("error", "Auth failed");
      showConnectFeedback(err.message, false);
    } finally {
      els.btnConnectSubmit.disabled = false;
    }
  });

  els.searchInput.addEventListener("input", () => {
    clearTimeout(state.searchTimer);
    state.searchTimer = setTimeout(() => {
      state.searchQuery = els.searchInput.value;
      if (state.section === "dashboard") {
        setSection("all");
      } else {
        state.page = 1;
        loadCurrentSection();
      }
    }, 250);
  });

  els.sortSelect.addEventListener("change", () => {
    state.sort = els.sortSelect.value;
    state.page = 1;
    loadCurrentSection();
  });

  els.btnSortOrder.addEventListener("click", () => {
    state.order = state.order === "desc" ? "asc" : "desc";
    els.btnSortOrder.textContent = state.order === "desc" ? "Desc ↓" : "Asc ↑";
    state.page = 1;
    loadCurrentSection();
  });

  els.btnRefreshLibrary.addEventListener("click", () => loadCurrentSection());
  els.btnPrevPage.addEventListener("click", () => {
    if (state.page > 1) { state.page--; loadCurrentSection(); }
  });
  els.btnNextPage.addEventListener("click", () => {
    if (state.page < state.totalPages) { state.page++; loadCurrentSection(); }
  });

  els.btnSettingsTest.addEventListener("click", async () => {
    try {
      const info = await testConnection(els.settingsServerUrl.value);
      toast(`Server reachable (${info.deviceModel || "Android"})`, "ok");
    } catch (err) {
      toast(err.message, "err");
    }
  });

  els.btnSettingsSaveUrl.addEventListener("click", () => {
    const url = normalizeBaseUrl(els.settingsServerUrl.value);
    if (!url) return;
    localStorage.setItem(STORAGE_KEYS.SERVER_URL, url);
    state.baseUrl = url;
    clearSession();
    showConnectView("Server address updated. Enter the PIN or scan the new QR code to pair.");
  });

  els.btnClearHistory.addEventListener("click", () => {
    state.recent = [];
    state.resumeMap = {};
    saveJson(STORAGE_KEYS.RECENT, []);
    saveJson(STORAGE_KEYS.RESUME, {});
    toast("Recently played history cleared", "ok");
  });

  els.btnClearFavorites.addEventListener("click", () => {
    state.favorites = [];
    saveJson(STORAGE_KEYS.FAVORITES, []);
    toast("Favorites cleared", "ok");
  });

  // Video Controls
  els.btnCloseVideo.addEventListener("click", closeVideoModal);
  els.btnVideoFav.addEventListener("click", () => {
    const item = state.videoList[state.videoIndex];
    if (!item) return;
    const active = toggleFavorite(item);
    els.btnVideoFav.textContent = active ? "♥" : "♡";
    els.btnVideoFav.classList.toggle("active", active);
  });
  els.btnPrevVideo.addEventListener("click", () => {
    if (state.videoIndex > 0) {
      state.videoIndex--;
      openVideoModal(state.videoList[state.videoIndex]);
    }
  });
  els.btnNextVideo.addEventListener("click", () => {
    if (state.videoIndex < state.videoList.length - 1) {
      state.videoIndex++;
      openVideoModal(state.videoList[state.videoIndex]);
    }
  });
  els.videoSpeedSelect.addEventListener("change", () => {
    els.videoElement.playbackRate = Number(els.videoSpeedSelect.value || 1);
  });
  els.btnVideoPip.addEventListener("click", async () => {
    try {
      if (document.pictureInPictureElement) await document.exitPictureInPicture();
      else if (els.videoElement.requestPictureInPicture) await els.videoElement.requestPictureInPicture();
      else toast("Picture-in-Picture is not supported in this browser");
    } catch {
      toast("Unable to enter Picture-in-Picture");
    }
  });
  els.btnVideoFullscreen.addEventListener("click", () => {
    if (els.videoElement.requestFullscreen) els.videoElement.requestFullscreen().catch(() => {});
  });

  // Photo Controls
  els.btnClosePhoto.addEventListener("click", closePhotoModal);
  els.btnPhotoFav.addEventListener("click", () => {
    const item = state.photoList[state.photoIndex];
    if (!item) return;
    const active = toggleFavorite(item);
    els.btnPhotoFav.textContent = active ? "♥" : "♡";
    els.btnPhotoFav.classList.toggle("active", active);
  });
  els.btnZoomIn.addEventListener("click", () => adjustPhotoZoom(0.35));
  els.btnZoomOut.addEventListener("click", () => adjustPhotoZoom(-0.35));
  els.btnZoomReset.addEventListener("click", () => {
    state.photoZoom = 1;
    els.photoElement.style.transform = "scale(1)";
  });
  els.btnPrevPhoto.addEventListener("click", () => {
    if (state.photoIndex > 0) {
      state.photoIndex--;
      openPhotoModal(state.photoList[state.photoIndex]);
    }
  });
  els.btnNextPhoto.addEventListener("click", () => {
    if (state.photoIndex < state.photoList.length - 1) {
      state.photoIndex++;
      openPhotoModal(state.photoList[state.photoIndex]);
    }
  });

  // Music Controls
  els.btnPlayPause.addEventListener("click", () => {
    if (els.audioElement.paused) {
      els.audioElement.play().catch(() => {});
    } else {
      els.audioElement.pause();
    }
  });
  els.audioElement.addEventListener("play", () => { els.btnPlayPause.textContent = "❚❚"; });
  els.audioElement.addEventListener("pause", () => { els.btnPlayPause.textContent = "▶"; });
  els.audioElement.addEventListener("ended", playNextTrack);
  els.audioElement.addEventListener("timeupdate", () => {
    const cur = els.audioElement.currentTime || 0;
    const dur = els.audioElement.duration || 0;
    els.musicCurrentTime.textContent = formatDuration(cur * 1000);
    els.musicDuration.textContent = formatDuration(dur * 1000);
    if (dur > 0) els.musicSeek.value = String((cur / dur) * 100);
  });
  els.musicSeek.addEventListener("input", () => {
    const dur = els.audioElement.duration || 0;
    if (dur > 0) els.audioElement.currentTime = (Number(els.musicSeek.value) / 100) * dur;
  });
  els.musicVolume.addEventListener("input", () => {
    els.audioElement.volume = Number(els.musicVolume.value);
    els.audioElement.muted = false;
  });
  els.btnMuteAudio.addEventListener("click", () => {
    els.audioElement.muted = !els.audioElement.muted;
    els.btnMuteAudio.textContent = els.audioElement.muted ? "🔇" : "🔊";
  });
  els.btnNextTrack.addEventListener("click", playNextTrack);
  els.btnPrevTrack.addEventListener("click", playPrevTrack);
  els.btnShuffle.addEventListener("click", () => {
    state.shuffle = !state.shuffle;
    els.btnShuffle.classList.toggle("active", state.shuffle);
    toast(state.shuffle ? "Shuffle enabled" : "Shuffle disabled");
  });
  els.btnRepeat.addEventListener("click", () => {
    state.repeatMode = state.repeatMode === "off" ? "all" : state.repeatMode === "all" ? "one" : "off";
    els.btnRepeat.classList.toggle("active", state.repeatMode !== "off");
    els.btnRepeat.textContent = state.repeatMode === "one" ? "↻1" : "↻";
    toast(`Repeat: ${state.repeatMode}`);
  });
  els.btnMusicFav.addEventListener("click", () => {
    const track = state.audioQueue[state.audioIndex];
    if (!track) return;
    const active = toggleFavorite(track);
    els.btnMusicFav.textContent = active ? "♥" : "♡";
    els.btnMusicFav.classList.toggle("active", active);
  });
  els.btnToggleQueue.addEventListener("click", () => { els.queueDrawer.hidden = !els.queueDrawer.hidden; });
  els.btnCloseQueue.addEventListener("click", () => { els.queueDrawer.hidden = true; });
  els.btnCloseMusic.addEventListener("click", stopAudio);

  // Global Keyboard Shortcuts
  document.addEventListener("keydown", (e) => {
    const tag = (e.target && e.target.tagName) ? e.target.tagName.toLowerCase() : "";
    if (tag === "input" || tag === "textarea" || tag === "select") return;

    if (!els.videoModal.hidden) {
      if (e.key === "Escape") closeVideoModal();
      else if (e.key === " ") {
        e.preventDefault();
        if (els.videoElement.paused) els.videoElement.play().catch(() => {});
        else els.videoElement.pause();
      } else if (e.key === "ArrowRight") els.videoElement.currentTime += 10;
      else if (e.key === "ArrowLeft") els.videoElement.currentTime = Math.max(0, els.videoElement.currentTime - 10);
      else if (e.key.toLowerCase() === "f" && els.videoElement.requestFullscreen) {
        els.videoElement.requestFullscreen().catch(() => {});
      } else if (e.key.toLowerCase() === "m") {
        els.videoElement.muted = !els.videoElement.muted;
      }
      return;
    }

    if (!els.photoModal.hidden) {
      if (e.key === "Escape") closePhotoModal();
      else if (e.key === "ArrowRight" && state.photoIndex < state.photoList.length - 1) {
        state.photoIndex++;
        openPhotoModal(state.photoList[state.photoIndex]);
      } else if (e.key === "ArrowLeft" && state.photoIndex > 0) {
        state.photoIndex--;
        openPhotoModal(state.photoList[state.photoIndex]);
      } else if (e.key === "+" || e.key === "=") adjustPhotoZoom(0.35);
      else if (e.key === "-") adjustPhotoZoom(-0.35);
    }
  });

  // Boot & QR Hash Auto-Pair
  async function init() {
    state.baseUrl = detectInitialServerUrl();
    els.serverUrlInput.value = state.baseUrl;

    const hash = location.hash || "";
    if (hash.startsWith("#pair=")) {
      const qrToken = decodeURIComponent(hash.slice(6));
      // Immediately clear token from browser URL bar & history
      history.replaceState(null, "", location.pathname + location.search);
      const targetUrl = state.baseUrl || location.origin;
      try {
        await pairWithServer(targetUrl, { token: qrToken });
        return;
      } catch (err) {
        showConnectView(`QR pairing failed: ${err.message}. Enter the 6-digit PIN manually.`);
        return;
      }
    }

    showConnectView();
  }

  init();
})();
