'use strict';

/**
 * Full-featured mobile book reader engine for Листа Android (Huawei Y9a / Android 10+).
 * Supports: Reflow (FB2/FB2.ZIP/EPUB/DOCX/RTF/TXT/MD/HTML/XLSX/CSV), PDF (PdfRenderer),
 * CBZ & Images. Dual reading mode (Book paginated / Scroll), 5 themes + PDF tints,
 * Aa typography studio, edge-swipe brightness, 4-color highlights + notes, bookmarks,
 * footnotes popup, full-text search, TOC & PDF thumbnail grid, TTS mini-player + sleep
 * timer, smooth auto-scroll, volume-key turn, orientation lock, Markdown toggle.
 *
 * Strictly ES2018 compatible (Chromium 79+).
 */
(function (global) {
  var THEME_META = {
    light:   { label: 'Светлая',  bar: '#F6F5F1', dark: false },
    paper:   { label: 'Бумага',   bar: '#F0EADB', dark: false },
    sepia:   { label: 'Сепия',    bar: '#E6DAC1', dark: false },
    dark:    { label: 'Ночь',     bar: '#151D18', dark: true  },
    discord: { label: 'Дискорд',  bar: '#2B2D31', dark: true  },
    amoled:  { label: 'AMOLED',   bar: '#000000', dark: true  }
  };

  var FONT_PRESETS = [
    { id: 'georgia', label: 'Классика',   css: 'Georgia, "Noto Serif", "Droid Serif", serif' },
    { id: 'serif',   label: 'Книжный',    css: '"Noto Serif", "PT Serif", Georgia, serif' },
    { id: 'sans',    label: 'Гротеск',    css: 'Roboto, "Noto Sans", system-ui, sans-serif' },
    { id: 'soft',    label: 'Мягкий',     css: '"Trebuchet MS", "Noto Sans", Roboto, sans-serif' },
    { id: 'mono',    label: 'Моно',       css: '"Roboto Mono", "Droid Sans Mono", monospace' }
  ];

  var TTS_SPEEDS = [0.75, 0.9, 1.0, 1.15, 1.3, 1.5, 1.75, 2.0];
  var ORIENT_MODES = [
    { id: 'auto',      label: 'Поворот' },
    { id: 'portrait',  label: 'Книжн.' },
    { id: 'landscape', label: 'Альбом' }
  ];

  var r = {
    open: false,
    bookId: '',
    book: null,
    renderKind: 'reflow', // 'reflow' | 'pdf' | 'images'
    toc: [],
    chapters: [],
    totalChars: 0,
    pageCount: 0,
    pageRatios: [],
    imagePages: [],
    bookmarks: [],
    highlights: [],

    // Position
    unitIndex: 0,         // current chapter (reflow) or page (pdf/images)
    unitProgress: 0,      // 0..1 within current chapter
    overallProgress: 0,   // 0..1 across book
    chapterTitle: '',
    chapterHtml: '',

    // Paged (CSS multi-column) state
    pagedPage: 0,
    pagedTotal: 1,
    pagedStep: 360,
    pagedPadX: 20,

    // PDF/Image zoom & observer
    mediaZoom: 1,
    mediaObserver: null,
    pdfThumbObserver: null,
    mediaScrollTimer: null,
    zoomHudTimer: 0,

    // UI states
    hudVisible: false,
    brightness: -1,       // -1 = system, 0.02..1.0 manual
    orientIndex: 0,
    pendingJump: null,

    // Reader preferences (persisted in SQLite settings)
    prefs: {
      rTheme: 'light',
      rMode: 'paged',     // 'paged' | 'scroll'
      rFont: 'georgia',
      rSize: 18,
      rLh: 1.66,
      rMargin: 20,
      rAlign: 'justify',  // 'justify' | 'left'
      rIndent: true,
      rHyphens: true,
      rBold: false,
      rWarm: 0,           // 0..65
      rPdfFilter: 'none', // 'none' | 'warm' | 'invert'
      rTtsRate: 1.0,
      rAutoSpeed: 36
    },

    // Selection state
    selText: '',
    selPrefix: '',
    selSuffix: '',
    selTimer: null,

    // TTS state
    ttsActive: false,
    ttsPlaying: false,
    ttsCollapsed: false,
    ttsParas: [],         // DOM elements
    ttsTexts: [],         // strings
    ttsIndex: 0,
    ttsLoadingMsg: '',
    ttsSpeaker: '',
    ttsSleepMode: 'off',  // 'off' | 'timer' | 'chapter'
    ttsSleepEnd: 0,
    ttsSleepInterval: null,
    hasTranscript: false, // PDF: saved text transcript (embedded/OCR)
    pdfLineCache: {},     // PDF: page index -> {lines, text} from getPdfPageText

    // Auto-scroll state
    autoActive: false,
    autoRunning: false,
    autoTouching: false,
    autoRaf: 0,
    autoLastTs: 0,
    autoCarry: 0,

    // Session & timers
    sessionStartTs: 0,
    sessionPages: 0,
    sessionTimer: null,
    saveTimer: null,
    clockTimer: null,
    brightHudTimer: null,
    resizeTimer: null,
    searchQuery: '',
    searchResults: [],
    tocTab: 'toc',
    bound: false
  };

  function $(id) { return document.getElementById(id); }
  function esc(s) { return global.ListaApp.esc(s); }
  function toast(m, ms) { global.ListaApp.showToast(m, ms); }

  function clamp(v, lo, hi) {
    return v < lo ? lo : (v > hi ? hi : v);
  }

  function loadPrefsFromSettings() {
    var s = (global.ListaApp && global.ListaApp.state && global.ListaApp.state.settings) || {};
    var unified = (global.ListaApp && global.ListaApp.getTheme) ? global.ListaApp.getTheme() : (s.appTheme || s.rTheme || 'light');
    r.prefs.rTheme = THEME_META[unified] ? unified : 'light';
    if (s.rMode === 'paged' || s.rMode === 'scroll') r.prefs.rMode = s.rMode;
    if (s.rFont) r.prefs.rFont = s.rFont;
    if (s.rSize) r.prefs.rSize = clamp(parseInt(s.rSize, 10) || 18, 13, 32);
    if (s.rLh) r.prefs.rLh = clamp(parseFloat(s.rLh) || 1.66, 1.25, 2.2);
    if (s.rMargin) r.prefs.rMargin = clamp(parseInt(s.rMargin, 10) || 20, 10, 44);
    if (s.rAlign === 'left' || s.rAlign === 'justify') r.prefs.rAlign = s.rAlign;
    if (s.rIndent !== undefined) r.prefs.rIndent = s.rIndent !== '0';
    if (s.rHyphens !== undefined) r.prefs.rHyphens = s.rHyphens !== '0';
    if (s.rBold !== undefined) r.prefs.rBold = s.rBold === '1';
    if (s.rWarm !== undefined) r.prefs.rWarm = clamp(parseInt(s.rWarm, 10) || 0, 0, 65);
    if (s.rPdfFilter) r.prefs.rPdfFilter = s.rPdfFilter;
    if (s.rTtsRate) r.prefs.rTtsRate = clamp(parseFloat(s.rTtsRate) || 1.0, 0.5, 2.5);
    if (s.rAutoSpeed) r.prefs.rAutoSpeed = clamp(parseInt(s.rAutoSpeed, 10) || 36, 10, 120);
    if (s.rBrightness !== undefined && s.rBrightness !== '') {
      var bv = parseFloat(s.rBrightness);
      r.brightness = (!isNaN(bv) && bv >= 0.02 && bv <= 1) ? bv : -1;
    } else {
      r.brightness = -1;
    }
  }

  function savePref(patch) {
    var payload = {};
    var st = global.ListaApp.state.settings;
    Object.keys(patch).forEach(function (k) {
      r.prefs[k] = patch[k];
      var val = typeof patch[k] === 'boolean' ? (patch[k] ? '1' : '0') : String(patch[k]);
      st[k] = val;
      payload[k] = val;
    });
    global.Bridge.call('saveSettings', payload).catch(function () {});
  }

  function isSettingOn(key, defVal) {
    var s = global.ListaApp.state.settings || {};
    if (s[key] === undefined) return defVal;
    return s[key] !== '0';
  }

  function syncNativeReaderFlags() {
    var volKeys = isSettingOn('volumeKeys', true);
    var volInv = isSettingOn('volumeInvert', false);
    var keepOn = isSettingOn('keepScreenOn', true);
    global.Bridge.setReaderState(r.open, volKeys, volInv);
    global.Bridge.setKeepScreenOn(r.open && keepOn);
  }

  /** TTS line-veil opacity in percent (0–100, default 14). */
  function getTtsVeilPct() {
    var st = (global.ListaApp && global.ListaApp.state && global.ListaApp.state.settings) || {};
    var v = parseInt(st.ttsVeil, 10);
    return isNaN(v) ? 14 : Math.max(0, Math.min(100, v));
  }

  function applyTtsVeil(pct) {
    var mw = $('readerMediaWrap');
    if (mw) {
      var v = Math.max(0, Math.min(100, Number(pct)));
      if (isNaN(v)) v = 14;
      mw.style.setProperty('--tts-veil-a', (v / 100).toFixed(3));
    }
  }

  function applyThemeAndWarm() {
    var view = $('readerView');
    var t = THEME_META[r.prefs.rTheme] ? r.prefs.rTheme : 'light';
    view.setAttribute('data-rtheme', t);
    var meta = THEME_META[t];
    if (r.open) {
      global.Bridge.applySystemBars(meta.bar, meta.bar, meta.dark);
    }
    var alpha = (r.prefs.rWarm / 100) * 0.42;
    $('warmFilterOverlay').style.background = alpha > 0 ? ('rgba(255, 160, 48, ' + alpha.toFixed(3) + ')') : 'rgba(255, 160, 48, 0)';
    var mw = $('readerMediaWrap');
    if (mw) {
      var pf = r.renderKind === 'pdf' ? r.prefs.rPdfFilter : 'none';
      if (pf === 'none') mw.removeAttribute('data-pdf-filter');
      else mw.setAttribute('data-pdf-filter', pf);
      applyTtsVeil(getTtsVeilPct());
    }
  }

  function getFontCss() {
    for (var i = 0; i < FONT_PRESETS.length; i++) {
      if (FONT_PRESETS[i].id === r.prefs.rFont) return FONT_PRESETS[i].css;
    }
    return FONT_PRESETS[0].css;
  }

  function applyArticleTypography(el, isPaged) {
    if (!el) return;
    var p = r.prefs;
    el.style.fontFamily = getFontCss();
    el.style.fontSize = p.rSize + 'px';
    el.style.lineHeight = String(p.rLh);
    el.style.textAlign = p.rAlign;
    el.style.fontWeight = p.rBold ? '600' : '400';
    el.setAttribute('lang', (r.book && r.book.language) ? r.book.language : 'ru');
    el.classList.toggle('indent-on', !!p.rIndent);
    el.classList.toggle('hyphens-on', !!p.rHyphens);
    if (!isPaged) {
      el.style.paddingLeft = p.rMargin + 'px';
      el.style.paddingRight = p.rMargin + 'px';
    }
  }

  function applyMiniBarVisibility() {
    var userWants = isSettingOn('showMiniBar', true);
    var showPill = !!(r.ttsActive && r.ttsCollapsed);
    var bar = $('readerMiniBar');
    var pill = $('ttsMiniPill');
    if (pill) pill.hidden = !showPill;
    if (bar) {
      bar.hidden = !userWants && !showPill;
      bar.classList.toggle('has-tts-pill', showPill);
      bar.classList.toggle('tts-dock-only', showPill && !userWants);
    }
  }

  function syncTtsChrome(reflowPaged) {
    var expanded = !!(r.ttsActive && !r.ttsCollapsed && !r.hudVisible);
    var bar = $('ttsBar');
    var view = $('readerView');
    if (bar) bar.hidden = !expanded;
    if (view) view.classList.toggle('tts-expanded', !!(r.ttsActive && !r.ttsCollapsed));
    var lbl = $('readerTtsLabel');
    if (lbl) lbl.textContent = r.ttsActive ? 'Плеер' : 'Вслух';
    applyMiniBarVisibility();
    if (reflowPaged && r.open && r.renderKind === 'reflow' && r.prefs.rMode === 'paged') {
      layoutPagedColumns(r.unitProgress, false);
      if (r.ttsActive && r.ttsParas[r.ttsIndex]) {
        scrollElementIntoPagedView(r.ttsParas[r.ttsIndex]);
      }
    }
  }

  function setTtsCollapsed(collapsed, silent) {
    var next = !!collapsed;
    if (r.ttsCollapsed === next && r.ttsActive) {
      syncTtsChrome(false);
      return;
    }
    r.ttsCollapsed = next;
    syncTtsChrome(true);
    updateTtsUi();
    if (!silent && next) {
      toast('Панель свёрнута — нажмите на значок внизу, чтобы вернуть', 2000);
    }
  }

  function updateClock() {
    var el = $('miniClock');
    if (!el) return;
    var d = new Date();
    var hh = d.getHours();
    var mm = d.getMinutes();
    el.textContent = (hh < 10 ? '0' : '') + hh + ':' + (mm < 10 ? '0' : '') + mm;
  }

  // ==================== OPEN / CLOSE ====================

  function open(bookId, jumpOpts) {
    if (!r.bound) bindAllOnce();
    stopTts(true);
    stopAutoScroll(true);
    hideSelectionBar();
    loadPrefsFromSettings();

    r.open = true;
    r.bookId = bookId;
    r.pendingJump = jumpOpts || null;
    r.hudVisible = false;
    r.mediaZoom = 1;
    r.searchResults = [];
    r.orientIndex = 0;

    $('shellView').hidden = true;
    $('readerView').hidden = false;
    $('readerTopHud').hidden = true;
    $('readerBottomHud').hidden = true;
    $('readerScrollWrap').hidden = true;
    $('readerPageViewport').hidden = true;
    $('readerMediaWrap').hidden = true;
    showLoading('Открываю книгу…');

    applyThemeAndWarm();
    applyMiniBarVisibility();
    updateClock();
    clearInterval(r.clockTimer);
    r.clockTimer = setInterval(updateClock, 20000);

    global.Bridge.setImmersive(true);
    global.Bridge.setBrightness(r.brightness);
    syncNativeReaderFlags();
    updateOrientLabel();

    global.Bridge.call('openBook', { bookId: bookId }).then(function (desc) {
      if (!r.open || r.bookId !== bookId) return;
      r.book = desc.book;
      r.renderKind = desc.renderKind || 'reflow';
      r.toc = desc.toc || [];
      r.chapters = desc.chapters || [];
      r.totalChars = Number(desc.totalChars) || 0;
      r.pageCount = Number(desc.pageCount) || (r.chapters.length || 1);
      r.pageRatios = desc.pageRatios || [];
      r.imagePages = desc.imagePages || [];
      r.bookmarks = desc.bookmarks || [];
      r.highlights = desc.highlights || [];
      r.hasTranscript = !!desc.hasTranscript;
      r.pdfLineCache = {};

      var fmt = (r.book.format || '').toLowerCase();
      var mdBtn = $('readerMdBtn');
      if (fmt === 'txt' || fmt === 'md') {
        mdBtn.hidden = false;
        mdBtn.classList.toggle('active', !!r.book.markdownEnabled);
      } else {
        mdBtn.hidden = true;
      }

      // TTS & search button availability (PDF speaks via its saved transcript)
      var isReflow = r.renderKind === 'reflow';
      $('readerTtsBtn').style.opacity = (isReflow || r.renderKind === 'pdf') ? '1' : '0.4';
      $('readerSearchBtn').hidden = !isReflow;

      $('readerHudTitle').textContent = r.book.title || 'Книга';
      $('readerHudSub').textContent = r.book.author || fmt.toUpperCase();

      // Determine starting position
      var startUnit = Number(r.book.currentUnit) || 0;
      var startProg = Number(r.book.unitProgress) || 0;
      if (r.pendingJump && r.pendingJump.unit !== undefined) {
        startUnit = Number(r.pendingJump.unit) || 0;
        startProg = Number(r.pendingJump.unitProgress) || 0;
      }

      // Start reading session telemetry
      startSession();

      updateModeButton();
      applyThemeAndWarm();

      if (r.renderKind === 'reflow') {
        startUnit = clamp(startUnit, 0, Math.max(0, r.chapters.length - 1));
        loadChapter(startUnit, startProg, false);
      } else {
        startUnit = clamp(startUnit, 0, Math.max(0, r.pageCount - 1));
        r.unitIndex = startUnit;
        renderMediaReader();
        hideLoading();
        updateProgressUI();
        saveProgressNow(true);
      }
    }).catch(function (err) {
      hideLoading();
      toast((err && err.message) || 'Не удалось открыть книгу', 3400);
      close();
    });
  }

  function close() {
    if (!r.open) return;
    var flushPromise = flushSession(true);
    stopSessionTimer();
    clearTimeout(r.saveTimer);
    saveProgressNow(false);
    stopTts(true);
    stopAutoScroll(true);
    hideSelectionBar();
    destroyMediaObserver();
    clearInterval(r.clockTimer);

    var closedId = r.bookId;
    r.open = false;
    r.bookId = '';
    r.book = null;
    $('readerArticle').innerHTML = '';
    $('readerPageArticle').innerHTML = '';
    $('readerMediaWrap').innerHTML = '';
    $('readerView').hidden = true;
    $('shellView').hidden = false;
    global.Bridge.closeReaderEngine(closedId);
    global.ListaApp.onReaderClosed(flushPromise);
  }

  function showLoading(text) {
    $('readerLoadingText').textContent = text || 'Загрузка…';
    $('readerLoading').hidden = false;
  }

  function hideLoading() {
    $('readerLoading').hidden = true;
  }

  // ==================== SESSION & PROGRESS ====================

  function startSession() {
    r.sessionStartTs = Date.now();
    r.sessionPages = 0;
    stopSessionTimer();
    r.sessionTimer = setInterval(function () {
      flushSession(false, false);
    }, 15000);
  }

  function stopSessionTimer() {
    if (r.sessionTimer) {
      clearInterval(r.sessionTimer);
      r.sessionTimer = null;
    }
  }

  function flushSession(forceShort, useSync) {
    if (!r.open || !r.bookId || !r.sessionStartTs) return Promise.resolve(false);
    var now = Date.now();
    var sec = Math.floor((now - r.sessionStartTs) / 1000);
    var pages = r.sessionPages;
    var minSec = forceShort ? 1 : 3;
    if (sec >= minSec || pages > 0) {
      r.sessionStartTs = now;
      r.sessionPages = 0;
      // Cap a single flush at 5 minutes unless TTS is actively playing with screen off (up to 60 min)
      var cap = (r.ttsActive && r.ttsPlaying) ? 3600 : 300;
      sec = Math.min(Math.max(0, sec), cap);
      if (useSync && global.Bridge.isNative && typeof global.Bridge.recordSessionSync === 'function') {
        global.Bridge.recordSessionSync(r.bookId, sec, pages);
        return Promise.resolve(true);
      }
      return global.Bridge.call('recordSession', { bookId: r.bookId, seconds: sec, pages: pages }).catch(function () { return false; });
    }
    return Promise.resolve(false);
  }

  function computeOverallProgress() {
    if (r.renderKind === 'reflow') {
      var n = r.chapters.length;
      if (n <= 0) return 0;
      var ch = r.chapters[r.unitIndex];
      if (r.totalChars > 0 && ch) {
        var charsDone = (ch.charOffset || 0) + (ch.charCount || 0) * clamp(r.unitProgress, 0, 1);
        var ratio = charsDone / r.totalChars;
        if (r.unitIndex === n - 1 && r.unitProgress >= 0.985) return 1;
        return clamp(ratio, 0, 1);
      }
      var res = (r.unitIndex + clamp(r.unitProgress, 0, 1)) / n;
      return clamp(res, 0, 1);
    } else {
      if (r.pageCount <= 1) return 1;
      return clamp(r.unitIndex / (r.pageCount - 1), 0, 1);
    }
  }

  function scheduleSaveProgress() {
    clearTimeout(r.saveTimer);
    r.saveTimer = setTimeout(function () { saveProgressNow(false); }, 650);
  }

  function saveProgressNow(markOpened) {
    if (!r.bookId) return;
    r.overallProgress = computeOverallProgress();
    global.Bridge.call('saveProgress', {
      bookId: r.bookId,
      unit: r.unitIndex,
      unitProgress: Number(r.unitProgress.toFixed(4)),
      overallProgress: Number(r.overallProgress.toFixed(4)),
      markOpened: !!markOpened
    }).catch(function () {});
  }

  function updateProgressUI() {
    r.overallProgress = computeOverallProgress();
    var pct = Math.round(r.overallProgress * 100);
    var slider = $('readerSlider');

    if (r.renderKind === 'reflow') {
      var chTitle = r.chapterTitle || ('Глава ' + (r.unitIndex + 1));
      $('miniChapter').textContent = chTitle;
      $('sliderChapterLabel').textContent = chTitle + (r.chapters.length > 1 ? (' (' + (r.unitIndex + 1) + '/' + r.chapters.length + ')') : '');

      if (r.prefs.rMode === 'paged') {
        $('miniProgress').textContent = (r.pagedPage + 1) + '/' + r.pagedTotal + ' · ' + pct + '%';
        $('sliderPageLabel').textContent = 'экр. ' + (r.pagedPage + 1) + '/' + r.pagedTotal + ' · ' + pct + '%' + formatEtaSuffix();
      } else {
        $('miniProgress').textContent = pct + '%';
        $('sliderPageLabel').textContent = pct + '%' + formatEtaSuffix();
      }

      slider.min = '0';
      slider.max = '1000';
      slider.value = String(Math.round(r.overallProgress * 1000));
    } else {
      var pNum = r.unitIndex + 1;
      var label = (r.renderKind === 'images' && r.imagePages[r.unitIndex]) ? r.imagePages[r.unitIndex].label : ('Страница ' + pNum);
      $('miniChapter').textContent = label;
      $('miniProgress').textContent = pNum + ' / ' + r.pageCount + ' · ' + pct + '%';
      $('sliderChapterLabel').textContent = (r.book && r.book.rtlMode) ? 'Манга (RTL)' : label;
      $('sliderPageLabel').textContent = pNum + ' / ' + r.pageCount + ' (' + pct + '%)';

      slider.min = '0';
      slider.max = String(Math.max(0, r.pageCount - 1));
      slider.value = String(r.unitIndex);
    }

    updateQuickBookmarkIcon();
  }

  function formatEtaSuffix() {
    if (!r.totalChars || r.overallProgress >= 0.99) return '';
    var remChars = r.totalChars * (1 - r.overallProgress);
    var mins = Math.max(1, Math.round(remChars / 1150));
    if (mins < 60) return ' · ≈' + mins + ' мин';
    var h = Math.floor(mins / 60);
    var m = mins % 60;
    return ' · ≈' + h + 'ч ' + (m > 0 ? (m + 'м') : '');
  }

  function updateModeButton() {
    var isPaged = r.prefs.rMode === 'paged';
    $('readerModeLabel').textContent = isPaged ? 'Книга' : 'Свиток';
    $('readerModeIcon').setAttribute('href', isPaged ? '#icon-book' : '#icon-scroll');
  }

  function updateOrientLabel() {
    $('readerRotateLabel').textContent = ORIENT_MODES[r.orientIndex].label;
  }

  // ==================== HUD & IMMERSIVE ====================

  function setHudVisible(visible) {
    r.hudVisible = !!visible;
    $('readerTopHud').hidden = !r.hudVisible;
    $('readerBottomHud').hidden = !r.hudVisible;
    if (r.hudVisible) {
      updateProgressUI();
      global.Bridge.setImmersive(false);
      var meta = THEME_META[r.prefs.rTheme] || THEME_META.light;
      global.Bridge.applySystemBars(meta.bar, meta.bar, meta.dark);
    } else {
      global.Bridge.setImmersive(true);
    }
    if (r.ttsActive) syncTtsChrome(false);
  }

  function toggleHud() {
    hideSelectionBar();
    setHudVisible(!r.hudVisible);
  }

  // ==================== REFLOW CHAPTER LOADING & RENDERING ====================

  function getActiveArticle() {
    return r.prefs.rMode === 'paged' ? $('readerPageArticle') : $('readerArticle');
  }

  function loadChapter(index, targetProgress, fromEnd, onLoaded) {
    var clampedIdx = clamp(index, 0, Math.max(0, r.chapters.length - 1));
    showLoading(r.chapters.length > 1 ? ('Глава ' + (clampedIdx + 1) + ' из ' + r.chapters.length + '…') : 'Загрузка…');
    hideSelectionBar();

    var bid = r.bookId;
    global.Bridge.call('getChapter', { bookId: bid, index: clampedIdx }).then(function (ch) {
      if (!r.open || r.bookId !== bid) return;
      r.unitIndex = ch.index;
      r.chapterTitle = ch.title || ('Глава ' + (ch.index + 1));
      r.chapterHtml = ch.html || '<p></p>';
      r.unitProgress = fromEnd ? 1 : clamp(Number(targetProgress) || 0, 0, 1);

      renderCurrentChapter(fromEnd);
      hideLoading();

      // Apply pending anchor / search quote / highlight jump
      var jmp = r.pendingJump;
      r.pendingJump = null;
      if (jmp) {
        if (jmp.anchor) jumpToAnchorInArticle(jmp.anchor);
        else if (jmp.searchTerm) flashAndJumpToText(jmp.searchTerm, jmp.occurrence || 0);
        else if (jmp.searchQuote) flashAndJumpToText(jmp.searchQuote, 0);
      }

      updateProgressUI();
      saveProgressNow(true);
      if (typeof onLoaded === 'function') onLoaded();
    }).catch(function (err) {
      hideLoading();
      toast((err && err.message) || 'Ошибка загрузки главы');
    });
  }

  function renderCurrentChapter(fromEnd) {
    $('readerMediaWrap').hidden = true;
    if (r.prefs.rMode === 'paged') {
      $('readerScrollWrap').hidden = true;
      $('readerArticle').innerHTML = '';
      $('readerPageViewport').hidden = false;
      var pa = $('readerPageArticle');
      pa.innerHTML = r.chapterHtml;
      enhanceArticleDom(pa);
      applyArticleTypography(pa, true);
      applyHighlightsToArticle(pa);
      layoutPagedColumns(fromEnd ? 1 : r.unitProgress, fromEnd);
    } else {
      $('readerPageViewport').hidden = true;
      $('readerPageArticle').innerHTML = '';
      var sw = $('readerScrollWrap');
      sw.hidden = false;
      var sa = $('readerArticle');
      sa.innerHTML = r.chapterHtml;
      enhanceArticleDom(sa);
      applyArticleTypography(sa, false);
      applyHighlightsToArticle(sa);

      $('readerPrevChapWrap').hidden = (r.unitIndex <= 0);
      $('readerNextChapWrap').hidden = (r.unitIndex >= r.chapters.length - 1);

      requestAnimationFrame(function () {
        var maxScroll = Math.max(0, sw.scrollHeight - sw.clientHeight);
        sw.scrollTop = fromEnd ? maxScroll : Math.round(maxScroll * clamp(r.unitProgress, 0, 1));
        updateProgressUI();
      });
    }
  }

  function enhanceArticleDom(article) {
    // Wrap wide tables in scroll wrapper
    var tables = article.querySelectorAll('table');
    for (var i = 0; i < tables.length; i++) {
      var tb = tables[i];
      if (!tb.parentElement || !tb.parentElement.classList.contains('table-scroll')) {
        var w = document.createElement('div');
        w.className = 'table-scroll';
        tb.parentNode.insertBefore(w, tb);
        w.appendChild(tb);
      }
    }
    // Re-layout paged mode once embedded images load
    var imgs = article.querySelectorAll('img');
    for (var j = 0; j < imgs.length; j++) {
      imgs[j].addEventListener('load', function () {
        if (r.open && r.renderKind === 'reflow' && r.prefs.rMode === 'paged') {
          layoutPagedColumns(r.unitProgress, false);
        }
      });
    }
  }

  // ==================== PAGINATED CSS-COLUMN ENGINE ====================

  function layoutPagedColumns(preserveProg, jumpLast) {
    var vp = $('readerPageViewport');
    var track = $('readerPageTrack');
    var art = $('readerPageArticle');
    if (!vp || vp.hidden) return;

    var vw = Math.max(240, vp.clientWidth);
    var vh = Math.max(200, vp.clientHeight);
    var padX = r.prefs.rMargin;
    var padTop = 18;
    var padBot = (r.ttsActive && !r.ttsCollapsed) ? 124 : 16;
    var colW = Math.max(180, vw - padX * 2);
    var colGap = padX * 2;
    r.pagedStep = colW + colGap; // exact vw
    r.pagedPadX = padX;

    art.style.height = (vh - padTop - padBot) + 'px';
    art.style.paddingTop = '0px';
    art.style.paddingBottom = '0px';
    art.style.paddingLeft = padX + 'px';
    art.style.paddingRight = padX + 'px';
    art.style.marginTop = padTop + 'px';
    art.style.width = vw + 'px';
    art.style.columnWidth = colW + 'px';
    art.style.webkitColumnWidth = colW + 'px';
    art.style.columnGap = colGap + 'px';
    art.style.webkitColumnGap = colGap + 'px';

    // Measure true rightmost extent using sentinel span inside article
    var oldEnd = art.querySelector('.lista-col-end');
    if (oldEnd) oldEnd.remove();
    var sentinel = document.createElement('span');
    sentinel.className = 'lista-col-end';
    sentinel.style.display = 'inline-block';
    sentinel.style.width = '1px';
    sentinel.style.height = '1px';
    art.appendChild(sentinel);

    var sw = art.scrollWidth;
    // Also check sentinel rect relative to art left
    var artRect = art.getBoundingClientRect();
    var senRect = sentinel.getBoundingClientRect();
    var contentMaxX = Math.max(sw - padX, senRect.right - artRect.left);
    var total = Math.max(1, Math.ceil((contentMaxX - 4) / r.pagedStep));
    // Guard against tiny phantom blank trailing page
    if (total > 1 && (senRect.left - artRect.left) < (total - 1) * r.pagedStep - 2) {
      total = Math.max(1, Math.floor((senRect.left - artRect.left) / r.pagedStep) + 1);
    }

    r.pagedTotal = total;
    var targetPage = jumpLast ? (total - 1) : Math.round(clamp(preserveProg || 0, 0, 1) * Math.max(0, total - 1));
    goToPagedPage(targetPage, false);
  }

  function goToPagedPage(pageIdx, animate) {
    var track = $('readerPageTrack');
    r.pagedPage = clamp(pageIdx, 0, Math.max(0, r.pagedTotal - 1));
    track.classList.toggle('no-anim', !animate);
    track.style.transform = 'translate3d(' + (-r.pagedPage * r.pagedStep) + 'px, 0, 0)';
    r.unitProgress = r.pagedTotal <= 1 ? 0 : (r.pagedPage / (r.pagedTotal - 1));
    updateProgressUI();
    scheduleSaveProgress();
  }

  function stepPage(dir) {
    if (!r.open) return;
    hideSelectionBar();

    if (r.renderKind === 'reflow') {
      if (r.prefs.rMode === 'paged') {
        if (dir > 0) {
          if (r.pagedPage < r.pagedTotal - 1) {
            r.sessionPages++;
            goToPagedPage(r.pagedPage + 1, true);
          } else if (r.unitIndex < r.chapters.length - 1) {
            r.sessionPages++;
            loadChapter(r.unitIndex + 1, 0, false);
          } else {
            r.unitProgress = 1;
            updateProgressUI();
            saveProgressNow(false);
            toast('Конец книги');
          }
        } else {
          if (r.pagedPage > 0) {
            goToPagedPage(r.pagedPage - 1, true);
          } else if (r.unitIndex > 0) {
            loadChapter(r.unitIndex - 1, 1, true);
          } else {
            toast('Начало книги');
          }
        }
      } else {
        // Scroll mode step (for volume keys / prev-next buttons)
        var sw = $('readerScrollWrap');
        var step = Math.round(sw.clientHeight * 0.84);
        var maxS = Math.max(0, sw.scrollHeight - sw.clientHeight);
        if (dir > 0) {
          if (sw.scrollTop >= maxS - 8 && r.unitIndex < r.chapters.length - 1) {
            loadChapter(r.unitIndex + 1, 0, false);
          } else {
            r.sessionPages++;
            sw.scrollBy({ top: step, behavior: 'smooth' });
          }
        } else {
          if (sw.scrollTop <= 8 && r.unitIndex > 0) {
            loadChapter(r.unitIndex - 1, 1, true);
          } else {
            sw.scrollBy({ top: -step, behavior: 'smooth' });
          }
        }
      }
    } else {
      // PDF / CBZ / Image
      var logicalDir = (r.book && r.book.rtlMode && r.prefs.rMode === 'paged') ? -dir : dir;
      var nextIdx = r.unitIndex + logicalDir;
      if (nextIdx >= 0 && nextIdx < r.pageCount) {
        if (logicalDir > 0) r.sessionPages++;
        jumpToMediaPage(nextIdx);
      } else {
        toast(nextIdx < 0 ? 'Первая страница' : 'Последняя страница');
      }
    }
  }

  function scrollElementIntoPagedView(el) {
    if (!el) return;
    if (r.prefs.rMode === 'paged') {
      var art = $('readerPageArticle');
      var artRect = art.getBoundingClientRect();
      var elRect = el.getBoundingClientRect();
      var relX = elRect.left - artRect.left;
      var pg = clamp(Math.floor(Math.max(0, relX) / r.pagedStep), 0, r.pagedTotal - 1);
      if (pg !== r.pagedPage) goToPagedPage(pg, true);
    } else {
      try {
        el.scrollIntoView({ behavior: 'smooth', block: 'center' });
      } catch (e) {
        el.scrollIntoView(true);
      }
    }
  }

  // ==================== PDF & CBZ / IMAGES ENGINE ====================

  function getMediaBaseWidth() {
    var wrap = $('readerMediaWrap');
    var vw = (wrap && wrap.clientWidth > 0) ? wrap.clientWidth : (global.innerWidth || 360);
    return Math.min(Math.max(200, vw - 12), 920);
  }

  function mediaPageUrl(idx, isThumb) {
    if (r.renderKind === 'pdf') {
      var dpr = Math.min(2.2, global.devicePixelRatio || 1.5);
      var zoomMult = r.mediaZoom > 1.01 ? Math.min(2.6, r.mediaZoom) : 1;
      var w = isThumb ? 180 : Math.min(2160, Math.round((global.innerWidth || 360) * dpr * zoomMult));
      return 'https://appassets.lista.app/pdf/' + encodeURIComponent(r.bookId) + '/' + idx + '?w=' + w + '&thumb=' + (isThumb ? 1 : 0);
    }
    var ip = r.imagePages[idx];
    return ip ? ip.url : '';
  }

  function destroyPdfThumbObserver() {
    if (r.pdfThumbObserver) {
      try { r.pdfThumbObserver.disconnect(); } catch (e) {}
      r.pdfThumbObserver = null;
    }
  }

  function destroyMediaObserver() {
    destroyPdfThumbObserver();
    clearTimeout(r.mediaResTimer);
    if (r.mediaObserver) {
      try { r.mediaObserver.disconnect(); } catch (e) {}
      r.mediaObserver = null;
    }
  }

  function schedulePdfResUpgrade() {
    if (r.renderKind !== 'pdf' || r.prefs.rMode !== 'scroll') return;
    clearTimeout(r.mediaResTimer);
    r.mediaResTimer = setTimeout(function () {
      if (!r.open || r.renderKind !== 'pdf' || r.prefs.rMode !== 'scroll') return;
      var wrap = $('readerMediaWrap');
      if (!wrap) return;
      var boxes = wrap.querySelectorAll('.media-page-box');
      var viewTop = wrap.scrollTop - 400;
      var viewBot = wrap.scrollTop + wrap.clientHeight + 400;
      for (var i = 0; i < boxes.length; i++) {
        var bx = boxes[i];
        var top = bx.offsetTop;
        var bot = top + bx.offsetHeight;
        if (bot < viewTop || top > viewBot) continue;
        var im = bx.querySelector('img');
        if (!im) continue;
        var pIdx = parseInt(bx.getAttribute('data-page-idx'), 10);
        var targetUrl = mediaPageUrl(pIdx, false);
        if (im.getAttribute('src') === targetUrl) continue;
        (function (imgEl, url) {
          var pre = new Image();
          pre.onload = function () {
            if (imgEl.isConnected && r.open) imgEl.setAttribute('src', url);
          };
          pre.src = url;
        })(im, targetUrl);
      }
    }, 180);
  }

  function applyMediaZoom(newZoom, focusClientX, focusClientY) {
    var z = Math.round(clamp(newZoom, 0.75, 3.0) * 100) / 100;
    if (z >= 0.97 && z <= 1.03) z = 1.0;

    var wrap = $('readerMediaWrap');
    if (r.prefs.rMode === 'paged') {
      var prevFrame = wrap ? wrap.querySelector('.media-single-frame') : null;
      var fxP = 0.5, fyP = 0.5;
      if (prevFrame && prevFrame.scrollWidth > 0 && prevFrame.scrollHeight > 0 && r.mediaZoom > 1.01) {
        fxP = (prevFrame.scrollLeft + prevFrame.clientWidth * 0.5) / prevFrame.scrollWidth;
        fyP = (prevFrame.scrollTop + prevFrame.clientHeight * 0.5) / prevFrame.scrollHeight;
      }
      r.mediaZoom = z;
      renderSingleMediaPage(r.unitIndex);
      if (z > 1.01 && wrap) {
        var nextFrame = wrap.querySelector('.media-single-frame');
        if (nextFrame) {
          requestAnimationFrame(function () {
            nextFrame.scrollLeft = Math.max(0, Math.round(fxP * nextFrame.scrollWidth - nextFrame.clientWidth * 0.5));
            nextFrame.scrollTop = Math.max(0, Math.round(fyP * nextFrame.scrollHeight - nextFrame.clientHeight * 0.5));
          });
        }
      }
      return z;
    }

    // Scroll mode: resize all page boxes in place (no DOM wipe, no snap-back, preserves exact pinch focal point!)
    var inner = wrap ? wrap.querySelector('.media-scroll-inner') : null;
    if (!wrap || !inner) {
      r.mediaZoom = z;
      renderMediaReader();
      return z;
    }
    var wRect = wrap.getBoundingClientRect();
    var fx = (typeof focusClientX === 'number') ? clamp(focusClientX - wRect.left, 0, Math.max(1, wrap.clientWidth)) : (wrap.clientWidth * 0.5);
    var fy = (typeof focusClientY === 'number') ? clamp(focusClientY - wRect.top, 0, Math.max(1, wrap.clientHeight)) : (wrap.clientHeight * 0.5);
    var oldSW = Math.max(1, wrap.scrollWidth);
    var oldSH = Math.max(1, wrap.scrollHeight);
    var relX = (wrap.scrollLeft + fx) / oldSW;
    var relY = (wrap.scrollTop + fy) / oldSH;

    r.mediaZoom = z;
    var isZoomed = z > 1.01;
    wrap.classList.toggle('zoomed-media', isZoomed);

    var baseW = getMediaBaseWidth();
    var pageW = Math.round(baseW * z);
    inner.style.width = isZoomed ? (pageW + 12) + 'px' : '';

    var boxes = inner.querySelectorAll('.media-page-box');
    for (var i = 0; i < boxes.length; i++) {
      var bx = boxes[i];
      var pIdx = parseInt(bx.getAttribute('data-page-idx'), 10) || i;
      var ratio = Number(r.pageRatios[pIdx]) || 0.7071;
      var estH = Math.round(baseW / Math.max(0.25, Math.min(3, ratio)));
      bx.style.width = pageW + 'px';
      bx.style.minHeight = Math.round(estH * z) + 'px';
    }

    var newSW = Math.max(1, wrap.scrollWidth);
    var newSH = Math.max(1, wrap.scrollHeight);
    wrap.scrollLeft = isZoomed ? Math.max(0, Math.round(relX * newSW - fx)) : 0;
    wrap.scrollTop = Math.max(0, Math.round(relY * newSH - fy));

    schedulePdfResUpgrade();
    return z;
  }

  function renderMediaReader() {
    $('readerScrollWrap').hidden = true;
    $('readerPageViewport').hidden = true;
    var wrap = $('readerMediaWrap');
    wrap.hidden = false;
    wrap.innerHTML = '';
    destroyMediaObserver();

    if (r.prefs.rMode === 'paged') {
      wrap.classList.add('paged-media');
      wrap.classList.remove('zoomed-media');
      renderSingleMediaPage(r.unitIndex);
    } else {
      wrap.classList.remove('paged-media');
      var isZoomed = r.mediaZoom > 1.01;
      wrap.classList.toggle('zoomed-media', isZoomed);
      var inner = document.createElement('div');
      inner.className = 'media-scroll-inner';
      var baseW = getMediaBaseWidth();
      var pageW = Math.round(baseW * r.mediaZoom);
      if (isZoomed) inner.style.width = (pageW + 12) + 'px';

      var frag = document.createDocumentFragment();
      for (var i = 0; i < r.pageCount; i++) {
        var box = document.createElement('div');
        box.className = 'media-page-box';
        box.setAttribute('data-page-idx', String(i));
        var ratio = Number(r.pageRatios[i]) || 0.7071; // width / height
        var estH = Math.round(baseW / Math.max(0.25, Math.min(3, ratio)));
        box.style.width = pageW + 'px';
        box.style.minHeight = Math.round(estH * r.mediaZoom) + 'px';

        var img = document.createElement('img');
        img.alt = 'Страница ' + (i + 1);
        img.decoding = 'async';
        box.appendChild(img);
        frag.appendChild(box);

        var num = document.createElement('div');
        num.className = 'media-page-num';
        num.textContent = (i + 1) + ' / ' + r.pageCount;
        frag.appendChild(num);
      }
      inner.appendChild(frag);
      wrap.appendChild(inner);

      if ('IntersectionObserver' in global) {
        r.mediaObserver = new IntersectionObserver(function (entries) {
          for (var e = 0; e < entries.length; e++) {
            var ent = entries[e];
            var bx = ent.target;
            var pIdx = parseInt(bx.getAttribute('data-page-idx'), 10);
            var im = bx.querySelector('img');
            if (!im) continue;
            if (ent.isIntersecting) {
              if (!im.getAttribute('src')) im.setAttribute('src', mediaPageUrl(pIdx, false));
            } else if (Math.abs(pIdx - r.unitIndex) > 4) {
              // Release decoded bitmap memory on distant pages (Huawei Y9a friendly)
              if (im.getAttribute('src')) im.removeAttribute('src');
            }
          }
        }, { root: wrap, rootMargin: '650px 0px' });

        var boxes = wrap.querySelectorAll('.media-page-box');
        for (var k = 0; k < boxes.length; k++) r.mediaObserver.observe(boxes[k]);
      }

      // Jump to saved page
      requestAnimationFrame(function () {
        var target = wrap.querySelector('.media-page-box[data-page-idx="' + r.unitIndex + '"]');
        if (target) {
          wrap.scrollTop = Math.max(0, target.offsetTop - 8);
          var im = target.querySelector('img');
          if (im && !im.getAttribute('src')) im.setAttribute('src', mediaPageUrl(r.unitIndex, false));
        }
      });
    }
  }

  function renderSingleMediaPage(idx) {
    var wrap = $('readerMediaWrap');
    r.unitIndex = clamp(idx, 0, Math.max(0, r.pageCount - 1));
    var frame = document.createElement('div');
    frame.className = 'media-single-frame' + (r.mediaZoom > 1.01 ? ' zoomed' : '');
    var img = document.createElement('img');
    img.src = mediaPageUrl(r.unitIndex, false);
    img.alt = 'Страница ' + (r.unitIndex + 1);
    if (r.mediaZoom > 1.01) {
      img.style.width = Math.round(global.innerWidth * r.mediaZoom) + 'px';
    }
    frame.appendChild(img);
    wrap.innerHTML = '';
    wrap.appendChild(frame);

    // Preload next page quietly
    if (r.unitIndex + 1 < r.pageCount) {
      var pre = new Image();
      pre.src = mediaPageUrl(r.unitIndex + 1, false);
    }

    updateProgressUI();
    scheduleSaveProgress();
  }

  function jumpToMediaPage(idx) {
    r.unitIndex = clamp(idx, 0, Math.max(0, r.pageCount - 1));
    if (r.prefs.rMode === 'paged') {
      r.mediaZoom = 1;
      renderSingleMediaPage(r.unitIndex);
    } else {
      var wrap = $('readerMediaWrap');
      var target = wrap.querySelector('.media-page-box[data-page-idx="' + r.unitIndex + '"]');
      if (target) wrap.scrollTop = Math.max(0, target.offsetTop - 8);
      updateProgressUI();
      scheduleSaveProgress();
    }
  }

  // ==================== HIGHLIGHTS & SELECTION ====================

  function hideSelectionBar() {
    $('selectionBar').hidden = true;
    r.selText = '';
    r.selPrefix = '';
    r.selSuffix = '';
  }

  function checkSelection() {
    if (!r.open || r.renderKind !== 'reflow') return;
    var sel = global.getSelection ? global.getSelection() : null;
    if (!sel || sel.isCollapsed || sel.rangeCount === 0) {
      hideSelectionBar();
      return;
    }
    var txt = sel.toString().replace(/\s+/g, ' ').trim();
    if (!txt || txt.length < 2) {
      hideSelectionBar();
      return;
    }
    var art = getActiveArticle();
    var range = sel.getRangeAt(0);
    if (!art || !art.contains(range.commonAncestorContainer)) {
      hideSelectionBar();
      return;
    }
    r.selText = txt.slice(0, 1200);
    // Capture short prefix/suffix for robust matching
    try {
      var full = art.textContent || '';
      var pos = full.indexOf(txt);
      if (pos >= 0) {
        r.selPrefix = full.slice(Math.max(0, pos - 24), pos);
        r.selSuffix = full.slice(pos + txt.length, pos + txt.length + 24);
      }
    } catch (e) {}

    // Always anchor selection palette in the bottom thumb zone (above mini-bar / TTS bar)
    // so it never overlaps selected lines, native drag handles, or OEM system popups.
    var bar = $('selectionBar');
    bar.style.top = '';
    bar.style.bottom = '';
    bar.hidden = false;
  }

  function saveCurrentSelection(color, noteText) {
    if (!r.selText || !r.bookId) return;
    var quote = r.selText;
    var payload = {
      bookId: r.bookId,
      unitIndex: r.unitIndex,
      unitTitle: r.chapterTitle || '',
      quote: quote,
      prefix: r.selPrefix || '',
      suffix: r.selSuffix || '',
      note: noteText || '',
      color: color || 'sage',
      overallProgress: computeOverallProgress()
    };
    clearBrowserSelection();
    hideSelectionBar();

    global.Bridge.call('saveHighlight', payload).then(function (hl) {
      if (hl) {
        r.highlights.unshift(hl);
        var art = getActiveArticle();
        if (art) wrapTextMatchInDom(art, hl.quote, 'lista-hl lista-hl-' + hl.color, hl.id, 0);
        global.Bridge.haptic('light');
        toast(noteText ? 'Цитата и заметка сохранены' : 'Цитата сохранена');
      }
    }).catch(function (e) { toast(e.message); });
  }

  function openNewNoteForSelection() {
    var quote = r.selText;
    if (!quote) return;
    var chosen = 'sage';
    var html = '<div class="quote-card color-sage" id="newHlPrev"><p class="quote-text">«' + esc(quote.slice(0, 260)) + (quote.length > 260 ? '…' : '') + '»</p></div>'
      + '<div class="form-field"><label>Цвет выделения</label>'
      + '<div class="sel-colors" style="padding:4px 0">'
      +   '<button class="hl-dot hl-sage selected" data-pick-c="sage" type="button"></button>'
      +   '<button class="hl-dot hl-honey" data-pick-c="honey" type="button"></button>'
      +   '<button class="hl-dot hl-sky" data-pick-c="sky" type="button"></button>'
      +   '<button class="hl-dot hl-terra" data-pick-c="terra" type="button"></button>'
      + '</div></div>'
      + '<div class="form-field"><label>Личная заметка</label><textarea id="newHlNote" class="text-area" placeholder="Ваша мысль к этой цитате…"></textarea></div>'
      + '<button id="newHlSave" class="btn btn-primary btn-block" type="button">Сохранить цитату</button>';

    global.ListaApp.openSheet('Заметка к цитате', html, function (body) {
      var dots = body.querySelectorAll('[data-pick-c]');
      for (var i = 0; i < dots.length; i++) {
        dots[i].onclick = function () {
          chosen = this.getAttribute('data-pick-c');
          for (var j = 0; j < dots.length; j++) dots[j].classList.toggle('selected', dots[j] === this);
          body.querySelector('#newHlPrev').className = 'quote-card color-' + chosen;
        };
      }
      body.querySelector('#newHlSave').onclick = function () {
        var note = body.querySelector('#newHlNote').value.trim();
        global.ListaApp.closeSheet();
        saveCurrentSelection(chosen, note);
      };
    });
  }

  function openEditHighlightSheet(hlId) {
    var hl = null;
    for (var i = 0; i < r.highlights.length; i++) {
      if (r.highlights[i].id === hlId) { hl = r.highlights[i]; break; }
    }
    if (!hl) return;
    var chosen = hl.color || 'sage';
    var html = '<div class="quote-card color-' + esc(chosen) + '" id="edHlPrev"><p class="quote-text">«' + esc(hl.quote) + '»</p></div>'
      + '<div class="form-field"><label>Цвет</label><div class="sel-colors">'
      + ['sage', 'honey', 'sky', 'terra'].map(function (c) {
          return '<button class="hl-dot hl-' + c + (chosen === c ? ' selected' : '') + '" data-ed-c="' + c + '" type="button"></button>';
        }).join('')
      + '</div></div>'
      + '<div class="form-field"><label>Заметка</label><textarea id="edHlNote" class="text-area">' + esc(hl.note || '') + '</textarea></div>'
      + '<button id="edHlSave" class="btn btn-primary btn-block" type="button">Сохранить</button>'
      + '<div class="sheet-actions-row">'
      +   '<button id="edHlShare" class="btn btn-secondary" type="button">Поделиться</button>'
      +   '<button id="edHlDel" class="btn btn-danger" type="button">Удалить</button>'
      + '</div>';

    global.ListaApp.openSheet('Цитата', html, function (body) {
      var dots = body.querySelectorAll('[data-ed-c]');
      for (var d = 0; d < dots.length; d++) {
        dots[d].onclick = function () {
          chosen = this.getAttribute('data-ed-c');
          for (var j = 0; j < dots.length; j++) dots[j].classList.toggle('selected', dots[j] === this);
          body.querySelector('#edHlPrev').className = 'quote-card color-' + chosen;
        };
      }
      body.querySelector('#edHlSave').onclick = function () {
        var note = body.querySelector('#edHlNote').value.trim();
        global.Bridge.call('updateHighlight', { id: hl.id, color: chosen, note: note }).then(function () {
          hl.color = chosen;
          hl.note = note;
          var marks = getActiveArticle().querySelectorAll('mark[data-hl-id="' + hl.id + '"]');
          for (var m = 0; m < marks.length; m++) marks[m].className = 'lista-hl lista-hl-' + chosen;
          global.ListaApp.closeSheet();
          toast('Цитата обновлена');
        });
      };
      body.querySelector('#edHlShare').onclick = function () {
        var bk = r.book || {};
        global.Bridge.shareText('«' + hl.quote + '»\n— ' + (bk.author ? bk.author + ', ' : '') + (bk.title || ''), bk.title || '');
      };
      body.querySelector('#edHlDel').onclick = function () {
        global.Bridge.call('deleteHighlight', { id: hl.id }).then(function () {
          r.highlights = r.highlights.filter(function (x) { return x.id !== hl.id; });
          unwrapMarks(getActiveArticle(), 'mark[data-hl-id="' + hl.id + '"]');
          global.ListaApp.closeSheet();
          toast('Цитата удалена');
        });
      };
    });
  }

  function applyHighlightsToArticle(article) {
    if (!article || !r.highlights.length) return;
    for (var i = 0; i < r.highlights.length; i++) {
      var h = r.highlights[i];
      if (h.unitIndex === r.unitIndex && h.quote) {
        wrapTextMatchInDom(article, h.quote, 'lista-hl lista-hl-' + (h.color || 'sage'), h.id, 0);
      }
    }
  }

  function wrapTextMatchInDom(root, query, className, hlId, occurrence) {
    if (!root || !query) return null;
    var normQ = query.replace(/\s+/g, ' ').trim().toLowerCase();
    if (normQ.length < 2) return null;

    var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
    var nodes = [];
    var n;
    while ((n = walker.nextNode())) {
      if (!n.nodeValue || !n.nodeValue.trim()) continue;
      if (n.parentElement && n.parentElement.tagName === 'SCRIPT') continue;
      nodes.push(n);
    }

    // Build flattened normalized index map (handles whitespace collapsing across inline tags)
    var flat = '';
    var map = []; // parallel array: { node, offset }
    var lastWasSpace = false;
    for (var i = 0; i < nodes.length; i++) {
      var txt = nodes[i].nodeValue;
      for (var c = 0; c < txt.length; c++) {
        var ch = txt.charAt(c);
        var isSp = /\s/.test(ch);
        if (isSp) {
          if (!lastWasSpace && flat.length > 0) {
            flat += ' ';
            map.push({ node: nodes[i], offset: c });
            lastWasSpace = true;
          }
        } else {
          flat += ch.toLowerCase();
          map.push({ node: nodes[i], offset: c });
          lastWasSpace = false;
        }
      }
    }

    var searchFrom = 0;
    var hitPos = -1;
    var targetOcc = Math.max(0, occurrence || 0);
    for (var o = 0; o <= targetOcc; o++) {
      hitPos = flat.indexOf(normQ, searchFrom);
      if (hitPos < 0) break;
      searchFrom = hitPos + normQ.length;
    }
    if (hitPos < 0) {
      // Fallback: match first 45 chars if selection spanned unusual punctuation
      if (normQ.length > 50) return wrapTextMatchInDom(root, normQ.slice(0, 45), className, hlId, 0);
      return null;
    }

    var startEntry = map[hitPos];
    var endEntry = map[hitPos + normQ.length - 1];
    if (!startEntry || !endEntry) return null;

    // Collect contiguous text-node slices inside [startEntry, endEntry]
    var startNodeIdx = nodes.indexOf(startEntry.node);
    var endNodeIdx = nodes.indexOf(endEntry.node);
    var firstMark = null;
    for (var k = endNodeIdx; k >= startNodeIdx; k--) {
      var tn = nodes[k];
      var sOff = (k === startNodeIdx) ? startEntry.offset : 0;
      var eOff = (k === endNodeIdx) ? (endEntry.offset + 1) : tn.nodeValue.length;
      if (eOff <= sOff) continue;
      try {
        var rng = document.createRange();
        rng.setStart(tn, sOff);
        rng.setEnd(tn, eOff);
        var mk = document.createElement('mark');
        mk.className = className;
        if (hlId) mk.setAttribute('data-hl-id', hlId);
        rng.surroundContents(mk);
        firstMark = mk;
      } catch (e) {}
    }
    return firstMark;
  }

  function unwrapMarks(root, selector) {
    if (!root) return;
    var marks = root.querySelectorAll(selector);
    for (var i = 0; i < marks.length; i++) {
      var mk = marks[i];
      var parent = mk.parentNode;
      if (!parent) continue;
      while (mk.firstChild) parent.insertBefore(mk.firstChild, mk);
      parent.removeChild(mk);
      parent.normalize();
    }
  }

  function clearBrowserSelection() {
    try {
      var sel = global.getSelection && global.getSelection();
      if (sel && sel.removeAllRanges) sel.removeAllRanges();
    } catch (e) {}
  }

  function flashAndJumpToText(term, occurrence) {
    var art = getActiveArticle();
    if (!art || !term) return;
    unwrapMarks(art, 'mark.lista-search-hit');
    var mk = wrapTextMatchInDom(art, term, 'lista-search-hit', '', occurrence || 0);
    if (mk) {
      setTimeout(function () { scrollElementIntoPagedView(mk); }, 60);
      setTimeout(function () { unwrapMarks(art, 'mark.lista-search-hit'); }, 5200);
    }
  }

  function jumpToAnchorInArticle(anchorId) {
    var art = getActiveArticle();
    if (!art || !anchorId) return;
    var el = art.querySelector('[id="' + anchorId.replace(/"/g, '\\"') + '"]')
      || art.querySelector('a[name="' + anchorId.replace(/"/g, '\\"') + '"]');
    if (el) {
      setTimeout(function () { scrollElementIntoPagedView(el); }, 40);
    }
  }

  // ==================== BOOKMARKS ====================

  function findNearbyBookmark() {
    for (var i = 0; i < r.bookmarks.length; i++) {
      var bm = r.bookmarks[i];
      if (bm.unitIndex !== r.unitIndex) continue;
      if (r.renderKind !== 'reflow') return bm;
      var tol = r.prefs.rMode === 'paged' ? (0.8 / Math.max(1, r.pagedTotal)) : 0.06;
      if (Math.abs((bm.unitProgress || 0) - r.unitProgress) <= Math.max(0.04, tol)) return bm;
    }
    return null;
  }

  function updateQuickBookmarkIcon() {
    var near = findNearbyBookmark();
    var ico = $('readerQuickBmIcon');
    if (ico) ico.setAttribute('href', near ? '#icon-bookmark-filled' : '#icon-bookmark');
    var btn = $('readerQuickBmBtn');
    if (btn) btn.style.color = near ? 'var(--r-accent)' : '';
  }

  function extractCurrentExcerpt() {
    if (r.renderKind !== 'reflow') return 'Страница ' + (r.unitIndex + 1) + ' из ' + r.pageCount;
    var art = getActiveArticle();
    if (!art) return '';
    var paras = art.querySelectorAll('p');
    var vpRect = (r.prefs.rMode === 'paged' ? $('readerPageViewport') : $('readerScrollWrap')).getBoundingClientRect();
    for (var i = 0; i < paras.length; i++) {
      var pr = paras[i].getBoundingClientRect();
      var vis = (r.prefs.rMode === 'paged')
        ? (pr.right > vpRect.left + 8 && pr.left < vpRect.right - 8)
        : (pr.bottom > vpRect.top + 8 && pr.top < vpRect.bottom);
      if (vis) {
        var t = (paras[i].textContent || '').replace(/\s+/g, ' ').trim();
        if (t.length >= 16) return t.slice(0, 120) + (t.length > 120 ? '…' : '');
      }
    }
    return '';
  }

  function toggleQuickBookmark() {
    var near = findNearbyBookmark();
    if (near) {
      global.Bridge.call('deleteBookmark', { id: near.id }).then(function () {
        r.bookmarks = r.bookmarks.filter(function (x) { return x.id !== near.id; });
        updateQuickBookmarkIcon();
        toast('Закладка удалена');
      });
    } else {
      var lbl = r.renderKind === 'reflow'
        ? (r.chapterTitle || ('Глава ' + (r.unitIndex + 1))) + (r.prefs.rMode === 'paged' ? (' · экр. ' + (r.pagedPage + 1)) : '')
        : ('Страница ' + (r.unitIndex + 1));
      global.Bridge.call('addBookmark', {
        bookId: r.bookId,
        unitIndex: r.unitIndex,
        unitProgress: r.unitProgress,
        overallProgress: computeOverallProgress(),
        label: lbl,
        excerpt: extractCurrentExcerpt()
      }).then(function (bm) {
        if (bm) r.bookmarks.unshift(bm);
        global.Bridge.haptic('light');
        updateQuickBookmarkIcon();
        toast('Закладка добавлена');
      });
    }
  }

  // ==================== FOOTNOTES POPUP ====================

  function openFootnote(noteId) {
    if (!noteId) return;
    global.Bridge.call('getFootnote', { bookId: r.bookId, noteId: noteId }).then(function (res) {
      if (res && res.found && res.html) {
        global.ListaApp.openSheet('Примечание', '<div class="footnote-body">' + res.html + '</div>');
      } else {
        toast('Примечание не найдено');
      }
    }).catch(function () { toast('Не удалось открыть примечание'); });
  }

  // ==================== TYPOGRAPHY STUDIO (Aa SHEET) ====================

  function openAaSheet() {
    var p = r.prefs;
    var brightPct = r.brightness < 0 ? 'Авто' : (Math.round(r.brightness * 100) + '%');
    var brightSliderVal = r.brightness < 0 ? 50 : Math.round(r.brightness * 100);

    var themesHtml = (global.ListaApp && global.ListaApp.buildThemeSwatchesHtml)
      ? global.ListaApp.buildThemeSwatchesHtml(p.rTheme)
      : '';

    var bodyHtml = themesHtml
      + '<div class="typo-row">'
      +   '<span class="typo-label">Яркость</span>'
      +   '<input id="aaBright" class="range-input" type="range" min="2" max="100" value="' + brightSliderVal + '">'
      +   '<button id="aaBrightAuto" class="mini-pill-btn' + (r.brightness < 0 ? ' active' : '') + '" style="min-width:52px;justify-content:center" type="button">' + brightPct + '</button>'
      + '</div>'
      + '<div class="typo-row">'
      +   '<span class="typo-label">Тёплый свет</span>'
      +   '<input id="aaWarm" class="range-input" type="range" min="0" max="65" step="5" value="' + p.rWarm + '">'
      +   '<span id="aaWarmVal" class="typo-val">' + p.rWarm + '%</span>'
      + '</div>';

    if (r.renderKind === 'reflow') {
      var fontChips = '<div class="chips-scroll" style="margin:6px 0 8px">';
      FONT_PRESETS.forEach(function (fp) {
        fontChips += '<button class="chip' + (p.rFont === fp.id ? ' active' : '') + '" data-rf="' + fp.id + '" style="font-family:' + esc(fp.css) + '" type="button">' + fp.label + '</button>';
      });
      fontChips += '</div>';

      bodyHtml += '<div class="settings-heading" style="margin-top:10px">Шрифт и вёрстка</div>'
        + fontChips
        + '<div class="typo-row"><span class="typo-label">Размер шрифта</span>'
        +   '<div class="stepper"><button id="aaSizeDec" type="button">−</button><span id="aaSizeVal">' + p.rSize + ' пт</span><button id="aaSizeInc" type="button">+</button></div></div>'
        + '<div class="typo-row"><span class="typo-label">Интервал строк</span>'
        +   '<div class="stepper"><button id="aaLhDec" type="button">−</button><span id="aaLhVal">' + p.rLh.toFixed(2) + '</span><button id="aaLhInc" type="button">+</button></div></div>'
        + '<div class="typo-row"><span class="typo-label">Поля экрана</span>'
        +   '<div class="stepper"><button id="aaMarDec" type="button">−</button><span id="aaMarVal">' + p.rMargin + '</span><button id="aaMarInc" type="button">+</button></div></div>'
        + '<div class="typo-row"><span class="typo-label">Выравнивание</span>'
        +   '<div class="seg-tabs cols-2" style="width:186px;margin:0">'
        +     '<button class="seg-tab' + (p.rAlign === 'justify' ? ' active' : '') + '" data-ra="justify" type="button">По ширине</button>'
        +     '<button class="seg-tab' + (p.rAlign === 'left' ? ' active' : '') + '" data-ra="left" type="button">По левому</button>'
        +   '</div></div>'
        + '<div class="settings-group" style="margin-top:8px">'
        +   miniSwitchRow('aaIndent', 'Красная строка (отступ абзаца)', p.rIndent)
        +   miniSwitchRow('aaHyphens', 'Переносы слов', p.rHyphens)
        +   miniSwitchRow('aaBold', 'Утолщённый шрифт', p.rBold)
        + '</div>';
    } else if (r.renderKind === 'pdf') {
      bodyHtml += '<div class="settings-heading" style="margin-top:10px">Отображение PDF</div>'
        + '<div class="seg-tabs" style="grid-template-columns:repeat(3,minmax(0,1fr))">'
        +   '<button class="seg-tab' + (p.rPdfFilter === 'none' ? ' active' : '') + '" data-pf="none" type="button">Оригинал</button>'
        +   '<button class="seg-tab' + (p.rPdfFilter === 'warm' ? ' active' : '') + '" data-pf="warm" type="button">Тёплый</button>'
        +   '<button class="seg-tab' + (p.rPdfFilter === 'invert' ? ' active' : '') + '" data-pf="invert" type="button">Ночной</button>'
        + '</div>'
        + '<div class="typo-row"><span class="typo-label">Масштаб</span>'
        +   '<div class="stepper"><button id="aaZoomDec" type="button">−</button><span id="aaZoomVal">' + Math.round(r.mediaZoom * 100) + '%</span><button id="aaZoomInc" type="button">+</button></div></div>'
        + '<div class="typo-row"><span class="typo-label">Подсветка строки</span>'
        +   '<input id="aaVeil" class="range-input" type="range" min="0" max="100" value="' + getTtsVeilPct() + '">'
        +   '<span id="aaVeilVal" class="typo-val">' + getTtsVeilPct() + '%</span></div>'
        + '<div id="aaVeilPrev" class="aa-veil-prev">'
        +   '<div id="aaVeilPrevPage" class="aa-veil-prev-page'
        +     (p.rPdfFilter === 'invert' ? ' invert' : p.rPdfFilter === 'warm' ? ' warm' : '')
        +     '"><span>Пример: строка текста под подсветкой</span><div class="aa-veil-prev-mask"></div></div>'
        + '</div>';
    } else {
      var isRtl = !!(r.book && r.book.rtlMode);
      bodyHtml += '<div class="settings-heading" style="margin-top:10px">Комикс / Изображения</div>'
        + '<div class="settings-group">' + miniSwitchRow('aaRtl', 'Режим манги (справа налево)', isRtl) + '</div>'
        + '<div class="typo-row"><span class="typo-label">Масштаб</span>'
        +   '<div class="stepper"><button id="aaZoomDec" type="button">−</button><span id="aaZoomVal">' + Math.round(r.mediaZoom * 100) + '%</span><button id="aaZoomInc" type="button">+</button></div></div>';
    }

    bodyHtml += '<div class="settings-heading" style="margin-top:10px">Управление при чтении</div>'
      + '<div class="settings-group">'
      +   miniSwitchRow('aaPinchZoom', 'Масштаб двумя пальцами', isSettingOn('pinchZoom', true))
      +   miniSwitchRow('aaVol', 'Листать кнопками громкости', isSettingOn('volumeKeys', true))
      +   miniSwitchRow('aaKeep', 'Не выключать экран', isSettingOn('keepScreenOn', true))
      +   miniSwitchRow('aaMini', 'Нижняя строка статуса', isSettingOn('showMiniBar', true))
      +   miniSwitchRow('aaFollow', 'Плавно листать за диктором при озвучке', isSettingOn('ttsFollow', true))
      + '</div>';

    global.ListaApp.openSheet('Вид и оформление', bodyHtml, function (body) {
      // Unified theme swatches (updates reader, open sheet, library & system bars together)
      var sw = body.querySelectorAll('[data-rt]');
      for (var i = 0; i < sw.length; i++) {
        sw[i].onclick = function () {
          var id = this.getAttribute('data-rt');
          r.prefs.rTheme = id;
          if (global.ListaApp && global.ListaApp.setTheme) {
            global.ListaApp.setTheme(id);
          } else {
            savePref({ rTheme: id });
          }
          applyThemeAndWarm();
        };
      }

      // Brightness
      var brEl = body.querySelector('#aaBright');
      var brBtn = body.querySelector('#aaBrightAuto');
      brEl.oninput = function () {
        var v = clamp(parseInt(this.value, 10) / 100, 0.02, 1);
        r.brightness = v;
        global.Bridge.setBrightness(v);
        brBtn.textContent = Math.round(v * 100) + '%';
        brBtn.classList.remove('active');
        global.ListaApp.state.settings.rBrightness = String(v.toFixed(2));
        global.Bridge.call('saveSettings', { rBrightness: v.toFixed(2) }).catch(function () {});
      };
      brBtn.onclick = function () {
        r.brightness = -1;
        global.Bridge.setBrightness(-1);
        brBtn.textContent = 'Авто';
        brBtn.classList.add('active');
        global.ListaApp.state.settings.rBrightness = '';
        global.Bridge.call('saveSettings', { rBrightness: '' }).catch(function () {});
        toast('Системная яркость');
      };

      // Warm filter
      var warmEl = body.querySelector('#aaWarm');
      warmEl.oninput = function () {
        var w = parseInt(this.value, 10) || 0;
        body.querySelector('#aaWarmVal').textContent = w + '%';
        savePref({ rWarm: w });
        applyThemeAndWarm();
      };

      function refreshReflowLayout() {
        var art = getActiveArticle();
        applyArticleTypography(art, r.prefs.rMode === 'paged');
        if (r.prefs.rMode === 'paged') layoutPagedColumns(r.unitProgress, false);
      }

      if (r.renderKind === 'reflow') {
        var fBtns = body.querySelectorAll('[data-rf]');
        for (var f = 0; f < fBtns.length; f++) {
          fBtns[f].onclick = function () {
            var fid = this.getAttribute('data-rf');
            for (var k = 0; k < fBtns.length; k++) fBtns[k].classList.toggle('active', fBtns[k] === this);
            savePref({ rFont: fid });
            refreshReflowLayout();
          };
        }
        body.querySelector('#aaSizeDec').onclick = function () {
          var nv = clamp(r.prefs.rSize - 1, 13, 32);
          body.querySelector('#aaSizeVal').textContent = nv + ' пт';
          savePref({ rSize: nv }); refreshReflowLayout();
        };
        body.querySelector('#aaSizeInc').onclick = function () {
          var nv = clamp(r.prefs.rSize + 1, 13, 32);
          body.querySelector('#aaSizeVal').textContent = nv + ' пт';
          savePref({ rSize: nv }); refreshReflowLayout();
        };
        body.querySelector('#aaLhDec').onclick = function () {
          var nv = Math.round(clamp(r.prefs.rLh - 0.08, 1.25, 2.2) * 100) / 100;
          body.querySelector('#aaLhVal').textContent = nv.toFixed(2);
          savePref({ rLh: nv }); refreshReflowLayout();
        };
        body.querySelector('#aaLhInc').onclick = function () {
          var nv = Math.round(clamp(r.prefs.rLh + 0.08, 1.25, 2.2) * 100) / 100;
          body.querySelector('#aaLhVal').textContent = nv.toFixed(2);
          savePref({ rLh: nv }); refreshReflowLayout();
        };
        body.querySelector('#aaMarDec').onclick = function () {
          var nv = clamp(r.prefs.rMargin - 4, 10, 44);
          body.querySelector('#aaMarVal').textContent = String(nv);
          savePref({ rMargin: nv }); refreshReflowLayout();
        };
        body.querySelector('#aaMarInc').onclick = function () {
          var nv = clamp(r.prefs.rMargin + 4, 10, 44);
          body.querySelector('#aaMarVal').textContent = String(nv);
          savePref({ rMargin: nv }); refreshReflowLayout();
        };
        var aBtns = body.querySelectorAll('[data-ra]');
        for (var a = 0; a < aBtns.length; a++) {
          aBtns[a].onclick = function () {
            var al = this.getAttribute('data-ra');
            for (var k = 0; k < aBtns.length; k++) aBtns[k].classList.toggle('active', aBtns[k] === this);
            savePref({ rAlign: al }); refreshReflowLayout();
          };
        }
        body.querySelector('#aaIndent').onchange = function () { savePref({ rIndent: this.checked }); refreshReflowLayout(); };
        body.querySelector('#aaHyphens').onchange = function () { savePref({ rHyphens: this.checked }); refreshReflowLayout(); };
        body.querySelector('#aaBold').onchange = function () { savePref({ rBold: this.checked }); refreshReflowLayout(); };
      } else {
        var pfBtns = body.querySelectorAll('[data-pf]');
        for (var pf = 0; pf < pfBtns.length; pf++) {
          pfBtns[pf].onclick = function () {
            var val = this.getAttribute('data-pf');
            for (var k = 0; k < pfBtns.length; k++) pfBtns[k].classList.toggle('active', pfBtns[k] === this);
            savePref({ rPdfFilter: val });
            applyThemeAndWarm();
            var vpPage = body.querySelector('#aaVeilPrevPage');
            if (vpPage) vpPage.className = 'aa-veil-prev-page' + (val === 'invert' ? ' invert' : val === 'warm' ? ' warm' : '');
          };
        }
        // Veil-opacity slider with a live example (0–100%).
        var veilEl = body.querySelector('#aaVeil');
        if (veilEl) {
          var veilVal = body.querySelector('#aaVeilVal');
          var veilPrev = body.querySelector('#aaVeilPrev');
          veilPrev.style.setProperty('--tts-veil-a', (getTtsVeilPct() / 100).toFixed(3));
          veilEl.oninput = function () {
            var v = Math.max(0, Math.min(100, parseInt(this.value, 10) || 0));
            veilVal.textContent = v + '%';
            veilPrev.style.setProperty('--tts-veil-a', (v / 100).toFixed(3));
            applyTtsVeil(v);
            if (global.ListaApp && global.ListaApp.state) global.ListaApp.state.settings.ttsVeil = String(v);
            global.Bridge.call('saveSettings', { ttsVeil: String(v) }).catch(function () {});
          };
        }
        var rtlEl = body.querySelector('#aaRtl');
        if (rtlEl) {
          rtlEl.onchange = function () {
            var v = this.checked;
            r.book.rtlMode = v;
            global.Bridge.call('updateBook', { bookId: r.bookId, rtlMode: v }).catch(function () {});
            updateProgressUI();
          };
        }
        body.querySelector('#aaZoomDec').onclick = function () {
          var nz = applyMediaZoom(r.mediaZoom - 0.25);
          body.querySelector('#aaZoomVal').textContent = Math.round(nz * 100) + '%';
        };
        body.querySelector('#aaZoomInc').onclick = function () {
          var nz = applyMediaZoom(r.mediaZoom + 0.25);
          body.querySelector('#aaZoomVal').textContent = Math.round(nz * 100) + '%';
        };
      }

      body.querySelector('#aaPinchZoom').onchange = function () {
        var v = this.checked ? '1' : '0';
        global.ListaApp.state.settings.pinchZoom = v;
        global.Bridge.call('saveSettings', { pinchZoom: v }).catch(function () {});
        toast(this.checked ? 'Масштаб двумя пальцами включён' : 'Масштаб двумя пальцами выключен', 1400);
      };
      body.querySelector('#aaVol').onchange = function () {
        var v = this.checked ? '1' : '0';
        global.ListaApp.state.settings.volumeKeys = v;
        global.Bridge.call('saveSettings', { volumeKeys: v }).catch(function () {});
        syncNativeReaderFlags();
      };
      body.querySelector('#aaKeep').onchange = function () {
        var v = this.checked ? '1' : '0';
        global.ListaApp.state.settings.keepScreenOn = v;
        global.Bridge.call('saveSettings', { keepScreenOn: v }).catch(function () {});
        syncNativeReaderFlags();
      };
      body.querySelector('#aaMini').onchange = function () {
        var v = this.checked ? '1' : '0';
        global.ListaApp.state.settings.showMiniBar = v;
        global.Bridge.call('saveSettings', { showMiniBar: v }).catch(function () {});
        applyMiniBarVisibility();
        if (r.renderKind === 'reflow' && r.prefs.rMode === 'paged') {
          setTimeout(function () { layoutPagedColumns(r.unitProgress, false); }, 40);
        }
      };
      body.querySelector('#aaFollow').onchange = function () {
        var v = this.checked ? '1' : '0';
        global.ListaApp.state.settings.ttsFollow = v;
        global.Bridge.call('saveSettings', { ttsFollow: v }).catch(function () {});
      };
    });
  }

  function miniSwitchRow(id, label, checked) {
    return '<label class="setting-row" style="min-height:46px;padding:8px 13px" for="' + id + '">'
      + '<div class="setting-row-text"><strong style="font-size:13.5px;font-weight:550">' + esc(label) + '</strong></div>'
      + '<span class="switch"><input id="' + id + '" type="checkbox"' + (checked ? ' checked' : '') + '><span class="switch-slider"></span></span>'
      + '</label>';
  }

  // ==================== TOC / THUMBNAILS / BOOKMARKS / HIGHLIGHTS SHEET ====================

  function openTocSheet(initialTab) {
    if (initialTab) r.tocTab = initialTab;
    var tab1Lbl = r.renderKind === 'reflow' ? 'Оглавление' : 'Страницы';
    var html = '<div class="toc-tabs-sticky"><div class="seg-tabs" style="grid-template-columns:repeat(3,minmax(0,1fr));margin-bottom:0">'
      + '<button class="seg-tab' + (r.tocTab === 'toc' ? ' active' : '') + '" data-tt="toc" type="button">' + tab1Lbl + '</button>'
      + '<button class="seg-tab' + (r.tocTab === 'bm' ? ' active' : '') + '" data-tt="bm" type="button">Закладки (' + r.bookmarks.length + ')</button>'
      + '<button class="seg-tab' + (r.tocTab === 'hl' ? ' active' : '') + '" data-tt="hl" type="button">Цитаты (' + r.highlights.length + ')</button>'
      + '</div></div>';

    if (r.tocTab === 'toc') {
      if (r.renderKind === 'reflow') {
        var items = r.toc.length ? r.toc : r.chapters.map(function (c) { return { title: c.title, chapterIndex: c.index, level: 0, anchor: '' }; });
        if (!items.length) {
          html += '<div class="empty-state"><p>В этой книге один раздел.</p></div>';
        } else {
          for (var i = 0; i < items.length; i++) {
            var it = items[i];
            var lvl = Math.min(2, Math.max(0, it.level || 0));
            var isCur = it.chapterIndex === r.unitIndex && !it.anchor;
            html += '<button class="toc-row lvl-' + lvl + (isCur ? ' active' : '') + '" data-toc-ch="' + it.chapterIndex + '" data-toc-an="' + esc(it.anchor || '') + '" type="button">'
              + esc(it.title || ('Глава ' + (it.chapterIndex + 1))) + '</button>';
          }
        }
      } else {
        // PDF / CBZ page jump input + FULL lazy-loaded thumbnail grid (all pages 1..pageCount)
        html += '<div style="display:flex;margin-bottom:8px">'
          + '<input id="pdfJumpInput" class="text-input" type="number" min="1" max="' + r.pageCount + '" placeholder="Страница (1–' + r.pageCount + ')">'
          + '<button id="pdfJumpGo" class="btn btn-primary" style="margin-left:8px;flex-shrink:0" type="button">Перейти</button>'
          + '</div>'
          + '<div style="font-size:11.5px;color:var(--muted);margin-bottom:6px">Все страницы: ' + r.pageCount + ' · текущая: ' + (r.unitIndex + 1) + '</div>';
        html += '<div id="pdfThumbGrid" class="pdf-thumb-grid"></div>';
      }
    } else if (r.tocTab === 'bm') {
      html += '<button id="tocAddBm" class="btn btn-soft btn-block" style="margin-bottom:10px" type="button">+ Добавить закладку здесь</button>';
      if (!r.bookmarks.length) {
        html += '<div class="empty-state"><p>В этой книге пока нет закладок.</p></div>';
      } else {
        for (var b = 0; b < r.bookmarks.length; b++) {
          var bm = r.bookmarks[b];
          html += '<div class="quote-card is-bookmark">'
            + '<div data-rbm-go="' + b + '" style="cursor:pointer">'
            +   '<strong style="font-size:14px">' + esc(bm.label || ('Раздел ' + (bm.unitIndex + 1))) + '</strong>'
            +   (bm.excerpt ? '<p style="margin:3px 0 0;font-size:12.5px;color:var(--muted)">' + esc(bm.excerpt) + '</p>' : '')
            + '</div>'
            + '<div class="quote-foot"><span>' + Math.round((bm.overallProgress || 0) * 100) + '% · ' + global.ListaApp.formatDate(bm.createdAt) + '</span>'
            + '<button class="icon-btn sm" data-rbm-del="' + esc(bm.id) + '" type="button" aria-label="Удалить закладку"><svg class="icon"><use href="#icon-trash"/></svg></button></div></div>';
        }
      }
    } else {
      if (!r.highlights.length) {
        html += '<div class="empty-state"><p>Выделите фрагмент текста в книге, чтобы сохранить цитату или заметку.</p></div>';
      } else {
        for (var h = 0; h < r.highlights.length; h++) {
          var hl = r.highlights[h];
          html += '<div class="quote-card color-' + esc(hl.color || 'sage') + '">'
            + '<p class="quote-text" data-rhl-go="' + h + '" style="cursor:pointer">«' + esc(hl.quote) + '»</p>'
            + (hl.note ? '<div class="quote-note">' + esc(hl.note) + '</div>' : '')
            + '<div class="quote-foot"><span>' + esc(hl.unitTitle || ('Глава ' + (hl.unitIndex + 1))) + '</span>'
            + '<div class="quote-actions">'
            +   '<button class="icon-btn sm" data-rhl-ed="' + esc(hl.id) + '" type="button"><svg class="icon"><use href="#icon-edit"/></svg></button>'
            +   '<button class="icon-btn sm" data-rhl-del="' + esc(hl.id) + '" type="button"><svg class="icon"><use href="#icon-trash"/></svg></button>'
            + '</div></div></div>';
        }
      }
    }

    destroyPdfThumbObserver();
    global.ListaApp.openSheet((r.book && r.book.title) || 'Навигация', html, function (body) {
      var tabs = body.querySelectorAll('[data-tt]');
      for (var t = 0; t < tabs.length; t++) {
        tabs[t].onclick = function () { openTocSheet(this.getAttribute('data-tt')); };
      }

      var tocBtns = body.querySelectorAll('[data-toc-ch]');
      for (var i = 0; i < tocBtns.length; i++) {
        tocBtns[i].onclick = function () {
          var chIdx = parseInt(this.getAttribute('data-toc-ch'), 10) || 0;
          var anc = this.getAttribute('data-toc-an') || '';
          global.ListaApp.closeSheet();
          setHudVisible(false);
          if (chIdx === r.unitIndex && anc) {
            jumpToAnchorInArticle(anc);
          } else {
            r.pendingJump = anc ? { anchor: anc } : null;
            loadChapter(chIdx, 0, false);
          }
        };
      }

      var pGo = body.querySelector('#pdfJumpGo');
      var pIn = body.querySelector('#pdfJumpInput');
      if (pGo && pIn) {
        var runJump = function () {
          var v = parseInt(pIn.value, 10);
          if (v >= 1 && v <= r.pageCount) {
            global.ListaApp.closeSheet();
            setHudVisible(false);
            jumpToMediaPage(v - 1);
          } else {
            toast('Введите номер от 1 до ' + r.pageCount);
          }
        };
        pGo.onclick = runJump;
        pIn.onkeydown = function (ev) { if (ev.key === 'Enter') runJump(); };
      }

      var thumbGrid = body.querySelector('#pdfThumbGrid');
      if (thumbGrid) {
        var frag = document.createDocumentFragment();
        var defaultRatio = Number(r.pageRatios[0]) || 0.7071;
        var lastVisPage = r.unitIndex;
        for (var p = 0; p < r.pageCount; p++) {
          var btn = document.createElement('button');
          btn.className = 'pdf-thumb-btn' + (p === r.unitIndex ? ' active' : '');
          btn.setAttribute('data-pdf-p', String(p));
          btn.type = 'button';

          var box = document.createElement('div');
          box.className = 'pdf-thumb-box';
          var rat = clamp(Number(r.pageRatios[p]) || defaultRatio, 0.55, 1.55);
          box.style.paddingTop = Math.round(100 / rat) + '%';

          var ph = document.createElement('i');
          ph.className = 'pdf-thumb-placeholder';
          ph.textContent = String(p + 1);
          box.appendChild(ph);

          var img = document.createElement('img');
          img.alt = 'Стр. ' + (p + 1);
          img.decoding = 'async';
          box.appendChild(img);

          var lbl = document.createElement('span');
          lbl.textContent = String(p + 1);

          btn.appendChild(box);
          btn.appendChild(lbl);
          frag.appendChild(btn);
        }
        thumbGrid.appendChild(frag);

        // Single delegated click listener for all page cards (fast even on 1000+ pages)
        thumbGrid.onclick = function (e) {
          var card = e.target.closest('[data-pdf-p]');
          if (!card) return;
          var pi = parseInt(card.getAttribute('data-pdf-p'), 10) || 0;
          global.ListaApp.closeSheet();
          setHudVisible(false);
          jumpToMediaPage(pi);
        };

        // Lazy-load only visible/nearby thumbnails and release distant bitmaps to keep RAM low
        if ('IntersectionObserver' in global) {
          var loadedBtns = [];
          r.pdfThumbObserver = new IntersectionObserver(function (entries) {
            for (var ei = 0; ei < entries.length; ei++) {
              var ent = entries[ei];
              var el = ent.target;
              var pi = parseInt(el.getAttribute('data-pdf-p'), 10);
              var im = el.querySelector('img');
              if (!im) continue;
              if (ent.isIntersecting) {
                lastVisPage = pi;
                if (!im.getAttribute('src')) {
                  im.setAttribute('src', mediaPageUrl(pi, true));
                  loadedBtns.push(el);
                }
              } else if (Math.abs(pi - lastVisPage) > 42) {
                if (im.getAttribute('src')) im.removeAttribute('src');
              }
            }
            if (loadedBtns.length > 72) {
              var kept = [];
              for (var li = 0; li < loadedBtns.length; li++) {
                var lb = loadedBtns[li];
                var lpi = parseInt(lb.getAttribute('data-pdf-p'), 10);
                if (Math.abs(lpi - lastVisPage) > 36) {
                  var lim = lb.querySelector('img');
                  if (lim && lim.getAttribute('src')) lim.removeAttribute('src');
                } else {
                  kept.push(lb);
                }
              }
              loadedBtns = kept;
            }
          }, { root: body, rootMargin: '380px 0px' });

          var allThumbBtns = thumbGrid.children;
          for (var ti = 0; ti < allThumbBtns.length; ti++) {
            r.pdfThumbObserver.observe(allThumbBtns[ti]);
          }
        } else {
          // Fallback for ancient engines: load around current page
          var lo = Math.max(0, r.unitIndex - 15);
          var hi = Math.min(r.pageCount, lo + 40);
          for (var fi = lo; fi < hi; fi++) {
            var fb = thumbGrid.children[fi];
            var fim = fb && fb.querySelector('img');
            if (fim) fim.setAttribute('src', mediaPageUrl(fi, true));
          }
        }
      }

      var addBm = body.querySelector('#tocAddBm');
      if (addBm) {
        addBm.onclick = function () {
          global.Bridge.call('addBookmark', {
            bookId: r.bookId,
            unitIndex: r.unitIndex,
            unitProgress: r.unitProgress,
            overallProgress: computeOverallProgress(),
            label: r.renderKind === 'reflow' ? (r.chapterTitle || ('Глава ' + (r.unitIndex + 1))) : ('Страница ' + (r.unitIndex + 1)),
            excerpt: extractCurrentExcerpt()
          }).then(function (bm) {
            if (bm) r.bookmarks.unshift(bm);
            updateQuickBookmarkIcon();
            openTocSheet('bm');
          });
        };
      }
      var bmGo = body.querySelectorAll('[data-rbm-go]');
      for (var bg = 0; bg < bmGo.length; bg++) {
        bmGo[bg].onclick = function () {
          var bm = r.bookmarks[parseInt(this.getAttribute('data-rbm-go'), 10)];
          if (!bm) return;
          global.ListaApp.closeSheet();
          setHudVisible(false);
          if (r.renderKind === 'reflow') loadChapter(bm.unitIndex, bm.unitProgress, false);
          else jumpToMediaPage(bm.unitIndex);
        };
      }
      var bmDel = body.querySelectorAll('[data-rbm-del]');
      for (var bd = 0; bd < bmDel.length; bd++) {
        bmDel[bd].onclick = function (e) {
          if (e && e.stopPropagation) e.stopPropagation();
          var id = this.getAttribute('data-rbm-del');
          global.Bridge.call('deleteBookmark', { id: id }).then(function () {
            r.bookmarks = r.bookmarks.filter(function (x) { return x.id !== id; });
            updateQuickBookmarkIcon();
            toast('Закладка удалена', 1400);
            openTocSheet('bm');
          }).catch(function (err) {
            toast((err && err.message) || 'Не удалось удалить закладку');
          });
        };
      }

      var hlGo = body.querySelectorAll('[data-rhl-go]');
      for (var hg = 0; hg < hlGo.length; hg++) {
        hlGo[hg].onclick = function () {
          var hl = r.highlights[parseInt(this.getAttribute('data-rhl-go'), 10)];
          if (!hl) return;
          global.ListaApp.closeSheet();
          setHudVisible(false);
          if (hl.unitIndex === r.unitIndex) {
            flashAndJumpToText(hl.quote, 0);
          } else {
            r.pendingJump = { searchQuote: hl.quote };
            loadChapter(hl.unitIndex, 0, false);
          }
        };
      }
      var hlEd = body.querySelectorAll('[data-rhl-ed]');
      for (var he = 0; he < hlEd.length; he++) {
        hlEd[he].onclick = function () { openEditHighlightSheet(this.getAttribute('data-rhl-ed')); };
      }
      var hlDel = body.querySelectorAll('[data-rhl-del]');
      for (var hd = 0; hd < hlDel.length; hd++) {
        hlDel[hd].onclick = function () {
          var id = this.getAttribute('data-rhl-del');
          global.Bridge.call('deleteHighlight', { id: id }).then(function () {
            r.highlights = r.highlights.filter(function (x) { return x.id !== id; });
            unwrapMarks(getActiveArticle(), 'mark[data-hl-id="' + id + '"]');
            toast('Цитата удалена', 1400);
            openTocSheet('hl');
          });
        };
      }

      // Scroll active TOC item or active PDF page thumbnail into view
      var activeRow = body.querySelector('.toc-row.active, .pdf-thumb-btn.active');
      if (activeRow) {
        setTimeout(function () { try { activeRow.scrollIntoView({ block: 'center' }); } catch (e) {} }, 40);
      }
    }, destroyPdfThumbObserver);
  }

  // ==================== IN-BOOK SEARCH ====================

  function openSearchSheet(prefill) {
    if (r.renderKind !== 'reflow') {
      toast('Текстовый поиск доступен для FB2, EPUB, DOCX, TXT и HTML');
      return;
    }
    var initQ = prefill !== undefined ? prefill : r.searchQuery;
    var html = '<div style="display:flex;margin-bottom:10px">'
      + '<input id="bkSearchIn" class="text-input" type="search" placeholder="Слово или фраза (от 2 букв)…" value="' + esc(initQ) + '">'
      + '<button id="bkSearchGo" class="btn btn-primary" style="margin-left:8px;flex-shrink:0" type="button">Найти</button>'
      + '</div>'
      + '<div id="bkSearchStatus" style="font-size:12px;color:var(--muted);margin-bottom:6px"></div>'
      + '<div id="bkSearchList"></div>';

    global.ListaApp.openSheet('Поиск по книге', html, function (body) {
      var input = body.querySelector('#bkSearchIn');
      var status = body.querySelector('#bkSearchStatus');
      var list = body.querySelector('#bkSearchList');

      function renderHits(hits, q) {
        if (!hits || !hits.length) {
          status.textContent = q.length >= 2 ? 'Совпадений не найдено.' : '';
          list.innerHTML = '';
          return;
        }
        status.textContent = 'Найдено совпадений: ' + hits.length + (hits.length >= 120 ? '+' : '');
        var h = '';
        for (var i = 0; i < hits.length; i++) {
          var it = hits[i];
          h += '<button class="search-res-btn" data-hit-i="' + i + '" type="button">'
            + '<div class="search-res-chap">' + esc(it.chapterTitle || ('Глава ' + (it.chapterIndex + 1))) + '</div>'
            + '<div class="search-res-snip">' + esc(it.before) + '<mark>' + esc(it.match) + '</mark>' + esc(it.after) + '</div>'
            + '</button>';
        }
        list.innerHTML = h;
        var btns = list.querySelectorAll('[data-hit-i]');
        for (var b = 0; b < btns.length; b++) {
          btns[b].onclick = function () {
            var hit = hits[parseInt(this.getAttribute('data-hit-i'), 10)];
            if (!hit) return;
            global.ListaApp.closeSheet();
            setHudVisible(false);
            if (hit.chapterIndex === r.unitIndex) {
              flashAndJumpToText(hit.match || q, hit.occurrence || 0);
            } else {
              r.pendingJump = { searchTerm: hit.match || q, occurrence: hit.occurrence || 0 };
              loadChapter(hit.chapterIndex, hit.charRatio || 0, false);
            }
          };
        }
      }

      function runSearch() {
        var q = input.value.trim();
        r.searchQuery = q;
        if (q.length < 2) {
          status.textContent = 'Введите минимум 2 символа.';
          list.innerHTML = '';
          return;
        }
        status.textContent = 'Ищу по всей книге…';
        global.Bridge.call('searchBook', { bookId: r.bookId, query: q }).then(function (hits) {
          r.searchResults = hits || [];
          renderHits(r.searchResults, q);
        }).catch(function () { status.textContent = 'Ошибка поиска'; });
      }

      body.querySelector('#bkSearchGo').onclick = runSearch;
      input.onkeydown = function (e) { if (e.key === 'Enter') { e.preventDefault(); runSearch(); } };

      if (prefill && prefill.length >= 2) runSearch();
      else if (r.searchResults.length && initQ === r.searchQuery) renderHits(r.searchResults, initQ);
      setTimeout(function () { input.focus(); }, 100);
    });
  }

  // ==================== TTS READ-ALOUD & SLEEP TIMER ====================

  function startTts(startFromVisible) {
    if (r.renderKind === 'pdf') { startPdfTts(startFromVisible); return; }
    if (r.renderKind !== 'reflow') {
      toast('Озвучка доступна для текстовых книг (FB2, EPUB, DOCX, TXT, HTML)');
      return;
    }
    stopAutoScroll(true);
    setHudVisible(false);

    var art = getActiveArticle();
    if (!art) return;
    var els = art.querySelectorAll('h1, h2, h3, h4, p, li');
    r.ttsParas = [];
    r.ttsTexts = [];
    var vpRect = (r.prefs.rMode === 'paged' ? $('readerPageViewport') : $('readerScrollWrap')).getBoundingClientRect();
    var startIdx = 0;
    var foundVis = false;

    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.querySelector('p')) continue;
      var txt = (el.textContent || '').replace(/\[\d+\]/g, '').replace(/\s+/g, ' ').trim();
      if (!txt) continue;
      var curIdx = r.ttsParas.length;
      r.ttsParas.push(el);
      r.ttsTexts.push(txt);
      if (startFromVisible && !foundVis) {
        var er = el.getBoundingClientRect();
        var vis = r.prefs.rMode === 'paged'
          ? (er.right > vpRect.left + 10 && er.left < vpRect.right - 10)
          : (er.bottom > vpRect.top + 10 && er.top < vpRect.bottom);
        if (vis) { startIdx = curIdx; foundVis = true; }
      }
    }

    if (!r.ttsTexts.length) {
      toast('В этом разделе нет текста для озвучки');
      return;
    }

    var wasActive = r.ttsActive;
    r.ttsActive = true;
    r.ttsPlaying = true;
    if (!wasActive) r.ttsCollapsed = false;
    r.ttsLoadingMsg = '';
    r.ttsSpeaker = '';
    r.ttsIndex = startIdx;
    $('readerTtsBtn').classList.add('active');
    $('ttsSpeedBtn').textContent = r.prefs.rTtsRate.toFixed(r.prefs.rTtsRate % 0.5 === 0 ? 1 : 2) + '×';
    syncTtsChrome(true);
    highlightTtsParagraph(startIdx);
    updateTtsUi();

    var lang = (r.book && r.book.language) ? r.book.language : 'ru';
    global.Bridge.ttsStart(r.ttsTexts, startIdx, lang, r.prefs.rTtsRate, 1.0);
  }

  /** PDF: read the current page from its saved transcript, one segment per line. */
  function startPdfTts(startFromVisible) {
    stopAutoScroll(true);
    setHudVisible(false);
    var page = r.unitIndex;
    ensurePdfLines(page, function (lines, pageText) {
      if (!r.open || r.unitIndex !== page) return;
      r.ttsParas = [];
      r.ttsTexts = [];
      var visLines = [];
      for (var i = 0; i < lines.length; i++) {
        var txt = String((lines[i] && lines[i].t) || '').replace(/\s+/g, ' ').trim();
        if (txt) visLines.push({ t: txt, x: lines[i].x, y: lines[i].y, w: lines[i].w, h: lines[i].h });
      }
      if (visLines.length) {
        var ov = buildPdfLineOverlay(page, visLines);
        for (var j = 0; j < visLines.length; j++) {
          r.ttsTexts.push(visLines[j].t);
          r.ttsParas.push(ov ? ov.children[j] : null);
        }
      } else if (pageText) {
        // No line boxes — speak the page text; there is nothing to highlight.
        var hid = document.getElementById('pdfTtsHidden');
        if (!hid) {
          hid = document.createElement('div');
          hid.id = 'pdfTtsHidden';
          hid.style.display = 'none';
          document.body.appendChild(hid);
        }
        hid.innerHTML = '';
        var parts = String(pageText).split(/\n+/);
        for (var k = 0; k < parts.length; k++) {
          var pt = parts[k].replace(/\s+/g, ' ').trim();
          if (!pt) continue;
          var span = document.createElement('span');
          span.textContent = pt;
          hid.appendChild(span);
          r.ttsTexts.push(pt);
          r.ttsParas.push(span);
        }
      } else {
        toast(r.hasTranscript
          ? 'На этой странице нет текста'
          : 'Текст ещё распознаётся — повторите через минуту или распознайте книгу в меню', 3600);
        return;
      }
      if (!r.ttsTexts.length) {
        toast(r.hasTranscript ? 'На этой странице нет текста' : 'Текст ещё распознаётся — повторите через минуту', 3600);
        return;
      }
      var wasActive = r.ttsActive;
      r.ttsActive = true;
      r.ttsPlaying = true;
      if (!wasActive) r.ttsCollapsed = false;
      r.ttsLoadingMsg = '';
      r.ttsSpeaker = '';
      r.ttsIndex = 0;
      $('readerTtsBtn').classList.add('active');
      $('ttsSpeedBtn').textContent = r.prefs.rTtsRate.toFixed(r.prefs.rTtsRate % 0.5 === 0 ? 1 : 2) + '×';
      syncTtsChrome(true);
      highlightTtsParagraph(0);
      updateTtsUi();
      var lang = (r.book && r.book.language) ? r.book.language : 'ru';
      global.Bridge.ttsStart(r.ttsTexts, 0, lang, r.prefs.rTtsRate, 1.0);
    });
  }

  function ensurePdfLines(page, cb) {
    if (r.pdfLineCache[page]) {
      cb(r.pdfLineCache[page].lines, r.pdfLineCache[page].text);
      return;
    }
    global.Bridge.call('getPdfPageText', { bookId: r.bookId, page: page }).then(function (res) {
      var entry = { lines: (res && res.lines) || [], text: (res && res.text) || '' };
      r.pdfLineCache[page] = entry;
      cb(entry.lines, entry.text);
    }).catch(function () { cb([], ''); });
  }

  function buildPdfLineOverlay(page, lines) {
    var box = document.querySelector('.media-page-box[data-page-idx="' + page + '"]')
      || document.querySelector('.media-single-frame');
    if (!box) return null;
    clearPdfOverlays();
    var ov = document.createElement('div');
    ov.className = 'pdf-line-overlay';
    // Pad every box outward so the tint rectangle's edge never slices
    // through glyphs (OCR boxes hug the text too tightly).
    var padX = 0.0025;
    var padY = 0.005;
    for (var i = 0; i < lines.length; i++) {
      var l = lines[i];
      var d = document.createElement('div');
      d.className = 'pdf-line';
      d.textContent = l.t || '';
      d.style.left = (((l.x || 0) - padX) * 100) + '%';
      d.style.top = (((l.y || 0) - padY) * 100) + '%';
      d.style.width = Math.max(2, ((l.w || 0.02) + padX * 2) * 100) + '%';
      d.style.height = Math.max(1.2, ((l.h || 0.014) + padY * 2) * 100) + '%';
      ov.appendChild(d);
    }
    box.appendChild(ov);
    return ov;
  }

  function clearPdfOverlays() {
    var ovs = document.querySelectorAll('.pdf-line-overlay');
    for (var i = 0; i < ovs.length; i++) {
      var n = ovs[i].parentNode;
      if (n) n.removeChild(ovs[i]);
    }
  }

  function stopTts(silent) {
    clearTtsHighlight();
    if (r.renderKind === 'pdf') clearPdfOverlays();
    clearSleepTimer();
    r.ttsLoadingMsg = '';
    r.ttsSpeaker = '';
    if (r.ttsActive) {
      r.ttsActive = false;
      r.ttsPlaying = false;
      r.ttsCollapsed = false;
      $('readerTtsBtn').classList.remove('active');
      syncTtsChrome(!silent);
      global.Bridge.ttsStop();
    } else if (!silent) {
      global.Bridge.ttsStop();
    }
    r.ttsParas = [];
    r.ttsTexts = [];
  }

  function clearTtsHighlight() {
    var prev = document.querySelectorAll('.tts-active-para');
    for (var i = 0; i < prev.length; i++) prev[i].classList.remove('tts-active-para');
  }

  function highlightTtsParagraph(idx) {
    clearTtsHighlight();
    var el = r.ttsParas[idx];
    if (el) {
      el.classList.add('tts-active-para');
      if (r.renderKind === 'pdf') {
        // Smooth follow for the page reader — switchable (ttsFollow setting).
        if (r.prefs.rMode === 'scroll' && isSettingOn('ttsFollow', true)) scrollElementIntoPagedView(el);
      } else {
        scrollElementIntoPagedView(el);
      }
    }
  }

  function updateTtsUi() {
    var playIconHref = r.ttsPlaying ? '#icon-pause' : '#icon-play';
    $('ttsPlayIcon').setAttribute('href', playIconHref);
    var miniIcon = $('ttsMiniPlayIcon');
    if (miniIcon) miniIcon.setAttribute('href', playIconHref);
    var miniLbl = $('ttsMiniLabel');
    var total = r.ttsTexts.length || 1;
    var posStr = Math.min(r.ttsIndex + 1, total) + '/' + total;
    if (r.ttsLoadingMsg) {
      $('ttsStatusLabel').textContent = r.ttsLoadingMsg;
      if (miniLbl) miniLbl.textContent = 'Загрузка…';
      return;
    }
    var prefix = r.ttsPlaying ? (r.ttsSpeaker ? ('Читаю · ' + r.ttsSpeaker + ' · ') : 'Читаю · ') : 'Пауза · ';
    $('ttsStatusLabel').textContent = prefix + posStr;
    if (miniLbl) {
      if (r.ttsPlaying) {
        miniLbl.textContent = r.ttsSpeaker ? (r.ttsSpeaker + ' · ' + posStr) : ('Вслух · ' + posStr);
      } else {
        miniLbl.textContent = 'Пауза · ' + posStr;
      }
    }
  }

  /** BookEngine pdfText events: transcript ready / OCR question / error. */
  function onPdfTextEvent(ev) {
    if (!ev || !r.open || ev.bookId !== r.bookId) return;
    if (ev.status === 'ready') {
      r.hasTranscript = true;
      r.pdfLineCache = {};
      if (r.renderKind === 'pdf') {
        var btn = $('readerTtsBtn');
        if (btn) btn.style.opacity = '1';
        // If TTS is on but this page has no segments yet (was spoken from nothing) — restart.
        if (r.ttsActive && !r.ttsTexts.length) {
          startPdfTts(false);
        } else if (!r.ttsActive) {
          ensurePdfLines(r.unitIndex, function () {}); // warm up current page for instant playback
        }
      }
      if (!ev.fromDisk) toast('Текст распознан — можно слушать (кнопка «Вслух»)', 3400);
    } else if (ev.status === 'ask') {
      openOcrAskDialog(ev);
    } else if (ev.status === 'error') {
      toast(ev.error || 'Не удалось распознать текст PDF', 3600);
    }
  }

  function openOcrAskDialog(ev) {
    var secs = Number(ev.estSeconds) || Math.max(5, (ev.thinPages || 1) * 3);
    var timeStr = secs < 60 ? ('≈ ' + secs + ' сек') : ('≈ ' + Math.ceil(secs / 60) + ' мин');
    var html = '<p style="margin:0 0 8px;font-size:14px;line-height:1.55">В книге <strong>'
      + esc(r.book && r.book.title ? r.book.title : 'PDF') + '</strong> страницы без текста (сканы). '
      + 'Распознать их, чтобы можно было слушать книгу и читать по строкам?</p>'
      + '<p style="margin:0 0 14px;font-size:13px;color:var(--muted)">Страниц к распознаванию: <strong>'
      + (ev.thinPages || '—') + '</strong> из ' + (ev.pageCount || '—')
      + ' · ориентировочное время: <strong>' + timeStr + '</strong></p>'
      + '<div class="sheet-actions-col">'
      + '<button id="ocrYes" class="btn btn-primary btn-block" type="button">Распознать (' + timeStr + ')</button>'
      + '<button id="ocrNo" class="btn btn-secondary btn-block" type="button">Не сейчас</button>'
      + '<button id="ocrNever" class="btn btn-secondary btn-block" type="button">Больше не спрашивать</button>'
      + '</div>';
    global.ListaApp.openSheet('Распознавание текста PDF', html, function (body) {
      body.querySelector('#ocrYes').onclick = function () {
        global.ListaApp.closeSheet();
        global.Bridge.call('ocrPdf', { bookId: r.bookId }).then(function () {
          toast('Распознавание запущено — текст появится через минуту…', 3200);
        }).catch(function (e) {
          toast((e && e.message) || 'Не удалось запустить распознавание', 3600);
        });
      };
      body.querySelector('#ocrNo').onclick = function () {
        global.ListaApp.closeSheet();
      };
      body.querySelector('#ocrNever').onclick = function () {
        global.ListaApp.closeSheet();
        global.Bridge.call('saveSettings', { ocrMode: 'off' }).catch(function () {});
        try {
          if (global.ListaApp.state) global.ListaApp.state.settings.ocrMode = 'off';
        } catch (ignore) {}
        toast('Распознавание PDF отключено в настройках');
      };
    });
  }

  function onTtsEvent(ev) {
    if (!ev) return;
    if (ev.sample) {
      if (ev.state === 'error' && ev.error) toast(ev.error, 3600);
      else if (ev.state === 'loading' && ev.message) toast(ev.message, 2200);
      return;
    }
    if (!r.open) return;
    if (ev.state === 'loading') {
      r.ttsActive = true;
      r.ttsPlaying = true;
      r.ttsLoadingMsg = ev.message || 'Подготовка диктора…';
      syncTtsChrome(false);
      updateTtsUi();
    } else if (ev.state === 'playing') {
      r.ttsActive = true;
      r.ttsPlaying = true;
      r.ttsLoadingMsg = '';
      if (typeof ev.speaker === 'string') r.ttsSpeaker = ev.speaker;
      if (typeof ev.index === 'number') r.ttsIndex = ev.index;
      syncTtsChrome(false);
      highlightTtsParagraph(r.ttsIndex);
      updateTtsUi();
    } else if (ev.state === 'paused') {
      r.ttsPlaying = false;
      r.ttsLoadingMsg = '';
      updateTtsUi();
    } else if (ev.state === 'stopped') {
      r.ttsPlaying = false;
      r.ttsLoadingMsg = '';
      clearTtsHighlight();
      updateTtsUi();
    } else if (ev.state === 'chapter_done') {
      r.ttsLoadingMsg = '';
      if (r.ttsSleepMode === 'chapter') {
        stopTts(true);
        toast('Таймер сна: конец главы');
        return;
      }
      if (r.renderKind === 'pdf') {
        // TTS speaks one page per chapter: advance to the next page and continue.
        if (r.unitIndex < r.pageCount - 1) {
          jumpToMediaPage(r.unitIndex + 1);
          if (r.open && r.ttsActive) startPdfTts(false);
        } else {
          stopTts(true);
          toast('Книга прочитана до конца');
        }
      } else if (r.unitIndex < r.chapters.length - 1) {
        loadChapter(r.unitIndex + 1, 0, false, function () {
          if (r.open && r.ttsActive) startTts(false);
        });
      } else {
        stopTts(true);
        toast('Книга прочитана до конца');
      }
    } else if (ev.state === 'error') {
      r.ttsPlaying = false;
      r.ttsLoadingMsg = '';
      updateTtsUi();
      toast(ev.error || 'Ошибка озвучки TTS', 3600);
    }
  }

  function clearSleepTimer() {
    r.ttsSleepMode = 'off';
    r.ttsSleepEnd = 0;
    if (r.ttsSleepInterval) { clearInterval(r.ttsSleepInterval); r.ttsSleepInterval = null; }
    $('ttsSleepBadge').hidden = true;
  }

  function openSleepTimerSheet() {
    var opts = [
      { id: 'off', label: 'Выключить таймер' },
      { id: '10', label: 'Через 10 минут' },
      { id: '15', label: 'Через 15 минут' },
      { id: '30', label: 'Через 30 минут' },
      { id: '45', label: 'Через 45 минут' },
      { id: '60', label: 'Через 60 минут' },
      { id: 'chapter', label: 'В конце текущей главы' }
    ];
    var html = '<div class="sheet-actions-col">';
    opts.forEach(function (o) {
      html += '<button class="action-list-btn" data-st="' + o.id + '" type="button"><svg class="icon"><use href="#icon-timer"/></svg>' + o.label + '</button>';
    });
    html += '</div>';
    global.ListaApp.openSheet('Таймер сна', html, function (body) {
      var btns = body.querySelectorAll('[data-st]');
      for (var i = 0; i < btns.length; i++) {
        btns[i].onclick = function () {
          var v = this.getAttribute('data-st');
          clearSleepTimer();
          if (v === 'chapter') {
            r.ttsSleepMode = 'chapter';
            $('ttsSleepBadge').textContent = 'до конца главы';
            $('ttsSleepBadge').hidden = false;
            toast('Озвучка остановится в конце главы');
          } else if (v !== 'off') {
            var mins = parseInt(v, 10);
            r.ttsSleepMode = 'timer';
            r.ttsSleepEnd = Date.now() + mins * 60000;
            updateSleepBadge();
            r.ttsSleepInterval = setInterval(updateSleepBadge, 1000);
            toast('Таймер сна: ' + mins + ' мин');
          } else {
            toast('Таймер сна выключен');
          }
          global.ListaApp.closeSheet();
        };
      }
    });
  }

  function updateSleepBadge() {
    if (r.ttsSleepMode !== 'timer') return;
    var left = Math.max(0, Math.ceil((r.ttsSleepEnd - Date.now()) / 1000));
    if (left <= 0) {
      stopTts(true);
      toast('Таймер сна сработал — озвучка остановлена');
      return;
    }
    var m = Math.floor(left / 60);
    var s = left % 60;
    $('ttsSleepBadge').textContent = m + ':' + (s < 10 ? '0' : '') + s;
    $('ttsSleepBadge').hidden = false;
  }

  // ==================== SMOOTH AUTO-SCROLL ====================

  function startAutoScroll() {
    stopTts(true);
    setHudVisible(false);
    if (r.prefs.rMode !== 'scroll') {
      savePref({ rMode: 'scroll' });
      updateModeButton();
      if (r.renderKind === 'reflow') renderCurrentChapter(false);
      else renderMediaReader();
      toast('Включён режим «Свиток» для автопрокрутки');
    }
    r.autoActive = true;
    r.autoRunning = true;
    r.autoLastTs = 0;
    r.autoCarry = 0;
    $('autoSpeedSlider').value = String(r.prefs.rAutoSpeed);
    $('autoSpeedVal').textContent = String(r.prefs.rAutoSpeed);
    $('autoToggleIcon').setAttribute('href', '#icon-pause');
    $('autoScrollBar').hidden = false;
    $('readerAutoBtn').classList.add('active');
    r.autoRaf = requestAnimationFrame(autoScrollTick);
  }

  function stopAutoScroll(silent) {
    if (r.autoRaf) { cancelAnimationFrame(r.autoRaf); r.autoRaf = 0; }
    r.autoActive = false;
    r.autoRunning = false;
    $('autoScrollBar').hidden = true;
    $('readerAutoBtn').classList.remove('active');
    if (!silent) scheduleSaveProgress();
  }

  function autoScrollTick(ts) {
    if (!r.autoActive || !r.open) return;
    if (r.autoRunning && !r.autoTouching && !global.ListaApp.isSheetOpen()) {
      if (r.autoLastTs > 0) {
        var dt = Math.min(0.1, (ts - r.autoLastTs) / 1000);
        var scroller = (r.renderKind === 'reflow') ? $('readerScrollWrap') : $('readerMediaWrap');
        r.autoCarry += r.prefs.rAutoSpeed * dt;
        var px = Math.floor(r.autoCarry);
        if (px >= 1) {
          r.autoCarry -= px;
          var maxS = Math.max(0, scroller.scrollHeight - scroller.clientHeight);
          if (scroller.scrollTop >= maxS - 2) {
            if (r.renderKind === 'reflow' && r.unitIndex < r.chapters.length - 1) {
              r.autoLastTs = 0;
              loadChapter(r.unitIndex + 1, 0, false);
            } else {
              r.autoRunning = false;
              $('autoToggleIcon').setAttribute('href', '#icon-play');
              toast('Достигнут конец книги');
            }
          } else {
            scroller.scrollTop += px;
          }
        }
      }
      r.autoLastTs = ts;
    } else {
      r.autoLastTs = 0;
    }
    r.autoRaf = requestAnimationFrame(autoScrollTick);
  }

  // ==================== BRIGHTNESS EDGE-SWIPE & TOUCH GESTURES ====================

  function showBrightnessHud(val) {
    var pct = Math.round(clamp(val, 0.02, 1) * 100);
    $('brightnessBarFill').style.height = pct + '%';
    $('brightnessHudText').textContent = pct + '%';
    $('brightnessHud').hidden = false;
    clearTimeout(r.brightHudTimer);
    r.brightHudTimer = setTimeout(function () { $('brightnessHud').hidden = true; }, 900);
  }

  function showZoomHud(text) {
    var el = $('zoomHud');
    if (!el) return;
    el.textContent = text;
    el.hidden = false;
    clearTimeout(r.zoomHudTimer);
    r.zoomHudTimer = setTimeout(function () { el.hidden = true; }, 850);
  }

  function touchDist(t0, t1) {
    var dx = t0.clientX - t1.clientX;
    var dy = t0.clientY - t1.clientY;
    return Math.sqrt(dx * dx + dy * dy);
  }

  function bindTouchGestures() {
    var stage = $('readerStage');
    var startX = 0, startY = 0, startTime = 0;
    var gesture = 'none'; // 'none' | 'bright' | 'swipe' | 'pinch' | 'pinch-blocked'
    var startBright = 0.5;
    var lastTapTs = 0;
    var pinchStartDist = 0;
    var pinchStartSize = 18;
    var pinchTargetSize = 18;
    var pinchStartZoom = 1;
    var pinchTargetZoom = 1;
    var pinchMidX = 180;
    var pinchMidY = 360;
    var lastPinchEndTs = 0;

    function getPinchPreviewEl() {
      if (r.renderKind === 'reflow') {
        return r.prefs.rMode === 'paged' ? $('readerPageViewport') : $('readerArticle');
      }
      var wrap = $('readerMediaWrap');
      if (r.prefs.rMode === 'scroll' && wrap) {
        return wrap.querySelector('.media-scroll-inner') || wrap;
      }
      return wrap ? (wrap.querySelector('.media-single-frame img') || wrap) : null;
    }

    function clearPinchPreview() {
      var el = getPinchPreviewEl();
      if (el) {
        el.style.transform = '';
        el.style.transformOrigin = '';
      }
    }

    stage.addEventListener('touchstart', function (e) {
      if (!r.open) return;
      if (e.touches.length === 2) {
        r.autoTouching = true;
        if (gesture === 'swipe' && r.renderKind === 'reflow') {
          goToPagedPage(r.pagedPage, false);
        }
        if (!isSettingOn('pinchZoom', true)) {
          gesture = 'pinch-blocked';
          return;
        }
        gesture = 'pinch';
        pinchStartDist = Math.max(12, touchDist(e.touches[0], e.touches[1]));
        pinchMidX = (e.touches[0].clientX + e.touches[1].clientX) * 0.5;
        pinchMidY = (e.touches[0].clientY + e.touches[1].clientY) * 0.5;
        pinchStartSize = r.prefs.rSize;
        pinchTargetSize = r.prefs.rSize;
        pinchStartZoom = r.mediaZoom;
        pinchTargetZoom = r.mediaZoom;
        return;
      }
      if (e.touches.length !== 1) return;
      if (gesture === 'pinch' || gesture === 'pinch-blocked') return;
      r.autoTouching = true;
      var t = e.touches[0];
      startX = t.clientX;
      startY = t.clientY;
      startTime = Date.now();
      gesture = 'none';
      startBright = r.brightness < 0 ? 0.5 : r.brightness;
    }, { passive: true });

    stage.addEventListener('touchmove', function (e) {
      if (!r.open) return;
      if (gesture === 'pinch-blocked') return;
      if (gesture === 'pinch' && e.touches.length >= 2) {
        e.preventDefault();
        var dist = Math.max(12, touchDist(e.touches[0], e.touches[1]));
        var scale = dist / Math.max(12, pinchStartDist);
        var prevEl = getPinchPreviewEl();
        if (r.renderKind === 'reflow') {
          var nextSize = Math.round(clamp(pinchStartSize * scale, 13, 32));
          pinchTargetSize = nextSize;
          var visRatio = clamp(nextSize / Math.max(1, pinchStartSize), 0.72, 1.48);
          if (prevEl) {
            prevEl.style.transformOrigin = 'center center';
            prevEl.style.transform = 'scale(' + visRatio.toFixed(3) + ')';
          }
          showZoomHud(nextSize + ' пт');
        } else {
          pinchMidX = (e.touches[0].clientX + e.touches[1].clientX) * 0.5;
          pinchMidY = (e.touches[0].clientY + e.touches[1].clientY) * 0.5;
          var nextZoom = Math.round(clamp(pinchStartZoom * scale, 0.75, 3.0) * 20) / 20;
          pinchTargetZoom = nextZoom;
          var mRatio = clamp(nextZoom / Math.max(0.5, pinchStartZoom), 0.65, 2.2);
          if (prevEl) {
            if (r.prefs.rMode === 'scroll') {
              var mw = $('readerMediaWrap');
              var mr = mw ? mw.getBoundingClientRect() : { left: 0, top: 0 };
              var ox = (mw ? mw.scrollLeft : 0) + (pinchMidX - mr.left);
              var oy = (mw ? mw.scrollTop : 0) + (pinchMidY - mr.top);
              prevEl.style.transformOrigin = Math.round(ox) + 'px ' + Math.round(oy) + 'px';
            } else {
              prevEl.style.transformOrigin = 'center center';
            }
            prevEl.style.transform = 'scale(' + mRatio.toFixed(3) + ')';
          }
          showZoomHud(Math.round(nextZoom * 100) + '%');
        }
        return;
      }
      if (e.touches.length !== 1) return;
      // Don't hijack while selecting text
      var sel = global.getSelection && global.getSelection();
      if (sel && !sel.isCollapsed) return;

      var t = e.touches[0];
      var dx = t.clientX - startX;
      var dy = t.clientY - startY;
      var vw = stage.clientWidth || 360;
      var vh = stage.clientHeight || 640;

      if (gesture === 'none') {
        if (Math.abs(dy) > 16 && Math.abs(dy) > Math.abs(dx) * 1.4 && startX < vw * 0.14) {
          gesture = 'bright';
        } else if (r.prefs.rMode === 'paged' && r.mediaZoom <= 1.01 && Math.abs(dx) > 14 && Math.abs(dx) > Math.abs(dy) * 1.2) {
          gesture = 'swipe';
        }
      }

      if (gesture === 'bright') {
        e.preventDefault();
        var delta = -dy / (vh * 0.58);
        var nv = clamp(startBright + delta, 0.02, 1.0);
        r.brightness = nv;
        global.Bridge.setBrightness(nv);
        showBrightnessHud(nv);
      } else if (gesture === 'swipe' && r.renderKind === 'reflow') {
        e.preventDefault();
        var track = $('readerPageTrack');
        track.classList.add('no-anim');
        var resist = 1;
        if ((r.pagedPage === 0 && r.unitIndex === 0 && dx > 0) ||
            (r.pagedPage >= r.pagedTotal - 1 && r.unitIndex >= r.chapters.length - 1 && dx < 0)) {
          resist = 0.28;
        }
        track.style.transform = 'translate3d(' + (-r.pagedPage * r.pagedStep + dx * resist) + 'px, 0, 0)';
      }
    }, { passive: false });

    function finishPinch() {
      clearPinchPreview();
      lastPinchEndTs = Date.now();
      if (r.renderKind === 'reflow') {
        if (pinchTargetSize !== r.prefs.rSize) {
          savePref({ rSize: pinchTargetSize });
          var art = getActiveArticle();
          applyArticleTypography(art, r.prefs.rMode === 'paged');
          if (r.prefs.rMode === 'paged') layoutPagedColumns(r.unitProgress, false);
          showZoomHud(pinchTargetSize + ' пт');
        }
      } else {
        if (Math.abs(pinchTargetZoom - r.mediaZoom) >= 0.03) {
          var finalZ = applyMediaZoom(pinchTargetZoom, pinchMidX, pinchMidY);
          showZoomHud(Math.round(finalZ * 100) + '%');
        }
      }
    }

    stage.addEventListener('touchend', function (e) {
      if (gesture === 'pinch') {
        if (e.touches.length < 2) {
          finishPinch();
          gesture = e.touches.length === 1 ? 'pinch-blocked' : 'none';
        }
        if (e.touches.length === 0) r.autoTouching = false;
        return;
      }
      if (gesture === 'pinch-blocked') {
        if (e.touches.length === 0) {
          gesture = 'none';
          r.autoTouching = false;
          lastPinchEndTs = Date.now();
        }
        return;
      }
      r.autoTouching = false;
      if (!r.open) return;
      if (gesture === 'bright') {
        gesture = 'none';
        global.ListaApp.state.settings.rBrightness = r.brightness.toFixed(2);
        global.Bridge.call('saveSettings', { rBrightness: r.brightness.toFixed(2) }).catch(function () {});
        return;
      }
      if (gesture === 'swipe') {
        gesture = 'none';
        var ch = e.changedTouches && e.changedTouches[0];
        var dx = ch ? (ch.clientX - startX) : 0;
        var dt = Math.max(1, Date.now() - startTime);
        var vw = stage.clientWidth || 360;
        var fast = Math.abs(dx) > 34 && dt < 280;
        if (dx < -vw * 0.19 || (fast && dx < 0)) {
          stepPage(1);
        } else if (dx > vw * 0.19 || (fast && dx > 0)) {
          stepPage(-1);
        } else if (r.renderKind === 'reflow') {
          goToPagedPage(r.pagedPage, true);
        }
        return;
      }
    }, { passive: true });

    stage.addEventListener('touchcancel', function () {
      if (gesture === 'pinch') clearPinchPreview();
      gesture = 'none';
      r.autoTouching = false;
    }, { passive: true });

    // Tap zones (works for both touch & desktop mouse click in Playwright!)
    stage.addEventListener('click', function (e) {
      if (!r.open) return;
      if (Date.now() - lastPinchEndTs < 280) return;
      // Ignore interactive clicks
      if (e.target.closest('button, input, textarea, select')) return;

      // Saved highlight tap -> edit sheet
      var hlMark = e.target.closest('mark[data-hl-id]');
      if (hlMark) {
        e.preventDefault();
        e.stopPropagation();
        openEditHighlightSheet(hlMark.getAttribute('data-hl-id'));
        return;
      }

      // Footnote tap -> popover sheet
      var noteRef = e.target.closest('[data-lista-note]');
      if (noteRef) {
        e.preventDefault();
        e.stopPropagation();
        openFootnote(noteRef.getAttribute('data-lista-note'));
        return;
      }

      // Internal EPUB/FB2 cross-link
      var link = e.target.closest('a');
      if (link) {
        var cAttr = link.getAttribute('data-lista-chap');
        var aAttr = link.getAttribute('data-lista-anchor');
        if (cAttr !== null || aAttr) {
          e.preventDefault();
          var targetCh = cAttr !== null ? (parseInt(cAttr, 10) || 0) : r.unitIndex;
          if (targetCh === r.unitIndex && aAttr) jumpToAnchorInArticle(aAttr);
          else { r.pendingJump = aAttr ? { anchor: aAttr } : null; loadChapter(targetCh, 0, false); }
          return;
        }
        var href = link.getAttribute('href') || '';
        if (href.indexOf('#') === 0 && href.length > 1) {
          e.preventDefault();
          jumpToAnchorInArticle(href.slice(1));
          return;
        }
        if (/^https?:|^mailto:/i.test(href)) return; // MainActivity opens in external browser
      }

      // If text is currently selected, don't flip page
      var sel = global.getSelection && global.getSelection();
      if (sel && !sel.isCollapsed && sel.toString().trim().length > 0) return;

      // Double-tap zoom on PDF / CBZ (both single-page and scroll modes)
      if (r.renderKind !== 'reflow') {
        var now = Date.now();
        if (now - lastTapTs < 270) {
          lastTapTs = 0;
          var targetZ = r.mediaZoom > 1.15 ? 1.0 : (r.prefs.rMode === 'paged' ? 2.0 : 1.85);
          var appliedZ = applyMediaZoom(targetZ, e.clientX, e.clientY);
          toast(appliedZ > 1.01 ? ('Масштаб ' + Math.round(appliedZ * 100) + '%') : 'По размеру экрана', 1200);
          return;
        }
        lastTapTs = now;
      }

      var rect = stage.getBoundingClientRect();
      var relX = (e.clientX - rect.left) / Math.max(1, rect.width);

      if (r.hudVisible) {
        setHudVisible(false);
        return;
      }

      if (r.prefs.rMode === 'paged' && r.mediaZoom <= 1.01) {
        if (relX < 0.27) stepPage(-1);
        else if (relX > 0.73) stepPage(1);
        else toggleHud();
      } else {
        toggleHud();
      }
    });
  }

  // ==================== ONE-TIME BINDINGS ====================

  function bindAllOnce() {
    r.bound = true;

    $('readerBackBtn').onclick = close;
    $('readerSearchBtn').onclick = function () { openSearchSheet(); };
    $('readerQuickBmBtn').onclick = toggleQuickBookmark;
    $('readerTocBtn').onclick = function () { openTocSheet(); };
    $('readerAaBtn').onclick = openAaSheet;

    $('readerMdBtn').onclick = function () {
      if (!r.book) return;
      var next = !r.book.markdownEnabled;
      global.Bridge.call('updateBook', { bookId: r.bookId, markdownEnabled: next }).then(function () {
        toast(next ? 'Markdown включён' : 'Обычный текст (без Markdown)');
        open(r.bookId, { unit: 0, unitProgress: r.unitProgress });
      });
    };

    $('readerModeBtn').onclick = function () {
      var next = r.prefs.rMode === 'paged' ? 'scroll' : 'paged';
      if (next === 'paged' && r.autoActive) stopAutoScroll(true);
      savePref({ rMode: next });
      updateModeButton();
      if (r.renderKind === 'reflow') {
        renderCurrentChapter(false);
        updateProgressUI();
      } else {
        renderMediaReader();
        updateProgressUI();
      }
      toast(next === 'paged' ? 'Режим: Книга (страницы)' : 'Режим: Свиток (прокрутка)', 1500);
    };

    $('readerTtsBtn').onclick = function () {
      if (r.ttsActive) {
        setHudVisible(false);
        setTtsCollapsed(false, true);
      } else {
        startTts(true);
      }
    };

    $('readerAutoBtn').onclick = function () {
      if (r.autoActive) stopAutoScroll(false);
      else startAutoScroll();
    };

    $('readerRotateBtn').onclick = function () {
      r.orientIndex = (r.orientIndex + 1) % ORIENT_MODES.length;
      var m = ORIENT_MODES[r.orientIndex];
      updateOrientLabel();
      global.Bridge.setOrientation(m.id);
      toast('Ориентация: ' + m.label, 1400);
    };

    $('readerPrevBtn').onclick = function () { stepPage(-1); };
    $('readerNextBtn').onclick = function () { stepPage(1); };

    $('btnPrevChapterBanner').onclick = function () {
      if (r.unitIndex > 0) loadChapter(r.unitIndex - 1, 0, false);
    };
    $('btnNextChapterBanner').onclick = function () {
      if (r.unitIndex < r.chapters.length - 1) loadChapter(r.unitIndex + 1, 0, false);
    };

    // Slider scrubbing
    var slider = $('readerSlider');
    slider.oninput = function () {
      var val = parseInt(this.value, 10) || 0;
      if (r.renderKind === 'reflow') {
        var frac = val / 1000;
        var tgt = mapOverallFractionToChapter(frac);
        var chName = (r.chapters[tgt.unit] && r.chapters[tgt.unit].title) || ('Глава ' + (tgt.unit + 1));
        $('sliderChapterLabel').textContent = chName;
        $('sliderPageLabel').textContent = Math.round(frac * 100) + '%';
      } else {
        $('sliderPageLabel').textContent = (val + 1) + ' / ' + r.pageCount;
      }
    };
    slider.onchange = function () {
      var val = parseInt(this.value, 10) || 0;
      if (r.renderKind === 'reflow') {
        var tgt = mapOverallFractionToChapter(val / 1000);
        if (tgt.unit === r.unitIndex) {
          r.unitProgress = tgt.prog;
          if (r.prefs.rMode === 'paged') {
            goToPagedPage(Math.round(tgt.prog * Math.max(0, r.pagedTotal - 1)), false);
          } else {
            var sw = $('readerScrollWrap');
            sw.scrollTop = Math.round(Math.max(0, sw.scrollHeight - sw.clientHeight) * tgt.prog);
            updateProgressUI();
            scheduleSaveProgress();
          }
        } else {
          loadChapter(tgt.unit, tgt.prog, false);
        }
      } else {
        jumpToMediaPage(val);
      }
    };

    // Scroll listener (reflow scroll mode)
    $('readerScrollWrap').addEventListener('scroll', function () {
      if (!r.open || r.renderKind !== 'reflow' || r.prefs.rMode !== 'scroll') return;
      var sw = this;
      var maxS = Math.max(0, sw.scrollHeight - sw.clientHeight);
      r.unitProgress = maxS <= 0 ? 1 : clamp(sw.scrollTop / maxS, 0, 1);
      updateProgressUI();
      scheduleSaveProgress();
    }, { passive: true });

    // Scroll listener (media scroll mode)
    $('readerMediaWrap').addEventListener('scroll', function () {
      if (!r.open || r.renderKind === 'reflow' || r.prefs.rMode !== 'scroll') return;
      var wrap = this;
      clearTimeout(r.mediaScrollTimer);
      r.mediaScrollTimer = setTimeout(function () {
        var mid = wrap.scrollTop + wrap.clientHeight * 0.4;
        var boxes = wrap.querySelectorAll('.media-page-box');
        var best = r.unitIndex;
        for (var i = 0; i < boxes.length; i++) {
          var top = boxes[i].offsetTop;
          if (top <= mid) best = i;
          else break;
        }
        if (best !== r.unitIndex) {
          if (best > r.unitIndex) r.sessionPages += (best - r.unitIndex);
          r.unitIndex = best;
          updateProgressUI();
          scheduleSaveProgress();
        }
      }, 100);
    }, { passive: true });

    // Text selection palette
    document.addEventListener('selectionchange', function () {
      if (!r.open || r.renderKind !== 'reflow') return;
      clearTimeout(r.selTimer);
      r.selTimer = setTimeout(checkSelection, 140);
    });
    var hlDots = $('selectionBar').querySelectorAll('[data-hl-color]');
    for (var d = 0; d < hlDots.length; d++) {
      hlDots[d].onclick = function () { saveCurrentSelection(this.getAttribute('data-hl-color'), ''); };
    }
    $('selNoteBtn').onclick = openNewNoteForSelection;
    $('selCopyBtn').onclick = function () {
      if (!r.selText) return;
      global.Bridge.copyText(r.selText);
      clearBrowserSelection();
      hideSelectionBar();
      toast('Текст скопирован');
    };
    $('selShareBtn').onclick = function () {
      if (!r.selText) return;
      var bk = r.book || {};
      global.Bridge.shareText('«' + r.selText + '»\n— ' + (bk.author ? bk.author + ', ' : '') + (bk.title || ''), bk.title || '');
      clearBrowserSelection();
      hideSelectionBar();
    };
    $('selSearchBtn').onclick = function () {
      var q = (r.selText || '').slice(0, 60);
      clearBrowserSelection();
      hideSelectionBar();
      openSearchSheet(q);
    };

    // TTS mini-player buttons & collapse/expand pill
    $('ttsCollapseBtn').onclick = function () { setTtsCollapsed(true, false); };
    $('ttsMiniExpandBtn').onclick = function (e) {
      if (e && e.stopPropagation) e.stopPropagation();
      setHudVisible(false);
      setTtsCollapsed(false, true);
    };
    $('ttsMiniPlayBtn').onclick = function (e) {
      if (e && e.stopPropagation) e.stopPropagation();
      if (r.ttsPlaying) global.Bridge.ttsPause();
      else global.Bridge.ttsResume();
    };
    $('ttsCloseBtn').onclick = function () { stopTts(false); };
    $('ttsTimerBtn').onclick = openSleepTimerSheet;
    $('ttsSysBtn').onclick = function () { global.ListaApp.openTtsVoiceSheet(); };
    $('ttsPlayPause').onclick = function () {
      if (r.ttsPlaying) global.Bridge.ttsPause();
      else global.Bridge.ttsResume();
    };
    $('ttsPrevPara').onclick = function () {
      if (r.ttsIndex > 0) {
        r.ttsIndex--;
        highlightTtsParagraph(r.ttsIndex);
        updateTtsUi();
        global.Bridge.ttsJump(r.ttsIndex);
      } else if (r.unitIndex > 0) {
        loadChapter(r.unitIndex - 1, 0, false, function () { if (r.ttsActive) startTts(false); });
      }
    };
    $('ttsNextPara').onclick = function () {
      if (r.ttsIndex + 1 < r.ttsTexts.length) {
        r.ttsIndex++;
        highlightTtsParagraph(r.ttsIndex);
        updateTtsUi();
        global.Bridge.ttsJump(r.ttsIndex);
      } else if (r.unitIndex + 1 < r.chapters.length) {
        loadChapter(r.unitIndex + 1, 0, false, function () { if (r.ttsActive) startTts(false); });
      }
    };
    $('ttsSpeedBtn').onclick = function () {
      var cur = r.prefs.rTtsRate;
      var idx = 0;
      for (var i = 0; i < TTS_SPEEDS.length; i++) {
        if (TTS_SPEEDS[i] > cur + 0.02) { idx = i; break; }
      }
      var next = TTS_SPEEDS[idx];
      savePref({ rTtsRate: next });
      this.textContent = next.toFixed(next % 0.5 === 0 ? 1 : 2) + '×';
      global.Bridge.ttsSetParams(next, 1.0);
    };

    // Auto-scroll mini-bar buttons
    $('autoToggleBtn').onclick = function () {
      r.autoRunning = !r.autoRunning;
      r.autoLastTs = 0;
      $('autoToggleIcon').setAttribute('href', r.autoRunning ? '#icon-pause' : '#icon-play');
    };
    $('autoSpeedSlider').oninput = function () {
      var v = parseInt(this.value, 10) || 36;
      $('autoSpeedVal').textContent = String(v);
      savePref({ rAutoSpeed: v });
    };
    $('autoCloseBtn').onclick = function () { stopAutoScroll(false); };

    // Resize / orientation reflow
    global.addEventListener('resize', function () {
      if (!r.open) return;
      clearTimeout(r.resizeTimer);
      r.resizeTimer = setTimeout(function () {
        if (r.open && r.renderKind === 'reflow' && r.prefs.rMode === 'paged') {
          layoutPagedColumns(r.unitProgress, false);
        }
      }, 140);
    });

    // Keyboard shortcuts (for Bluetooth keyboards / desktop preview)
    global.addEventListener('keydown', function (e) {
      if (!r.open || global.ListaApp.isSheetOpen()) return;
      if (e.target && /^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName)) return;
      if (e.key === 'ArrowRight' || e.key === 'PageDown') { e.preventDefault(); stepPage(1); }
      else if (e.key === 'ArrowLeft' || e.key === 'PageUp') { e.preventDefault(); stepPage(-1); }
      else if (e.key === 'Escape') { e.preventDefault(); if (r.hudVisible) setHudVisible(false); else close(); }
    });

    // Allow native Android copy/paste popup when editing input/textarea inside sheets,
    // and suppress it while selecting book text so it never overlaps #selectionBar.
    document.addEventListener('focusin', function (e) {
      if (!r.open) return;
      var tag = e.target && e.target.tagName ? e.target.tagName.toUpperCase() : '';
      if (tag === 'INPUT' || tag === 'TEXTAREA') {
        global.Bridge.setSelectionMenuSuppressed(false);
      }
    });
    document.addEventListener('focusout', function () {
      if (!r.open) return;
      setTimeout(function () {
        if (!r.open) return;
        var ae = document.activeElement;
        var tag = ae && ae.tagName ? ae.tagName.toUpperCase() : '';
        global.Bridge.setSelectionMenuSuppressed(tag !== 'INPUT' && tag !== 'TEXTAREA');
      }, 40);
    });

    // Pause/resume reading timer cleanly when switching apps or locking screen
    function ensureSessionAnchor() {
      if (r.open && !r.sessionStartTs && !document.hidden) {
        r.sessionStartTs = Date.now();
      }
    }
    document.addEventListener('visibilitychange', function () {
      if (!r.open) return;
      if (document.hidden) {
        if (!(r.ttsActive && r.ttsPlaying)) {
          flushSession(true, true);
          r.sessionStartTs = 0;
        }
      } else {
        ensureSessionAnchor();
      }
    });
    global.addEventListener('focus', ensureSessionAnchor);
    global.addEventListener('pageshow', ensureSessionAnchor);
    $('readerStage').addEventListener('touchstart', ensureSessionAnchor, { passive: true });

    bindTouchGestures();
  }

  function mapOverallFractionToChapter(frac) {
    var f = clamp(frac, 0, 1);
    var n = r.chapters.length;
    if (n <= 1) return { unit: 0, prog: f };
    if (r.totalChars > 0) {
      var targetChar = f * r.totalChars;
      for (var i = 0; i < n; i++) {
        var ch = r.chapters[i];
        var off = ch.charOffset || 0;
        var len = Math.max(1, ch.charCount || 1);
        if (targetChar <= off + len || i === n - 1) {
          return { unit: i, prog: clamp((targetChar - off) / len, 0, 1) };
        }
      }
    }
    var exact = f * n;
    var u = Math.min(n - 1, Math.floor(exact));
    return { unit: u, prog: clamp(exact - u, 0, 1) };
  }

  // ==================== PUBLIC API ====================

  global.ListaReader = {
    isOpen: function () { return r.open; },
    isTtsPlaying: function () { return !!(r.open && r.ttsActive && r.ttsPlaying); },
    syncTheme: function (id) {
      if (THEME_META[id]) {
        r.prefs.rTheme = id;
        var view = $('readerView');
        if (view) view.setAttribute('data-rtheme', id);
      }
    },
    open: open,
    close: close,
    onVolumeTurn: function (dir) { stepPage(dir === 'prev' ? -1 : 1); },
    onTtsEvent: onTtsEvent,
    onPdfTextEvent: onPdfTextEvent,
    onPause: function () {
      flushSession(true, true);
      if (!(r.ttsActive && r.ttsPlaying)) {
        r.sessionStartTs = 0;
      }
      saveProgressNow(false);
    },
    onResume: function () {
      if (r.open && !r.sessionStartTs) {
        r.sessionStartTs = Date.now();
      }
    },
    onBack: function () {
      if (!$('selectionBar').hidden) { clearBrowserSelection(); hideSelectionBar(); return true; }
      if (r.hudVisible) { setHudVisible(false); return true; }
      close();
      return true;
    }
  };
})(window);
