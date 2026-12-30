(() => {
  "use strict";

  const STORAGE_KEYS = {
    SERVER_URL: "airmedia.serverUrl",
    FAVORITES: "airmedia.favorites",
    RECENT: "airmedia.recentlyPlayed",
    RESUME: "airmedia.resumePositions"
  };

  // Security: sessionToken & mediaTicket stay strictly in JS memory, never in localStorage.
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
    photoPanX: 0,
    photoPanY: 0,
    photoDragging: false,
    photoDragStartX: 0,
    photoDragStartY: 0,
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
    sidebarBackdrop: document.getElementById("sidebarBackdrop"),
    btnMobileMenu: document.getElementById("btnMobileMenu"),
    navItems: Array.from(document.querySelectorAll(".nav-item")),
    filterPills: Array.from(document.querySelectorAll(".pill-btn")),
    quickFilterPills: document.getElementById("quickFilterPills"),
    searchInput: document.getElementById("searchInput"),
    sidebarStatusDot: document.getElementById("sidebarStatusDot"),
    sidebarStatusText: document.getElementById("sidebarStatusText"),
    btnSidebarDisconnect: document.getElementById("btnSidebarDisconnect"),
    topStatusDot: document.getElementById("topStatusDot"),
    topStatusText: document.getElementById("topStatusText"),
    btnReconnect: document.getElementById("btnReconnect"),
    offlineBanner: document.getElementById("offlineBanner"),
    btnOfflineRetry: document.getElementById("btnOfflineRetry"),

    connectView: document.getElementById("connectView"),
    connectTitle: document.getElementById("connectTitle"),
    connectSubtitle: document.getElementById("connectSubtitle"),
    launcherSteps: document.getElementById("launcherSteps"),
    launcherActions: document.getElementById("launcherActions"),
    btnLaunchDirect: document.getElementById("btnLaunchDirect"),
    launcherPreview: document.getElementById("launcherPreview"),
    pinPairingBlock: document.getElementById("pinPairingBlock"),
    advancedPairDetails: document.getElementById("advancedPairDetails"),
    advancedPairBody: document.getElementById("advancedPairBody"),
    mixedContentAlert: document.getElementById("mixedContentAlert"),
    directPhoneLink: document.getElementById("directPhoneLink"),
    connectForm: document.getElementById("connectForm"),
    serverUrlInput: document.getElementById("serverUrlInput"),
    serverUrlHint: document.getElementById("serverUrlHint"),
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
    statDocs: document.getElementById("statDocs"),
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
    screenContainer: document.getElementById("screenContainer"),
    screenMirrorImg: document.getElementById("screenMirrorImg"),
    screenMirrorWaiting: document.getElementById("screenMirrorWaiting"),
    screenMirrorStatus: document.getElementById("screenMirrorStatus"),
    screenMirrorWrap: document.getElementById("screenMirrorWrap"),
    btnScreenFullscreen: document.getElementById("btnScreenFullscreen"),
    btnScreenSound: document.getElementById("btnScreenSound"),
    btnScreenRecord: document.getElementById("btnScreenRecord"),
    screenQuality: document.getElementById("screenQuality"),
    screenControlText: document.getElementById("screenControlText"),
    btnScreenSendText: document.getElementById("btnScreenSendText"),
    settingsServerUrl: document.getElementById("settingsServerUrl"),
    btnSettingsTest: document.getElementById("btnSettingsTest"),
    btnSettingsSaveUrl: document.getElementById("btnSettingsSaveUrl"),
    btnSettingsDisconnect: document.getElementById("btnSettingsDisconnect"),
    settingsServerInfo: document.getElementById("settingsServerInfo"),
    btnClearHistory: document.getElementById("btnClearHistory"),
    btnClearFavorites: document.getElementById("btnClearFavorites"),

    videoModal: document.getElementById("videoModal"),
    videoStage: document.getElementById("videoStage"),
    videoTitle: document.getElementById("videoTitle"),
    videoMeta: document.getElementById("videoMeta"),
    videoCounter: document.getElementById("videoCounter"),
    videoElement: document.getElementById("videoElement"),
    videoSpinner: document.getElementById("videoSpinner"),
    videoErrorBanner: document.getElementById("videoErrorBanner"),
    btnVideoDownload: document.getElementById("btnVideoDownload"),
    btnVideoFav: document.getElementById("btnVideoFav"),
    btnVideoDelete: document.getElementById("btnVideoDelete"),
    btnCloseVideo: document.getElementById("btnCloseVideo"),
    btnPrevVideo: document.getElementById("btnPrevVideo"),
    btnNextVideo: document.getElementById("btnNextVideo"),
    videoSpeedSelect: document.getElementById("videoSpeedSelect"),
    btnVideoPip: document.getElementById("btnVideoPip"),
    btnVideoFullscreen: document.getElementById("btnVideoFullscreen"),

    photoModal: document.getElementById("photoModal"),
    photoModalCard: document.getElementById("photoModalCard"),
    photoTitle: document.getElementById("photoTitle"),
    photoMeta: document.getElementById("photoMeta"),
    photoCounter: document.getElementById("photoCounter"),
    photoStage: document.getElementById("photoStage"),
    photoFrame: document.getElementById("photoFrame"),
    photoElement: document.getElementById("photoElement"),
    photoLoading: document.getElementById("photoLoading"),
    btnPhotoDownload: document.getElementById("btnPhotoDownload"),
    btnPhotoFav: document.getElementById("btnPhotoFav"),
    btnPhotoDelete: document.getElementById("btnPhotoDelete"),
    btnZoomOut: document.getElementById("btnZoomOut"),
    btnZoomReset: document.getElementById("btnZoomReset"),
    btnZoomIn: document.getElementById("btnZoomIn"),
    btnPhotoFullscreen: document.getElementById("btnPhotoFullscreen"),
    btnClosePhoto: document.getElementById("btnClosePhoto"),
    btnPrevPhoto: document.getElementById("btnPrevPhoto"),
    btnNextPhoto: document.getElementById("btnNextPhoto"),

    docModal: document.getElementById("docModal"),
    docTitle: document.getElementById("docTitle"),
    docMeta: document.getElementById("docMeta"),
    btnDocFav: document.getElementById("btnDocFav"),
    btnDocDelete: document.getElementById("btnDocDelete"),
    btnDocOpenTab: document.getElementById("btnDocOpenTab"),
    btnDocDownload: document.getElementById("btnDocDownload"),
    btnCloseDoc: document.getElementById("btnCloseDoc"),
    docPdfFrame: document.getElementById("docPdfFrame"),
    docTextPreview: document.getElementById("docTextPreview"),
    docFallbackCard: document.getElementById("docFallbackCard"),
    docFallbackBadge: document.getElementById("docFallbackBadge"),
    docFallbackName: document.getElementById("docFallbackName"),
    docFallbackInfo: document.getElementById("docFallbackInfo"),
    btnDocFallbackDownload: document.getElementById("btnDocFallbackDownload"),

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
    queueCount: document.getElementById("queueCount"),
    btnClearQueue: document.getElementById("btnClearQueue"),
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
    try { localStorage.setItem(key, JSON.stringify(value)); } catch {}
  }

  function normalizeBaseUrl(raw) {
    const cleaned = (raw || "").trim().replace(/\/+$/, "");
    if (!cleaned) return "";
    if (!/^https?:\/\//i.test(cleaned)) return `http://${cleaned}`;
    return cleaned;
  }

  function isSafeHttpUrl(url) {
    try {
      const parsed = new URL(url);
      return parsed.protocol === "http:" || parsed.protocol === "https:";
    } catch {
      return false;
    }
  }

  function isPrivateOrLocalHttpUrl(url) {
    try {
      const parsed = new URL(url);
      if (parsed.protocol !== "http:") return false;
      const h = parsed.hostname.toLowerCase();
      if (h === "localhost" || h === "127.0.0.1" || h.endsWith(".local")) return true;
      const parts = h.split(".").map((p) => (/^\d+$/.test(p) ? Number(p) : -1));
      if (parts.length !== 4 || parts.some((n) => n < 0 || n > 255)) return false;
      return (
        parts[0] === 10 ||
        (parts[0] === 192 && parts[1] === 168) ||
        (parts[0] === 172 && parts[1] >= 16 && parts[1] <= 31)
      );
    } catch {
      return false;
    }
  }

  function isExternalHostPage() {
    return location.protocol === "https:" || location.protocol === "file:";
  }

  function needsDirectLaunch(rawUrl) {
    if (!isExternalHostPage()) return false;
    const trimmed = (rawUrl || "").trim();
    if (!trimmed) return true;
    const normalized = normalizeBaseUrl(trimmed);
    if (!isSafeHttpUrl(normalized)) return true;
    if (location.protocol === "file:") return true;
    return isPrivateOrLocalHttpUrl(normalized);
  }

  function detectInitialServerUrl() {
    try {
      const qp = new URLSearchParams(location.search).get("server");
      if (qp) {
        const normalizedQp = normalizeBaseUrl(qp);
        if (isSafeHttpUrl(normalizedQp)) return normalizedQp;
      }
    } catch {}
    const saved = localStorage.getItem(STORAGE_KEYS.SERVER_URL);
    if (location.protocol === "http:" && !location.hostname.endsWith(".github.io") && location.hostname !== "localhost" && location.hostname !== "127.0.0.1") {
      return location.origin;
    }
    if (saved && isSafeHttpUrl(saved)) return normalizeBaseUrl(saved);
    return "";
  }

  function launchDirectPlayer(rawUrl, qrToken = null) {
    const normalized = normalizeBaseUrl(rawUrl);
    if (!normalized || !isSafeHttpUrl(normalized)) {
      showConnectFeedback("Enter your phone's address first, e.g. http://192.168.1.5:8765", false);
      els.serverUrlInput.focus();
      return;
    }
    localStorage.setItem(STORAGE_KEYS.SERVER_URL, normalized);
    const target = qrToken
      ? `${normalized}/#pair=${encodeURIComponent(qrToken)}`
      : normalized;
    location.assign(target);
  }

  function updateMixedContentHint(rawUrl) {
    const trimmed = (rawUrl || "").trim();
    const normalized = normalizeBaseUrl(trimmed);
    const launcherMode = needsDirectLaunch(trimmed);

    // Toggle Hosted Launcher Mode (Option 1: redirect HTTPS/file:// directly to phone LAN HTTP player)
    els.launcherSteps.hidden = !launcherMode;
    els.launcherActions.hidden = !launcherMode;
    els.advancedPairDetails.hidden = !launcherMode;
    els.mixedContentAlert.hidden = true;

    if (launcherMode) {
      els.connectTitle.textContent = "Launch AirMedia Player";
      els.connectSubtitle.textContent = "Enter your Android phone's Wi-Fi address to open the full media player directly — zero browser blocks, full LAN speed.";
      els.serverUrlHint.textContent = "Example: 192.168.1.5:8765 (shown on your phone after tapping Start Server).";
      if (els.pinPairingBlock.parentElement !== els.advancedPairBody) {
        els.advancedPairBody.appendChild(els.pinPairingBlock);
      }
      if (trimmed && isSafeHttpUrl(normalized)) {
        els.btnLaunchDirect.textContent = "Open Player →";
        els.launcherPreview.textContent = `Opens ${normalized} directly on your Wi-Fi`;
      } else {
        els.btnLaunchDirect.textContent = "Open Player →";
        els.launcherPreview.textContent = "Redirects straight to your phone's built-in player";
      }
      if (location.protocol === "file:" && trimmed && isSafeHttpUrl(normalized)) {
        els.directPhoneLink.href = normalized;
        els.directPhoneLink.textContent = normalized;
      }
    } else {
      els.connectTitle.textContent = "Connect to AirMedia Server";
      els.connectSubtitle.textContent = "Stream videos, photos, and music directly from your Android phone over local Wi-Fi — no cables, no cloud uploads.";
      els.serverUrlHint.textContent = "Shown on your phone after tapping Start Server. Never hardcoded.";
      if (els.pinPairingBlock.parentElement !== els.connectForm) {
        els.connectForm.insertBefore(els.pinPairingBlock, els.advancedPairDetails);
      }
      els.advancedPairDetails.open = false;
    }
  }

  function toast(message, kind = "info") {
    const node = document.createElement("div");
    node.className = `toast ${kind}`;
    node.textContent = message;
    els.toastStack.appendChild(node);
    setTimeout(() => node.remove(), 3600);
  }

  function setSidebarOpen(open) {
    els.sidebar.classList.toggle("open", open);
    els.sidebarBackdrop.hidden = !open;
  }

  function setConnectionStatus(kind, label) {
    const cls = kind === "connected" ? "connected" : kind === "connecting" ? "connecting" : kind === "error" ? "error" : "";
    [els.sidebarStatusDot, els.topStatusDot].forEach((dot) => { dot.className = `status-dot ${cls}`; });
    els.sidebarStatusText.textContent = label;
    els.topStatusText.textContent = label;
    els.statConn.textContent = label;
    els.btnSidebarDisconnect.hidden = kind !== "connected";
    els.offlineBanner.hidden = !(kind === "error" && state.sessionToken);
  }

  function showConnectFeedback(message, ok) {
    els.connectFeedback.hidden = false;
    els.connectFeedback.className = `connect-status-box ${ok ? "ok" : "err"}`;
    els.connectFeedback.textContent = message;
  }

  async function apiFetch(path, options = {}, requiresAuth = true) {
    const base = normalizeBaseUrl(state.baseUrl);
    if (!base || !isSafeHttpUrl(base)) throw new Error("Please configure a valid Android Server URL first.");

    const headers = Object.assign({}, options.headers || {});
    if (requiresAuth && state.sessionToken) headers.Authorization = `Bearer ${state.sessionToken}`;
    if (options.body && !headers["Content-Type"]) headers["Content-Type"] = "application/json";

    let res;
    try {
      res = await fetch(`${base}${path}`, Object.assign({}, options, { headers }));
    } catch {
      setConnectionStatus("error", "Unavailable");
      throw new Error("Cannot reach phone server. Check Wi-Fi and verify the server is running.");
    }

    let payload = null;
    try { payload = await res.json(); } catch { payload = { success: false, message: `Server responded with HTTP ${res.status}` }; }

    if (res.status === 401 && requiresAuth) {
      clearSession();
      showConnectView("Session expired or revoked. Please pair again.");
      throw new Error(payload.message || "Authentication required.");
    }
    if (!res.ok || !payload.success) {
      throw new Error(payload.message || `Request failed (${res.status})`);
    }
    setConnectionStatus("connected", "Connected");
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
    if (!url || !isSafeHttpUrl(url)) throw new Error("Enter a valid URL, e.g. http://192.168.1.100:8765");
    setConnectionStatus("connecting", "Connecting…");
    let res;
    try {
      res = await fetch(`${url}/api/status`, { method: "GET" });
    } catch {
      const hint = location.protocol === "file:"
        ? `Browser blocked local file:// request. Open ${url} directly in a new browser tab instead.`
        : "Could not reach server. Confirm both devices are on the same Wi-Fi, turn off Brave Shields/VPN if active, and try opening the phone URL directly.";
      throw new Error(hint);
    }
    if (!res.ok) throw new Error(`Server returned HTTP ${res.status}`);
    const payload = await res.json();
    if (!payload.success) throw new Error(payload.message || "Unexpected response.");
    return payload.data;
  }

  async function pairWithServer(targetUrl, { token = null, pin = null } = {}) {
    const url = normalizeBaseUrl(targetUrl);
    if (!url || !isSafeHttpUrl(url)) throw new Error("Enter a valid Android Server URL.");
    state.baseUrl = url;
    localStorage.setItem(STORAGE_KEYS.SERVER_URL, url);

    setConnectionStatus("connecting", "Pairing…");
    const body = {};
    if (token) body.token = token;
    if (pin) body.pin = pin.replace(/\s+/g, "");

    const payload = await apiFetch("/api/pair", { method: "POST", body: JSON.stringify(body) }, false);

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
      } catch {}
    }, 60 * 60 * 1000);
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
        await apiFetch("/api/revoke", { method: "POST", body: JSON.stringify({ clientId: state.clientId }) });
      } catch {}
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
    const url = state.baseUrl || detectInitialServerUrl();
    els.serverUrlInput.value = url;
    updateMixedContentHint(url);
    if (errorMsg) showConnectFeedback(errorMsg, false);
    else els.connectFeedback.hidden = true;
  }

  function showWorkspaceView() {
    els.connectView.hidden = true;
    els.workspaceView.hidden = false;
  }


  // Screen mirror: live phone screen (MJPEG) from /api/screen/stream.
  let screenMirrorTimer = null;
  async function refreshScreenMirror() {
    try {
      const res = await apiFetch("/api/screen/status");
      const active = !!(res.data && res.data.active);
      if (els.screenMirrorStatus) {
        els.screenMirrorStatus.textContent = active
          ? "Mirror is live — phone screen is showing above"
          : "Mirror is off — start it from the AirMedia app on your phone";
      }
      if (els.screenMirrorWaiting) els.screenMirrorWaiting.hidden = active;
      if (els.screenMirrorImg) {
        els.screenMirrorImg.hidden = !active;
        if (active && !els.screenMirrorImg.src) {
          els.screenMirrorImg.src = buildMediaUrl("/api/screen/stream") + "&t=" + Date.now();
        }
        if (!active && els.screenMirrorImg.src) els.screenMirrorImg.removeAttribute("src");
      }
    } catch (e) { /* server unreachable; next poll retries */ }
  }
  function startScreenMirrorPolling() {
    refreshScreenMirror();
    if (screenMirrorTimer) clearInterval(screenMirrorTimer);
    screenMirrorTimer = setInterval(refreshScreenMirror, 3000);
  }
  function stopScreenMirrorPolling() {
    if (screenMirrorTimer) clearInterval(screenMirrorTimer);
    screenMirrorTimer = null;
    if (els.screenMirrorImg) els.screenMirrorImg.removeAttribute("src");
    stopScreenSound();
  }
  if (els.btnScreenFullscreen) {
    els.btnScreenFullscreen.addEventListener("click", () => {
      if (els.screenMirrorWrap && els.screenMirrorWrap.requestFullscreen) {
        els.screenMirrorWrap.requestFullscreen().catch(() => {});
      }
    });
  }


  // Screen mirror sound: raw PCM from /api/screen/audio via WebAudio.
  let screenSound = null;
  async function toggleScreenSound() {
    if (screenSound) { stopScreenSound(); return; }
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) { toast("This browser cannot play mirror sound"); return; }
    const ctx = new AudioCtx({ sampleRate: 48000 });
    const controller = new AbortController();
    screenSound = { ctx, controller, nextTime: 0 };
    if (els.btnScreenSound) els.btnScreenSound.textContent = "Sound on laptop: On";
    try {
      const res = await fetch(buildMediaUrl("/api/screen/audio"), { signal: controller.signal });
      if (!res.ok || !res.body) throw new Error("audio stream failed");
      const reader = res.body.getReader();
      let leftover = new Uint8Array(0);
      while (screenSound && screenSound.controller === controller) {
        const { done, value } = await reader.read();
        if (done) break;
        if (!value || !value.length) continue;
        const merged = new Uint8Array(leftover.length + value.length);
        merged.set(leftover); merged.set(value, leftover.length);
        const usable = merged.length - (merged.length % 4);
        leftover = merged.slice(usable);
        if (!usable) continue;
        const frames = usable / 4;
        const buffer = ctx.createBuffer(2, frames, 48000);
        const left = buffer.getChannelData(0);
        const right = buffer.getChannelData(1);
        const view = new DataView(merged.buffer, merged.byteOffset, usable);
        for (let i = 0; i < frames; i++) {
          left[i] = view.getInt16(i * 4, true) / 32768;
          right[i] = view.getInt16(i * 4 + 2, true) / 32768;
        }
        // Drift correction: if sound has fallen far behind the picture,
        // drop this chunk so it catches up instead of staying late.
        if ((screenSound.nextTime || 0) - ctx.currentTime > 0.45) continue;
        const source = ctx.createBufferSource();
        source.buffer = buffer;
        source.connect(ctx.destination);
        if (screenSound.recordDest) source.connect(screenSound.recordDest);
        const startAt = Math.max(ctx.currentTime + 0.12, screenSound.nextTime || 0);
        source.start(startAt);
        screenSound.nextTime = startAt + buffer.duration;
      }
    } catch (e) {
      if (screenSound && screenSound.controller === controller) {
        toast("Mirror sound stopped. Start mirror on the phone, then try again.");
      }
    } finally {
      if (screenSound && screenSound.controller === controller) stopScreenSound();
    }
  }
  function stopScreenSound() {
    if (!screenSound) return;
    const current = screenSound;
    screenSound = null;
    try { current.controller.abort(); } catch (e) {}
    try { current.ctx.close(); } catch (e) {}
    if (els.btnScreenSound) els.btnScreenSound.textContent = "Sound on laptop: Off";
  }
  if (els.btnScreenSound) els.btnScreenSound.addEventListener("click", toggleScreenSound);


  // Phone control + quality + recording for the Screen Mirror page.
  async function controlPost(path, body) {
    try {
      await apiFetch(path, { method: "POST", body: JSON.stringify(body || {}) });
      return true;
    } catch (e) {
      toast(e.message || "Phone control failed");
      return false;
    }
  }
  function mirrorPoint(event) {
    const img = els.screenMirrorImg;
    const rect = img.getBoundingClientRect();
    if (!rect.width || !rect.height) return null;
    // Account for object-fit: contain letterboxing inside the img box.
    const naturalRatio = (img.naturalWidth || rect.width) / (img.naturalHeight || rect.height);
    const boxRatio = rect.width / rect.height;
    let drawW = rect.width, drawH = rect.height, offX = 0, offY = 0;
    if (naturalRatio > boxRatio) { drawH = rect.width / naturalRatio; offY = (rect.height - drawH) / 2; }
    else { drawW = rect.height * naturalRatio; offX = (rect.width - drawW) / 2; }
    const x = (event.clientX - rect.left - offX) / drawW;
    const y = (event.clientY - rect.top - offY) / drawH;
    if (x < 0 || x > 1 || y < 0 || y > 1) return null;
    return { x, y };
  }
  if (els.screenMirrorImg) {
    let dragStart = null;
    els.screenMirrorImg.style.cursor = "pointer";
    els.screenMirrorImg.addEventListener("pointerdown", (e) => { dragStart = mirrorPoint(e); });
    els.screenMirrorImg.addEventListener("pointerup", (e) => {
      const end = mirrorPoint(e);
      if (!dragStart || !end) { dragStart = null; return; }
      const dx = Math.abs(end.x - dragStart.x), dy = Math.abs(end.y - dragStart.y);
      if (dx < 0.02 && dy < 0.02) controlPost("/api/control/tap", end);
      else controlPost("/api/control/swipe", { fromX: dragStart.x, fromY: dragStart.y, toX: end.x, toY: end.y, durationMs: 280 });
      dragStart = null;
    });
  }
  document.querySelectorAll("[data-control-global]").forEach((btn) => {
    btn.addEventListener("click", () => controlPost("/api/control/global", { action: btn.dataset.controlGlobal }));
  });
  if (els.btnScreenSendText) {
    els.btnScreenSendText.addEventListener("click", async () => {
      const text = els.screenControlText ? els.screenControlText.value : "";
      if (!text) return;
      if (await controlPost("/api/control/text", { text })) els.screenControlText.value = "";
    });
  }
  if (els.screenQuality) {
    els.screenQuality.addEventListener("change", () => {
      controlPost("/api/screen/quality", { mode: els.screenQuality.value });
    });
  }
  // Mirror recording: draw the MJPEG image to a canvas, save as WebM.
  let mirrorRecording = null;
  function toggleMirrorRecording() {
    if (mirrorRecording) { mirrorRecording.recorder.stop(); return; }
    const img = els.screenMirrorImg;
    if (!img || img.hidden || !img.naturalWidth) { toast("Pehle mirror Start karo, phir Record dabao"); return; }
    const canvas = document.createElement("canvas");
    canvas.width = img.naturalWidth; canvas.height = img.naturalHeight;
    const ctx2d = canvas.getContext("2d");
    const drawTimer = setInterval(() => {
      if (img.naturalWidth && canvas.width !== img.naturalWidth) {
        canvas.width = img.naturalWidth; canvas.height = img.naturalHeight;
      }
      try { ctx2d.drawImage(img, 0, 0, canvas.width, canvas.height); } catch (e) {}
    }, 50);
    const stream = canvas.captureStream(20);
    if (screenSound && screenSound.ctx) {
      try {
        const dest = screenSound.ctx.createMediaStreamDestination();
        screenSound.recordDest = dest;
        dest.stream.getAudioTracks().forEach((t) => stream.addTrack(t));
      } catch (e) {}
    }
    const chunks = [];
    const recorder = new MediaRecorder(stream, { mimeType: "video/webm" });
    recorder.ondataavailable = (e) => { if (e.data && e.data.size) chunks.push(e.data); };
    recorder.onstop = () => {
      clearInterval(drawTimer);
      mirrorRecording = null;
      if (els.btnScreenRecord) els.btnScreenRecord.textContent = "Record";
      const blob = new Blob(chunks, { type: "video/webm" });
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = "AirMedia-Mirror-" + new Date().toISOString().slice(0, 19).replace(/[:T]/g, "-") + ".webm";
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 4000);
      toast("Recording save ho gayi", "ok");
    };
    mirrorRecording = { recorder, drawTimer };
    recorder.start(500);
    if (els.btnScreenRecord) els.btnScreenRecord.textContent = "Stop recording";
    toast("Recording chal rahi hai…", "ok");
  }
  if (els.btnScreenRecord) els.btnScreenRecord.addEventListener("click", toggleMirrorRecording);

  async function setSection(section) {
    state.section = section;
    state.page = 1;
    setSidebarOpen(false);
    els.navItems.forEach((btn) => btn.classList.toggle("active", btn.dataset.section === section));
    els.filterPills.forEach((btn) => btn.classList.toggle("active", btn.dataset.filter === section));
    if (!state.sessionToken) return;
    await loadCurrentSection();
  }

  async function loadCurrentSection() {
    const s = state.section;
    const isMediaTab = s === "all" || s === "video" || s === "image" || s === "audio" || s === "document";
    els.dashboardContainer.hidden = s !== "dashboard";
    els.mediaContainer.hidden = (s === "dashboard" || s === "settings" || s === "screen");
    els.settingsContainer.hidden = s !== "settings";
    if (els.screenContainer) els.screenContainer.hidden = s !== "screen";
    if (s !== "screen") stopScreenMirrorPolling();
    els.libraryControls.hidden = !isMediaTab;
    els.quickFilterPills.hidden = !isMediaTab;

    const titles = {
      dashboard: ["Dashboard", `Streaming from ${state.baseUrl}`],
      all: ["All Media", "Videos, photos, music, and documents from your Android phone"],
      video: ["Videos", "Direct HTTP byte-range streaming with instant seeking"],
      image: ["Photos", "Lazy-loaded gallery previews and zoomable lightbox"],
      audio: ["Music", "Queue, shuffle, repeat, and album artwork playback"],
      document: ["Documents", "Browse PDFs, Office files, text files, and archives from your phone"],
      favorites: ["Favorites", "Saved locally in this browser"],
      recent: ["Recently Played", "Resume videos or replay recent files"],
      screen: ["Screen Mirror", "Your phone screen, live on this laptop — no download needed"],
      settings: ["Settings", "Manage connection URL, history, and shortcuts"]
    };
    const [t, sub] = titles[s] || titles.all;
    els.viewTitle.textContent = t;
    els.viewSubtitle.textContent = sub;

    if (s === "screen") startScreenMirrorPolling();
    else if (s === "dashboard") await loadDashboard();
    else if (s === "settings") await loadSettingsInfo();
    else if (s === "favorites") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.favorites), "No favorites yet. Tap the heart icon on any item.");
      els.paginationBar.hidden = true;
    } else if (s === "recent") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.recent), "No recently played items yet.", true);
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
      els.statDocs.textContent = String(statsRes.data.totalDocuments || 0);
      renderMediaGrid(els.recentAddedGrid, addedRes.data, "No media found on your phone yet.");
      renderMediaGrid(els.recentPlayedDashGrid, state.recent.slice(0, 4), "Play any video, photo, song, or document to see it here.", true);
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

  function isFavorite(id) { return state.favorites.some((item) => item.id === id); }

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

  function removeRecent(id) {
    state.recent = state.recent.filter((it) => it.id !== id);
    saveJson(STORAGE_KEYS.RECENT, state.recent);
    if (state.section === "recent") {
      renderMediaGrid(els.mediaGrid, filterLocalItems(state.recent), "No recently played items yet.", true);
    } else if (state.section === "dashboard") {
      renderMediaGrid(els.recentPlayedDashGrid, state.recent.slice(0, 4), "Play any video, photo, or song to see it here.", true);
    }
  }

  // Delete from dashboard: removes the file from the phone itself.
  // Photos/videos/audio may need one confirmation tap inside the phone app
  // (Android rule); PDFs/documents delete directly.
  async function deleteMediaItem(item, triggerBtn) {
    if (!item) return;
    const ok = window.confirm(
      `Delete "${item.name}" from your phone permanently?\n\nThis removes the original file from the phone, not just from this list.`
    );
    if (!ok) return;
    if (triggerBtn) triggerBtn.disabled = true;
    try {
      const res = await apiFetch(`/api/media/${item.id}`, { method: "DELETE" });
      const status = res.data && res.data.status;
      if (status === "needs_phone_confirmation") {
        toast("Confirm on your phone: open the AirMedia app and tap Allow delete", "info");
        pollUntilDeleted(item);
      } else {
        onItemDeleted(item);
      }
    } catch (err) {
      toast(err.message || "Delete failed", "err");
    } finally {
      if (triggerBtn) triggerBtn.disabled = false;
    }
  }

  function pollUntilDeleted(item) {
    let tries = 0;
    const timer = setInterval(async () => {
      tries += 1;
      if (tries > 40) { clearInterval(timer); return; }
      try {
        await apiFetch(`/api/media/${item.id}`);
      } catch (err) {
        // Item is gone from the phone once the detail request fails with 404.
        if (String(err.message || "").toLowerCase().includes("not found") ||
            String(err.message || "").toLowerCase().includes("unavailable")) {
          clearInterval(timer);
          onItemDeleted(item);
        }
      }
    }, 3000);
  }

  function onItemDeleted(item) {
    state.favorites = state.favorites.filter((it) => it.id !== item.id);
    state.recent = state.recent.filter((it) => it.id !== item.id);
    delete state.resumeMap[item.id];
    saveJson(STORAGE_KEYS.FAVORITES, state.favorites);
    saveJson(STORAGE_KEYS.RECENT, state.recent);
    saveJson(STORAGE_KEYS.RESUME, state.resumeMap);
    if (!els.photoModal.hidden) closePhotoModal();
    if (!els.videoModal.hidden) closeVideoModal();
    if (!els.docModal.hidden) closeDocumentModal();
    toast(`Deleted from phone: ${item.name}`, "ok");
    loadCurrentSection();
  }

  function renderMediaGrid(container, items, emptyMessage, allowRemoveRecent = false) {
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
      if (item.category === "document") {
        const ext = (item.extension || item.name.split(".").pop() || "DOC").slice(0, 6).toUpperCase();
        fallback.className = `doc-ext-badge ${docBadgeClass(ext)}`;
        fallback.textContent = ext;
      } else {
        fallback.className = "thumb-placeholder";
        fallback.textContent = item.category === "video" ? "▶" : item.category === "audio" ? "♪" : "▢";
      }
      thumbWrap.appendChild(fallback);

      const isPdf = item.category === "document" && (
        (item.mimeType || "").toLowerCase() === "application/pdf" ||
        (item.extension || "").toLowerCase() === "pdf" ||
        (item.name || "").toLowerCase().endsWith(".pdf")
      );
      if (item.category !== "document" || isPdf) {
        const img = document.createElement("img");
        img.loading = "lazy";
        img.alt = item.name;
        img.src = buildMediaUrl(item.thumbnailUrl);
        img.onload = () => { fallback.style.display = "none"; };
        img.onerror = () => { img.remove(); };
        thumbWrap.appendChild(img);
      }

      const typeChip = document.createElement("span");
      typeChip.className = "card-type-chip";
      typeChip.textContent = item.category === "document" ? "doc" : item.category;
      thumbWrap.appendChild(typeChip);

      const topActions = document.createElement("div");
      topActions.className = "card-actions-top";

      const favBtn = document.createElement("button");
      favBtn.type = "button";
      favBtn.className = `card-fav-btn ${isFavorite(item.id) ? "active" : ""}`;
      favBtn.title = "Toggle favorite";
      favBtn.textContent = isFavorite(item.id) ? "♥" : "♡";
      favBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        const active = toggleFavorite(item);
        favBtn.classList.toggle("active", active);
        favBtn.textContent = active ? "♥" : "♡";
      });
      topActions.appendChild(favBtn);

      if (allowRemoveRecent) {
        const rmBtn = document.createElement("button");
        rmBtn.type = "button";
        rmBtn.className = "card-fav-btn";
        rmBtn.title = "Remove from history";
        rmBtn.textContent = "×";
        rmBtn.addEventListener("click", (e) => {
          e.stopPropagation();
          removeRecent(item.id);
        });
        topActions.appendChild(rmBtn);
      }
      thumbWrap.appendChild(topActions);

      const resumeSec = Number(state.resumeMap[item.id] || 0);
      if (item.category === "video" && resumeSec > 5) {
        const resumePill = document.createElement("span");
        resumePill.className = "card-resume-pill";
        resumePill.textContent = `Resume ${formatDuration(resumeSec * 1000)}`;
        thumbWrap.appendChild(resumePill);
      }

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
      const deleteBtn = document.createElement("button");
      deleteBtn.type = "button";
      deleteBtn.className = "card-delete-btn";
      deleteBtn.textContent = "Delete from phone";
      deleteBtn.title = "Delete this file from the phone";
      deleteBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        deleteMediaItem(item, deleteBtn);
      });
      body.appendChild(deleteBtn);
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
    } else if (item.category === "document") {
      openDocumentModal(item);
    }
  }

  let activeDocItem = null;

  function docBadgeClass(extUpper) {
    const e = (extUpper || "").toLowerCase();
    if (e === "pdf") return "pdf";
    if (["doc", "docx", "rtf", "odt"].includes(e)) return "office";
    if (["xls", "xlsx", "csv", "ods"].includes(e)) return "sheet";
    if (["ppt", "pptx", "odp"].includes(e)) return "slide";
    if (["zip", "rar", "7z", "tar", "gz"].includes(e)) return "archive";
    return "";
  }

  async function openDocumentModal(item) {
    activeDocItem = item;
    const ext = (item.extension || (item.name.includes(".") ? item.name.split(".").pop() : "") || "FILE").toLowerCase();
    const extUpper = ext.slice(0, 6).toUpperCase();
    const isPdf = (item.mimeType || "").toLowerCase() === "application/pdf" || ext === "pdf";
    const isText = ["txt", "md", "csv", "json", "log"].includes(ext) ||
      (item.mimeType || "").toLowerCase().startsWith("text/plain");

    const inlineUrl = buildMediaUrl(item.streamUrl);
    const downloadUrl = buildMediaUrl(`${item.streamUrl}?download=1`);

    els.docTitle.textContent = item.name;
    els.docMeta.textContent = `${extUpper} • ${formatBytes(item.size)} • ${item.mimeType}`;
    els.btnDocFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnDocFav.classList.toggle("active", isFavorite(item.id));
    els.btnDocOpenTab.href = inlineUrl;
    els.btnDocDownload.href = downloadUrl;
    els.btnDocDownload.setAttribute("download", item.name);
    els.btnDocFallbackDownload.href = downloadUrl;
    els.btnDocFallbackDownload.setAttribute("download", item.name);

    els.docPdfFrame.hidden = true;
    els.docPdfFrame.src = "about:blank";
    els.docTextPreview.hidden = true;
    els.docTextPreview.textContent = "";
    els.docFallbackCard.hidden = true;
    els.docModal.hidden = false;

    if (isPdf) {
      els.docPdfFrame.hidden = false;
      els.docPdfFrame.src = inlineUrl;
    } else if (isText) {
      els.docTextPreview.hidden = false;
      els.docTextPreview.textContent = "Loading preview…";
      try {
        const res = await fetch(inlineUrl);
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const text = await res.text();
        const maxLen = 256 * 1024;
        els.docTextPreview.textContent = text.length > maxLen
          ? `${text.slice(0, maxLen)}\n\n— Preview truncated at 256 KB. Click Download for the full file. —`
          : text;
      } catch (err) {
        els.docTextPreview.textContent = `Could not load text preview (${err.message}). Click Download instead.`;
      }
    } else {
      els.docFallbackBadge.className = `doc-ext-badge lg ${docBadgeClass(extUpper)}`;
      els.docFallbackBadge.textContent = extUpper;
      els.docFallbackName.textContent = item.name;
      els.docFallbackInfo.textContent = `${extUpper} files (${formatBytes(item.size)}) cannot be previewed directly inside the browser. Click below to download and open it on your laptop.`;
      els.docFallbackCard.hidden = false;
    }
  }

  function closeDocumentModal() {
    els.docModal.hidden = true;
    els.docPdfFrame.src = "about:blank";
    els.docTextPreview.textContent = "";
    activeDocItem = null;
  }

  // Video Player
  function openVideoModal(item) {
    els.audioElement.pause();
    els.videoErrorBanner.hidden = true;
    els.videoSpinner.hidden = false;
    els.videoTitle.textContent = item.name;
    els.videoMeta.textContent = `${item.mimeType} • ${formatBytes(item.size)}${item.durationMs > 0 ? " • " + formatDuration(item.durationMs) : ""}`;
    els.videoCounter.textContent = state.videoList.length > 1 ? `${state.videoIndex + 1} / ${state.videoList.length}` : "";
    els.btnVideoFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnVideoFav.classList.toggle("active", isFavorite(item.id));
    const url = buildMediaUrl(item.streamUrl);
    els.btnVideoDownload.href = url;
    els.btnVideoDownload.setAttribute("download", item.name);
    els.videoModal.hidden = false;

    const savedTime = Number(state.resumeMap[item.id] || 0);
    els.videoElement.src = url;
    els.videoElement.playbackRate = Number(els.videoSpeedSelect.value || 1);

    els.videoElement.onwaiting = () => { els.videoSpinner.hidden = false; };
    els.videoElement.onseeking = () => { els.videoSpinner.hidden = false; };
    els.videoElement.oncanplay = () => { els.videoSpinner.hidden = true; };
    els.videoElement.onplaying = () => { els.videoSpinner.hidden = true; };
    els.videoElement.onseeked = () => { els.videoSpinner.hidden = true; };

    els.videoElement.onloadedmetadata = () => {
      if (savedTime > 5 && savedTime < els.videoElement.duration - 5) {
        els.videoElement.currentTime = savedTime;
        toast(`Resumed at ${formatDuration(savedTime * 1000)}`);
      }
      els.videoElement.play().catch(() => { els.videoSpinner.hidden = true; });
    };

    els.videoElement.ontimeupdate = () => {
      if (els.videoElement.currentTime > 3) {
        state.resumeMap[item.id] = Math.floor(els.videoElement.currentTime);
        saveJson(STORAGE_KEYS.RESUME, state.resumeMap);
      }
    };

    els.videoElement.onerror = () => {
      els.videoSpinner.hidden = true;
      els.videoErrorBanner.hidden = false;
      els.videoErrorBanner.textContent =
        `Unable to play "${item.name}". Your browser may not support this codec (${item.mimeType}) or the phone server became unreachable.`;
    };

    els.btnPrevVideo.disabled = state.videoIndex <= 0;
    els.btnNextVideo.disabled = state.videoIndex < 0 || state.videoIndex >= state.videoList.length - 1;
  }

  function closeVideoModal() {
    els.videoElement.pause();
    els.videoElement.removeAttribute("src");
    els.videoElement.load();
    els.videoSpinner.hidden = true;
    els.videoModal.hidden = true;
  }

  // Photo Viewer with Zoom, Pan, Wheel & Fullscreen
  function applyPhotoTransform() {
    if (state.photoZoom <= 1) {
      state.photoPanX = 0;
      state.photoPanY = 0;
    }
    els.photoElement.style.transform = `translate(${state.photoPanX}px, ${state.photoPanY}px) scale(${state.photoZoom})`;
  }

  function openPhotoModal(item) {
    state.photoZoom = 1;
    state.photoPanX = 0;
    state.photoPanY = 0;
    applyPhotoTransform();
    els.photoTitle.textContent = item.name;
    els.photoMeta.textContent = `${item.width && item.height ? `${item.width}×${item.height} • ` : ""}${formatBytes(item.size)} • ${item.mimeType}`;
    els.photoCounter.textContent = state.photoList.length > 1 ? `${state.photoIndex + 1} / ${state.photoList.length}` : "";
    els.btnPhotoFav.textContent = isFavorite(item.id) ? "♥" : "♡";
    els.btnPhotoFav.classList.toggle("active", isFavorite(item.id));
    const url = buildMediaUrl(item.streamUrl);
    els.btnPhotoDownload.href = url;
    els.btnPhotoDownload.setAttribute("download", item.name);
    els.photoLoading.textContent = "Loading original…";
    els.photoLoading.hidden = false;
    els.photoModalCard.style.width = "";
    els.photoModal.hidden = false;

    els.photoElement.onload = () => {
      els.photoLoading.hidden = true;
      fitPhotoCardToRatio();
    };
    els.photoElement.onerror = () => {
      els.photoLoading.hidden = false;
      els.photoLoading.textContent = "Could not load original photo.";
    };
    els.photoElement.src = url;

    els.btnPrevPhoto.disabled = state.photoIndex <= 0;
    els.btnNextPhoto.disabled = state.photoIndex < 0 || state.photoIndex >= state.photoList.length - 1;
  }

  // Size the preview card from the photo's own aspect ratio, so a portrait
  // photo opens in a tall card and a landscape photo in a wide card.
  function fitPhotoCardToRatio() {
    const img = els.photoElement;
    if (!img.naturalWidth || !img.naturalHeight) return;
    const ratio = img.naturalWidth / img.naturalHeight;
    const stageH = window.innerHeight * 0.74;
    const maxW = Math.min(1140, window.innerWidth * 0.96);
    const minW = Math.min(680, maxW);
    const idealW = stageH * ratio;
    els.photoModalCard.style.width = `${Math.round(Math.max(minW, Math.min(maxW, idealW)))}px`;
  }

  function closePhotoModal() {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    els.photoModal.hidden = true;
    els.photoElement.removeAttribute("src");
  }

  function adjustPhotoZoom(delta) {
    state.photoZoom = Math.min(4, Math.max(0.5, Number((state.photoZoom + delta).toFixed(2))));
    applyPhotoTransform();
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
    els.audioElement.play().then(() => { els.btnPlayPause.textContent = "❚❚"; }).catch(() => { els.btnPlayPause.textContent = "▶"; });

    if ("mediaSession" in navigator) {
      try {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: item.name,
          artist: item.artist || "AirMedia Server",
          album: item.album || ""
        });
      } catch {}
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
      while (next === state.audioIndex) next = Math.floor(Math.random() * state.audioQueue.length);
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
    if (els.audioElement.currentTime > 4) { els.audioElement.currentTime = 0; return; }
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
    els.queueCount.textContent = String(state.audioQueue.length);
    els.queueList.textContent = "";
    state.audioQueue.forEach((track, idx) => {
      const row = document.createElement("div");
      row.className = "queue-row";

      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `queue-item ${idx === state.audioIndex ? "active" : ""}`;
      const title = document.createElement("div");
      title.className = "queue-item-title";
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

      const rm = document.createElement("button");
      rm.type = "button";
      rm.className = "icon-btn sm";
      rm.title = "Remove from queue";
      rm.textContent = "×";
      rm.addEventListener("click", () => {
        state.audioQueue.splice(idx, 1);
        if (idx < state.audioIndex) state.audioIndex--;
        else if (idx === state.audioIndex && state.audioQueue.length > 0) {
          state.audioIndex = Math.min(state.audioIndex, state.audioQueue.length - 1);
          playAudioItem(state.audioQueue[state.audioIndex]);
        } else if (state.audioQueue.length === 0) {
          stopAudio();
          return;
        }
        renderQueue();
      });

      row.appendChild(btn);
      row.appendChild(rm);
      els.queueList.appendChild(row);
    });
  }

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

  // Events
  els.btnMobileMenu.addEventListener("click", () => setSidebarOpen(!els.sidebar.classList.contains("open")));
  els.sidebarBackdrop.addEventListener("click", () => setSidebarOpen(false));
  els.navItems.forEach((btn) => btn.addEventListener("click", () => setSection(btn.dataset.section)));
  els.filterPills.forEach((btn) => btn.addEventListener("click", () => setSection(btn.dataset.filter)));
  document.querySelectorAll("[data-jump]").forEach((el) => {
    el.addEventListener("click", () => setSection(el.dataset.jump));
    el.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); setSection(el.dataset.jump); } });
  });

  els.btnSidebarDisconnect.addEventListener("click", disconnect);
  els.btnSettingsDisconnect.addEventListener("click", disconnect);
  els.serverUrlInput.addEventListener("input", () => updateMixedContentHint(els.serverUrlInput.value));

  async function retryConnection() {
    if (!state.sessionToken) { showConnectView(); return; }
    try {
      await testConnection(state.baseUrl);
      setConnectionStatus("connected", "Connected");
      toast("Connection restored", "ok");
      await loadCurrentSection();
    } catch (err) {
      setConnectionStatus("error", "Unavailable");
      toast(err.message, "err");
    }
  }
  els.btnReconnect.addEventListener("click", retryConnection);
  els.btnOfflineRetry.addEventListener("click", retryConnection);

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

  els.btnLaunchDirect.addEventListener("click", () => {
    launchDirectPlayer(els.serverUrlInput.value);
  });

  els.connectForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const url = els.serverUrlInput.value.trim();
    const pin = els.pinInput.value.trim();
    if (needsDirectLaunch(url) && !pin) {
      launchDirectPlayer(url);
      return;
    }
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
      if (state.section === "dashboard") setSection("all");
      else { state.page = 1; loadCurrentSection(); }
    }, 250);
  });

  els.sortSelect.addEventListener("change", () => { state.sort = els.sortSelect.value; state.page = 1; loadCurrentSection(); });
  els.btnSortOrder.addEventListener("click", () => {
    state.order = state.order === "desc" ? "asc" : "desc";
    els.btnSortOrder.textContent = state.order === "desc" ? "Desc ↓" : "Asc ↑";
    state.page = 1;
    loadCurrentSection();
  });
  els.btnRefreshLibrary.addEventListener("click", () => loadCurrentSection());
  els.btnPrevPage.addEventListener("click", () => { if (state.page > 1) { state.page--; loadCurrentSection(); } });
  els.btnNextPage.addEventListener("click", () => { if (state.page < state.totalPages) { state.page++; loadCurrentSection(); } });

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
    if (!url || !isSafeHttpUrl(url)) { toast("Enter a valid http:// or https:// URL", "err"); return; }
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
  els.videoStage.addEventListener("dblclick", () => {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    else if (els.videoElement.requestFullscreen) els.videoElement.requestFullscreen().catch(() => {});
  });
  els.btnVideoFav.addEventListener("click", () => {
    const item = state.videoList[state.videoIndex];
    if (!item) return;
    const active = toggleFavorite(item);
    els.btnVideoFav.textContent = active ? "♥" : "♡";
    els.btnVideoFav.classList.toggle("active", active);
  });
  els.btnVideoDelete.addEventListener("click", () => {
    deleteMediaItem(state.videoList[state.videoIndex], els.btnVideoDelete);
  });
  els.btnPrevVideo.addEventListener("click", () => {
    if (state.videoIndex > 0) { state.videoIndex--; openVideoModal(state.videoList[state.videoIndex]); }
  });
  els.btnNextVideo.addEventListener("click", () => {
    if (state.videoIndex < state.videoList.length - 1) { state.videoIndex++; openVideoModal(state.videoList[state.videoIndex]); }
  });
  els.videoSpeedSelect.addEventListener("change", () => { els.videoElement.playbackRate = Number(els.videoSpeedSelect.value || 1); });
  els.btnVideoPip.addEventListener("click", async () => {
    try {
      if (document.pictureInPictureElement) await document.exitPictureInPicture();
      else if (els.videoElement.requestPictureInPicture) await els.videoElement.requestPictureInPicture();
      else toast("Picture-in-Picture is not supported in this browser");
    } catch { toast("Unable to enter Picture-in-Picture"); }
  });
  els.btnVideoFullscreen.addEventListener("click", () => {
    if (els.videoElement.requestFullscreen) els.videoElement.requestFullscreen().catch(() => {});
  });

  // Photo Controls (Zoom, Pan, Wheel, Fullscreen)
  els.btnClosePhoto.addEventListener("click", closePhotoModal);
  els.btnPhotoFav.addEventListener("click", () => {
    const item = state.photoList[state.photoIndex];
    if (!item) return;
    const active = toggleFavorite(item);
    els.btnPhotoFav.textContent = active ? "♥" : "♡";
    els.btnPhotoFav.classList.toggle("active", active);
  });
  els.btnPhotoDelete.addEventListener("click", () => {
    deleteMediaItem(state.photoList[state.photoIndex], els.btnPhotoDelete);
  });
  els.btnZoomIn.addEventListener("click", () => adjustPhotoZoom(0.35));
  els.btnZoomOut.addEventListener("click", () => adjustPhotoZoom(-0.35));
  els.btnZoomReset.addEventListener("click", () => { state.photoZoom = 1; applyPhotoTransform(); });
  els.btnPhotoFullscreen.addEventListener("click", () => {
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    else if (els.photoModalCard.requestFullscreen) els.photoModalCard.requestFullscreen().catch(() => {});
  });
  els.btnPrevPhoto.addEventListener("click", () => {
    if (state.photoIndex > 0) { state.photoIndex--; openPhotoModal(state.photoList[state.photoIndex]); }
  });
  els.btnNextPhoto.addEventListener("click", () => {
    if (state.photoIndex < state.photoList.length - 1) { state.photoIndex++; openPhotoModal(state.photoList[state.photoIndex]); }
  });
  els.photoFrame.addEventListener("wheel", (e) => {
    e.preventDefault();
    adjustPhotoZoom(e.deltaY < 0 ? 0.2 : -0.2);
  }, { passive: false });
  els.photoFrame.addEventListener("dblclick", () => {
    state.photoZoom = state.photoZoom > 1 ? 1 : 2;
    applyPhotoTransform();
  });
  els.photoFrame.addEventListener("pointerdown", (e) => {
    if (state.photoZoom <= 1) return;
    state.photoDragging = true;
    state.photoDragStartX = e.clientX - state.photoPanX;
    state.photoDragStartY = e.clientY - state.photoPanY;
    els.photoFrame.classList.add("dragging");
  });
  window.addEventListener("pointermove", (e) => {
    if (!state.photoDragging) return;
    state.photoPanX = e.clientX - state.photoDragStartX;
    state.photoPanY = e.clientY - state.photoDragStartY;
    applyPhotoTransform();
  });
  window.addEventListener("pointerup", () => {
    state.photoDragging = false;
    els.photoFrame.classList.remove("dragging");
  });

  // Music Controls
  els.btnPlayPause.addEventListener("click", () => {
    if (els.audioElement.paused) els.audioElement.play().catch(() => {});
    else els.audioElement.pause();
  });
  els.musicArtwork.addEventListener("click", () => { els.queueDrawer.hidden = !els.queueDrawer.hidden; });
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
  els.btnClearQueue.addEventListener("click", () => { state.audioQueue = []; stopAudio(); toast("Queue cleared"); });
  els.btnCloseMusic.addEventListener("click", stopAudio);

  // Document Modal Controls
  els.btnCloseDoc.addEventListener("click", closeDocumentModal);
  els.btnDocDelete.addEventListener("click", () => {
    deleteMediaItem(activeDocItem, els.btnDocDelete);
  });
  els.btnDocFav.addEventListener("click", () => {
    if (!activeDocItem) return;
    const active = toggleFavorite(activeDocItem);
    els.btnDocFav.textContent = active ? "♥" : "♡";
    els.btnDocFav.classList.toggle("active", active);
  });

  // Global Keyboard Shortcuts
  document.addEventListener("keydown", (e) => {
    const tag = (e.target && e.target.tagName) ? e.target.tagName.toLowerCase() : "";
    if (tag === "input" || tag === "textarea" || tag === "select") return;

    if (!els.docModal.hidden) {
      if (e.key === "Escape") closeDocumentModal();
      return;
    }

    if (!els.videoModal.hidden) {
      if (e.key === "Escape") closeVideoModal();
      else if (e.key === " ") {
        e.preventDefault();
        if (els.videoElement.paused) els.videoElement.play().catch(() => {});
        else els.videoElement.pause();
      } else if (e.key === "ArrowRight") els.videoElement.currentTime += 10;
      else if (e.key === "ArrowLeft") els.videoElement.currentTime = Math.max(0, els.videoElement.currentTime - 10);
      else if (e.key === "ArrowUp") { e.preventDefault(); els.videoElement.volume = Math.min(1, els.videoElement.volume + 0.1); }
      else if (e.key === "ArrowDown") { e.preventDefault(); els.videoElement.volume = Math.max(0, els.videoElement.volume - 0.1); }
      else if (e.key.toLowerCase() === "f" && els.videoElement.requestFullscreen) els.videoElement.requestFullscreen().catch(() => {});
      else if (e.key.toLowerCase() === "m") els.videoElement.muted = !els.videoElement.muted;
      return;
    }

    if (!els.photoModal.hidden) {
      if (e.key === "Escape") closePhotoModal();
      else if (e.key === "ArrowRight" && state.photoIndex < state.photoList.length - 1) { state.photoIndex++; openPhotoModal(state.photoList[state.photoIndex]); }
      else if (e.key === "ArrowLeft" && state.photoIndex > 0) { state.photoIndex--; openPhotoModal(state.photoList[state.photoIndex]); }
      else if (e.key.toLowerCase() === "f" && els.photoModalCard.requestFullscreen) els.photoModalCard.requestFullscreen().catch(() => {});
      else if (e.key === "+" || e.key === "=") adjustPhotoZoom(0.35);
      else if (e.key === "-") adjustPhotoZoom(-0.35);
      return;
    }

    if (!els.musicDock.hidden && e.key === " ") {
      e.preventDefault();
      if (els.audioElement.paused) els.audioElement.play().catch(() => {});
      else els.audioElement.pause();
    } else if (!els.musicDock.hidden && e.key.toLowerCase() === "m") {
      els.audioElement.muted = !els.audioElement.muted;
      els.btnMuteAudio.textContent = els.audioElement.muted ? "🔇" : "🔊";
    }
  });

  // Boot & QR Hash Auto-Pair
  async function init() {
    state.baseUrl = detectInitialServerUrl();
    els.serverUrlInput.value = state.baseUrl;
    updateMixedContentHint(state.baseUrl);

    const hash = location.hash || "";
    if (hash.startsWith("#pair=")) {
      const qrToken = decodeURIComponent(hash.slice(6));
      history.replaceState(null, "", location.pathname + location.search);
      const targetUrl = state.baseUrl || location.origin;
      // On HTTPS / file:// launcher origins, hand off QR pairing straight to the phone's LAN player.
      if (isExternalHostPage() && isPrivateOrLocalHttpUrl(targetUrl)) {
        launchDirectPlayer(targetUrl, qrToken);
        return;
      }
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
