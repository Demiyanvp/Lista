'use strict';

/**
 * Promise wrapper over Android @JavascriptInterface (window.ListaBridge).
 * Inside the APK, every call routes directly to native SQLite, SAF, PdfRenderer, and TTS.
 * When opened in a standard desktop browser for preview/testing (no window.ListaBridge),
 * a lightweight in-memory mock handles calls so UI flows can be inspected end-to-end.
 */
(function (global) {
  var isNative = !!(global.ListaBridge && typeof global.ListaBridge.callAsync === 'function');
  var pending = {};
  var seq = 0;
  var eventHandlers = {};

  function call(method, payload) {
    if (isNative) {
      return new Promise(function (resolve, reject) {
        var reqId = 'r' + (++seq);
        pending[reqId] = { resolve: resolve, reject: reject };
        try {
          global.ListaBridge.callAsync(reqId, method, JSON.stringify(payload || {}));
        } catch (err) {
          delete pending[reqId];
          reject(err);
        }
      });
    }
    return mockCall(method, payload || {});
  }

  function onReply(reqId, response) {
    var entry = pending[reqId];
    if (!entry) return;
    delete pending[reqId];
    if (response && response.ok) {
      entry.resolve(response.data);
    } else {
      entry.reject(new Error((response && response.error) || 'Ошибка операции'));
    }
  }

  function on(eventName, fn) {
    if (!eventHandlers[eventName]) eventHandlers[eventName] = [];
    eventHandlers[eventName].push(fn);
  }

  function emit(eventName, payload) {
    var list = eventHandlers[eventName];
    if (!list) return;
    for (var i = 0; i < list.length; i++) {
      try { list[i](payload); } catch (e) {}
    }
  }

  function safeNative(fnName) {
    if (!isNative || typeof global.ListaBridge[fnName] !== 'function') return;
    var args = Array.prototype.slice.call(arguments, 1);
    try {
      global.ListaBridge[fnName].apply(global.ListaBridge, args);
    } catch (e) {}
  }

  // ==================== Browser-only Mock (inactive in APK) ====================
  var mockState = null;
  function getMock() {
    if (mockState) return mockState;
    var emptyParam = global.location && global.location.search && global.location.search.indexOf('empty=1') >= 0;
    var now = Date.now();
    var demoChapters = [
      {
        index: 0,
        title: 'Добро пожаловать в Листу',
        charCount: 1240,
        html: '<h2 class="chapter-title">Добро пожаловать в Листу</h2>'
          + '<blockquote class="fb2-epigraph"><p>Книга — тихое место, которое всегда с тобой.</p><p class="fb2-text-author">Заметка на полях</p></blockquote>'
          + '<p>Привет! Это встроенная книга, чтобы вы могли сразу проверить все возможности приложения на смартфоне Huawei Y9a — ещё до того, как добавите собственную библиотеку.</p>'
          + '<h4 class="fb2-subtitle">Основные жесты при чтении</h4>'
          + '<p><strong>Центр экрана</strong> — показать или скрыть панели управления и системные полосы (полноэкранный режим).</p>'
          + '<p><strong>Левый и правый края</strong> — в режиме «Книга» листают страницы назад и вперёд. Также работают плавные свайпы и <strong>кнопки громкости</strong><a href="#" class="lista-note-ref" data-lista-note="n1">[1]</a>.</p>'
          + '<p><strong>Свайп по левому краю вверх/вниз</strong> — плавная регулировка яркости экрана прямо во время чтения, независимо от системной яркости.</p>'
          + '<p><strong>Долгое нажатие на слово</strong> — выделение цитаты в один из четырёх оттенков, добавление личной заметки, копирование или отправка.</p>'
          + '<p>Во вкладке <strong>«Настройки»</strong> или по кнопке <strong>Aa</strong> доступны <strong>шесть единых тем</strong> — «Светлая», «Бумага», «Сепия», «Тёмная», <strong>«Дискорд»</strong> и «Ночь» (AMOLED). Во время чтения вслух нажмите <strong>«Свернуть»</strong>, чтобы убрать панель в нижнюю строку статуса и не перекрывать текст.</p>'
          + '<div class="fb2-break"></div>'
          + '<div class="fb2-poem"><div class="fb2-stanza">'
          + '<p class="fb2-verse">Тихо шелестит страница,</p>'
          + '<p class="fb2-verse">Свет вечерний мягок, тёпл.</p>'
          + '<p class="fb2-verse">Пусть история продлится,</p>'
          + '<p class="fb2-verse">Пока ветер бьёт в окно.</p>'
          + '</div></div>'
      },
      {
        index: 1,
        title: 'Размазня',
        charCount: 3000,
        html: '<h2 class="chapter-title">Размазня</h2>'
          + '<h4 class="fb2-subtitle">А. П. Чехов · 1883</h4>'
          + '<p>На днях я пригласил к себе в кабинет гувернантку<a href="#" class="lista-note-ref" data-lista-note="n3">[3]</a> моих детей, Юлию Васильевну. Нужно было посчитаться.</p>'
          + '<p>— Садитесь, Юлия Васильевна! — сказал я ей. — Давайте посчитаемся. Вам наверное нужны деньги, а вы такая церемонная, что сами не спросите… Ну-с… Договорились мы с вами по тридцати рублей в месяц…</p>'
          + '<p>— По сорока…</p>'
          + '<p>— Нет, по тридцати… У меня записано… Я всегда платил гувернанткам по тридцати. Ну-с, прожили вы два месяца…</p>'
          + '<p>— Два месяца и пять дней…</p>'
          + '<p>— Ровно два месяца… У меня так записано. Следует вам, значит, шестьдесят рублей…</p>'
          + '<p>— Я не брала, — шепнула Юлия Васильевна.</p>'
          + '<p>— Но у меня записано!</p>'
          + '<p>— Я раз только брала, — сказала она дрожащим голосом. — Я у вашей супруги взяла три рубля… Больше не брала…</p>'
          + '<p>— Merci<a href="#" class="lista-note-ref" data-lista-note="n4">[4]</a>, — прошептала она.</p>'
          + '<p>— За что же merci? — спросил я.</p>'
          + '<p>— За деньги…</p>'
          + '<p>— Но ведь я же вас обобрал, чёрт возьми, ограбил! Ведь я украл у вас! За что же merci?</p>'
          + '<p>— В других местах мне и вовсе не давали…</p>'
          + '<p>Я попросил у нее прощение за жестокий урок и отдал ей, к великому ее удивлению, все восемьдесят.</p>'
      },
      {
        index: 2,
        title: 'Шуточка',
        charCount: 3600,
        html: '<h2 class="chapter-title">Шуточка</h2>'
          + '<h4 class="fb2-subtitle">А. П. Чехов · 1886</h4>'
          + '<p>Ясный, зимний полдень… Мороз крепок, трещит, и у Наденьки, которая держит меня под руку, покрываются серебристым инеем кудри на висках.</p>'
          + '<p>— Съедемте вниз, Надежда Петровна! — умоляю я. — Один только раз! Уверяю вас, мы останемся целы и невредимы.</p>'
          + '<p>— Я люблю вас, Надя! — говорю я вполголоса.</p>'
          + '<p>— Ни за что в другой раз не поеду, — говорит она, глядя на меня широкими, полными ужаса глазами. — Ни за что на свете! Я едва не умерла!</p>'
          + '<p>— Знаете что? — говорит она, не глядя на меня.</p>'
          + '<p>— Что? — спрашиваю я.</p>'
          + '<p>— Давайте ещё раз… прокатим.</p>'
      }
    ];
    mockState = {
      settings: { storageMode: 'hybrid', dailyGoalMin: '30', volumeKeys: '1', keepScreenOn: '1' },
      collections: [
        { id: 'col-want', name: 'Хочу прочитать', color: 'sage', bookCount: emptyParam ? 0 : 2 },
        { id: 'col-classics', name: 'Классика', color: 'ochre', bookCount: emptyParam ? 0 : 2 },
        { id: 'col-sf', name: 'Фантастика', color: 'sky', bookCount: emptyParam ? 0 : 1 }
      ],
      books: emptyParam ? [] : [
        {
          id: 'sample-chekhov-lista', title: 'Рассказы и знакомство с Листой', author: 'Антон Павлович Чехов',
          series: 'Библиотека классики', seriesIndex: 1, genres: ['Русская классика', 'Юмор'], genresText: 'Русская классика, Юмор',
          description: 'Небольшая книга-знакомство с возможностями читалки «Листа» и два классических рассказа А. П. Чехова.',
          language: 'ru', publisher: 'Листа · Демо', pubYear: '1884', format: 'fb2', fileName: 'Chekhov_Lista_Demo.fb2',
          fileSize: 14820, storageMode: 'copy', coverUrl: '', coverColor: 'pine', totalUnits: 3, charCount: 5690,
          currentUnit: 1, unitProgress: 0.25, overallProgress: 0.42, status: 'reading', favorite: true, rating: 5,
          markdownEnabled: false, rtlMode: false, addedAt: now - 86400000 * 3, lastOpenedAt: now - 1800000,
          totalReadSec: 1620, isMissing: false, collectionIds: ['col-classics'], bookmarkCount: 1, highlightCount: 2, sourceFolder: 'Встроенная'
        },
        {
          id: 'b-master', title: 'Мастер и Маргарита', author: 'Михаил Булгаков',
          series: 'Библиотека классики', seriesIndex: 2, genres: ['Русская классика', 'Мистика'], genresText: 'Русская классика, Мистика',
          description: 'Роман о любви, творчестве и вечном противостоянии света и тени в Москве 1930-х годов.',
          language: 'ru', publisher: 'Азбука', pubYear: '1967', format: 'epub', fileName: 'Master_i_Margarita.epub',
          fileSize: 942100, storageMode: 'copy', coverUrl: '', coverColor: 'plum', totalUnits: 32, charCount: 685000,
          currentUnit: 12, unitProgress: 0.4, overallProgress: 0.38, status: 'reading', favorite: true, rating: 5,
          markdownEnabled: false, rtlMode: false, addedAt: now - 86400000 * 7, lastOpenedAt: now - 86400000,
          totalReadSec: 7800, isMissing: false, collectionIds: ['col-classics'], bookmarkCount: 0, highlightCount: 0, sourceFolder: 'Books'
        },
        {
          id: 'b-picnic', title: 'Пикник на обочине', author: 'Аркадий и Борис Стругацкие',
          series: '', seriesIndex: 0, genres: ['Фантастика'], genresText: 'Фантастика',
          description: 'Философская научно-фантастическая повесть о Зоне посещения и сталкере Рэдрике Шухарте.',
          language: 'ru', publisher: 'АСТ', pubYear: '1972', format: 'fb2.zip', fileName: 'Piknik.fb2.zip',
          fileSize: 285400, storageMode: 'link', coverUrl: '', coverColor: 'moss', totalUnits: 5, charCount: 290000,
          currentUnit: 0, unitProgress: 0, overallProgress: 0, status: 'planned', favorite: false, rating: 0,
          markdownEnabled: false, rtlMode: false, addedAt: now - 86400000 * 2, lastOpenedAt: 0,
          totalReadSec: 0, isMissing: false, collectionIds: ['col-want', 'col-sf'], bookmarkCount: 0, highlightCount: 0, sourceFolder: 'Downloads'
        },
        {
          id: 'b-design', title: 'Дизайн привычных вещей', author: 'Дональд Норман',
          series: '', seriesIndex: 0, genres: ['Нон-фикшн', 'Дизайн'], genresText: 'Нон-фикшн, Дизайн',
          description: 'Классическая книга о том, почему одни интерфейсы и предметы понятны сразу, а другие раздражают.',
          language: 'ru', publisher: 'МИФ', pubYear: '2018', format: 'pdf', fileName: 'Norman_Design.pdf',
          fileSize: 8420000, storageMode: 'copy', coverUrl: '', coverColor: 'slate', totalUnits: 368, charCount: 0,
          currentUnit: 367, unitProgress: 1, overallProgress: 1.0, status: 'finished', favorite: false, rating: 4,
          markdownEnabled: false, rtlMode: false, addedAt: now - 86400000 * 20, lastOpenedAt: now - 86400000 * 5,
          totalReadSec: 14400, isMissing: false, collectionIds: [], bookmarkCount: 0, highlightCount: 0, sourceFolder: 'Books'
        },
        {
          id: 'b-notes', title: 'Заметки о садоводстве', author: 'Личный документ',
          series: '', seriesIndex: 0, genres: ['Заметки'], genresText: 'Заметки',
          description: '', language: 'ru', publisher: '', pubYear: '2026', format: 'md', fileName: 'garden.md',
          fileSize: 19400, storageMode: 'copy', coverUrl: '', coverColor: 'sage', totalUnits: 1, charCount: 12000,
          currentUnit: 0, unitProgress: 0, overallProgress: 0.12, status: 'reading', favorite: false, rating: 0,
          markdownEnabled: true, rtlMode: false, addedAt: now - 86400000, lastOpenedAt: now - 43200000,
          totalReadSec: 420, isMissing: false, collectionIds: ['col-want'], bookmarkCount: 0, highlightCount: 0, sourceFolder: 'Documents'
        },
        {
          id: 'b-contract', title: 'Путеводитель по Кавказу', author: 'И. М. Соколов',
          series: 'Маршруты юга', seriesIndex: 1, genres: ['Путешествия'], genresText: 'Путешествия',
          description: 'Справочник горных троп Краснодарского края и Адыгеи.', language: 'ru', publisher: '', pubYear: '2025',
          format: 'docx', fileName: 'kavkaz.docx', fileSize: 1540000, storageMode: 'copy', coverUrl: '', coverColor: 'ochre',
          totalUnits: 6, charCount: 95000, currentUnit: 0, unitProgress: 0, overallProgress: 0, status: 'unread',
          favorite: false, rating: 0, markdownEnabled: false, rtlMode: false, addedAt: now - 86400000 * 4, lastOpenedAt: 0,
          totalReadSec: 0, isMissing: false, collectionIds: [], bookmarkCount: 0, highlightCount: 0, sourceFolder: 'Downloads'
        }
      ],
      bookmarks: emptyParam ? [] : [
        { id: 'bm-1', bookId: 'sample-chekhov-lista', bookTitle: 'Рассказы и знакомство с Листой', bookAuthor: 'А. П. Чехов', unitIndex: 1, unitProgress: 0.25, overallProgress: 0.42, label: 'Разговор в кабинете', excerpt: 'На днях я пригласил к себе в кабинет гувернантку моих детей, Юлию Васильевну…', createdAt: now - 3600000 }
      ],
      highlights: emptyParam ? [] : [
        { id: 'hl-1', bookId: 'sample-chekhov-lista', bookTitle: 'Рассказы и знакомство с Листой', bookAuthor: 'А. П. Чехов', unitIndex: 0, unitTitle: 'Добро пожаловать в Листу', quote: 'Книга — тихое место, которое всегда с тобой.', note: 'Отличная фраза для начала дня', color: 'sage', overallProgress: 0.08, createdAt: now - 7200000 },
        { id: 'hl-2', bookId: 'sample-chekhov-lista', bookTitle: 'Рассказы и знакомство с Листой', bookAuthor: 'А. П. Чехов', unitIndex: 1, unitTitle: 'Размазня', quote: 'Я попросил у нее прощение за жестокий урок и отдал ей, к великому ее удивлению, все восемьдесят.', note: '', color: 'honey', overallProgress: 0.48, createdAt: now - 3200000 }
      ],
      demoChapters: demoChapters,
      footnotes: {
        n1: '<p><strong>1.</strong> Перелистывание кнопками громкости включается в меню «Aa» или во вкладке «Настройки».</p>',
        n3: '<p><strong>3.</strong> Гувернантка — домашняя воспитательница и учительница детей в дворянских семьях XIX века.</p>',
        n4: '<p><strong>4.</strong> Merci (фр. «мерси») — спасибо, благодарю.</p>'
      },
      extraTodaySec: 0,
      extraTodayPages: 0,
      diagEnabled: false,
      diagCount: 0
    };
    return mockState;
  }

  function mockStats(ms) {
    var goal = parseInt(ms.settings.dailyGoalMin || '30', 10) || 30;
    var addSec = ms.extraTodaySec || 0;
    var addPages = ms.extraTodayPages || 0;
    return {
      dailyGoalMin: goal,
      todaySec: (ms.books.length ? 1320 : 0) + addSec,
      todayPages: (ms.books.length ? 28 : 0) + addPages,
      totalSec: (ms.books.length ? 24240 : 0) + addSec,
      totalPages: (ms.books.length ? 492 : 0) + addPages,
      streakDays: ms.books.length ? 5 : 0,
      activeDays: ms.books.length ? 14 : 0,
      totalBooks: ms.books.length,
      readingBooks: ms.books.filter(function (b) { return b.status === 'reading'; }).length,
      finishedBooks: ms.books.filter(function (b) { return b.status === 'finished'; }).length,
      totalQuotes: ms.highlights.length,
      totalBookmarks: ms.bookmarks.length,
      week: [
        { label: 'Пн', seconds: ms.books.length ? 900 : 0, isToday: false },
        { label: 'Вт', seconds: ms.books.length ? 2100 : 0, isToday: false },
        { label: 'Ср', seconds: ms.books.length ? 1500 : 0, isToday: false },
        { label: 'Чт', seconds: ms.books.length ? 600 : 0, isToday: false },
        { label: 'Пт', seconds: ms.books.length ? 2400 : 0, isToday: false },
        { label: 'Сб', seconds: ms.books.length ? 1860 : 0, isToday: false },
        { label: 'Вс', seconds: ms.books.length ? 1320 : 0, isToday: true }
      ],
      topBooks: ms.books.filter(function (b) { return b.totalReadSec > 0; })
        .sort(function (a, b) { return b.totalReadSec - a.totalReadSec; })
        .slice(0, 5)
        .map(function (b) { return { id: b.id, title: b.title, author: b.author, seconds: b.totalReadSec, progress: b.overallProgress, coverColor: b.coverColor }; })
    };
  }

  function mockCall(method, p) {
    var ms = getMock();
    return new Promise(function (resolve) {
      setTimeout(function () {
        if (method === 'getInitialState') {
          resolve({
            books: ms.books.slice(),
            collections: ms.collections.slice(),
            settings: Object.assign({}, ms.settings),
            stats: mockStats(ms),
            diagEnabled: ms.diagEnabled,
            diagCount: ms.diagCount,
            storageBytes: 11221720,
            ttsInfo: ms.ttsInfo || (ms.ttsInfo = {
              hasBuiltin: true,
              engineId: 'silero',
              engineTitle: 'Silero v5.6 · нейросеть 48 кГц (офлайн)',
              licenseNote: 'Встроенный диктор: Silero TTS v5.6 RU (5 голосов, 48 кГц + BERT-ударения) · CC BY-NC-SA 4.0 (некоммерческое использование)',
              supportsPitch: false,
              supportsRoles: true,
              engineMode: 'builtin',
              voiceId: 'xenia',
              voiceLabel: 'Ксения',
              roleMode: true,
              pitch: 1.0,
              rate: 1.0,
              voices: [
                { id: 'xenia', label: 'Ксения', gender: 'female', subtitle: 'Silero v5.6 · мягкий, живой · 48 кГц' },
                { id: 'eugene', label: 'Евгений', gender: 'male', subtitle: 'Silero v5.6 · выразительный · 48 кГц' },
                { id: 'baya', label: 'Бая', gender: 'female', subtitle: 'Silero v5.6 · тёплый, плавный · 48 кГц' },
                { id: 'kseniya', label: 'Ксения (диктор)', gender: 'female', subtitle: 'Silero v5.6 · чёткий студийный · 48 кГц' },
                { id: 'aidar', label: 'Айдар', gender: 'male', subtitle: 'Silero v5.6 · классический · 48 кГц' }
              ]
            }),
            device: { appVersion: '1.6.0-neural', model: 'HUAWEI Y9a (FRL-L22)', androidVersion: '10', sdkInt: 29 }
          });
        } else if (method === 'listBooks') {
          resolve(ms.books.slice());
        } else if (method === 'ensureSampleBook') {
          var existing = ms.books.filter(function (b) { return b.id === 'sample-chekhov-lista'; })[0];
          if (!existing) {
            existing = {
              id: 'sample-chekhov-lista', title: 'Рассказы и знакомство с Листой', author: 'Антон Павлович Чехов',
              series: 'Библиотека классики', seriesIndex: 1, genres: ['Русская классика', 'Юмор'], genresText: 'Русская классика, Юмор',
              description: 'Книга-знакомство с возможностями Листы и рассказы А. П. Чехова.',
              language: 'ru', format: 'fb2', fileName: 'Chekhov_Lista_Demo.fb2', fileSize: 14820, storageMode: 'copy',
              coverUrl: '', coverColor: 'pine', totalUnits: 3, charCount: 5690, currentUnit: 0, unitProgress: 0, overallProgress: 0,
              status: 'unread', favorite: false, rating: 0, markdownEnabled: false, rtlMode: false,
              addedAt: Date.now(), lastOpenedAt: 0, totalReadSec: 0, isMissing: false, collectionIds: [], bookmarkCount: 0, highlightCount: 0
            };
            ms.books.unshift(existing);
          }
          resolve(existing);
        } else if (method === 'openBook') {
          var bk = ms.books.filter(function (b) { return b.id === p.bookId; })[0] || ms.books[0];
          if (bk && bk.format === 'pdf') {
            var pc = bk.totalUnits || 277;
            var ratios = [];
            for (var ri = 0; ri < pc; ri++) ratios.push(0.7071);
            resolve({
              book: bk,
              renderKind: 'pdf',
              pageCount: pc,
              pageRatios: ratios,
              bookmarks: ms.bookmarks.filter(function (x) { return x.bookId === bk.id; }),
              highlights: ms.highlights.filter(function (x) { return x.bookId === bk.id; })
            });
            return;
          }
          var offset = 0;
          var chMeta = ms.demoChapters.map(function (c) {
            var o = { index: c.index, title: c.title, charCount: c.charCount, charOffset: offset };
            offset += c.charCount;
            return o;
          });
          resolve({
            book: bk,
            renderKind: 'reflow',
            toc: ms.demoChapters.map(function (c) { return { title: c.title, chapterIndex: c.index, level: 0, anchor: '' }; }),
            chapters: chMeta,
            totalChars: offset,
            footnoteCount: 2,
            bookmarks: ms.bookmarks.filter(function (x) { return x.bookId === bk.id; }),
            highlights: ms.highlights.filter(function (x) { return x.bookId === bk.id; })
          });
        } else if (method === 'getChapter') {
          var ch = ms.demoChapters[Math.max(0, Math.min(p.index || 0, ms.demoChapters.length - 1))];
          resolve(Object.assign({ totalChapters: ms.demoChapters.length }, ch));
        } else if (method === 'getFootnote') {
          var fn = ms.footnotes[p.noteId];
          resolve(fn ? { found: true, html: fn } : { found: false });
        } else if (method === 'searchBook') {
          var q = (p.query || '').trim().toLowerCase();
          var hits = [];
          if (q.length >= 2) {
            ms.demoChapters.forEach(function (c) {
              var plain = c.html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ');
              var pos = plain.toLowerCase().indexOf(q);
              if (pos >= 0) {
                hits.push({
                  chapterIndex: c.index, chapterTitle: c.title, occurrence: 0,
                  charRatio: pos / plain.length,
                  before: (pos > 40 ? '…' : '') + plain.slice(Math.max(0, pos - 40), pos),
                  match: plain.slice(pos, pos + q.length),
                  after: plain.slice(pos + q.length, pos + q.length + 55) + '…'
                });
              }
            });
          }
          resolve(hits);
        } else if (method === 'recordSession') {
          var ds = Math.max(0, Number(p.seconds) || 0);
          var dp = Math.max(0, Number(p.pages) || 0);
          ms.extraTodaySec = (ms.extraTodaySec || 0) + ds;
          ms.extraTodayPages = (ms.extraTodayPages || 0) + dp;
          ms.books.forEach(function (b) {
            if (b.id === p.bookId) b.totalReadSec = (b.totalReadSec || 0) + ds;
          });
          resolve(true);
        } else if (method === 'saveProgress') {
          ms.books.forEach(function (b) {
            if (b.id === p.bookId) {
              b.currentUnit = p.unit;
              b.unitProgress = p.unitProgress;
              b.overallProgress = p.overallProgress;
              if (p.markOpened) b.lastOpenedAt = Date.now();
              if (b.status === 'unread' && p.overallProgress > 0.01) b.status = 'reading';
            }
          });
          resolve(true);
        } else if (method === 'updateBook') {
          var target = null;
          ms.books.forEach(function (b) {
            if (b.id === p.bookId) {
              Object.keys(p).forEach(function (k) {
                if (k !== 'bookId') b[k] = p[k];
              });
              if (p.genresText !== undefined) {
                b.genres = p.genresText ? p.genresText.split(',').map(function (s) { return s.trim(); }).filter(Boolean) : [];
              }
              target = b;
            }
          });
          resolve(target);
        } else if (method === 'deleteBook') {
          ms.books = ms.books.filter(function (b) { return b.id !== p.bookId; });
          ms.bookmarks = ms.bookmarks.filter(function (x) { return x.bookId !== p.bookId; });
          ms.highlights = ms.highlights.filter(function (x) { return x.bookId !== p.bookId; });
          resolve(5240000);
        } else if (method === 'createCollection') {
          var nc = { id: 'col-' + Date.now(), name: p.name, color: p.color || 'sage', bookCount: 0 };
          ms.collections.push(nc);
          resolve(nc);
        } else if (method === 'renameCollection') {
          ms.collections.forEach(function (c) {
            if (c.id === p.id) { c.name = p.name; if (p.color) c.color = p.color; }
          });
          resolve(ms.collections.slice());
        } else if (method === 'deleteCollection') {
          ms.collections = ms.collections.filter(function (c) { return c.id !== p.id; });
          ms.books.forEach(function (b) { b.collectionIds = (b.collectionIds || []).filter(function (id) { return id !== p.id; }); });
          resolve(ms.collections.slice());
        } else if (method === 'setBookCollections') {
          ms.books.forEach(function (b) { if (b.id === p.bookId) b.collectionIds = p.collectionIds || []; });
          ms.collections.forEach(function (c) {
            c.bookCount = ms.books.filter(function (b) { return (b.collectionIds || []).indexOf(c.id) >= 0; }).length;
          });
          resolve(ms.collections.slice());
        } else if (method === 'listBookmarks') {
          resolve(p.bookId ? ms.bookmarks.filter(function (x) { return x.bookId === p.bookId; }) : ms.bookmarks.slice());
        } else if (method === 'addBookmark') {
          var bk2 = ms.books.filter(function (b) { return b.id === p.bookId; })[0];
          var bm = { id: 'bm-' + Date.now(), bookId: p.bookId, bookTitle: bk2 ? bk2.title : '', bookAuthor: bk2 ? bk2.author : '', unitIndex: p.unitIndex, unitProgress: p.unitProgress, overallProgress: p.overallProgress, label: p.label || '', excerpt: p.excerpt || '', createdAt: Date.now() };
          ms.bookmarks.unshift(bm);
          resolve(bm);
        } else if (method === 'deleteBookmark') {
          ms.bookmarks = ms.bookmarks.filter(function (x) { return x.id !== p.id; });
          resolve(true);
        } else if (method === 'batchDeleteBooks') {
          var delSet = {};
          (p.bookIds || []).forEach(function (id) { delSet[id] = true; });
          var beforeLen = ms.books.length;
          ms.books = ms.books.filter(function (b) { return !delSet[b.id]; });
          ms.bookmarks = ms.bookmarks.filter(function (x) { return !delSet[x.bookId]; });
          ms.highlights = ms.highlights.filter(function (x) { return !delSet[x.bookId]; });
          ms.collections.forEach(function (c) {
            c.bookCount = ms.books.filter(function (b) { return (b.collectionIds || []).indexOf(c.id) >= 0; }).length;
          });
          resolve({ removed: beforeLen - ms.books.length, storageBytes: ms.books.length * 1800000, collections: ms.collections.slice(), stats: mockStats(ms) });
        } else if (method === 'batchUpdateCollections') {
          var uSet = {};
          (p.bookIds || []).forEach(function (id) { uSet[id] = true; });
          var cid = p.collectionId || '';
          var mode = p.mode || 'add';
          ms.books.forEach(function (b) {
            if (!uSet[b.id]) return;
            var arr = (b.collectionIds || []).slice();
            if (mode === 'move') {
              b.collectionIds = cid ? [cid] : [];
            } else if (mode === 'remove') {
              b.collectionIds = cid ? arr.filter(function (x) { return x !== cid; }) : [];
            } else if (cid && arr.indexOf(cid) < 0) {
              arr.push(cid);
              b.collectionIds = arr;
            }
          });
          ms.collections.forEach(function (c) {
            c.bookCount = ms.books.filter(function (b) { return (b.collectionIds || []).indexOf(c.id) >= 0; }).length;
          });
          resolve({ books: ms.books.slice(), collections: ms.collections.slice() });
        } else if (method === 'deleteAllBookmarks') {
          var bCnt = ms.bookmarks.length;
          ms.bookmarks = [];
          resolve({ removed: bCnt, stats: mockStats(ms) });
        } else if (method === 'deleteAllLibraryData') {
          ms.books = [];
          ms.bookmarks = [];
          ms.highlights = [];
          if (p && p.clearStats) { ms.extraTodaySec = 0; ms.extraTodayPages = 0; }
          ms.collections.forEach(function (c) { c.bookCount = 0; });
          resolve({ storageBytes: 0, collections: ms.collections.slice(), stats: mockStats(ms) });
        } else if (method === 'listHighlights') {
          resolve(p.bookId ? ms.highlights.filter(function (x) { return x.bookId === p.bookId; }) : ms.highlights.slice());
        } else if (method === 'saveHighlight') {
          var bk3 = ms.books.filter(function (b) { return b.id === p.bookId; })[0];
          var hl = { id: p.id || ('hl-' + Date.now()), bookId: p.bookId, bookTitle: bk3 ? bk3.title : '', bookAuthor: bk3 ? bk3.author : '', unitIndex: p.unitIndex, unitTitle: p.unitTitle || '', quote: p.quote, note: p.note || '', color: p.color || 'sage', overallProgress: p.overallProgress || 0, createdAt: Date.now() };
          ms.highlights.unshift(hl);
          resolve(hl);
        } else if (method === 'updateHighlight') {
          ms.highlights.forEach(function (h) { if (h.id === p.id) { if (p.note !== undefined) h.note = p.note; if (p.color) h.color = p.color; } });
          resolve(true);
        } else if (method === 'deleteHighlight') {
          ms.highlights = ms.highlights.filter(function (h) { return h.id !== p.id; });
          resolve(true);
        } else if (method === 'getStats') {
          resolve(mockStats(ms));
        } else if (method === 'saveSettings') {
          Object.assign(ms.settings, p);
          resolve(true);
        } else if (method === 'estimateBackup') {
          resolve({ bookCount: ms.books.length, embeddableCount: ms.books.length, skippedLargeCount: 0, estimatedZipBytes: 11221720, estimatedJsonBytes: 6400 });
        } else if (method === 'setDiagnosticsEnabled') {
          ms.diagEnabled = !!p.enabled;
          resolve(ms.diagCount);
        } else if (method === 'clearDiagnostics') {
          ms.diagCount = 0;
          resolve(0);
        } else if (method === 'clearCache') {
          resolve(10800000);
        } else if (method === 'getTtsInfo') {
          resolve(ms.ttsInfo);
        } else if (method === 'setTtsVoiceConfig') {
          if (ms.ttsInfo) {
            if (p.engineMode) ms.ttsInfo.engineMode = p.engineMode;
            if (p.voiceId) {
              ms.ttsInfo.voiceId = p.voiceId;
              ms.ttsInfo.voices.forEach(function (v) { if (v.id === p.voiceId) ms.ttsInfo.voiceLabel = v.label; });
            }
            if (p.roleMode !== undefined) ms.ttsInfo.roleMode = !!p.roleMode;
            if (p.pitch !== undefined) ms.ttsInfo.pitch = Number(p.pitch) || 1.0;
          }
          resolve(ms.ttsInfo);
        } else if (method === 'ttsTestSample') {
          emit('toast', { message: 'Пример озвучки воспроизведён (демо)' });
          resolve(true);
        } else if (method === 'confirmScanImport') {
          var idxs = Array.isArray(p.indices) ? p.indices : [];
          var scan = ms.pendingScan;
          ms.pendingScan = null;
          if (!scan || !idxs.length) {
            resolve(true);
            return;
          }
          var added = 0, dupes = 0, lastId = '';
          var palette = ['pine', 'slate', 'cedar', 'clay', 'moss', 'ochre', 'plum', 'sage'];
          idxs.forEach(function (i) {
            var it = scan.items[i];
            if (!it) return;
            if (it.alreadyImported) { dupes++; return; }
            var id = 'mock-imp-' + Date.now() + '-' + i;
            lastId = id;
            added++;
            ms.books.unshift({
              id: id,
              title: it.title,
              author: it.format === 'pdf' ? 'PDF документ' : 'Импортировано',
              format: it.format,
              fileSize: it.size,
              fileName: it.name,
              folder: it.folder || 'Загрузки',
              coverColor: palette[i % palette.length],
              coverUrl: '',
              status: 'unread',
              overallProgress: 0,
              currentUnit: 0,
              unitProgress: 0,
              totalUnits: it.format === 'pdf' ? 42 : 3,
              charCount: it.format === 'pdf' ? 0 : 68000,
              addedAt: Date.now(),
              lastOpenedAt: 0,
              favorite: false,
              rating: 0,
              genres: [],
              collections: [],
              bookmarkCount: 0,
              highlightCount: 0,
              totalReadSec: 0
            });
          });
          setTimeout(function () {
            emit('importDone', {
              added: added,
              duplicates: dupes,
              skipped: 0,
              failed: 0,
              folderScan: true,
              lastBookId: lastId,
              books: ms.books.slice(),
              storageBytes: 12400000 + added * 520000
            });
          }, 80);
          resolve(true);
        } else if (method === 'cancelScanSession') {
          ms.pendingScan = null;
          resolve(true);
        } else {
          resolve(true);
        }
      }, 15);
    });
  }

  global.Bridge = {
    isNative: isNative,
    call: call,
    on: on,
    emit: emit,
    onReply: onReply,
    appReady: function () { safeNative('appReady'); },
    pickFiles: function (relinkId) {
      if (isNative) safeNative('pickFiles', relinkId || '');
      else emit('toast', { message: 'В Android откроется системный выбор файлов (SAF)' });
    },
    pickFolder: function () {
      if (isNative) {
        safeNative('pickFolder');
      } else {
        var ms = getMock();
        var items = [
          { idx: 0, name: 'Архитектура_Android_2026.pdf', title: 'Архитектура Android 2026', format: 'pdf', size: 8420100, folder: 'Download/Техника', alreadyImported: false, hasThumbProbe: false },
          { idx: 1, name: 'Мастер и Маргарита.fb2', title: 'Мастер и Маргарита', format: 'fb2', size: 1245600, folder: 'Download/Книги', alreadyImported: false, hasThumbProbe: false },
          { idx: 2, name: 'Дюна — Фрэнк Герберт.epub', title: 'Дюна — Фрэнк Герберт', format: 'epub', size: 2890400, folder: 'Download/Фантастика', alreadyImported: false, hasThumbProbe: false },
          { idx: 3, name: 'Справочник_Python.pdf', title: 'Справочник Python', format: 'pdf', size: 5120000, folder: 'Download/Техника', alreadyImported: false, hasThumbProbe: false },
          { idx: 4, name: 'Понедельник начинается в субботу.fb2.zip', title: 'Понедельник начинается в субботу', format: 'fb2.zip', size: 486200, folder: 'Download/Книги', alreadyImported: false, hasThumbProbe: false },
          { idx: 5, name: 'Конспект_лекций.docx', title: 'Конспект лекций', format: 'docx', size: 312400, folder: 'Download/Учёба', alreadyImported: false, hasThumbProbe: false },
          { idx: 6, name: 'Комикс_Том_1.cbz', title: 'Комикс Том 1', format: 'cbz', size: 24500000, folder: 'Download/Комиксы', alreadyImported: false, hasThumbProbe: false },
          { idx: 7, name: 'Заметки_по_книге.txt', title: 'Заметки по книге', format: 'txt', size: 48200, folder: 'Download', alreadyImported: false, hasThumbProbe: false },
          { idx: 8, name: 'Руководство_PDF_277стр.pdf', title: 'Руководство PDF 277стр', format: 'pdf', size: 11200000, folder: 'Download', alreadyImported: true, hasThumbProbe: false }
        ];
        ms.pendingScan = { scanId: 'mock-scan-1', items: items };
        emit('importProgress', { text: 'Сканирую папку…' });
        setTimeout(function () {
          emit('folderScanReady', {
            scanId: 'mock-scan-1',
            title: 'Download',
            source: 'folder',
            preselectAll: false,
            total: items.length,
            items: items
          });
        }, 60);
      }
    },
    exportBackup: function (includeFiles) {
      if (isNative) safeNative('exportBackup', !!includeFiles);
      else emit('toast', { message: includeFiles ? 'Экспорт ZIP-копии доступен в Android APK' : 'Экспорт JSON-копии доступен в Android APK' });
    },
    importBackup: function () {
      if (isNative) safeNative('importBackup');
      else emit('toast', { message: 'Импорт резервной копии доступен в Android APK' });
    },
    exportDiagnostics: function () {
      if (isNative) safeNative('exportDiagnostics');
      else emit('toast', { message: 'Экспорт журнала доступен в Android APK' });
    },
    applySystemBars: function (s, n, isDark) { safeNative('applySystemBars', s, n, !!isDark); },
    setImmersive: function (v) { safeNative('setImmersive', !!v); },
    setBrightness: function (v) { safeNative('setBrightness', Number(v)); },
    setKeepScreenOn: function (v) { safeNative('setKeepScreenOn', !!v); },
    setOrientation: function (m) { safeNative('setOrientation', m || 'auto'); },
    setReaderState: function (a, vk, vi) { safeNative('setReaderState', !!a, !!vk, !!vi); },
    setSelectionMenuSuppressed: function (s) { safeNative('setSelectionMenuSuppressed', !!s); },
    recordSessionSync: function (bookId, sec, pages) {
      if (isNative) {
        safeNative('recordSessionSync', bookId || '', Math.max(0, Math.floor(sec || 0)), Math.max(0, Math.floor(pages || 0)));
      } else {
        call('recordSession', { bookId: bookId, seconds: sec, pages: pages });
      }
    },
    haptic: function (k) { safeNative('haptic', k || 'light'); },
    shareText: function (txt, subj) {
      if (isNative) safeNative('shareText', txt, subj || '');
      else emit('toast', { message: 'Текст готов к отправке' });
    },
    copyText: function (txt) {
      if (isNative) {
        safeNative('copyText', txt);
      } else if (global.navigator && global.navigator.clipboard && global.navigator.clipboard.writeText) {
        global.navigator.clipboard.writeText(txt).catch(function () {});
      }
    },
    openTtsSettings: function () {
      if (isNative) safeNative('openTtsSettings');
      else emit('toast', { message: 'Откроются настройки синтеза речи Android' });
    },
    ttsStart: function (paras, idx, lang, rate, pitch) {
      if (isNative) safeNative('ttsStart', JSON.stringify(paras), idx, lang || 'ru', rate || 1, pitch || 1);
      else {
        var ms = getMock();
        var spk = (ms.ttsInfo && ms.ttsInfo.engineMode === 'builtin') ? (ms.ttsInfo.voiceLabel || 'Анна') : '';
        emit('tts', { state: 'playing', index: idx, total: paras.length, rate: rate || 1, speaker: spk });
      }
    },
    ttsPause: function () {
      if (isNative) safeNative('ttsPause');
      else emit('tts', { state: 'paused', index: 0, total: 1 });
    },
    ttsResume: function () {
      if (isNative) safeNative('ttsResume');
      else emit('tts', { state: 'playing', index: 0, total: 1 });
    },
    ttsStop: function () {
      if (isNative) safeNative('ttsStop');
      else emit('tts', { state: 'stopped', index: 0, total: 0 });
    },
    ttsJump: function (idx) {
      if (isNative) safeNative('ttsJump', idx);
      else emit('tts', { state: 'playing', index: idx, total: 10 });
    },
    ttsSetParams: function (rate, pitch) { safeNative('ttsSetParams', rate, pitch); },
    closeReaderEngine: function (bookId) { safeNative('closeReaderEngine', bookId || ''); }
  };
})(window);
