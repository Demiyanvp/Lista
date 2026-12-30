'use strict';

/**
 * Main mobile shell controller for Листа Android.
 * Tabs: Книги (library), Полки (collections/authors/series/formats), Цитаты (highlights & bookmarks),
 * Прогресс (reading stats & daily goal), Настройки (unified themes, storage policy, TTS, backups, diagnostics).
 * Strictly ES2018-compatible for stock Android 10 WebView (Huawei Y9a / EMUI 10.1).
 */
(function (global) {
  var state = {
    tab: 'books',
    books: [],
    collections: [],
    bookmarks: [],
    highlights: [],
    settings: {},
    stats: null,
    diagEnabled: false,
    diagCount: 0,
    storageBytes: 0,
    device: { appVersion: '1.6.0', model: 'Android', androidVersion: '10', sdkInt: 29 },
    ttsInfo: null,

    // Library view controls
    statusFilter: 'all', // all | reading | planned | finished | favorite
    extraFilter: null,   // { type: 'collection'|'author'|'series'|'format'|'folder', value, label }
    searchQuery: '',
    searchOpen: false,
    sortBy: 'recent',    // recent | added | title | author | progress | series
    viewMode: 'grid',    // grid | list
    selectMode: false,
    selectedIds: {},

    // Sub-tabs
    shelfMode: 'collections', // collections | authors | series | formats
    quoteMode: 'highlights',  // highlights | bookmarks
    quoteColor: 'all',        // all | sage | honey | sky | terra
    quoteQuery: ''
  };

  var toastTimer = null;
  var sheetOpen = false;
  var sheetOnClose = null;

  var STATUS_LABELS = {
    unread: 'Новая',
    reading: 'Читаю',
    planned: 'В планах',
    finished: 'Прочитана'
  };

  var SORT_OPTIONS = [
    { id: 'recent', label: 'Недавно открытые' },
    { id: 'added', label: 'Сначала новые' },
    { id: 'title', label: 'По названию (А–Я)' },
    { id: 'author', label: 'По автору (А–Я)' },
    { id: 'series', label: 'По сериям и номеру' },
    { id: 'progress', label: 'По прогрессу чтения' }
  ];

  var HL_COLORS = [
    { id: 'sage', label: 'Шалфей', dot: '#8fb87f' },
    { id: 'honey', label: 'Мёд', dot: '#d9b24c' },
    { id: 'sky', label: 'Небо', dot: '#6fa3c2' },
    { id: 'terra', label: 'Терракота', dot: '#d18170' }
  ];

  var COL_COLORS = [
    { id: 'sage', label: 'Шалфей' },
    { id: 'ochre', label: 'Охра' },
    { id: 'sky', label: 'Небо' },
    { id: 'clay', label: 'Терракота' },
    { id: 'plum', label: 'Слива' }
  ];

  // ==================== Helpers ====================

  function $(id) { return document.getElementById(id); }

  function esc(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatBytes(bytes) {
    var b = Number(bytes) || 0;
    if (b < 1024) return b + ' Б';
    if (b < 1024 * 1024) return (b / 1024).toFixed(b < 10240 ? 1 : 0) + ' КБ';
    if (b < 1024 * 1024 * 1024) return (b / (1024 * 1024)).toFixed(1) + ' МБ';
    return (b / (1024 * 1024 * 1024)).toFixed(2) + ' ГБ';
  }

  function formatDuration(sec) {
    var s = Math.max(0, Math.round(Number(sec) || 0));
    var m = Math.floor(s / 60);
    if (m < 1) return s > 0 ? '< 1 мин' : '0 мин';
    var h = Math.floor(m / 60);
    var rem = m % 60;
    if (h === 0) return m + ' мин';
    return rem > 0 ? (h + ' ч ' + rem + ' мин') : (h + ' ч');
  }

  function estimateRemainingText(book) {
    if (!book) return '';
    var pct = Math.max(0, Math.min(1, Number(book.overallProgress) || 0));
    if (pct >= 0.99 || book.status === 'finished') return 'Прочитано';
    if (book.format === 'pdf' || book.format === 'cbz') {
      var leftP = Math.max(1, Math.round((book.totalUnits || 1) * (1 - pct)));
      return 'ост. ' + leftP + ' стр.';
    }
    var chars = Number(book.charCount) || 0;
    if (chars > 0) {
      // Average calm Russian reading speed ~1150 chars/min
      var mins = Math.max(1, Math.round((chars * (1 - pct)) / 1150));
      return '≈ ' + formatDuration(mins * 60);
    }
    return '';
  }

  function formatDate(ts) {
    if (!ts) return '—';
    try {
      var d = new Date(ts);
      var months = ['янв', 'фев', 'мар', 'апр', 'мая', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'];
      return d.getDate() + ' ' + months[d.getMonth()] + ' ' + d.getFullYear();
    } catch (e) {
      return '';
    }
  }

  function pluralRu(n, one, few, many) {
    var abs = Math.abs(n) % 100;
    var n1 = abs % 10;
    if (abs > 10 && abs < 20) return n + ' ' + many;
    if (n1 > 1 && n1 < 5) return n + ' ' + few;
    if (n1 === 1) return n + ' ' + one;
    return n + ' ' + many;
  }

  function showToast(msg, ms) {
    if (!msg) return;
    var el = $('toast');
    el.textContent = msg;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.hidden = true; }, ms || 2600);
  }

  function setProgressPill(text) {
    var pill = $('progressPill');
    if (!text) {
      pill.hidden = true;
    } else {
      $('progressPillText').textContent = text;
      pill.hidden = false;
    }
  }

  function coverHtml(book, sizeClass, showBadges) {
    var cls = 'cover-box' + (sizeClass ? ' ' + sizeClass : '');
    var color = book.coverColor || 'pine';
    var fmt = (book.format || 'txt').toUpperCase();
    var pct = Math.round((Number(book.overallProgress) || 0) * 100);
    var inner;
    if (book.coverUrl) {
      inner = '<div class="cover-inner cover-' + esc(color) + '">'
        + '<span class="cover-fmt-tag">' + esc(fmt) + '</span>'
        + '<span class="cover-typo-title">' + esc(book.title) + '</span>'
        + '</div>'
        + '<img class="cover-img" loading="lazy" src="' + esc(book.coverUrl) + '" alt="" onerror="this.style.display=\'none\'">';
    } else {
      inner = '<div class="cover-inner cover-' + esc(color) + '">'
        + '<span class="cover-fmt-tag">' + esc(fmt) + '</span>'
        + '<span class="cover-typo-title">' + esc(book.title) + '</span>'
        + '<span class="cover-typo-author">' + esc(book.author || 'Без автора') + '</span>'
        + '</div>';
    }
    var badges = '';
    if (showBadges) {
      if (book.favorite) {
        badges += '<span class="cover-badge-fav"><svg class="icon"><use href="#icon-star-filled"/></svg></span>';
      }
      if (pct > 0 && !book.isMissing) {
        badges += '<span class="cover-badge-pct">' + (pct >= 100 ? '✓' : (pct + '%')) + '</span>';
      } else if (book.isMissing) {
        badges += '<span class="cover-badge-pct" style="background:#8f3a32">!</span>';
      }
    }
    return '<div class="' + cls + '">' + inner + badges + '</div>';
  }

  // ==================== Unified App + Reader Theme (6 themes) ====================

  var THEME_ORDER = ['light', 'paper', 'sepia', 'dark', 'discord', 'amoled'];
  var THEMES = {
    light:   { label: 'Светлая',  dark: false, bar: '#F6F5F1', readerBar: '#F6F5F1' },
    paper:   { label: 'Бумага',   dark: false, bar: '#F0EADB', readerBar: '#F0EADB' },
    sepia:   { label: 'Сепия',    dark: false, bar: '#E6DAC1', readerBar: '#E6DAC1' },
    dark:    { label: 'Ночь',     dark: true,  bar: '#151D18', readerBar: '#151D18' },
    discord: { label: 'Дискорд',  dark: true,  bar: '#1E1F22', readerBar: '#2B2D31' },
    amoled:  { label: 'AMOLED',   dark: true,  bar: '#000000', readerBar: '#000000' }
  };

  function getResolvedAppTheme() {
    var saved = state.settings.appTheme;
    if (saved && THEMES[saved]) return saved;
    var rSaved = state.settings.rTheme;
    if (rSaved && THEMES[rSaved]) return rSaved;
    try {
      if (global.matchMedia && global.matchMedia('(prefers-color-scheme: dark)').matches) {
        return 'dark';
      }
    } catch (e) {}
    return 'light';
  }

  function applyAppTheme() {
    var theme = getResolvedAppTheme();
    var info = THEMES[theme] || THEMES.light;
    var dark = !!info.dark;
    document.documentElement.dataset.theme = theme;
    document.documentElement.dataset.dark = dark ? '1' : '0';
    var rv = $('readerView');
    if (rv) rv.setAttribute('data-rtheme', theme);
    var inReader = !!(global.ListaReader && global.ListaReader.isOpen());
    var barHex = inReader ? info.readerBar : info.bar;
    var meta = $('themeColor');
    if (meta) meta.setAttribute('content', barHex);
    var ico = $('topThemeIcon');
    if (ico) ico.setAttribute('href', dark ? '#icon-sun' : '#icon-moon');
    global.Bridge.applySystemBars(barHex, barHex, dark);
    if (global.ListaReader && global.ListaReader.syncTheme) {
      global.ListaReader.syncTheme(theme);
    }
    syncThemeSwatchDOM(theme);
  }

  function syncThemeSwatchDOM(activeId) {
    var btns = document.querySelectorAll('.theme-swatch[data-rt]');
    for (var i = 0; i < btns.length; i++) {
      var on = btns[i].getAttribute('data-rt') === activeId;
      btns[i].classList.toggle('active', on);
      btns[i].setAttribute('aria-pressed', on ? 'true' : 'false');
    }
  }

  function setAppTheme(themeId) {
    if (!THEMES[themeId]) return;
    var info = THEMES[themeId];
    state.settings.appTheme = themeId;
    state.settings.rTheme = themeId;
    var patch = { appTheme: themeId, rTheme: themeId };
    if (info.dark) {
      state.settings.lastDarkTheme = themeId;
      patch.lastDarkTheme = themeId;
    } else {
      state.settings.lastLightTheme = themeId;
      patch.lastLightTheme = themeId;
    }
    applyAppTheme();
    global.Bridge.call('saveSettings', patch).catch(function () {});
  }

  function toggleAppTheme() {
    var cur = getResolvedAppTheme();
    var isDark = !!(THEMES[cur] && THEMES[cur].dark);
    var next;
    if (isDark) {
      var ll = state.settings.lastLightTheme;
      next = (ll && THEMES[ll] && !THEMES[ll].dark) ? ll : 'light';
    } else {
      var ld = state.settings.lastDarkTheme;
      next = (ld && THEMES[ld] && THEMES[ld].dark) ? ld : 'dark';
    }
    setAppTheme(next);
  }

  function buildThemeSwatchesHtml(activeId) {
    var cur = (activeId && THEMES[activeId]) ? activeId : getResolvedAppTheme();
    var html = '<div class="theme-swatches">';
    for (var i = 0; i < THEME_ORDER.length; i++) {
      var id = THEME_ORDER[i];
      var on = (cur === id);
      html += '<button class="theme-swatch sw-' + id + (on ? ' active' : '') + '" data-rt="' + id + '" type="button" aria-pressed="' + (on ? 'true' : 'false') + '">'
        + '<span class="sw-check" aria-hidden="true"><svg class="icon"><use href="#icon-check"/></svg></span>'
        + '<span class="sw-aa">Аа</span>'
        + '<span class="sw-bar" aria-hidden="true"></span>'
        + '<span>' + esc(THEMES[id].label) + '</span>'
        + '</button>';
    }
    html += '</div>';
    return html;
  }

  // ==================== Bottom Sheet Manager ====================

  function openSheet(title, html, onBind, onClose) {
    $('sheetTitle').textContent = title || '';
    var body = $('sheetBody');
    body.innerHTML = html;
    body.scrollTop = 0;
    $('sheetBackdrop').hidden = false;
    sheetOpen = true;
    sheetOnClose = onClose || null;
    if (typeof onBind === 'function') onBind(body);
  }

  function closeSheet() {
    if (!sheetOpen) return;
    $('sheetBackdrop').hidden = true;
    var body = $('sheetBody');
    body.classList.remove('is-scan-sheet');
    if (body.parentElement) body.parentElement.classList.remove('is-tall');
    body.innerHTML = '';
    sheetOpen = false;
    var cb = sheetOnClose;
    sheetOnClose = null;
    if (typeof cb === 'function') cb();
  }

  // ==================== Navigation ====================

  function closeAndResetSearch(shouldRerender) {
    var hadQuery = !!state.searchQuery;
    state.searchOpen = false;
    state.searchQuery = '';
    var bar = $('libSearchBar');
    var inp = $('libSearchInput');
    var clr = $('libSearchClear');
    if (bar) bar.hidden = true;
    if (inp) {
      inp.value = '';
      try { inp.blur(); } catch (e) {}
    }
    if (clr) clr.hidden = true;
    if (shouldRerender && hadQuery && state.tab === 'books') {
      renderBooks();
    }
  }

  function getSelectedBookIds() {
    var out = [];
    for (var i = 0; i < state.books.length; i++) {
      var id = state.books[i].id;
      if (state.selectedIds[id]) out.push(id);
    }
    return out;
  }

  function syncBatchBar() {
    var bar = $('batchActionBar');
    var shell = $('shellView');
    if (!bar || !shell) return;
    var active = !!(state.selectMode && state.tab === 'books' && state.books.length > 0);
    bar.hidden = !active;
    shell.classList.toggle('selecting-books', active);
    if (!active) return;
    var cnt = getSelectedBookIds().length;
    var numEl = $('batchCountNum');
    if (numEl) numEl.textContent = String(cnt);
    var shBtn = $('batchShelfBtn');
    var dlBtn = $('batchDelBtn');
    if (shBtn) shBtn.disabled = cnt === 0;
    if (dlBtn) dlBtn.disabled = cnt === 0;
  }

  function exitSelectMode(shouldRerender) {
    var wasActive = state.selectMode;
    state.selectMode = false;
    state.selectedIds = {};
    syncBatchBar();
    if (shouldRerender && wasActive && state.tab === 'books') {
      renderBooks();
    }
  }

  function enterSelectMode(initialBookId) {
    if (!state.books.length) return;
    state.selectMode = true;
    state.selectedIds = {};
    if (initialBookId) state.selectedIds[initialBookId] = true;
    renderBooks();
    syncBatchBar();
  }

  function toggleBookSelected(bookId) {
    if (!bookId) return;
    if (state.selectedIds[bookId]) delete state.selectedIds[bookId];
    else state.selectedIds[bookId] = true;
    renderBooks();
    syncBatchBar();
  }

  function setTab(tabName) {
    var prevTab = state.tab;
    state.tab = tabName;
    var tabs = ['books', 'shelves', 'quotes', 'stats', 'more'];
    for (var i = 0; i < tabs.length; i++) {
      var t = tabs[i];
      var pane = $('tab' + t.charAt(0).toUpperCase() + t.slice(1));
      if (pane) pane.hidden = (t !== tabName);
    }
    var navBtns = document.querySelectorAll('.bottom-nav .nav-item');
    for (var j = 0; j < navBtns.length; j++) {
      navBtns[j].classList.toggle('active', navBtns[j].getAttribute('data-tab') === tabName);
    }
    $('topSearchToggle').hidden = (tabName !== 'books');
    // Leaving Books clears active search bar & filter ("нет поиска — нет фильтра") and exits multi-select
    if (tabName !== 'books') {
      if (state.searchOpen || state.searchQuery) closeAndResetSearch(false);
      if (state.selectMode) exitSelectMode(false);
    } else if (prevTab !== 'books' && !state.searchOpen && state.searchQuery) {
      closeAndResetSearch(false);
    }
    syncBatchBar();
    $('shellMain').scrollTop = 0;

    if (tabName === 'books') renderBooks();
    else if (tabName === 'shelves') renderShelves();
    else if (tabName === 'quotes') loadAndRenderQuotes();
    else if (tabName === 'stats') loadAndRenderStats();
    else if (tabName === 'more') renderMore();
  }

  // ==================== Add Menu Sheet ====================

  function openAddMenu() {
    var html = '<div class="sheet-actions-col">'
      + '<button class="action-list-btn" id="actPickFiles" type="button">'
      +   '<svg class="icon"><use href="#icon-plus"/></svg>'
      +   '<div><div>Выбрать файлы</div><div style="font-size:11.5px;color:var(--muted);font-weight:400">FB2, EPUB, PDF, DOCX, TXT, RTF, CBZ, XLSX…</div></div>'
      + '</button>'
      + '<button class="action-list-btn" id="actPickFolder" type="button">'
      +   '<svg class="icon"><use href="#icon-folder-scan"/></svg>'
      +   '<div><div>Сканировать папку</div><div style="font-size:11.5px;color:var(--muted);font-weight:400">Поиск с фильтром форматов и мини-превью книг</div></div>'
      + '</button>'
      + '<button class="action-list-btn" id="actImportBackup" type="button">'
      +   '<svg class="icon"><use href="#icon-upload"/></svg>'
      +   '<div><div>Импорт резервной копии</div><div style="font-size:11.5px;color:var(--muted);font-weight:400">ZIP или JSON (включая копию из веб-Листы)</div></div>'
      + '</button>'
      + '<button class="action-list-btn" id="actAddSample" type="button">'
      +   '<svg class="icon"><use href="#icon-spark"/></svg>'
      +   '<div><div>Добавить книгу-знакомство</div><div style="font-size:11.5px;color:var(--muted);font-weight:400">Гид по жестам и рассказы А. П. Чехова (FB2)</div></div>'
      + '</button>'
      + '</div>';
    openSheet('Добавить в библиотеку', html, function (body) {
      body.querySelector('#actPickFiles').onclick = function () { closeSheet(); global.Bridge.pickFiles(''); };
      body.querySelector('#actPickFolder').onclick = function () { closeSheet(); global.Bridge.pickFolder(); };
      body.querySelector('#actImportBackup').onclick = function () { closeSheet(); global.Bridge.importBackup(); };
      body.querySelector('#actAddSample').onclick = function () { closeSheet(); openSampleBook(); };
    });
  }

  function openSampleBook() {
    global.Bridge.call('ensureSampleBook').then(function (book) {
      return global.Bridge.call('listBooks').then(function (books) {
        state.books = books || [];
        renderBooks();
        if (book && book.id) launchReader(book.id);
      });
    }).catch(function (e) { showToast(e.message); });
  }

  // ==================== TAB 1: BOOKS / WELCOME ====================

  function getFilteredSortedBooks() {
    var list = state.books.slice();
    if (state.extraFilter) {
      var ef = state.extraFilter;
      list = list.filter(function (b) {
        if (ef.type === 'collection') return (b.collectionIds || []).indexOf(ef.value) >= 0;
        if (ef.type === 'author') return (b.author || 'Автор не указан') === ef.value;
        if (ef.type === 'series') return (b.series || '') === ef.value;
        if (ef.type === 'format') return (b.format || '').toLowerCase() === ef.value;
        if (ef.type === 'folder') return (b.sourceFolder || 'Другие') === ef.value;
        return true;
      });
    }
    if (state.statusFilter === 'reading') list = list.filter(function (b) { return b.status === 'reading'; });
    else if (state.statusFilter === 'planned') list = list.filter(function (b) { return b.status === 'planned' || b.status === 'unread'; });
    else if (state.statusFilter === 'finished') list = list.filter(function (b) { return b.status === 'finished'; });
    else if (state.statusFilter === 'favorite') list = list.filter(function (b) { return !!b.favorite; });

    var q = state.searchQuery.trim().toLowerCase();
    if (q) {
      list = list.filter(function (b) {
        return (b.title || '').toLowerCase().indexOf(q) >= 0
          || (b.author || '').toLowerCase().indexOf(q) >= 0
          || (b.series || '').toLowerCase().indexOf(q) >= 0
          || (b.genresText || '').toLowerCase().indexOf(q) >= 0
          || (b.format || '').toLowerCase().indexOf(q) >= 0;
      });
    }

    var sortBy = state.sortBy;
    list.sort(function (a, b) {
      if (sortBy === 'added') return (b.addedAt || 0) - (a.addedAt || 0);
      if (sortBy === 'title') return (a.title || '').localeCompare(b.title || '', 'ru');
      if (sortBy === 'author') {
        var ac = (a.author || 'яяя').localeCompare(b.author || 'яяя', 'ru');
        return ac !== 0 ? ac : (a.title || '').localeCompare(b.title || '', 'ru');
      }
      if (sortBy === 'series') {
        var sa = a.series || 'яяя', sb = b.series || 'яяя';
        var sc = sa.localeCompare(sb, 'ru');
        if (sc !== 0) return sc;
        if ((a.seriesIndex || 0) !== (b.seriesIndex || 0)) return (a.seriesIndex || 0) - (b.seriesIndex || 0);
        return (a.title || '').localeCompare(b.title || '', 'ru');
      }
      if (sortBy === 'progress') return (b.overallProgress || 0) - (a.overallProgress || 0);
      // recent
      var ta = a.lastOpenedAt > 0 ? a.lastOpenedAt : a.addedAt;
      var tb = b.lastOpenedAt > 0 ? b.lastOpenedAt : b.addedAt;
      return (tb || 0) - (ta || 0);
    });
    return list;
  }

  function renderBooks() {
    var root = $('tabBooks');
    if (!state.books.length) {
      if (state.selectMode) {
        state.selectMode = false;
        state.selectedIds = {};
      }
      syncBatchBar();
      root.innerHTML = '<div class="welcome-wrap">'
        + '<div class="paper-art" aria-hidden="true">'
        +   '<span class="paper paper-back"></span>'
        +   '<span class="paper paper-front"><span class="paper-landscape"></span><i></i><i></i><i></i><span class="paper-label">ЕЩЁ ОДНА СТРАНИЦА</span></span>'
        +   '<span class="art-spark">✳</span>'
        + '</div>'
        + '<p class="eyebrow">ПРОСТО ВЫ И ВАШИ КНИГИ</p>'
        + '<h1 class="welcome-title">Листайте.<br><span>Как вам удобно.</span></h1>'
        + '<p class="welcome-intro">Любимые страницы — всегда под рукой.<br>Откройте книгу или просканируйте папку на телефоне.</p>'
        + '<div class="welcome-btns">'
        +   '<button id="wAddFiles" class="btn btn-primary btn-block" type="button"><svg class="icon"><use href="#icon-plus"/></svg>Добавить книги</button>'
        +   '<div class="welcome-row-2">'
        +     '<button id="wScanFolder" class="btn btn-secondary" type="button">Найти в папке</button>'
        +     '<button id="wImportBackup" class="btn btn-secondary" type="button">Импорт копии</button>'
        +   '</div>'
        + '</div>'
        + '<button id="wOpenSample" class="sample-link-btn" type="button">Открыть книгу-знакомство →</button>'
        + '<div class="formats-row"><span>FB2</span><span>FB2.ZIP</span><span>EPUB</span><span>PDF</span><span>DOCX</span><span>RTF</span><span>TXT</span><span>MD</span><span>CBZ</span><span>XLSX</span><span>HTML</span></div>'
        + '<p class="privacy-note"><svg class="icon"><use href="#icon-lock"/></svg>100% офлайн · файлы остаются на вашем устройстве</p>'
        + '</div>';
      $('wAddFiles').onclick = function () { global.Bridge.pickFiles(''); };
      $('wScanFolder').onclick = function () { global.Bridge.pickFolder(); };
      $('wImportBackup').onclick = function () { global.Bridge.importBackup(); };
      $('wOpenSample').onclick = openSampleBook;
      return;
    }

    var html = '';

    // Extra shelf/author/series filter banner
    if (state.extraFilter) {
      html += '<div class="active-filter-banner">'
        + '<span>' + esc(state.extraFilter.label) + '</span>'
        + '<button id="clearExtraFilter" class="mini-pill-btn" type="button">Сбросить</button>'
        + '</div>';
    }

    // "Продолжить чтение" hero card (shown on main unfiltered 'all' tab)
    var heroBook = null;
    if (!state.extraFilter && state.statusFilter === 'all' && !state.searchQuery.trim()) {
      var opened = state.books.filter(function (b) { return b.lastOpenedAt > 0 && !b.isMissing && b.status !== 'finished'; });
      opened.sort(function (a, b) { return b.lastOpenedAt - a.lastOpenedAt; });
      if (opened.length) heroBook = opened[0];
    }
    if (heroBook) {
      var hPct = Math.round((Number(heroBook.overallProgress) || 0) * 100);
      var rem = estimateRemainingText(heroBook);
      html += '<div class="hero-card" data-open-book="' + esc(heroBook.id) + '" role="button" tabindex="0">'
        + coverHtml(heroBook, 'md', false)
        + '<div class="hero-info">'
        +   '<div>'
        +     '<div class="hero-kicker">Продолжить чтение</div>'
        +     '<h2 class="hero-title">' + esc(heroBook.title) + '</h2>'
        +     '<div class="hero-author">' + esc(heroBook.author || heroBook.format.toUpperCase()) + '</div>'
        +   '</div>'
        +   '<div class="hero-foot">'
        +     '<div class="hero-meta-row"><strong>' + hPct + '%</strong><span>' + esc(rem || ((heroBook.currentUnit + 1) + ' / ' + (heroBook.totalUnits || 1))) + '</span></div>'
        +     '<div class="progress-track"><div class="progress-fill" style="width:' + hPct + '%"></div></div>'
        +     '<div class="hero-resume-row">'
        +       '<span class="hero-cta"><svg class="icon"><use href="#icon-play"/></svg>Читать дальше</span>'
        +       '<button class="icon-btn sm" data-book-menu="' + esc(heroBook.id) + '" type="button" aria-label="О книге"><svg class="icon"><use href="#icon-dots"/></svg></button>'
        +     '</div>'
        +   '</div>'
        + '</div>'
        + '</div>';
    }

    // Status filter chips
    var cntAll = state.books.length;
    var cntReading = state.books.filter(function (b) { return b.status === 'reading'; }).length;
    var cntPlanned = state.books.filter(function (b) { return b.status === 'planned' || b.status === 'unread'; }).length;
    var cntFinished = state.books.filter(function (b) { return b.status === 'finished'; }).length;
    var cntFav = state.books.filter(function (b) { return !!b.favorite; }).length;

    var chips = [
      { id: 'all', label: 'Все', cnt: cntAll },
      { id: 'reading', label: 'Читаю', cnt: cntReading },
      { id: 'planned', label: 'В планах', cnt: cntPlanned },
      { id: 'finished', label: 'Прочитано', cnt: cntFinished },
      { id: 'favorite', label: 'Избранное', cnt: cntFav }
    ];
    html += '<div class="chips-scroll">';
    for (var i = 0; i < chips.length; i++) {
      var ch = chips[i];
      html += '<button class="chip' + (state.statusFilter === ch.id ? ' active' : '') + '" data-status-chip="' + ch.id + '" type="button">'
        + esc(ch.label) + '<span class="chip-count">' + ch.cnt + '</span></button>';
    }
    html += '</div>';

    var visible = getFilteredSortedBooks();
    var sortLbl = SORT_OPTIONS.filter(function (s) { return s.id === state.sortBy; })[0];
    var selActive = !!state.selectMode;
    var selCount = selActive ? getSelectedBookIds().length : 0;
    var allVisSelected = selActive && visible.length > 0 && visible.every(function (vb) { return !!state.selectedIds[vb.id]; });

    if (selActive) {
      html += '<div class="select-subbar">'
        + '<span class="select-subbar-lbl">Выбрано: ' + selCount + ' из ' + visible.length + '</span>'
        + '<div class="lib-subbar-btns">'
        +   '<button id="btnSelectAllToggle" class="mini-pill-btn" type="button">' + (allVisSelected ? 'Снять все' : 'Выбрать все') + '</button>'
        +   '<button id="btnSelectExit" class="mini-pill-btn" type="button">Готово</button>'
        + '</div>'
        + '</div>';
    } else {
      html += '<div class="lib-subbar">'
        + '<span class="lib-count-label">' + esc(pluralRu(visible.length, 'книга', 'книги', 'книг')) + '</span>'
        + '<div class="lib-subbar-btns">'
        +   '<button id="btnSelectMode" class="mini-pill-btn" type="button" title="Выбрать несколько книг"><svg class="icon"><use href="#icon-select"/></svg>Выбрать</button>'
        +   '<button id="btnSortPicker" class="mini-pill-btn" type="button"><svg class="icon"><use href="#icon-sort"/></svg>' + esc(sortLbl ? sortLbl.label.split(' ')[0] : 'Сорт.') + '</button>'
        +   '<button id="btnViewToggle" class="mini-pill-btn icon-only" type="button" aria-label="Сменить вид">'
        +     '<svg class="icon"><use href="#icon-' + (state.viewMode === 'grid' ? 'list' : 'grid') + '"/></svg>'
        +   '</button>'
        + '</div>'
        + '</div>';
    }

    if (!visible.length) {
      html += '<div class="empty-state"><svg class="icon"><use href="#icon-search"/></svg><p>В этом фильтре пока нет книг.</p></div>';
    } else if (state.viewMode === 'grid') {
      html += '<div class="books-grid">';
      for (var g = 0; g < visible.length; g++) {
        var b = visible[g];
        var pct = Math.round((Number(b.overallProgress) || 0) * 100);
        var isSelG = selActive && !!state.selectedIds[b.id];
        html += '<div class="book-grid-card' + (b.isMissing ? ' is-missing' : '') + (isSelG ? ' is-selected' : '') + '">'
          + (selActive
              ? '<span class="select-check" aria-hidden="true"><svg class="icon"><use href="#icon-check"/></svg></span>'
              : '<button class="book-grid-more" data-book-menu="' + esc(b.id) + '" type="button" aria-label="Меню книги"><svg class="icon"><use href="#icon-dots"/></svg></button>')
          + '<button class="book-grid-tap" data-open-book="' + esc(b.id) + '" type="button">'
          +   coverHtml(b, '', true)
          +   '<div class="book-grid-title">' + esc(b.title) + '</div>'
          +   '<div class="book-grid-author">' + esc(b.author || b.format.toUpperCase()) + '</div>'
          +   (pct > 0 ? '<div class="book-grid-prog"><i style="width:' + pct + '%"></i></div>' : '')
          + '</button>'
          + '</div>';
      }
      html += '</div>';
    } else {
      html += '<div class="books-list">';
      for (var l = 0; l < visible.length; l++) {
        var bl = visible[l];
        var pctL = Math.round((Number(bl.overallProgress) || 0) * 100);
        var remL = estimateRemainingText(bl);
        var isSelL = selActive && !!state.selectedIds[bl.id];
        html += '<div class="book-list-card' + (isSelL ? ' is-selected' : '') + '">'
          + '<button class="book-list-main" data-open-book="' + esc(bl.id) + '" type="button">'
          +   (selActive ? '<span class="select-check" aria-hidden="true"><svg class="icon"><use href="#icon-check"/></svg></span>' : '')
          +   coverHtml(bl, 'sm', false)
          +   '<div class="book-list-meta">'
          +     '<div class="book-list-title">' + esc(bl.title) + '</div>'
          +     (bl.author ? '<div class="book-list-author">' + esc(bl.author) + '</div>' : '')
          +     (bl.series ? '<div class="book-list-series">' + esc(bl.series) + (bl.seriesIndex ? ' #' + formatSeriesIdx(bl.seriesIndex) : '') + '</div>' : '')
          +     '<div class="book-list-tags">'
          +       '<span class="tag-badge">' + esc(bl.format.toUpperCase()) + '</span>'
          +       (bl.isMissing
                    ? '<span class="tag-badge danger">Файл не найден</span>'
                    : '<span class="book-list-sub">' + (pctL > 0 ? (pctL + '%' + (remL ? ' · ' + esc(remL) : '')) : formatBytes(bl.fileSize)) + '</span>')
          +     '</div>'
          +     (pctL > 0 && !bl.isMissing ? '<div class="book-list-prog"><i style="width:' + pctL + '%"></i></div>' : '')
          +   '</div>'
          + '</button>'
          + (selActive ? '' : '<button class="icon-btn sm" data-book-menu="' + esc(bl.id) + '" type="button" aria-label="О книге"><svg class="icon"><use href="#icon-dots"/></svg></button>')
          + '</div>';
      }
      html += '</div>';
    }

    root.innerHTML = html;
    syncBatchBar();

    // Bind events
    var clearBtn = $('clearExtraFilter');
    if (clearBtn) clearBtn.onclick = function () { state.extraFilter = null; renderBooks(); };

    var chipEls = root.querySelectorAll('[data-status-chip]');
    for (var ci = 0; ci < chipEls.length; ci++) {
      chipEls[ci].onclick = function () {
        state.statusFilter = this.getAttribute('data-status-chip');
        renderBooks();
      };
    }

    var selModeBtn = $('btnSelectMode');
    if (selModeBtn) selModeBtn.onclick = function () { enterSelectMode(''); };

    var selAllBtn = $('btnSelectAllToggle');
    if (selAllBtn) {
      selAllBtn.onclick = function () {
        if (allVisSelected) {
          for (var vi = 0; vi < visible.length; vi++) delete state.selectedIds[visible[vi].id];
        } else {
          for (var vj = 0; vj < visible.length; vj++) state.selectedIds[visible[vj].id] = true;
        }
        renderBooks();
      };
    }

    var selExitBtn = $('btnSelectExit');
    if (selExitBtn) selExitBtn.onclick = function () { exitSelectMode(true); };

    var sortBtn = $('btnSortPicker');
    if (sortBtn) sortBtn.onclick = openSortSheet;

    var viewBtn = $('btnViewToggle');
    if (viewBtn) viewBtn.onclick = function () {
      state.viewMode = state.viewMode === 'grid' ? 'list' : 'grid';
      state.settings.viewMode = state.viewMode;
      global.Bridge.call('saveSettings', { viewMode: state.viewMode }).catch(function () {});
      renderBooks();
    };

    var menuBtns = root.querySelectorAll('[data-book-menu]');
    for (var mi = 0; mi < menuBtns.length; mi++) {
      menuBtns[mi].onclick = function (e) {
        e.stopPropagation();
        openBookDetailSheet(this.getAttribute('data-book-menu'));
      };
    }

    var openBtns = root.querySelectorAll('[data-open-book]');
    for (var oi = 0; oi < openBtns.length; oi++) {
      (function (el) {
        var lpTimer = null;
        var lpTriggered = false;
        var lpX = 0, lpY = 0;
        var isCardItem = !el.classList.contains('hero-card');

        if (isCardItem) {
          el.addEventListener('touchstart', function (ev) {
            if (state.selectMode || !ev.touches || ev.touches.length !== 1) return;
            lpTriggered = false;
            lpX = ev.touches[0].clientX;
            lpY = ev.touches[0].clientY;
            clearTimeout(lpTimer);
            var id = el.getAttribute('data-open-book');
            lpTimer = setTimeout(function () {
              lpTriggered = true;
              global.Bridge.haptic('medium');
              enterSelectMode(id);
            }, 460);
          }, { passive: true });
          el.addEventListener('touchmove', function (ev) {
            if (!lpTimer || !ev.touches || !ev.touches[0]) return;
            if (Math.abs(ev.touches[0].clientX - lpX) > 10 || Math.abs(ev.touches[0].clientY - lpY) > 10) {
              clearTimeout(lpTimer); lpTimer = null;
            }
          }, { passive: true });
          el.addEventListener('touchend', function () { clearTimeout(lpTimer); lpTimer = null; }, { passive: true });
          el.addEventListener('touchcancel', function () { clearTimeout(lpTimer); lpTimer = null; }, { passive: true });
        }

        el.onclick = function () {
          if (lpTriggered) { lpTriggered = false; return; }
          var id = this.getAttribute('data-open-book');
          if (state.selectMode) {
            toggleBookSelected(id);
            return;
          }
          var bk = findBook(id);
          if (bk && bk.isMissing) {
            openBookDetailSheet(id);
          } else {
            launchReader(id);
          }
        };
      })(openBtns[oi]);
    }
  }

  function openBatchShelfSheet() {
    var ids = getSelectedBookIds();
    if (!ids.length) { showToast('Сначала выберите книги'); return; }
    var applyMode = 'add'; // 'add' | 'move'
    var activeColId = (state.extraFilter && state.extraFilter.type === 'collection') ? state.extraFilter.value : '';

    function renderShelfPicker() {
      var html = '<p style="font-size:13px;color:var(--muted);margin:0 0 10px">Выбрано: <strong style="color:var(--ink)">' + esc(pluralRu(ids.length, 'книга', 'книги', 'книг')) + '</strong></p>'
        + '<div class="seg-tabs cols-2" style="margin-bottom:10px">'
        +   '<button class="seg-tab' + (applyMode === 'add' ? ' active' : '') + '" data-bm-mode="add" type="button">Добавить в полку</button>'
        +   '<button class="seg-tab' + (applyMode === 'move' ? ' active' : '') + '" data-bm-mode="move" type="button">Переместить</button>'
        + '</div>'
        + '<p style="font-size:11.5px;color:var(--muted);margin:-4px 0 10px">'
        +   (applyMode === 'move' ? 'Уберёт выбранные книги с других полок и поместит только в выбранную.' : 'Добавит выбранные книги на полку, сохранив остальные полки.')
        + '</p>'
        + '<div class="sheet-actions-col">';

      for (var i = 0; i < state.collections.length; i++) {
        var c = state.collections[i];
        html += '<button class="action-list-btn" data-batch-col="' + esc(c.id) + '" type="button">'
          + '<svg class="icon"><use href="#icon-shelves"/></svg>'
          + '<div style="flex:1;text-align:left"><div>' + esc(c.name) + '</div>'
          + '<div style="font-size:11.5px;color:var(--muted);font-weight:400">' + esc(pluralRu(c.bookCount || 0, 'книга', 'книги', 'книг')) + '</div></div>'
          + '</button>';
      }
      if (!state.collections.length) {
        html += '<div class="empty-state" style="padding:18px 8px"><p>Полок пока нет — создайте новую ниже.</p></div>';
      }
      if (activeColId) {
        html += '<button class="action-list-btn" id="btnBatchRemoveCurCol" type="button" style="color:var(--danger)">'
          + '<svg class="icon"><use href="#icon-close"/></svg>Убрать с текущей полки</button>';
      }
      html += '</div>'
        + '<div style="display:flex;margin-top:12px">'
        +   '<input id="batchNewColName" class="text-input" type="text" placeholder="Новая полка / папка…">'
        +   '<button id="batchNewColGo" class="btn btn-secondary" style="margin-left:8px;flex-shrink:0" type="button">+ Создать</button>'
        + '</div>';

      openSheet('Полка для выбранных книг', html, function (body) {
        var mBtns = body.querySelectorAll('[data-bm-mode]');
        for (var m = 0; m < mBtns.length; m++) {
          mBtns[m].onclick = function () {
            applyMode = this.getAttribute('data-bm-mode');
            renderShelfPicker();
          };
        }
        var cBtns = body.querySelectorAll('[data-batch-col]');
        for (var k = 0; k < cBtns.length; k++) {
          cBtns[k].onclick = function () {
            var cid = this.getAttribute('data-batch-col');
            var colObj = state.collections.filter(function (x) { return x.id === cid; })[0];
            global.Bridge.call('batchUpdateCollections', { bookIds: ids, collectionId: cid, mode: applyMode }).then(function (res) {
              if (res && res.books) state.books = res.books;
              if (res && res.collections) state.collections = res.collections;
              closeSheet();
              exitSelectMode(true);
              showToast((applyMode === 'move' ? 'Перемещено' : 'Добавлено') + ' в «' + (colObj ? colObj.name : 'полку') + '»: ' + ids.length);
            }).catch(function (e) { showToast(e.message || 'Ошибка'); });
          };
        }
        var remBtn = body.querySelector('#btnBatchRemoveCurCol');
        if (remBtn) {
          remBtn.onclick = function () {
            global.Bridge.call('batchUpdateCollections', { bookIds: ids, collectionId: activeColId, mode: 'remove' }).then(function (res) {
              if (res && res.books) state.books = res.books;
              if (res && res.collections) state.collections = res.collections;
              closeSheet();
              exitSelectMode(true);
              showToast('Убрано с полки: ' + ids.length);
            }).catch(function (e) { showToast(e.message || 'Ошибка'); });
          };
        }
        var addGo = body.querySelector('#batchNewColGo');
        var addIn = body.querySelector('#batchNewColName');
        if (addGo && addIn) {
          addGo.onclick = function () {
            var nm = (addIn.value || '').trim();
            if (!nm) { showToast('Введите название полки'); return; }
            global.Bridge.call('createCollection', { name: nm, color: 'sage' }).then(function (newCol) {
              if (newCol) state.collections.push(newCol);
              return global.Bridge.call('batchUpdateCollections', { bookIds: ids, collectionId: newCol.id, mode: applyMode }).then(function (res) {
                if (res && res.books) state.books = res.books;
                if (res && res.collections) state.collections = res.collections;
                closeSheet();
                exitSelectMode(true);
                showToast('Создана полка «' + nm + '» (' + ids.length + ')');
              });
            }).catch(function (e) { showToast(e.message || 'Не удалось создать полку'); });
          };
        }
      });
    }
    renderShelfPicker();
  }

  function openBatchDeleteSheet() {
    var ids = getSelectedBookIds();
    if (!ids.length) { showToast('Сначала выберите книги'); return; }
    var label = pluralRu(ids.length, 'книгу', 'книги', 'книг');
    var html = '<div class="danger-box">'
      + '<strong>Удалить ' + esc(label) + '?</strong><br>'
      + 'Из библиотеки Листы будут удалены выбранные книги, их локальные копии, обложки, закладки и цитаты. Оригинальные файлы в памяти телефона останутся на месте.'
      + '</div>'
      + '<div class="sheet-actions-col">'
      +   '<button id="confirmBatchDel" class="btn btn-danger-solid btn-block" type="button">Удалить (' + ids.length + ')</button>'
      +   '<button id="cancelBatchDel" class="btn btn-secondary btn-block" type="button">Отмена</button>'
      + '</div>';
    openSheet('Удаление книг', html, function (body) {
      body.querySelector('#cancelBatchDel').onclick = closeSheet;
      body.querySelector('#confirmBatchDel').onclick = function () {
        global.Bridge.call('batchDeleteBooks', { bookIds: ids }).then(function (res) {
          var delMap = {};
          for (var i = 0; i < ids.length; i++) delMap[ids[i]] = true;
          state.books = state.books.filter(function (b) { return !delMap[b.id]; });
          if (res && res.storageBytes !== undefined) state.storageBytes = Number(res.storageBytes) || 0;
          if (res && res.collections) state.collections = res.collections;
          if (res && res.stats) state.stats = res.stats;
          closeSheet();
          exitSelectMode(true);
          showToast('Удалено книг: ' + ids.length);
        }).catch(function (e) { showToast(e.message || 'Не удалось удалить'); });
      };
    });
  }

  function formatSeriesIdx(v) {
    var n = Number(v) || 0;
    return n % 1 === 0 ? String(Math.round(n)) : String(n);
  }

  function findBook(id) {
    for (var i = 0; i < state.books.length; i++) {
      if (state.books[i].id === id) return state.books[i];
    }
    return null;
  }

  function openSortSheet() {
    var html = '<div class="sheet-actions-col">';
    for (var i = 0; i < SORT_OPTIONS.length; i++) {
      var o = SORT_OPTIONS[i];
      var active = state.sortBy === o.id;
      html += '<button class="action-list-btn' + (active ? ' active-opt' : '') + '" data-sort-id="' + o.id + '" type="button">'
        + '<svg class="icon"><use href="#icon-' + (active ? 'check' : 'sort') + '"/></svg>'
        + esc(o.label) + '</button>';
    }
    html += '</div>';
    openSheet('Сортировка библиотеки', html, function (body) {
      var btns = body.querySelectorAll('[data-sort-id]');
      for (var j = 0; j < btns.length; j++) {
        btns[j].onclick = function () {
          state.sortBy = this.getAttribute('data-sort-id');
          state.settings.sortBy = state.sortBy;
          global.Bridge.call('saveSettings', { sortBy: state.sortBy }).catch(function () {});
          closeSheet();
          renderBooks();
        };
      }
    });
  }

  // ==================== BOOK DETAIL / EDIT / COLLECTIONS SHEET ====================

  function openBookDetailSheet(bookId) {
    var b = findBook(bookId);
    if (!b) return;
    var pct = Math.round((Number(b.overallProgress) || 0) * 100);
    var starsHtml = '<div class="detail-stars">';
    for (var s = 1; s <= 5; s++) {
      var lit = (b.rating || 0) >= s;
      starsHtml += '<button class="star-btn' + (lit ? ' lit' : '') + '" data-rate="' + s + '" type="button" aria-label="Оценка ' + s + '">'
        + '<svg class="icon"><use href="#icon-' + (lit ? 'star-filled' : 'star') + '"/></svg></button>';
    }
    starsHtml += '</div>';

    var genresHtml = '';
    if (b.genres && b.genres.length) {
      genresHtml = '<div class="book-list-tags" style="margin-top:8px">';
      for (var g = 0; g < b.genres.length; g++) {
        genresHtml += '<span class="tag-badge accent">' + esc(b.genres[g]) + '</span>';
      }
      genresHtml += '</div>';
    }

    var modeText = b.storageMode === 'copy' ? 'Копия в приложении' : 'Ссылка на файл (SAF)';
    var html = '<div class="detail-top">'
      + coverHtml(b, 'lg', false)
      + '<div class="detail-info">'
      +   '<h3 class="detail-title">' + esc(b.title) + '</h3>'
      +   '<div class="detail-author">' + esc(b.author || 'Автор не указан') + '</div>'
      +   (b.series ? '<div class="detail-series">' + esc(b.series) + (b.seriesIndex ? ' · книга №' + formatSeriesIdx(b.seriesIndex) : '') + '</div>' : '')
      +   '<div class="book-list-tags"><span class="tag-badge">' + esc(b.format.toUpperCase()) + '</span><span class="book-list-sub">' + formatBytes(b.fileSize) + '</span></div>'
      +   starsHtml
      + '</div>'
      + '</div>'
      + (b.isMissing
          ? '<div class="card" style="background:var(--danger-bg);border-color:transparent;color:var(--danger);font-size:13px">'
            + '<strong>Исходный файл недоступен</strong><br>Возможно, файл переместили или удалили. Выберите его заново — прогресс, закладки и цитаты сохранятся.'
            + '<button id="bdRelink" class="btn btn-primary btn-block" style="margin-top:10px" type="button">Выбрать файл заново</button></div>'
          : '<div class="sheet-actions-row" style="margin-top:0;margin-bottom:12px">'
            + '<button id="bdRead" class="btn btn-primary" type="button"><svg class="icon"><use href="#icon-book"/></svg>' + (pct > 0 ? 'Читать (' + pct + '%)' : 'Открыть') + '</button>'
            + '<button id="bdFav" class="btn btn-secondary" type="button"><svg class="icon"><use href="#icon-' + (b.favorite ? 'star-filled' : 'star') + '"/></svg>' + (b.favorite ? 'В избранном' : 'В избранное') + '</button>'
            + '</div>')
      + '<div class="seg-tabs cols-4" style="grid-template-columns:repeat(4,minmax(0,1fr))">'
      +   statusTabBtn(b.status, 'unread', 'Новая')
      +   statusTabBtn(b.status, 'reading', 'Читаю')
      +   statusTabBtn(b.status, 'planned', 'В планах')
      +   statusTabBtn(b.status, 'finished', 'Готово')
      + '</div>'
      + genresHtml
      + (b.description ? '<div class="detail-desc">' + esc(b.description) + '</div>' : '')
      + '<div class="detail-meta-grid">'
      +   '<div class="detail-meta-cell"><span>Хранение</span><strong>' + esc(modeText) + '</strong></div>'
      +   '<div class="detail-meta-cell"><span>Время чтения</span><strong>' + esc(formatDuration(b.totalReadSec)) + '</strong></div>'
      +   '<div class="detail-meta-cell"><span>Разделов / стр.</span><strong>' + esc(String(b.totalUnits || 1)) + '</strong></div>'
      +   '<div class="detail-meta-cell"><span>Добавлена</span><strong>' + esc(formatDate(b.addedAt)) + '</strong></div>'
      +   (b.publisher ? '<div class="detail-meta-cell"><span>Издательство</span><strong>' + esc(b.publisher) + '</strong></div>' : '')
      +   (b.pubYear ? '<div class="detail-meta-cell"><span>Год</span><strong>' + esc(b.pubYear) + '</strong></div>' : '')
      + '</div>'
      + '<div class="sheet-actions-col" style="margin-top:6px">'
      +   '<button id="bdShelves" class="action-list-btn" type="button"><svg class="icon"><use href="#icon-shelves"/></svg>Полки (' + (b.collectionIds ? b.collectionIds.length : 0) + ')</button>'
      +   '<button id="bdEdit" class="action-list-btn" type="button"><svg class="icon"><use href="#icon-edit"/></svg>Редактировать название и автора</button>'
      +   (!b.isMissing ? '<button id="bdRelinkAlt" class="action-list-btn" type="button"><svg class="icon"><use href="#icon-upload"/></svg>Заменить / перепривязать файл</button>' : '')
      +   '<button id="bdDelete" class="action-list-btn danger-opt" type="button"><svg class="icon"><use href="#icon-trash"/></svg>Удалить из библиотеки</button>'
      + '</div>'
      + ((b.format || '').toLowerCase() === 'pdf'
          ? '<div class="settings-heading" style="margin-top:10px">Текст PDF</div>'
            + '<div class="sheet-actions-col" id="transcriptRow"></div>'
          : '');

    openSheet('О книге', html, function (body) {
      var readBtn = body.querySelector('#bdRead');
      if (readBtn) readBtn.onclick = function () { closeSheet(); launchReader(b.id); };

      // PDF transcript: status + recognize/delete actions (stored separately from the book)
      var trRow = body.querySelector('#transcriptRow');
      if (trRow) {
        global.Bridge.call('getTranscriptInfo', { bookId: b.id }).then(function (info) {
          if (!trRow || !document.contains(trRow)) return;
          var estSec = (info && info.estSeconds) || 60;
          var timeStr = estSec < 60 ? (estSec + ' сек') : (Math.ceil(estSec / 60) + ' мин');
          if (info && info.has) {
            var chars = Number(info.chars) || 0;
            trRow.innerHTML = '<div style="font-size:12.5px;color:var(--muted);padding:2px 2px 8px">✓ Расшифровка сохранена: '
              + (chars > 1000 ? Math.round(chars / 1000) + ' тыс. символов' : chars + ' символов')
              + ' · ' + (info.pages || 0) + ' стр.' + (info.ocr ? ' · сканы распознаны' : '')
              + '</div>'
              + '<button id="trDelBtn" class="action-list-btn danger-opt" type="button"><svg class="icon"><use href="#icon-trash"/></svg>Удалить расшифровку</button>';
            var delBtn = trRow.querySelector('#trDelBtn');
            if (delBtn) delBtn.onclick = function () {
              var ch = '<p style="margin:0 0 14px;font-size:14px;line-height:1.55">Удалить текстовую расшифровку <strong>«' + esc(b.title) + '»</strong>? '
                + 'Прослушивание и подсветка строк перестанут работать до повторного распознавания (≈ ' + timeStr + '). Сам PDF останется нетронутым.</p>'
                + '<div class="sheet-actions-row">'
                + '<button id="trCancel" class="btn btn-secondary" type="button">Отмена</button>'
                + '<button id="trOk" class="btn btn-danger" type="button">Удалить</button>'
                + '</div>';
              openSheet('Удаление расшифровки', ch, function (cb) {
                cb.querySelector('#trCancel').onclick = function () { openBookDetailSheet(b.id); };
                cb.querySelector('#trOk').onclick = function () {
                  global.Bridge.call('deleteTranscript', { bookId: b.id }).then(function () {
                    closeSheet();
                    showToast('Расшифровка удалена');
                  });
                };
              });
            };
          } else {
            trRow.innerHTML = '<div style="font-size:12.5px;color:var(--muted);padding:2px 2px 8px">Расшифровки пока нет — распознание займёт ≈ ' + timeStr + '</div>'
              + '<button id="trOcrBtn" class="action-list-btn" type="button"><svg class="icon"><use href="#icon-search"/></svg>Распознать текст (' + timeStr + ')</button>';
            var ocrBtn = trRow.querySelector('#trOcrBtn');
            if (ocrBtn) ocrBtn.onclick = function () {
              global.Bridge.call('ocrPdf', { bookId: b.id }).then(function () {
                closeSheet();
                showToast('Распознавание запущено — через минуту книгу можно слушать');
              }).catch(function (e) {
                showToast((e && e.message) || 'Не удалось запустить распознавание');
              });
            };
          }
        }).catch(function () {});
      }

      var favBtn = body.querySelector('#bdFav');
      if (favBtn) favBtn.onclick = function () {
        global.Bridge.call('updateBook', { bookId: b.id, favorite: !b.favorite }).then(function (upd) {
          replaceBook(upd);
          global.Bridge.haptic('light');
          openBookDetailSheet(b.id);
          renderBooks();
        });
      };

      var relink = body.querySelector('#bdRelink') || body.querySelector('#bdRelinkAlt');
      if (relink) relink.onclick = function () { closeSheet(); global.Bridge.pickFiles(b.id); };

      var stBtns = body.querySelectorAll('[data-set-status]');
      for (var i = 0; i < stBtns.length; i++) {
        stBtns[i].onclick = function () {
          var st = this.getAttribute('data-set-status');
          global.Bridge.call('updateBook', { bookId: b.id, status: st }).then(function (upd) {
            replaceBook(upd);
            showToast('Статус: ' + (STATUS_LABELS[st] || st));
            openBookDetailSheet(b.id);
            renderBooks();
          });
        };
      }

      var rBtns = body.querySelectorAll('[data-rate]');
      for (var r = 0; r < rBtns.length; r++) {
        rBtns[r].onclick = function () {
          var val = parseInt(this.getAttribute('data-rate'), 10);
          var nextVal = (b.rating === val) ? 0 : val;
          global.Bridge.call('updateBook', { bookId: b.id, rating: nextVal }).then(function (upd) {
            replaceBook(upd);
            openBookDetailSheet(b.id);
          });
        };
      }

      body.querySelector('#bdShelves').onclick = function () { openBookShelvesSheet(b.id); };
      body.querySelector('#bdEdit').onclick = function () { openEditBookSheet(b.id); };
      body.querySelector('#bdDelete').onclick = function () { confirmDeleteBook(b); };
    });
  }

  function statusTabBtn(cur, val, label) {
    return '<button class="seg-tab' + (cur === val ? ' active' : '') + '" data-set-status="' + val + '" type="button">' + label + '</button>';
  }

  function replaceBook(upd) {
    if (!upd || !upd.id) return;
    for (var i = 0; i < state.books.length; i++) {
      if (state.books[i].id === upd.id) { state.books[i] = upd; return; }
    }
  }

  function openBookShelvesSheet(bookId) {
    var b = findBook(bookId);
    if (!b) return;
    var selected = (b.collectionIds || []).slice();
    var html = '<div class="settings-group">';
    if (!state.collections.length) {
      html += '<div class="empty-state" style="padding:20px"><p>Пока нет ни одной полки.</p></div>';
    } else {
      for (var i = 0; i < state.collections.length; i++) {
        var c = state.collections[i];
        var chk = selected.indexOf(c.id) >= 0;
        html += '<label class="radio-row">'
          + '<input type="checkbox" value="' + esc(c.id) + '"' + (chk ? ' checked' : '') + '>'
          + '<div class="setting-row-text"><strong>' + esc(c.name) + '</strong><small>' + esc(pluralRu(c.bookCount || 0, 'книга', 'книги', 'книг')) + '</small></div>'
          + '</label>';
      }
    }
    html += '</div>'
      + '<div class="form-field"><label>Или создайте новую полку</label>'
      + '<div style="display:flex"><input id="quickColName" class="text-input" placeholder="Например, В дорогу" maxlength="60">'
      + '<button id="quickColAdd" class="btn btn-soft" style="margin-left:8px;flex-shrink:0" type="button">+</button></div></div>'
      + '<button id="saveBookCols" class="btn btn-primary btn-block" type="button">Сохранить</button>';

    openSheet('Полки для книги', html, function (body) {
      body.querySelector('#quickColAdd').onclick = function () {
        var name = body.querySelector('#quickColName').value.trim();
        if (!name) return;
        global.Bridge.call('createCollection', { name: name, color: 'sage' }).then(function (nc) {
          state.collections.push(nc);
          b.collectionIds = (b.collectionIds || []).concat([nc.id]);
          openBookShelvesSheet(bookId);
        }).catch(function (e) { showToast(e.message); });
      };
      body.querySelector('#saveBookCols').onclick = function () {
        var boxes = body.querySelectorAll('input[type="checkbox"]');
        var ids = [];
        for (var j = 0; j < boxes.length; j++) {
          if (boxes[j].checked) ids.push(boxes[j].value);
        }
        global.Bridge.call('setBookCollections', { bookId: bookId, collectionIds: ids }).then(function (cols) {
          state.collections = cols || state.collections;
          b.collectionIds = ids;
          showToast('Полки обновлены');
          openBookDetailSheet(bookId);
        });
      };
    });
  }

  function openEditBookSheet(bookId) {
    var b = findBook(bookId);
    if (!b) return;
    var html = '<div class="form-field"><label>Название</label><input id="edTitle" class="text-input" value="' + esc(b.title) + '"></div>'
      + '<div class="form-field"><label>Автор</label><input id="edAuthor" class="text-input" value="' + esc(b.author) + '" placeholder="Имя Фамилия"></div>'
      + '<div class="sheet-actions-row" style="margin-top:0">'
      +   '<div class="form-field"><label>Серия</label><input id="edSeries" class="text-input" value="' + esc(b.series) + '"></div>'
      +   '<div class="form-field"><label>Номер в серии</label><input id="edSeriesIdx" class="text-input" type="number" step="0.5" value="' + (b.seriesIndex || '') + '"></div>'
      + '</div>'
      + '<div class="form-field"><label>Жанры (через запятую)</label><input id="edGenres" class="text-input" value="' + esc(b.genresText || '') + '"></div>'
      + '<div class="form-field"><label>Аннотация</label><textarea id="edDesc" class="text-area">' + esc(b.description || '') + '</textarea></div>'
      + '<button id="edSave" class="btn btn-primary btn-block" type="button">Сохранить изменения</button>';

    openSheet('Редактировать данные', html, function (body) {
      body.querySelector('#edSave').onclick = function () {
        var title = body.querySelector('#edTitle').value.trim();
        if (!title) { showToast('Введите название книги'); return; }
        var payload = {
          bookId: bookId,
          title: title,
          author: body.querySelector('#edAuthor').value.trim(),
          series: body.querySelector('#edSeries').value.trim(),
          seriesIndex: parseFloat(body.querySelector('#edSeriesIdx').value) || 0,
          genresText: body.querySelector('#edGenres').value.trim(),
          description: body.querySelector('#edDesc').value.trim()
        };
        global.Bridge.call('updateBook', payload).then(function (upd) {
          replaceBook(upd);
          showToast('Сохранено');
          closeSheet();
          renderBooks();
        });
      };
    });
  }

  function confirmDeleteBook(b) {
    var html = '<p style="margin:0 0 14px;font-size:14px;line-height:1.55">'
      + 'Удалить <strong>«' + esc(b.title) + '»</strong> из библиотеки Листы? Закладки и цитаты этой книги тоже будут удалены.'
      + (b.storageMode === 'copy' ? ' Локальная копия внутри приложения освободит ' + formatBytes(b.fileSize) + '.' : ' Исходный файл в памяти телефона останется нетронутым.')
      + '</p>'
      + '<div class="sheet-actions-row">'
      +   '<button id="delCancel" class="btn btn-secondary" type="button">Отмена</button>'
      +   '<button id="delConfirm" class="btn btn-danger" type="button">Удалить</button>'
      + '</div>';
    openSheet('Удаление книги', html, function (body) {
      body.querySelector('#delCancel').onclick = function () { openBookDetailSheet(b.id); };
      body.querySelector('#delConfirm').onclick = function () {
        global.Bridge.call('deleteBook', { bookId: b.id }).then(function (bytes) {
          state.storageBytes = Number(bytes) || 0;
          state.books = state.books.filter(function (x) { return x.id !== b.id; });
          closeSheet();
          showToast('Книга удалена');
          renderBooks();
          global.Bridge.call('listCollections').then(function (c) { state.collections = c || []; });
        });
      };
    });
  }

  // ==================== TAB 2: SHELVES / AUTHORS / SERIES / FORMATS ====================

  function renderShelves() {
    var root = $('tabShelves');
    var html = '<div class="section-head">'
      + '<div><p class="eyebrow">ОРГАНИЗАЦИЯ</p><h1>Полки</h1></div>'
      + (state.shelfMode === 'collections' ? '<button id="btnNewShelf" class="btn-soft" type="button">+ Новая</button>' : '')
      + '</div>'
      + '<div class="seg-tabs">'
      +   '<button class="seg-tab' + (state.shelfMode === 'collections' ? ' active' : '') + '" data-sm="collections" type="button">Полки</button>'
      +   '<button class="seg-tab' + (state.shelfMode === 'authors' ? ' active' : '') + '" data-sm="authors" type="button">Авторы</button>'
      +   '<button class="seg-tab' + (state.shelfMode === 'series' ? ' active' : '') + '" data-sm="series" type="button">Серии</button>'
      +   '<button class="seg-tab' + (state.shelfMode === 'formats' ? ' active' : '') + '" data-sm="formats" type="button">Форматы</button>'
      + '</div>';

    if (state.shelfMode === 'collections') {
      if (!state.collections.length) {
        html += '<div class="empty-state"><svg class="icon"><use href="#icon-shelves"/></svg><p>Создайте первую полку, чтобы группировать книги по темам или настроению.</p></div>';
      } else {
        html += '<div class="group-list">';
        for (var i = 0; i < state.collections.length; i++) {
          var c = state.collections[i];
          var cnt = state.books.filter(function (b) { return (b.collectionIds || []).indexOf(c.id) >= 0; }).length;
          html += '<div class="group-row">'
            + '<button class="group-row-main" data-open-filter="collection" data-fval="' + esc(c.id) + '" data-flbl="Полка: ' + esc(c.name) + '" type="button">'
            +   '<span class="group-dot col-' + esc(c.color || 'sage') + '"><svg class="icon"><use href="#icon-shelves"/></svg></span>'
            +   '<div class="group-text"><div class="group-name">' + esc(c.name) + '</div><div class="group-sub">' + esc(pluralRu(cnt, 'книга', 'книги', 'книг')) + '</div></div>'
            + '</button>'
            + '<button class="icon-btn sm" data-edit-col="' + esc(c.id) + '" type="button" aria-label="Настроить полку"><svg class="icon"><use href="#icon-dots"/></svg></button>'
            + '</div>';
        }
        html += '</div>';
      }
    } else if (state.shelfMode === 'authors') {
      var byAuthor = groupCount(state.books, function (b) { return b.author || 'Автор не указан'; });
      html += renderGroupEntries(byAuthor, 'author', 'Автор: ', 'icon-user', 'sage', 'Пока нет книг для группировки по авторам.');
    } else if (state.shelfMode === 'series') {
      var withSeries = state.books.filter(function (b) { return b.series && b.series.trim(); });
      var bySeries = groupCount(withSeries, function (b) { return b.series.trim(); });
      html += renderGroupEntries(bySeries, 'series', 'Серия: ', 'icon-series', 'ochre', 'Книжные серии определяются автоматически из FB2 и EPUB — или их можно указать вручную в карточке книги.');
    } else {
      var byFmt = groupCount(state.books, function (b) { return (b.format || 'txt').toLowerCase(); });
      html += renderGroupEntries(byFmt, 'format', 'Формат: ', 'icon-book', 'sky', 'Добавьте файлы, чтобы увидеть список форматов.', true);
    }

    root.innerHTML = html;

    var newBtn = $('btnNewShelf');
    if (newBtn) newBtn.onclick = function () { openCollectionEditor(null); };

    var smBtns = root.querySelectorAll('[data-sm]');
    for (var s = 0; s < smBtns.length; s++) {
      smBtns[s].onclick = function () { state.shelfMode = this.getAttribute('data-sm'); renderShelves(); };
    }

    var openF = root.querySelectorAll('[data-open-filter]');
    for (var f = 0; f < openF.length; f++) {
      openF[f].onclick = function () {
        state.extraFilter = {
          type: this.getAttribute('data-open-filter'),
          value: this.getAttribute('data-fval'),
          label: this.getAttribute('data-flbl')
        };
        state.statusFilter = 'all';
        setTab('books');
      };
    }

    var editCols = root.querySelectorAll('[data-edit-col]');
    for (var e = 0; e < editCols.length; e++) {
      editCols[e].onclick = function () {
        var cid = this.getAttribute('data-edit-col');
        var col = state.collections.filter(function (x) { return x.id === cid; })[0];
        if (col) openCollectionEditor(col);
      };
    }
  }

  function groupCount(items, keyFn) {
    var map = {};
    for (var i = 0; i < items.length; i++) {
      var k = keyFn(items[i]);
      map[k] = (map[k] || 0) + 1;
    }
    return Object.keys(map).sort(function (a, b) { return a.localeCompare(b, 'ru'); })
      .map(function (k) { return { key: k, count: map[k] }; });
  }

  function renderGroupEntries(entries, type, prefix, iconId, color, emptyText, uppercase) {
    if (!entries.length) {
      return '<div class="empty-state"><svg class="icon"><use href="#' + iconId + '"/></svg><p>' + esc(emptyText) + '</p></div>';
    }
    var h = '<div class="group-list">';
    for (var i = 0; i < entries.length; i++) {
      var e = entries[i];
      var disp = uppercase ? e.key.toUpperCase() : e.key;
      h += '<button class="group-row" data-open-filter="' + type + '" data-fval="' + esc(e.key) + '" data-flbl="' + esc(prefix + disp) + '" type="button">'
        + '<span class="group-dot col-' + color + '"><svg class="icon"><use href="#' + iconId + '"/></svg></span>'
        + '<div class="group-text"><div class="group-name">' + esc(disp) + '</div><div class="group-sub">' + esc(pluralRu(e.count, 'книга', 'книги', 'книг')) + '</div></div>'
        + '<svg class="icon" style="color:var(--muted)"><use href="#icon-right"/></svg>'
        + '</button>';
    }
    h += '</div>';
    return h;
  }

  function openCollectionEditor(col) {
    var curColor = (col && col.color) || 'sage';
    var swatches = '<div class="chips-scroll" style="margin-bottom:14px">';
    for (var i = 0; i < COL_COLORS.length; i++) {
      var cc = COL_COLORS[i];
      swatches += '<button class="chip' + (curColor === cc.id ? ' active' : '') + '" data-cc="' + cc.id + '" type="button">' + cc.label + '</button>';
    }
    swatches += '</div>';

    var html = '<div class="form-field"><label>Название полки</label>'
      + '<input id="colNameInput" class="text-input" maxlength="60" placeholder="Например, Любимое фэнтези" value="' + esc(col ? col.name : '') + '"></div>'
      + '<div class="form-field"><label>Оттенок</label>' + swatches + '</div>'
      + '<button id="colSaveBtn" class="btn btn-primary btn-block" type="button">' + (col ? 'Сохранить' : 'Создать полку') + '</button>'
      + (col ? '<button id="colDelBtn" class="btn btn-danger btn-block" style="margin-top:8px" type="button">Удалить полку</button>' : '');

    openSheet(col ? 'Редактировать полку' : 'Новая полка', html, function (body) {
      var picked = curColor;
      var btns = body.querySelectorAll('[data-cc]');
      for (var j = 0; j < btns.length; j++) {
        btns[j].onclick = function () {
          picked = this.getAttribute('data-cc');
          for (var k = 0; k < btns.length; k++) btns[k].classList.toggle('active', btns[k] === this);
        };
      }
      body.querySelector('#colSaveBtn').onclick = function () {
        var name = body.querySelector('#colNameInput').value.trim();
        if (!name) { showToast('Введите название'); return; }
        var req = col
          ? global.Bridge.call('renameCollection', { id: col.id, name: name, color: picked })
          : global.Bridge.call('createCollection', { name: name, color: picked });
        req.then(function (res) {
          if (col) state.collections = res || [];
          else state.collections.push(res);
          closeSheet();
          renderShelves();
          showToast(col ? 'Полка обновлена' : 'Полка создана');
        }).catch(function (e) { showToast(e.message); });
      };
      var del = body.querySelector('#colDelBtn');
      if (del) del.onclick = function () {
        global.Bridge.call('deleteCollection', { id: col.id }).then(function (res) {
          state.collections = res || [];
          state.books.forEach(function (b) {
            b.collectionIds = (b.collectionIds || []).filter(function (id) { return id !== col.id; });
          });
          closeSheet();
          renderShelves();
          showToast('Полка удалена (книги сохранены)');
        });
      };
    });
  }

  // ==================== TAB 3: QUOTES & BOOKMARKS ====================

  function loadAndRenderQuotes() {
    Promise.all([
      global.Bridge.call('listHighlights', { bookId: '' }),
      global.Bridge.call('listBookmarks', { bookId: '' })
    ]).then(function (res) {
      state.highlights = res[0] || [];
      state.bookmarks = res[1] || [];
      renderQuotes();
    }).catch(function () { renderQuotes(); });
  }

  function renderQuotes() {
    var root = $('tabQuotes');
    var html = '<div class="section-head"><div><p class="eyebrow">ИЗБРАННЫЕ МЫСЛИ</p><h1>Цитаты</h1></div></div>'
      + '<div class="seg-tabs cols-2">'
      +   '<button class="seg-tab' + (state.quoteMode === 'highlights' ? ' active' : '') + '" data-qm="highlights" type="button">Цитаты (' + state.highlights.length + ')</button>'
      +   '<button class="seg-tab' + (state.quoteMode === 'bookmarks' ? ' active' : '') + '" data-qm="bookmarks" type="button">Закладки (' + state.bookmarks.length + ')</button>'
      + '</div>';

    if (state.quoteMode === 'highlights') {
      html += '<div class="color-filter-row chips-scroll">'
        + '<button class="cf-btn' + (state.quoteColor === 'all' ? ' active' : '') + '" data-qc="all" type="button">Все</button>';
      for (var c = 0; c < HL_COLORS.length; c++) {
        var hc = HL_COLORS[c];
        html += '<button class="cf-btn' + (state.quoteColor === hc.id ? ' active' : '') + '" data-qc="' + hc.id + '" type="button">'
          + '<span class="cf-swatch" style="background:' + hc.dot + '"></span>' + hc.label + '</button>';
      }
      html += '</div>';

      var filtered = state.highlights.filter(function (h) {
        return state.quoteColor === 'all' || h.color === state.quoteColor;
      });
      if (!filtered.length) {
        html += '<div class="empty-state"><svg class="icon"><use href="#icon-quote"/></svg><p>Цитат пока нет.<br>Выделите любой фрагмент текста в книге, чтобы сохранить его с цветом и заметкой.</p></div>';
      } else {
        for (var i = 0; i < filtered.length; i++) {
          var h = filtered[i];
          html += '<div class="quote-card color-' + esc(h.color || 'sage') + '">'
            + '<p class="quote-text" data-jump-hl="' + esc(h.id) + '">«' + esc(h.quote) + '»</p>'
            + (h.note ? '<div class="quote-note">' + esc(h.note) + '</div>' : '')
            + '<div class="quote-foot">'
            +   '<span class="quote-book">' + esc(h.bookTitle) + (h.unitTitle ? ' · ' + esc(h.unitTitle) : '') + '</span>'
            +   '<div class="quote-actions">'
            +     '<button class="icon-btn sm" data-copy-hl="' + esc(h.id) + '" type="button" title="Копировать"><svg class="icon"><use href="#icon-copy"/></svg></button>'
            +     '<button class="icon-btn sm" data-share-hl="' + esc(h.id) + '" type="button" title="Поделиться"><svg class="icon"><use href="#icon-share"/></svg></button>'
            +     '<button class="icon-btn sm" data-del-hl="' + esc(h.id) + '" type="button" title="Удалить"><svg class="icon"><use href="#icon-trash"/></svg></button>'
            +   '</div>'
            + '</div>'
            + '</div>';
        }
      }
    } else {
      if (!state.bookmarks.length) {
        html += '<div class="empty-state"><svg class="icon"><use href="#icon-bookmark"/></svg><p>Закладок пока нет.<br>Нажмите на значок закладки в верхней панели читалки, чтобы отметить страницу.</p></div>';
      } else {
        for (var j = 0; j < state.bookmarks.length; j++) {
          var bm = state.bookmarks[j];
          var pct = Math.round((Number(bm.overallProgress) || 0) * 100);
          html += '<div class="quote-card is-bookmark">'
            + '<div data-jump-bm="' + esc(bm.id) + '" style="cursor:pointer">'
            +   '<strong style="font-size:14.5px;display:block;margin-bottom:3px">' + esc(bm.label || ('Глава ' + (bm.unitIndex + 1))) + '</strong>'
            +   (bm.excerpt ? '<p style="margin:0;font-size:12.5px;color:var(--muted);line-height:1.45">' + esc(bm.excerpt) + '</p>' : '')
            + '</div>'
            + '<div class="quote-foot">'
            +   '<span class="quote-book">' + esc(bm.bookTitle) + ' · ' + pct + '% · ' + formatDate(bm.createdAt) + '</span>'
            +   '<div class="quote-actions"><button class="icon-btn sm" data-del-bm="' + esc(bm.id) + '" type="button"><svg class="icon"><use href="#icon-trash"/></svg></button></div>'
            + '</div>'
            + '</div>';
        }
      }
    }

    root.innerHTML = html;

    var qm = root.querySelectorAll('[data-qm]');
    for (var m = 0; m < qm.length; m++) qm[m].onclick = function () { state.quoteMode = this.getAttribute('data-qm'); renderQuotes(); };
    var qc = root.querySelectorAll('[data-qc]');
    for (var k = 0; k < qc.length; k++) qc[k].onclick = function () { state.quoteColor = this.getAttribute('data-qc'); renderQuotes(); };

    bindByAttr(root, 'data-jump-hl', function (id) {
      var h = state.highlights.filter(function (x) { return x.id === id; })[0];
      if (h) launchReader(h.bookId, { unit: h.unitIndex, searchQuote: h.quote });
    });
    bindByAttr(root, 'data-copy-hl', function (id) {
      var h = state.highlights.filter(function (x) { return x.id === id; })[0];
      if (h) { global.Bridge.copyText('«' + h.quote + '» — ' + h.bookTitle); showToast('Цитата скопирована'); }
    });
    bindByAttr(root, 'data-share-hl', function (id) {
      var h = state.highlights.filter(function (x) { return x.id === id; })[0];
      if (h) global.Bridge.shareText('«' + h.quote + '»\n— ' + (h.bookAuthor ? h.bookAuthor + ', ' : '') + h.bookTitle, h.bookTitle);
    });
    bindByAttr(root, 'data-del-hl', function (id) {
      global.Bridge.call('deleteHighlight', { id: id }).then(function () {
        state.highlights = state.highlights.filter(function (x) { return x.id !== id; });
        if (state.stats) state.stats.totalQuotes = state.highlights.length;
        renderQuotes();
        showToast('Цитата удалена');
      });
    });
    bindByAttr(root, 'data-jump-bm', function (id) {
      var bm = state.bookmarks.filter(function (x) { return x.id === id; })[0];
      if (bm) launchReader(bm.bookId, { unit: bm.unitIndex, unitProgress: bm.unitProgress });
    });
    bindByAttr(root, 'data-del-bm', function (id) {
      global.Bridge.call('deleteBookmark', { id: id }).then(function () {
        state.bookmarks = state.bookmarks.filter(function (x) { return x.id !== id; });
        if (state.stats) state.stats.totalBookmarks = state.bookmarks.length;
        renderQuotes();
        showToast('Закладка удалена');
      });
    });
  }

  function bindByAttr(root, attr, fn) {
    var els = root.querySelectorAll('[' + attr + ']');
    for (var i = 0; i < els.length; i++) {
      els[i].onclick = function () { fn(this.getAttribute(attr)); };
    }
  }

  // ==================== TAB 4: READING STATS ====================

  function loadAndRenderStats() {
    global.Bridge.call('getStats').then(function (st) {
      state.stats = st;
      renderStats();
    }).catch(function () { renderStats(); });
  }

  function renderStats() {
    var root = $('tabStats');
    var st = state.stats || { dailyGoalMin: 30, todaySec: 0, todayPages: 0, totalSec: 0, totalPages: 0, streakDays: 0, totalBooks: 0, readingBooks: 0, finishedBooks: 0, totalQuotes: 0, week: [], topBooks: [] };
    var todaySec = st.todaySec || 0;
    var todayMin = Math.floor(todaySec / 60);
    var todayMinLabel = (todayMin === 0 && todaySec > 0) ? '<1' : String(todayMin);
    var goalMin = Math.max(5, st.dailyGoalMin || 30);
    var ratio = Math.min(1, todaySec / (goalMin * 60));
    var r = 45, circ = 2 * Math.PI * r;
    var dashOffset = circ * (1 - ratio);

    var week = st.week || [];
    var maxSec = goalMin * 60;
    for (var i = 0; i < week.length; i++) {
      if ((week[i].seconds || 0) > maxSec) maxSec = week[i].seconds;
    }

    var weekHtml = '';
    for (var w = 0; w < week.length; w++) {
      var day = week[w];
      var dSec = day.seconds || 0;
      var mins = Math.floor(dSec / 60);
      var barLbl = mins > 0 ? (mins + 'м') : (dSec > 0 ? '<1м' : '');
      var hPct = maxSec > 0 ? Math.max(dSec > 0 ? 8 : 0, Math.round((dSec / maxSec) * 100)) : 0;
      weekHtml += '<div class="week-col' + (day.isToday ? ' today' : '') + '">'
        + '<span class="week-val">' + barLbl + '</span>'
        + '<div class="week-bar-track"><div class="week-bar-fill" style="height:' + hPct + '%"></div></div>'
        + '<span class="week-lbl">' + esc(day.label) + '</span>'
        + '</div>';
    }

    var topHtml = '';
    if (st.topBooks && st.topBooks.length) {
      topHtml = '<div class="card"><div class="card-title"><span>Больше всего времени</span></div><div class="group-list">';
      for (var t = 0; t < st.topBooks.length; t++) {
        var tb = st.topBooks[t];
        var pct = Math.round((tb.progress || 0) * 100);
        topHtml += '<button class="setting-row" style="padding:10px 0" data-open-top="' + esc(tb.id) + '" type="button">'
          + '<div class="setting-row-text"><strong>' + esc(tb.title) + '</strong><small>' + esc(tb.author || 'Книга') + ' · ' + pct + '%</small></div>'
          + '<span class="tag-badge accent">' + esc(formatDuration(tb.seconds)) + '</span>'
          + '</button>';
      }
      topHtml += '</div></div>';
    }

    var leftMin = Math.max(0, goalMin - todayMin);
    root.innerHTML = '<div class="section-head"><div><p class="eyebrow">ВАШ РИТМ</p><h1>Прогресс</h1></div></div>'
      + '<div class="card">'
      +   '<div class="goal-card-inner">'
      +     '<div class="goal-ring-wrap">'
      +       '<svg class="goal-ring-svg" viewBox="0 0 108 108">'
      +         '<circle class="goal-ring-bg" cx="54" cy="54" r="' + r + '"/>'
      +         '<circle class="goal-ring-fg" cx="54" cy="54" r="' + r + '" stroke-dasharray="' + circ.toFixed(1) + '" stroke-dashoffset="' + dashOffset.toFixed(1) + '"/>'
      +       '</svg>'
      +       '<div class="goal-ring-center"><span class="goal-ring-num">' + todayMinLabel + '</span><span class="goal-ring-unit">из ' + goalMin + ' мин</span></div>'
      +     '</div>'
      +     '<div class="goal-details">'
      +       '<div class="goal-big">' + (ratio >= 1 ? 'Цель на сегодня выполнена!' : 'Цель на сегодня') + '</div>'
      +       '<p class="goal-sub">' + (ratio >= 1 ? 'Отличный ритм чтения. Продолжайте в том же духе.' : ('Осталось ' + leftMin + ' мин. Серия: ' + pluralRu(st.streakDays || 0, 'день', 'дня', 'дней') + '.')) + '</p>'
      +       '<button id="btnEditGoal" class="mini-pill-btn" type="button">Изменить цель</button>'
      +     '</div>'
      +   '</div>'
      + '</div>'
      + '<div class="kpi-grid">'
      +   '<div class="kpi-box"><div class="kpi-val">' + esc(formatDuration(st.totalSec)) + '</div><div class="kpi-lbl">Всего прочитано</div></div>'
      +   '<div class="kpi-box"><div class="kpi-val">' + (st.streakDays || 0) + ' дн.</div><div class="kpi-lbl">Серия без пропусков</div></div>'
      +   '<div class="kpi-box"><div class="kpi-val">' + (st.finishedBooks || 0) + ' / ' + (st.totalBooks || 0) + '</div><div class="kpi-lbl">Книг завершено</div></div>'
      +   '<div class="kpi-box"><div class="kpi-val">' + (st.totalQuotes || 0) + '</div><div class="kpi-lbl">Сохранённых цитат</div></div>'
      + '</div>'
      + '<div class="card"><div class="card-title"><span>Последние 7 дней</span><span style="font-weight:500;color:var(--muted);font-size:11.5px">минуты чтения</span></div>'
      +   '<div class="week-chart">' + weekHtml + '</div>'
      + '</div>'
      + topHtml;

    $('btnEditGoal').onclick = openGoalPickerSheet;
    bindByAttr(root, 'data-open-top', function (id) { launchReader(id); });
  }

  function openGoalPickerSheet() {
    var presets = [10, 15, 20, 30, 45, 60, 90];
    var cur = parseInt(state.settings.dailyGoalMin || '30', 10) || 30;
    var html = '<div class="sheet-actions-col">';
    for (var i = 0; i < presets.length; i++) {
      var m = presets[i];
      html += '<button class="action-list-btn' + (cur === m ? ' active-opt' : '') + '" data-goal-min="' + m + '" type="button">'
        + '<svg class="icon"><use href="#icon-' + (cur === m ? 'check' : 'timer') + '"/></svg>' + m + ' минут в день</button>';
    }
    html += '</div>';
    openSheet('Ежедневная цель чтения', html, function (body) {
      bindByAttr(body, 'data-goal-min', function (val) {
        state.settings.dailyGoalMin = val;
        global.Bridge.call('saveSettings', { dailyGoalMin: val }).then(function () {
          closeSheet();
          loadAndRenderStats();
          showToast('Цель: ' + val + ' мин/день');
        });
      });
    });
  }

  // ==================== TAB 5: MORE / SETTINGS ====================

  function renderMore() {
    var root = $('tabMore');
    var s = state.settings;
    var storageMode = s.storageMode || 'hybrid';
    var ocrMode = s.ocrMode || 'ask';
    var volKeys = s.volumeKeys !== '0';
    var volInv = s.volumeInvert === '1';
    var keepOn = s.keepScreenOn !== '0';
    var miniBar = s.showMiniBar !== '0';
    var pinchZoom = s.pinchZoom !== '0';
    var curTheme = getResolvedAppTheme();
    var totalBmCount = state.stats && state.stats.totalBookmarks !== undefined
      ? Number(state.stats.totalBookmarks)
      : state.books.reduce(function (acc, b) { return acc + (Number(b.bookmarkCount) || 0); }, 0);
    var totalHlCount = state.stats && state.stats.totalQuotes !== undefined
      ? Number(state.stats.totalQuotes)
      : state.books.reduce(function (acc, b) { return acc + (Number(b.highlightCount) || 0); }, 0);

    root.innerHTML = '<div class="section-head"><div><p class="eyebrow">ЛИСТА</p><h1>Настройки</h1></div></div>'

      + '<div class="settings-heading">Оформление и тема</div>'
      + '<div class="theme-picker-card">'
      +   '<p class="theme-picker-note">Единая тема для всего приложения, меню и режима чтения</p>'
      +   buildThemeSwatchesHtml(curTheme)
      + '</div>'

      + '<div class="settings-heading">Импорт и библиотека</div>'
      + '<div class="settings-group">'
      +   '<button id="mScanFolder" class="setting-row" type="button"><div class="setting-row-text"><strong>Сканировать папку с книгами</strong><small>Выбор нужных форматов и книг с мини-превью из «Загрузки» или «Books»</small></div><svg class="icon" style="color:var(--accent-text)"><use href="#icon-folder-scan"/></svg></button>'
      +   '<button id="mAddSample" class="setting-row" type="button"><div class="setting-row-text"><strong>Книга-знакомство (FB2)</strong><small>Гид по жестам и рассказы А. П. Чехова со сносками</small></div><svg class="icon" style="color:var(--accent-text)"><use href="#icon-spark"/></svg></button>'
      + '</div>'

      + '<div class="settings-heading">Хранение импортированных книг</div>'
      + '<div class="settings-group">'
      +   radioRow('storageMode', 'hybrid', storageMode, 'Гибридный (рекомендуется)', 'Сначала постоянный доступ к исходнику; если источник не поддерживает его — локальная копия.')
      +   radioRow('storageMode', 'copy', storageMode, 'Всегда хранить копию', 'Книга доступна, даже если исходник переместить. Занимает память приложения.')
      +   radioRow('storageMode', 'link', storageMode, 'Только доступ к оригиналу', 'Не дублировать файлы. Источник должен поддерживать постоянное разрешение Android.')
      + '</div>'

      + '<div class="settings-heading">Распознавание текста PDF</div>'
      + '<div class="settings-group">'
      +   radioRow('ocrMode', 'ask', ocrMode, 'Спрашивать перед распознаванием', 'При открытии скана покажем примерное время и спросим, сканировать или нет')
      +   radioRow('ocrMode', 'auto', ocrMode, 'Распознавать всегда', 'Страницы-сканы распознаются сразу после открытия — книгу можно сразу слушать')
      +   radioRow('ocrMode', 'off', ocrMode, 'Не распознавать', 'Только текст, встроенный в PDF. Озвучка и поиск сканов будут недоступны')
      + '</div>'

      + '<div class="settings-heading">Управление и экран (Huawei Y9a / Android)</div>'
      + '<div class="settings-group">'
      +   toggleRow('stPinchZoom', 'Масштаб двумя пальцами', 'Сведение и разведение меняет шрифт в книгах и масштаб в PDF', pinchZoom)
      +   toggleRow('stVolKeys', 'Листать кнопками громкости', 'В режиме чтения «−» вперёд, «+» назад', volKeys)
      +   toggleRow('stVolInv', 'Инвертировать кнопки громкости', '«+» листает вперёд, «−» назад', volInv)
      +   toggleRow('stKeepOn', 'Не выключать экран при чтении', 'Удерживает подсветку, пока открыта книга', keepOn)
      +   toggleRow('stMiniBar', 'Строка статуса внизу книги', 'Глава, текущее время и процент прочтения', miniBar)
      +   '<button id="mTtsSettings" class="setting-row" type="button"><div class="setting-row-text"><strong>Диктор и озвучка (TTS)</strong><small>' + esc(formatTtsSummary()) + '</small></div><svg class="icon" style="color:var(--accent-text)"><use href="#icon-right"/></svg></button>'
      + '</div>'

      + '<div class="settings-heading">Резервные копии</div>'
      + '<div class="settings-group">'
      +   '<button id="mExportBackup" class="setting-row" type="button"><div class="setting-row-text"><strong>Экспорт резервной копии</strong><small>Полный ZIP-архив с книгами или лёгкий JSON с прогрессом</small></div><svg class="icon" style="color:var(--accent-text)"><use href="#icon-download"/></svg></button>'
      +   '<button id="mImportBackup" class="setting-row" type="button"><div class="setting-row-text"><strong>Импорт резервной копии</strong><small>Поддерживает ZIP/JSON и копии из веб-версии Листы</small></div><svg class="icon" style="color:var(--accent-text)"><use href="#icon-upload"/></svg></button>'
      + '</div>'

      + '<div class="settings-heading">Память и диагностика</div>'
      + '<div class="settings-group">'
      +   '<button id="mClearCache" class="setting-row" type="button"><div class="setting-row-text"><strong>Занято книгами и обложками: ' + esc(formatBytes(state.storageBytes)) + '</strong><small>Нажмите, чтобы очистить временный кэш парсера</small></div><span class="mini-pill-btn">Кэш</span></button>'
      +   toggleRow('stDiag', 'Журнал диагностики', 'По умолчанию выключен. Имена и текст книг никогда не записываются.', state.diagEnabled)
      +   '<div class="setting-row"><div class="setting-row-text"><strong>Событий в журнале: ' + state.diagCount + '</strong></div>'
      +     '<div style="display:flex"><button id="mDiagExp" class="mini-pill-btn"' + (state.diagCount ? '' : ' disabled') + ' type="button">Скачать</button>'
      +     '<button id="mDiagClr" class="mini-pill-btn" style="margin-left:6px"' + (state.diagCount ? '' : ' disabled') + ' type="button">Очистить</button></div></div>'
      + '</div>'

      + '<div class="settings-heading">Очистка данных</div>'
      + '<div class="settings-group">'
      +   '<button id="mDeleteAllBookmarks" class="setting-row is-danger" type="button"><div class="setting-row-text"><strong>Удалить все закладки</strong><small>Сейчас сохранено: ' + esc(pluralRu(totalBmCount, 'закладка', 'закладки', 'закладок')) + ' (книги и цитаты останутся)</small></div><svg class="icon"><use href="#icon-trash"/></svg></button>'
      +   '<button id="mDeleteAllLibrary" class="setting-row is-danger" type="button"><div class="setting-row-text"><strong>Удалить все книги и закладки</strong><small>' + esc(pluralRu(state.books.length, 'книга', 'книги', 'книг')) + ', ' + esc(pluralRu(totalBmCount, 'закладка', 'закладки', 'закладок')) + ', ' + esc(pluralRu(totalHlCount, 'цитата', 'цитаты', 'цитат')) + '</small></div><svg class="icon"><use href="#icon-trash"/></svg></button>'
      + '</div>'

      + '<div class="card" style="text-align:center;font-size:12px;color:var(--muted)">'
      +   '<strong style="color:var(--ink);font-size:14px">листа<span style="color:var(--dot)">.</span></strong> · версия ' + esc(state.device.appVersion || '1.6.0')
      +   '<div style="margin-top:4px">' + esc(state.device.model) + ' · Android ' + esc(state.device.androidVersion) + '</div>'
      +   '<div style="margin-top:6px"><svg class="icon" style="width:13px;height:13px;vertical-align:-2px;margin-right:4px"><use href="#icon-lock"/></svg>Без доступа к интернету и сервисов Google (HMS / EMUI ready)</div>'
      +   (state.ttsInfo && state.ttsInfo.licenseNote ? '<div style="margin-top:5px;font-size:11px;opacity:0.85">' + esc(state.ttsInfo.licenseNote) + '</div>' : '')
      + '</div>';

    var themeBtns = root.querySelectorAll('.theme-swatch[data-rt]');
    for (var ti = 0; ti < themeBtns.length; ti++) {
      themeBtns[ti].onclick = function () {
        setAppTheme(this.getAttribute('data-rt'));
      };
    }

    $('mScanFolder').onclick = function () { global.Bridge.pickFolder(); };
    $('mAddSample').onclick = openSampleBook;
    $('mTtsSettings').onclick = function () { openTtsVoiceSheet(); };
    $('mExportBackup').onclick = openBackupExportSheet;
    $('mImportBackup').onclick = function () { global.Bridge.importBackup(); };
    $('mClearCache').onclick = function () {
      global.Bridge.call('clearCache').then(function (bytes) {
        state.storageBytes = Number(bytes) || state.storageBytes;
        showToast('Временный кэш очищен');
        renderMore();
      });
    };

    var radios = root.querySelectorAll('input[name="storageMode"]');
    for (var i = 0; i < radios.length; i++) {
      radios[i].onchange = function () {
        state.settings.storageMode = this.value;
        global.Bridge.call('saveSettings', { storageMode: this.value }).then(function () {
          showToast('Режим применён к новым импортам');
        });
      };
    }

    var ocrRadios = root.querySelectorAll('input[name="ocrMode"]');
    for (var oi = 0; oi < ocrRadios.length; oi++) {
      ocrRadios[oi].onchange = function () {
        state.settings.ocrMode = this.value;
        global.Bridge.call('saveSettings', { ocrMode: this.value }).then(function () {
          showToast('Режим распознавания PDF сохранён');
        });
      };
    }

    bindSettingToggle('stPinchZoom', 'pinchZoom');
    bindSettingToggle('stVolKeys', 'volumeKeys');
    bindSettingToggle('stVolInv', 'volumeInvert');
    bindSettingToggle('stKeepOn', 'keepScreenOn');
    bindSettingToggle('stMiniBar', 'showMiniBar');

    $('mDeleteAllBookmarks').onclick = function () {
      openConfirmClearBookmarksSheet(totalBmCount);
    };
    $('mDeleteAllLibrary').onclick = function () {
      openConfirmClearLibrarySheet(state.books.length, totalBmCount, totalHlCount);
    };

    $('stDiag').onchange = function () {
      var en = this.checked;
      global.Bridge.call('setDiagnosticsEnabled', { enabled: en }).then(function (cnt) {
        state.diagEnabled = en;
        state.diagCount = Number(cnt) || 0;
        renderMore();
      });
    };
    $('mDiagExp').onclick = function () { global.Bridge.exportDiagnostics(); };
    $('mDiagClr').onclick = function () {
      global.Bridge.call('clearDiagnostics').then(function () {
        state.diagCount = 0;
        showToast('Журнал очищен');
        renderMore();
      });
    };
  }

  function radioRow(name, val, cur, title, desc) {
    return '<label class="radio-row">'
      + '<input type="radio" name="' + name + '" value="' + val + '"' + (cur === val ? ' checked' : '') + '>'
      + '<div class="setting-row-text"><strong>' + esc(title) + '</strong><small>' + esc(desc) + '</small></div>'
      + '</label>';
  }

  function toggleRow(id, title, desc, checked) {
    return '<label class="setting-row" for="' + id + '">'
      + '<div class="setting-row-text"><strong>' + esc(title) + '</strong><small>' + esc(desc) + '</small></div>'
      + '<span class="switch"><input id="' + id + '" type="checkbox"' + (checked ? ' checked' : '') + '><span class="switch-slider"></span></span>'
      + '</label>';
  }

  function bindSettingToggle(inputId, key) {
    var el = $(inputId);
    if (!el) return;
    el.onchange = function () {
      var v = this.checked ? '1' : '0';
      state.settings[key] = v;
      var o = {};
      o[key] = v;
      global.Bridge.call('saveSettings', o).catch(function () {});
    };
  }

  function openConfirmClearBookmarksSheet(bmCount) {
    var html = '<div class="danger-box">'
      + '<strong>Удалить все закладки (' + bmCount + ')?</strong><br>'
      + 'Все закладки во всех книгах будут удалены без возможности восстановления. Сами книги, прогресс чтения и цитаты останутся.'
      + '</div>'
      + '<label class="confirm-check-row is-danger-check">'
      +   '<input id="chkClearBm" type="checkbox">'
      +   '<span>Подтверждаю удаление всех закладок</span>'
      + '</label>'
      + '<div class="sheet-actions-col">'
      +   '<button id="btnDoClearBm" class="btn btn-danger-solid btn-block" type="button" disabled>Удалить все закладки</button>'
      +   '<button id="btnCancelClearBm" class="btn btn-secondary btn-block" type="button">Отмена</button>'
      + '</div>';
    openSheet('Удаление всех закладок', html, function (body) {
      var chk = body.querySelector('#chkClearBm');
      var go = body.querySelector('#btnDoClearBm');
      chk.onchange = function () { go.disabled = !this.checked; };
      body.querySelector('#btnCancelClearBm').onclick = closeSheet;
      go.onclick = function () {
        if (!chk.checked) return;
        global.Bridge.call('deleteAllBookmarks').then(function (res) {
          state.bookmarks = [];
          state.books.forEach(function (b) { b.bookmarkCount = 0; });
          if (res && res.stats) state.stats = res.stats;
          closeSheet();
          renderMore();
          showToast('Все закладки удалены');
        }).catch(function (e) { showToast(e.message || 'Ошибка при удалении'); });
      };
    });
  }

  function openConfirmClearLibrarySheet(bookCount, bmCount, hlCount) {
    var html = '<div class="danger-box">'
      + '<strong>Полная очистка библиотеки</strong><br>'
      + 'Будут навсегда удалены из Листы: <b>' + esc(pluralRu(bookCount, 'книга', 'книги', 'книг')) + '</b>, '
      + '<b>' + esc(pluralRu(bmCount, 'закладка', 'закладки', 'закладок')) + '</b>, '
      + '<b>' + esc(pluralRu(hlCount, 'цитата', 'цитаты', 'цитат')) + '</b>, а также локальные копии и обложки (' + esc(formatBytes(state.storageBytes)) + ').<br>'
      + '<span style="font-size:12px;color:var(--muted)">Исходные файлы в папках телефона («Загрузки», «Books») затронуты не будут.</span>'
      + '</div>'
      + '<label class="confirm-check-row">'
      +   '<input id="chkClearStats" type="checkbox">'
      +   '<span>Также сбросить статистику времени чтения</span>'
      + '</label>'
      + '<label class="confirm-check-row is-danger-check">'
      +   '<input id="chkClearAllConfirm" type="checkbox">'
      +   '<span>Я понимаю, что это действие нельзя отменить</span>'
      + '</label>'
      + '<div class="sheet-actions-col">'
      +   '<button id="btnBackupFirst" class="btn btn-soft btn-block" type="button">Сначала создать резервную копию</button>'
      +   '<button id="btnDoClearAll" class="btn btn-danger-solid btn-block" type="button" disabled>Удалить всё безвозвратно</button>'
      +   '<button id="btnCancelClearAll" class="btn btn-secondary btn-block" type="button">Отмена</button>'
      + '</div>';
    openSheet('Очистить библиотеку', html, function (body) {
      var chkConfirm = body.querySelector('#chkClearAllConfirm');
      var chkStats = body.querySelector('#chkClearStats');
      var go = body.querySelector('#btnDoClearAll');
      chkConfirm.onchange = function () { go.disabled = !this.checked; };
      body.querySelector('#btnCancelClearAll').onclick = closeSheet;
      body.querySelector('#btnBackupFirst').onclick = function () {
        closeSheet();
        openBackupExportSheet();
      };
      go.onclick = function () {
        if (!chkConfirm.checked) return;
        var clearStats = !!chkStats.checked;
        global.Bridge.call('deleteAllLibraryData', { clearStats: clearStats }).then(function (res) {
          state.books = [];
          state.bookmarks = [];
          state.highlights = [];
          state.extraFilter = null;
          state.selectMode = false;
          state.selectedIds = {};
          state.storageBytes = (res && res.storageBytes !== undefined) ? (Number(res.storageBytes) || 0) : 0;
          if (res && res.collections) state.collections = res.collections;
          if (res && res.stats) state.stats = res.stats;
          syncBatchBar();
          closeSheet();
          renderMore();
          showToast('Все книги и закладки удалены', 3200);
        }).catch(function (e) { showToast(e.message || 'Ошибка при очистке'); });
      };
    });
  }

  function formatTtsSummary() {
    var info = state.ttsInfo;
    if (!info || !info.hasBuiltin) return 'Системный синтез речи Android';
    if (info.engineMode === 'system') return 'Системный TTS Android (встроенный доступен)';
    var tag = info.engineId === 'silero' ? 'Silero AI' : (info.engineId === 'neural' ? 'AI' : 'RHVoice');
    var base = (info.voiceLabel || 'Встроенный') + ' (' + tag + ')';
    if (info.roleMode && info.supportsRoles) base += ' · по ролям';
    return base;
  }

  function openTtsVoiceSheet() {
    function renderInto(info) {
      if (info) state.ttsInfo = info;
      info = state.ttsInfo || { hasBuiltin: false, engineMode: 'system', voices: [] };
      var isBuiltin = info.hasBuiltin && info.engineMode !== 'system';
      var voices = info.voices || [];

      var html = '';
      if (info.hasBuiltin) {
        html += '<div class="tts-engine-badge"><svg class="icon"><use href="#icon-headphones"/></svg><span>' + esc(info.engineTitle || 'Встроенный диктор') + '</span></div>';
        html += '<div class="settings-heading" style="margin-top:10px">Основной голос диктора</div>';
        html += '<div class="settings-group">';
        for (var i = 0; i < voices.length; i++) {
          var v = voices[i];
          var active = isBuiltin && info.voiceId === v.id;
          html += '<button class="setting-row tts-voice-opt' + (active ? ' is-selected' : '') + '" data-tvid="' + esc(v.id) + '" type="button">'
            + '<div class="setting-row-text"><strong>' + esc(v.label) + '</strong><small>' + esc(v.subtitle || '') + '</small></div>'
            + '<span class="tts-radio-dot' + (active ? ' on' : '') + '">' + (active ? '<svg class="icon"><use href="#icon-check"/></svg>' : '') + '</span>'
            + '</button>';
        }
        html += '</div>';

        if (info.supportsRoles) {
          html += '<div class="settings-heading">Диалоги в книгах</div>';
          html += '<div class="settings-group">';
          html += toggleRow('ttsRoleToggle', 'Озвучка по ролям (диалоги)', 'Меняет женский и мужской голос по глаголам речи («сказал» / «сказала»). Эвристика: в репликах без слов автора может иногда ошибаться.', !!info.roleMode);
          html += '</div>';
          if (info.engineId === 'silero' && info.roleMode) {
            html += '<p style="margin:6px 4px 0;font-size:11.5px;color:var(--muted);line-height:1.45">Все 5 голосов Silero v5.6 48 кГц (Ксения ↔ Евгений, Бая ↔ Айдар, Ксения (диктор) ↔ Евгений) работают внутри одной общей модели (~380 МБ ОЗУ) и переключаются мгновенно.</p>';
          } else if (info.engineId === 'neural' && info.roleMode) {
            var isHybridDmitri = (info.voiceId === 'dmitri');
            var roleHint = isHybridDmitri
              ? 'Пара Дмитрий + Ольга: обе модели (~250–300 МБ ОЗУ) держатся в памяти во время чтения и выгружаются при остановке.'
              : 'Голоса 24 кГц (Ольга ↔ Сергей, Татьяна ↔ Алексей) работают внутри одной общей модели (~120 МБ ОЗУ) и переключаются мгновенно.';
            html += '<p style="margin:6px 4px 0;font-size:11.5px;color:var(--muted);line-height:1.45">' + roleHint + '</p>';
          }
        }

        if (info.supportsPitch && isBuiltin) {
          var pitches = [0.85, 0.92, 1.0, 1.08, 1.15];
          var curP = Number(info.pitch) || 1.0;
          html += '<div class="settings-heading">Тембр (высота голоса)</div>';
          html += '<div class="tts-pitch-row">';
          for (var pi = 0; pi < pitches.length; pi++) {
            var pv = pitches[pi];
            var pAct = Math.abs(curP - pv) < 0.03;
            html += '<button class="tts-pitch-pill' + (pAct ? ' active' : '') + '" data-tpitch="' + pv + '" type="button">'
              + (pv === 1.0 ? 'Норма' : pv.toFixed(2).replace(/0$/, '') + '×') + '</button>';
          }
          html += '</div>';
        }
      } else {
        html += '<p style="margin:0 0 12px;font-size:13px;color:var(--muted);line-height:1.5">В этой облегчённой сборке используется системный синтез речи Android.</p>';
      }

      html += '<div class="settings-heading">Альтернативный движок</div>';
      html += '<div class="settings-group">';
      var sysAct = !isBuiltin;
      html += '<button class="setting-row tts-voice-opt' + (sysAct ? ' is-selected' : '') + '" data-tsys="1" type="button">'
        + '<div class="setting-row-text"><strong>Системный TTS Android</strong><small>Движок из настроек телефона (если установлен русский пакет)</small></div>'
        + '<span class="tts-radio-dot' + (sysAct ? ' on' : '') + '">' + (sysAct ? '<svg class="icon"><use href="#icon-check"/></svg>' : '') + '</span>'
        + '</button>';
      html += '<button id="ttsOpenAndroidBtn" class="setting-row" type="button">'
        + '<div class="setting-row-text"><strong>Системные настройки TTS</strong><small>Открыть раздел «Синтез речи» в Android / EMUI</small></div>'
        + '<svg class="icon" style="color:var(--muted)"><use href="#icon-right"/></svg>'
        + '</button>';
      html += '</div>';

      html += '<div class="sheet-actions-col" style="margin-top:14px">'
        + '<button id="ttsSampleBtn" class="btn btn-secondary btn-block" type="button"><svg class="icon" style="margin-right:6px"><use href="#icon-play"/></svg>Прослушать пример голоса</button>'
        + '</div>';

      openSheet('Диктор и озвучка', html, function (body) {
        function updateCfg(patch, msg) {
          global.Bridge.call('setTtsVoiceConfig', patch).then(function (updated) {
            state.ttsInfo = updated || state.ttsInfo;
            if (state.tab === 'more') renderMore();
            if (msg) showToast(msg);
            renderInto(state.ttsInfo);
          }).catch(function () {});
        }

        var vBtns = body.querySelectorAll('[data-tvid]');
        for (var k = 0; k < vBtns.length; k++) {
          vBtns[k].onclick = function () {
            var id = this.getAttribute('data-tvid');
            var nm = this.querySelector('strong') ? this.querySelector('strong').textContent : id;
            updateCfg({ engineMode: 'builtin', voiceId: id }, 'Диктор: ' + nm);
          };
        }

        var sysBtn = body.querySelector('[data-tsys]');
        if (sysBtn) {
          sysBtn.onclick = function () {
            updateCfg({ engineMode: 'system' }, 'Выбран системный TTS Android');
          };
        }

        var roleEl = body.querySelector('#ttsRoleToggle');
        if (roleEl) {
          roleEl.onchange = function () {
            var on = !!this.checked;
            updateCfg({ engineMode: 'builtin', roleMode: on }, on ? 'Озвучка по ролям включена' : 'Озвучка по ролям выключена');
          };
        }

        var pBtns = body.querySelectorAll('[data-tpitch]');
        for (var j = 0; j < pBtns.length; j++) {
          pBtns[j].onclick = function () {
            var pv = parseFloat(this.getAttribute('data-tpitch')) || 1.0;
            updateCfg({ pitch: pv });
          };
        }

        var androidBtn = body.querySelector('#ttsOpenAndroidBtn');
        if (androidBtn) {
          androidBtn.onclick = function () { global.Bridge.openTtsSettings(); };
        }

        var sampleBtn = body.querySelector('#ttsSampleBtn');
        if (sampleBtn) {
          sampleBtn.onclick = function () {
            var rOpen = global.ListaReader && global.ListaReader.isOpen && global.ListaReader.isOpen();
            if (rOpen && global.ListaReader.isTtsPlaying && global.ListaReader.isTtsPlaying()) {
              showToast('Изменения уже применены к текущему чтению');
              return;
            }
            sampleBtn.disabled = true;
            sampleBtn.textContent = 'Воспроизвожу пример…';
            global.Bridge.call('ttsTestSample').catch(function () {});
            setTimeout(function () {
              if (sampleBtn && sampleBtn.parentNode) {
                sampleBtn.disabled = false;
                sampleBtn.innerHTML = '<svg class="icon" style="margin-right:6px"><use href="#icon-play"/></svg>Прослушать пример голоса';
              }
            }, 2500);
          };
        }
      });
    }

    global.Bridge.call('getTtsInfo').then(function (info) {
      renderInto(info);
    }).catch(function () {
      renderInto(state.ttsInfo);
    });
  }

  function openBackupExportSheet() {
    global.Bridge.call('estimateBackup').then(function (est) {
      var html = '<p style="margin:0 0 12px;font-size:13px;color:var(--muted);line-height:1.5">'
        + 'В библиотеке: <strong>' + esc(pluralRu(est.bookCount || 0, 'книга', 'книги', 'книг')) + '</strong>. '
        + 'Резервная копия сохраняет позиции чтения, полки, закладки, цитаты, заметки, статистику и настройки.'
        + '</p>'
        + '<div class="sheet-actions-col">'
        +   '<button id="expZipBtn" class="btn btn-primary btn-block" type="button">Полный ZIP с файлами (≈ ' + formatBytes(est.estimatedZipBytes) + ')</button>'
        +   '<button id="expJsonBtn" class="btn btn-secondary btn-block" type="button">Только метаданные и цитаты JSON (≈ ' + formatBytes(est.estimatedJsonBytes) + ')</button>'
        + '</div>'
        + (est.skippedLargeCount > 0 ? '<p style="font-size:11.5px;color:var(--muted);margin-top:10px">Файлы крупнее 30 МБ (' + est.skippedLargeCount + ' шт.) не встраиваются в ZIP, но их прогресс и закладки сохранятся.</p>' : '');
      openSheet('Экспорт резервной копии', html, function (body) {
        body.querySelector('#expZipBtn').onclick = function () { closeSheet(); global.Bridge.exportBackup(true); };
        body.querySelector('#expJsonBtn').onclick = function () { closeSheet(); global.Bridge.exportBackup(false); };
      });
    });
  }

  // ==================== LAUNCH READER ====================

  function launchReader(bookId, jumpOpts) {
    if (!global.ListaReader || typeof global.ListaReader.open !== 'function') return;
    global.ListaReader.open(bookId, jumpOpts || null);
  }

  function onReaderClosed(pendingFlush) {
    applyAppTheme();
    global.Bridge.setImmersive(false);
    global.Bridge.setBrightness(-1);
    global.Bridge.setKeepScreenOn(false);
    global.Bridge.setOrientation('auto');
    global.Bridge.setReaderState(false, false, false);
    var refresh = function () {
      Promise.all([
        global.Bridge.call('listBooks').catch(function () { return null; }),
        global.Bridge.call('getStats').catch(function () { return null; })
      ]).then(function (res) {
        if (res[0]) state.books = res[0];
        if (res[1]) state.stats = res[1];
        if (state.tab === 'books') renderBooks();
        else if (state.tab === 'quotes') loadAndRenderQuotes();
        else if (state.tab === 'stats') renderStats();
      });
    };
    if (pendingFlush && typeof pendingFlush.then === 'function') {
      pendingFlush.then(refresh, refresh);
    } else {
      refresh();
    }
  }

  // ==================== INTERACTIVE SCAN & IMPORT PICKER (v1.5) ====================

  var SCAN_COVER_PALETTE = ['pine', 'slate', 'cedar', 'clay', 'moss', 'ochre', 'plum', 'sage'];

  function scanColorFor(name) {
    var s = String(name || '');
    var h = 0;
    for (var i = 0; i < s.length; i++) h = ((h * 31) + s.charCodeAt(i)) | 0;
    return SCAN_COVER_PALETTE[Math.abs(h) % SCAN_COVER_PALETTE.length];
  }

  function scanFmtClass(fmt) {
    return 'fmt-' + String(fmt || 'txt').toLowerCase().replace(/[^a-z0-9]/g, '');
  }

  function scanFmtLabel(fmt) {
    return String(fmt || 'FILE').toUpperCase();
  }

  function openScanImportSheet(ev) {
    if (!ev || !ev.items || !ev.items.length) {
      showToast('Поддерживаемые книги не найдены');
      return;
    }
    var scanId = String(ev.scanId || '');
    var items = ev.items.slice();
    var sheetHeading = (ev.title ? (ev.title + ' · ') : 'Найдено · ') + items.length;
    var activeFormats = {}; // empty = All formats
    var selectedMap = {};
    var searchQ = '';
    var viewMode = 'grid'; // 'grid' | 'list'
    var hideImported = false;
    var importedCount = 0;
    var committed = false;
    var thumbObserver = null;

    // Count formats & preselect when picking explicit files
    var fmtCounts = {};
    for (var i = 0; i < items.length; i++) {
      var it = items[i];
      var fk = String(it.format || 'txt').toLowerCase();
      fmtCounts[fk] = (fmtCounts[fk] || 0) + 1;
      if (it.alreadyImported) importedCount++;
      if (ev.preselectAll && !it.alreadyImported) {
        selectedMap[it.idx] = true;
      }
    }
    var fmtKeys = Object.keys(fmtCounts).sort(function (a, b) {
      if (fmtCounts[b] !== fmtCounts[a]) return fmtCounts[b] - fmtCounts[a];
      return a < b ? -1 : 1;
    });

    function hasFormatFilter() {
      return Object.keys(activeFormats).length > 0;
    }

    function getVisibleItems() {
      var q = searchQ.trim().toLowerCase();
      var useFmt = hasFormatFilter();
      var out = [];
      for (var k = 0; k < items.length; k++) {
        var x = items[k];
        if (hideImported && x.alreadyImported) continue;
        var fk = String(x.format || 'txt').toLowerCase();
        if (useFmt && !activeFormats[fk]) continue;
        if (q) {
          var hay = ((x.title || '') + ' ' + (x.name || '') + ' ' + (x.folder || '') + ' ' + fk).toLowerCase();
          if (hay.indexOf(q) === -1) continue;
        }
        out.push(x);
      }
      return out;
    }

    function disconnectThumbObs() {
      if (thumbObserver) {
        try { thumbObserver.disconnect(); } catch (e) {}
        thumbObserver = null;
      }
    }

    var shellHtml = ''
      + '<div class="scan-sticky-top">'
      +   '<div class="scan-search-row">'
      +     '<div class="scan-search-box">'
      +       '<svg class="icon"><use href="#icon-search"/></svg>'
      +       '<input id="scanSearchInput" type="text" placeholder="Поиск по названию или папке…" autocomplete="off">'
      +       '<button id="scanSearchClear" class="scan-search-clear" type="button" hidden aria-label="Очистить"><svg class="icon"><use href="#icon-close"/></svg></button>'
      +     '</div>'
      +     '<button id="scanViewToggle" class="scan-view-btn" type="button" aria-label="Переключить вид"><svg class="icon"><use href="#icon-list"/></svg></button>'
      +   '</div>'
      +   '<div id="scanChipsRow" class="scan-chips-row"></div>'
      +   '<div class="scan-meta-row">'
      +     '<span id="scanShownLabel"></span>'
      +     '<div class="scan-meta-actions">'
      +       (importedCount > 0 ? '<button id="scanOnlyNewBtn" class="scan-link-btn is-pill" type="button">Только новые</button>' : '')
      +       '<button id="scanToggleVisBtn" class="scan-link-btn" type="button">Выбрать все</button>'
      +     '</div>'
      +   '</div>'
      + '</div>'
      + '<div id="scanScrollArea" class="scan-scroll-area"></div>'
      + '<div class="scan-sticky-foot">'
      +   '<div class="scan-foot-summary">'
      +     '<span id="scanFootLeft">Выберите книги для импорта</span>'
      +     '<span id="scanFootRight"></span>'
      +   '</div>'
      +   '<div class="scan-foot-btns">'
      +     '<button id="scanCancelBtn" class="btn btn-secondary" type="button">Отмена</button>'
      +     '<button id="scanImportBtn" class="btn btn-primary" type="button" disabled>Импортировать</button>'
      +   '</div>'
      + '</div>';

    openSheet(sheetHeading, shellHtml, function (body) {
      body.classList.add('is-scan-sheet');
      if (body.parentElement) body.parentElement.classList.add('is-tall');

      var chipsEl = body.querySelector('#scanChipsRow');
      var scrollEl = body.querySelector('#scanScrollArea');
      var shownEl = body.querySelector('#scanShownLabel');
      var toggleVisBtn = body.querySelector('#scanToggleVisBtn');
      var onlyNewBtn = body.querySelector('#scanOnlyNewBtn');
      var viewBtn = body.querySelector('#scanViewToggle');
      var searchInput = body.querySelector('#scanSearchInput');
      var searchClear = body.querySelector('#scanSearchClear');
      var footLeft = body.querySelector('#scanFootLeft');
      var footRight = body.querySelector('#scanFootRight');
      var importBtn = body.querySelector('#scanImportBtn');
      var cancelBtn = body.querySelector('#scanCancelBtn');

      function updateFooterAndMeta(vis) {
        var selCount = 0;
        var selBytes = 0;
        var visSelCount = 0;
        var visSelectable = 0;
        var visMap = {};
        for (var v = 0; v < vis.length; v++) {
          visMap[vis[v].idx] = true;
          if (!vis[v].alreadyImported) visSelectable++;
          if (selectedMap[vis[v].idx]) visSelCount++;
        }
        for (var j = 0; j < items.length; j++) {
          if (selectedMap[items[j].idx]) {
            selCount++;
            selBytes += Number(items[j].size) || 0;
          }
        }
        shownEl.textContent = 'Показано: ' + vis.length + ' из ' + items.length;
        var allVisPicked = (vis.length > 0) && (visSelectable > 0 ? visSelCount >= visSelectable : visSelCount === vis.length);
        toggleVisBtn.textContent = allVisPicked ? 'Снять выбор' : (hasFormatFilter() || searchQ.trim() ? 'Выбрать видимые' : 'Выбрать все');
        toggleVisBtn.disabled = vis.length === 0;

        if (selCount === 0) {
          footLeft.innerHTML = 'Нажмите на карточки, чтобы выбрать книги';
          footRight.textContent = '';
          importBtn.disabled = true;
          importBtn.textContent = 'Импортировать';
        } else {
          var hiddenSel = selCount - visSelCount;
          footLeft.innerHTML = 'Выбрано: <strong>' + esc(pluralRu(selCount, 'книга', 'книги', 'книг')) + '</strong>'
            + (hiddenSel > 0 ? ' <span style="opacity:0.78">(+' + hiddenSel + ' в др. форматах)</span>' : '');
          footRight.textContent = selBytes > 0 ? formatBytes(selBytes) : '';
          importBtn.disabled = false;
          importBtn.textContent = 'Импортировать (' + selCount + ')';
        }
      }

      function renderChips() {
        var allActive = !hasFormatFilter();
        var ch = '<button class="scan-chip' + (allActive ? ' active' : '') + '" data-scan-fmt="all" type="button">'
          + 'Все<span class="scan-chip-cnt">' + items.length + '</span></button>';
        for (var i = 0; i < fmtKeys.length; i++) {
          var fk = fmtKeys[i];
          var isAct = !!activeFormats[fk];
          ch += '<button class="scan-chip' + (isAct ? ' active' : '') + '" data-scan-fmt="' + esc(fk) + '" type="button">'
            + esc(scanFmtLabel(fk)) + '<span class="scan-chip-cnt">' + fmtCounts[fk] + '</span></button>';
        }
        chipsEl.innerHTML = ch;
        var btns = chipsEl.querySelectorAll('[data-scan-fmt]');
        for (var b = 0; b < btns.length; b++) {
          btns[b].onclick = function () {
            var f = this.getAttribute('data-scan-fmt');
            if (f === 'all') {
              activeFormats = {};
            } else {
              if (activeFormats[f]) delete activeFormats[f];
              else activeFormats[f] = true;
              if (Object.keys(activeFormats).length === fmtKeys.length) activeFormats = {};
            }
            renderChips();
            renderItems();
          };
        }
      }

      function loadThumbImg(imgEl) {
        if (!imgEl || imgEl.getAttribute('data-loaded')) return;
        var url = imgEl.getAttribute('data-thumb-url');
        if (!url) return;
        imgEl.setAttribute('data-loaded', '1');
        imgEl.onload = function () { imgEl.classList.add('is-loaded'); };
        imgEl.onerror = function () { imgEl.style.display = 'none'; };
        imgEl.src = url;
      }

      function renderItems() {
        disconnectThumbObs();
        var vis = getVisibleItems();
        viewBtn.innerHTML = '<svg class="icon"><use href="#icon-' + (viewMode === 'grid' ? 'list' : 'grid') + '"/></svg>';

        if (!vis.length) {
          scrollEl.innerHTML = '<div class="scan-empty">По текущему фильтру ничего не найдено</div>';
          updateFooterAndMeta(vis);
          return;
        }

        var html = '';
        if (viewMode === 'grid') {
          html += '<div class="scan-grid">';
          for (var i = 0; i < vis.length; i++) {
            var it = vis[i];
            var sel = !!selectedMap[it.idx];
            var col = scanColorFor(it.name || it.title);
            var thumbUrl = (it.hasThumbProbe && global.Bridge.isNative)
              ? ('https://appassets.lista.app/scan-thumb/' + encodeURIComponent(scanId) + '/' + it.idx)
              : '';
            var folderShort = it.folder ? it.folder.split('/').pop() : '';
            html += '<div class="scan-card-cell">'
              + '<button class="scan-card' + (sel ? ' is-selected' : '') + (it.alreadyImported ? ' is-imported' : '') + '" data-scan-idx="' + it.idx + '" type="button">'
              +   '<div class="scan-cover-wrap">'
              +     '<div class="scan-cover-typo cover-' + col + '">'
              +       '<span class="scan-cover-typo-title">' + esc(it.title || it.name) + '</span>'
              +     '</div>'
              +     (thumbUrl ? '<img class="scan-thumb-img" decoding="async" data-thumb-url="' + esc(thumbUrl) + '" alt="">' : '')
              +     '<span class="scan-fmt-badge ' + scanFmtClass(it.format) + '">' + esc(scanFmtLabel(it.format)) + '</span>'
              +     '<span class="scan-check-dot"><svg class="icon"><use href="#icon-check"/></svg></span>'
              +     (it.alreadyImported ? '<span class="scan-exists-badge">Уже есть</span>' : '')
              +     (it.size > 0 ? '<span class="scan-size-badge">' + esc(formatBytes(it.size)) + '</span>' : '')
              +   '</div>'
              +   '<div class="scan-card-cap">'
              +     '<div class="scan-card-title">' + esc(it.title || it.name) + '</div>'
              +     (folderShort ? '<div class="scan-card-sub">' + esc(folderShort) + '</div>' : '')
              +   '</div>'
              + '</button>'
              + '</div>';
          }
          html += '</div>';
        } else {
          html += '<div class="scan-list">';
          for (var r = 0; r < vis.length; r++) {
            var li = vis[r];
            var lsel = !!selectedMap[li.idx];
            var lcol = scanColorFor(li.name || li.title);
            var lthumb = (li.hasThumbProbe && global.Bridge.isNative)
              ? ('https://appassets.lista.app/scan-thumb/' + encodeURIComponent(scanId) + '/' + li.idx)
              : '';
            var metaParts = [scanFmtLabel(li.format)];
            if (li.size > 0) metaParts.push(formatBytes(li.size));
            if (li.folder) metaParts.push(li.folder);
            if (li.alreadyImported) metaParts.push('уже в библиотеке');
            html += '<button class="scan-list-row' + (lsel ? ' is-selected' : '') + (li.alreadyImported ? ' is-imported' : '') + '" data-scan-idx="' + li.idx + '" type="button">'
              + '<div class="scan-list-thumb">'
              +   '<div class="scan-cover-typo cover-' + lcol + '"><span class="scan-list-thumb-fmt">' + esc(scanFmtLabel(li.format)) + '</span></div>'
              +   (lthumb ? '<img class="scan-thumb-img" decoding="async" data-thumb-url="' + esc(lthumb) + '" alt="">' : '')
              + '</div>'
              + '<div class="scan-list-info">'
              +   '<div class="scan-list-title">' + esc(li.title || li.name) + '</div>'
              +   '<div class="scan-list-meta">' + esc(metaParts.join(' · ')) + '</div>'
              + '</div>'
              + '<span class="scan-check-dot"><svg class="icon"><use href="#icon-check"/></svg></span>'
              + '</button>';
          }
          html += '</div>';
        }

        scrollEl.innerHTML = html;
        scrollEl.scrollTop = 0;

        var cards = scrollEl.querySelectorAll('[data-scan-idx]');
        for (var c = 0; c < cards.length; c++) {
          cards[c].onclick = function () {
            var idx = parseInt(this.getAttribute('data-scan-idx'), 10);
            if (selectedMap[idx]) {
              delete selectedMap[idx];
              this.classList.remove('is-selected');
            } else {
              selectedMap[idx] = true;
              this.classList.add('is-selected');
            }
            updateFooterAndMeta(getVisibleItems());
          };
        }

        var imgs = scrollEl.querySelectorAll('img[data-thumb-url]');
        if (imgs.length) {
          if ('IntersectionObserver' in global) {
            thumbObserver = new IntersectionObserver(function (entries) {
              for (var ei = 0; ei < entries.length; ei++) {
                if (entries[ei].isIntersecting) {
                  loadThumbImg(entries[ei].target);
                  thumbObserver.unobserve(entries[ei].target);
                }
              }
            }, { root: scrollEl, rootMargin: '220px 0px' });
            for (var ii = 0; ii < imgs.length; ii++) thumbObserver.observe(imgs[ii]);
          } else {
            for (var ij = 0; ij < Math.min(imgs.length, 30); ij++) loadThumbImg(imgs[ij]);
          }
        }

        updateFooterAndMeta(vis);
      }

      searchInput.oninput = function () {
        searchQ = this.value || '';
        searchClear.hidden = !searchQ;
        renderItems();
      };
      searchClear.onclick = function () {
        searchQ = '';
        searchInput.value = '';
        this.hidden = true;
        renderItems();
      };
      viewBtn.onclick = function () {
        viewMode = viewMode === 'grid' ? 'list' : 'grid';
        renderItems();
      };
      if (onlyNewBtn) {
        onlyNewBtn.onclick = function () {
          hideImported = !hideImported;
          this.classList.toggle('active', hideImported);
          renderItems();
        };
      }
      toggleVisBtn.onclick = function () {
        var vis = getVisibleItems();
        if (!vis.length) return;
        var visSelectable = 0;
        var visSel = 0;
        for (var i = 0; i < vis.length; i++) {
          if (!vis[i].alreadyImported) visSelectable++;
          if (selectedMap[vis[i].idx]) visSel++;
        }
        var shouldClear = (visSelectable > 0 ? visSel >= visSelectable : visSel === vis.length);
        for (var j = 0; j < vis.length; j++) {
          if (shouldClear) {
            delete selectedMap[vis[j].idx];
          } else if (!vis[j].alreadyImported || visSelectable === 0) {
            selectedMap[vis[j].idx] = true;
          }
        }
        var nodes = scrollEl.querySelectorAll('[data-scan-idx]');
        for (var k = 0; k < nodes.length; k++) {
          var id = parseInt(nodes[k].getAttribute('data-scan-idx'), 10);
          nodes[k].classList.toggle('is-selected', !!selectedMap[id]);
        }
        updateFooterAndMeta(vis);
      };
      cancelBtn.onclick = closeSheet;
      importBtn.onclick = function () {
        var chosen = [];
        for (var i = 0; i < items.length; i++) {
          if (selectedMap[items[i].idx]) chosen.push(items[i].idx);
        }
        if (!chosen.length) return;
        committed = true;
        disconnectThumbObs();
        closeSheet();
        setProgressPill('Импортирую выбранные (' + chosen.length + ')…');
        global.Bridge.call('confirmScanImport', { scanId: scanId, indices: chosen }).then(function (ok) {
          if (ok === false) {
            setProgressPill('');
            showToast('Сессия сканирования устарела, выберите папку снова');
          }
        }).catch(function () {
          setProgressPill('');
          showToast('Не удалось запустить импорт');
        });
      };

      renderChips();
      renderItems();
    }, function () {
      disconnectThumbObs();
      if (!committed && scanId) {
        global.Bridge.call('cancelScanSession', { scanId: scanId }).catch(function () {});
      }
    });
  }

  // ==================== NATIVE EVENTS ====================

  function bindNativeEvents() {
    global.Bridge.on('importProgress', function (ev) {
      setProgressPill((ev && ev.text) || 'Импорт…');
    });

    global.Bridge.on('folderScanReady', function (ev) {
      setProgressPill('');
      openScanImportSheet(ev);
    });

    global.Bridge.on('importDone', function (ev) {
      setProgressPill('');
      if (ev && ev.books) state.books = ev.books;
      if (ev && ev.storageBytes !== undefined) state.storageBytes = Number(ev.storageBytes) || 0;
      if (state.tab === 'books') renderBooks();
      else if (state.tab === 'shelves') renderShelves();
      else if (state.tab === 'more') renderMore();

      if (ev.folderEmpty) {
        showToast('В выбранной папке не найдено поддерживаемых книг');
      } else if (ev.relinked) {
        showToast('Связь с файлом восстановлена');
      } else {
        var parts = [];
        if (ev.added > 0) parts.push('добавлено: ' + ev.added);
        if (ev.duplicates > 0) parts.push('уже в библиотеке: ' + ev.duplicates);
        if (ev.skipped > 0) parts.push('пропущено: ' + ev.skipped);
        if (ev.failed > 0) parts.push('ошибок: ' + ev.failed);
        var msg = parts.length ? ('Готово — ' + parts.join(', ')) : (ev.lastError || 'Не удалось добавить файл');
        if (ev.failed > 0 && ev.added === 0 && ev.lastError) msg = ev.lastError;
        showToast(msg, 3400);
      }

      if (ev.autoOpen && ev.lastBookId) {
        launchReader(ev.lastBookId);
      }
    });

    global.Bridge.on('backupDone', function (ev) {
      setProgressPill('');
      if (!ev || !ev.ok) {
        showToast((ev && ev.error) || 'Ошибка резервного копирования', 3400);
        return;
      }
      if (ev.action === 'export') {
        var sm = ev.summary || {};
        showToast(sm.includeFiles
          ? ('ZIP-копия сохранена (книг: ' + (sm.books || 0) + ', файлов: ' + (sm.filesEmbedded || 0) + ')')
          : ('JSON-копия сохранена (книг: ' + (sm.books || 0) + ')'), 3200);
      } else if (ev.action === 'import') {
        if (ev.books) state.books = ev.books;
        if (ev.collections) state.collections = ev.collections;
        if (ev.settings) state.settings = ev.settings;
        if (ev.stats) state.stats = ev.stats;
        if (ev.storageBytes !== undefined) state.storageBytes = Number(ev.storageBytes) || 0;
        applyAppTheme();
        setTab(state.tab);
        var im = ev.summary || {};
        showToast('Восстановлено книг: ' + (im.booksImported || 0) + ', закладок: ' + (im.bookmarksImported || 0) + ', цитат: ' + (im.highlightsImported || 0), 3600);
      }
    });

    global.Bridge.on('toast', function (ev) {
      showToast(ev && ev.message);
    });

    global.Bridge.on('tts', function (ev) {
      if (global.ListaReader && global.ListaReader.onTtsEvent) {
        global.ListaReader.onTtsEvent(ev);
      }
    });
    global.Bridge.on('pdfText', function (ev) {
      if (global.ListaReader && global.ListaReader.onPdfTextEvent) {
        global.ListaReader.onPdfTextEvent(ev);
      }
    });
  }

  // ==================== INIT ====================

  function init() {
    // Top bar
    $('brandBtn').onclick = function () {
      state.extraFilter = null;
      state.statusFilter = 'all';
      setTab('books');
    };
    $('topThemeToggle').onclick = toggleAppTheme;
    $('topAddBtn').onclick = openAddMenu;
    $('topSearchToggle').onclick = function () {
      if (state.searchOpen) {
        closeAndResetSearch(true);
      } else {
        state.searchOpen = true;
        $('libSearchBar').hidden = false;
        $('libSearchInput').focus();
      }
    };
    $('libSearchInput').oninput = function () {
      state.searchQuery = this.value;
      $('libSearchClear').hidden = !this.value;
      renderBooks();
    };
    $('libSearchClear').onclick = function () {
      state.searchQuery = '';
      $('libSearchInput').value = '';
      this.hidden = true;
      renderBooks();
      $('libSearchInput').focus();
    };

    // Multi-select batch action bar
    $('batchShelfBtn').onclick = openBatchShelfSheet;
    $('batchDelBtn').onclick = openBatchDeleteSheet;
    $('batchCancelBtn').onclick = function () { exitSelectMode(true); };

    // Bottom nav
    var navBtns = document.querySelectorAll('.bottom-nav .nav-item');
    for (var i = 0; i < navBtns.length; i++) {
      navBtns[i].onclick = function () { setTab(this.getAttribute('data-tab')); };
    }

    // Bottom sheet close
    $('sheetCloseBtn').onclick = closeSheet;
    $('sheetBackdrop').onclick = function (e) {
      if (e.target === $('sheetBackdrop')) closeSheet();
    };

    bindNativeEvents();

    global.Bridge.call('getInitialState').then(function (data) {
      if (data) {
        state.books = data.books || [];
        state.collections = data.collections || [];
        state.settings = data.settings || {};
        state.stats = data.stats || null;
        state.diagEnabled = !!data.diagEnabled;
        state.diagCount = Number(data.diagCount) || 0;
        state.storageBytes = Number(data.storageBytes) || 0;
        if (data.device) state.device = data.device;
        if (data.ttsInfo) state.ttsInfo = data.ttsInfo;
        if (state.settings.viewMode === 'list' || state.settings.viewMode === 'grid') state.viewMode = state.settings.viewMode;
        if (state.settings.sortBy) state.sortBy = state.settings.sortBy;
      }
      applyAppTheme();
      renderBooks();
      global.Bridge.appReady();
    }).catch(function () {
      applyAppTheme();
      renderBooks();
      global.Bridge.appReady();
    });
  }

  // Global hook called by Android MainActivity & ListaReader
  global.ListaApp = {
    state: state,
    THEMES: THEMES,
    THEME_ORDER: THEME_ORDER,
    getTheme: getResolvedAppTheme,
    setTheme: setAppTheme,
    buildThemeSwatchesHtml: buildThemeSwatchesHtml,
    esc: esc,
    showToast: showToast,
    openSheet: openSheet,
    closeSheet: closeSheet,
    openTtsVoiceSheet: openTtsVoiceSheet,
    isSheetOpen: function () { return sheetOpen; },
    formatBytes: formatBytes,
    formatDate: formatDate,
    formatDuration: formatDuration,
    onReaderClosed: onReaderClosed,
    onBridgeReply: function (reqId, res) { global.Bridge.onReply(reqId, res); },
    onNativeEvent: function (name, payload) { global.Bridge.emit(name, payload); },
    onVolumeTurn: function (dir) {
      if (global.ListaReader && global.ListaReader.isOpen()) {
        global.ListaReader.onVolumeTurn(dir);
      }
    },
    onAppPause: function () {
      if (global.ListaReader && global.ListaReader.onPause) global.ListaReader.onPause();
    },
    onAppResume: function () {
      if (global.ListaReader && global.ListaReader.onResume) global.ListaReader.onResume();
    },
    onBackPressed: function () {
      if (sheetOpen) { closeSheet(); return true; }
      if (global.ListaReader && global.ListaReader.isOpen()) {
        return global.ListaReader.onBack();
      }
      if (state.selectMode) {
        exitSelectMode(true);
        return true;
      }
      if (state.searchOpen || state.searchQuery) {
        closeAndResetSearch(true);
        return true;
      }
      if (state.extraFilter) {
        state.extraFilter = null;
        renderBooks();
        return true;
      }
      if (state.tab !== 'books') {
        setTab('books');
        return true;
      }
      return false;
    }
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})(window);
