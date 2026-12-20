# Lista v1.6.0 Neural — архитектура (декомпилированный код)

> Декомпилировано из `Lista-v1.6.0-Neural.apk` (SHA-256 см. в `../SHA256SUMS`)
> jadx 1.5.1, режим `--show-bad-code` — методы восстановлены полностью (0 нераспакованных dump'ов).
> Пакет: `app.lista.reader.neural`, versionCode 9, versionName 1.6.0, minSdk 24, targetSdk 33.

## Что это за приложение

«Листа» — офлайн-читалка электронных книг для Android с нейросетевым озвучиванием текста
(TTS). Интерфейс — WebView (HTML/CSS/JS), нативная часть — Java/Kotlin-бэкенд через
`@JavascriptInterface`-мост. Всё работает без интернета: книги, база, озвучка — локально.

## Состав

| Часть | Где | Описание |
|---|---|---|
| Нативный код (Java) | `sources/app/lista/reader/` | 24 класса, ~17 600 строк — ядро приложения |
| Стабы onnxruntime | `sources/ai/onnxruntime/` | Java-API ONNX Runtime (библиотечные классы) |
| Стабы RHVoice | `sources/com/github/olga_yakovleva/rhvoice/` | Java-обёртка TTS-движка RHVoice |
| Стабы sherpa-onnx | `sources/com/k2fsa/sherpa/onnx/` | Java-API sherpa-onnx (нейро-TTS) |
| Web-интерфейс | `www/` | index.html + app.css (4 500 стр.) + app.js (2 646) + reader.js (3 019) + bridge.js (691) |
| Манифест | `AndroidManifest.xml` | декодированный (jadx), разрешения/компоненты |

Бинарные файлы (`.so`, `.onnx`, `classes.dex`, ресурсы) — в отдельном наборе
`lista-binaries.zip.part-*`.

## Ключевые классы нативной части (`sources/app/lista/reader/`)

| Класс | Строк | Назначение |
|---|---|---|
| `DialogueSegmenter` | 1 761 | Разбивка текста на реплики для диалоговой озвучки (роли дикторов) |
| `OfficeAndTextParsers` | 1 535 | Парсеры DOCX/PPTX/ODT/TXT/MD |
| `SileroNeuralBackend` | 1 425 | Основной нейро-TTS: Silero v5.6 RU (acoustic + vocoder + стресс-модель ONNX) |
| `MainActivity` | 1 335 | Точка входа, WebView, разрешения, системные бары, яркость |
| `TtsController` | 1 208 | Оркестрация TTS: выбор движка, очередь аудио, audio-focus, скорости/тона |
| `ListaDb` | 1 186 | SQLite: схема и все запросы (см. ниже) |
| `RussianNumberNormalizer` | 1 163 | Превращение цифр/чисел в слова («2026» → «две тысячи двадцать шесть») |
| `RussianStressProcessor` | 1 159 | Расстановка ударений, обработка «ё», правописание |
| `BookStorage` | 1 148 | Импорт книг, копирование/SAF-доступ, обложки |
| `Fb2Parser` | 1 072 | Парсер FB2/FB2.ZIP |
| `SileroStressEngine` | 1 001 | Нейросетевая модель ударений (silero_stress.onnx, 117 МБ) |
| `EpubParser` | 664 | Парсер EPUB |
| `SherpaNeuralBackend` | 436 | Альтернативный нейро-TTS: sherpa-onnx 1.13.8 (KittenTTS/Piper) |
| `BookEngine` | 418 | Движок чтения: пагинация, единицы текста, поиск |
| `BackupManager` | 329 | Экспорт/импорт бэкапа (книги + БД) |
| `ListaBridge` | 313 | JS-мост: `callAsync` → `dispatch()` (41 метод, см. ниже) |
| `OfflineTtsBackend` | 311 | Интерфейс TTS-бэкенда (getVoices/synthesizeStream/prepareVoice…) |
| `RhVoiceBackend` | 244 | Встроенный TTS RHVoice 1.18.5 (Анна, Александр) |
| `BookModel` | 232 | POJO модели книги |
| `PdfHandler` | 214 | PdfRenderer: текст + страницы-картинки |
| `CharsetDetector` | 313→244 | Определение кодировки (windows-1251 и др.) |
| `SampleBookProvider` | 151 | Встроенная демо-книга |
| `IoUtils`, `R` | — | Утилиты / ресурсы |

## Мост JS ↔ Java

`assets/www/js/bridge.js` оборачивает `window.ListaBridge.callAsync(reqId, method, json)`
в Promise; без нативного окружения работает in-memory mock (UI можно открыть в браузере).

Методы `ListaBridge.dispatch(method, params)` (все 41):

```
getInitialState, getStats, listBooks, getBook, openBook, updateBook, deleteBook,
batchDeleteBooks, verifyBook, searchBook, getChapter, saveProgress, recordSession,
listCollections, createCollection, renameCollection, deleteCollection,
setBookCollections, batchUpdateCollections,
listBookmarks, addBookmark, deleteBookmark, deleteAllBookmarks,
listHighlights, saveHighlight, updateHighlight, deleteHighlight,
saveSettings, getTtsInfo, setTtsVoiceConfig, ttsTestSample,
ensureSampleBook, getStorageUsage, clearCache, estimateBackup,
getDiagnostics, setDiagnosticsEnabled, clearDiagnostics, deleteAllLibraryData,
cancelScanSession, confirmScanImport
```

Плюс прямые `@JavascriptInterface`-хелперы: `pickFiles`, `pickFolder`, `exportBackup`,
`importBackup`, `exportDiagnostics`, `ttsStart/Pause/Resume/Stop/Jump`, `ttsSetParams`,
`haptic`, `shareText`, `copyText`, `setBrightness`, `setKeepScreenOn`, `setOrientation`,
`applySystemBars`, `setImmersive`, `setReaderState`, `openTtsSettings`, `appReady`,
`recordSessionSync`, `setSelectionMenuSuppressed`, `closeReaderEngine`.

## TTS-движки (порядок детекта в `TtsController.detectOfflineBackend`)

1. **SileroNeuralBackend** (`silero`) — нейросеть, 24 кГц, основной.
   Модели из `assets/silero/v5_6_ru.zip`: acoustic (26 МБ), vocoder (150 МБ),
   silero_stress (117 МБ), dur/pitch-предикторы, ngram_core, fp16_weights.bin.
   Раньше файлы распаковываются в приватную папку (`reconstructModelsIfNeeded`).
2. **SherpaNeuralBackend** (`neural`) — sherpa-onnx + KittenTTS Nano RU
   (Ольга, Татьяна, Сергей, Алексей) + Piper VITS fp16 (Дмитрий) + espeak-ng.
3. **RhVoiceBackend** (`rhvoice`) — встроенный RHVoice 1.18.5 (Анна, Александр).
4. Системный TTS (`engineMode = "system"`, запрос `TTS_SERVICE` через `<queries>`).

Голоса имеют id вида `xenia`, `olga`, `irina`→`olga`, мужские/женские/ролевые
(`getVoiceIdForGender`, `getVoiceIdForRole`, `roleMode` — диалоги разными голосами).

## SQLite (`ListaDb`)

```
books            — метаданные, прогресс, статус, обложка, storage_mode (copy|link)
collections      — полки/коллекции
book_collections — M:N
bookmarks        — закладки
highlights       — цитаты/выделения с заметками
reading_sessions — статистика по дням (day_key, seconds, pages_turned)
settings         — key/value
diagnostics      — лог событий
```

## Web-UI (`www/`)

- `index.html` — SPA «Листа: ваше место для чтения», SVG-спрайт иконок в стиле 1.7px.
- `css/app.css` — 4 500 строк, темы light/dark, адаптив.
- `js/app.js` — экраны: библиотека, полки, статистика, настройки, поиск.
- `js/reader.js` — режим чтения, пагинация, закладки, выделения, озвучка в UI.
- `js/bridge.js` — Promise-мост + mock для превью в браузере.

## Разрешения / компоненты (манифест)

- `READ_EXTERNAL_STORAGE` (maxSdk 32), `<queries>` на `TTS_SERVICE`.
- `largeHeap`, `extractNativeLibs`, без cleartext, `allowBackup=false`.
- `MainActivity` — singleTask, exported, перехватывает configChanges.

## Нативные библиотеки (`lib/arm64-v8a/`)

- `libonnxruntime.so` (19 МБ) — ONNX Runtime, только arm64-v8a.
- `libonnxruntime4j_jni.so` (100 КБ) — JNI-мост.

## Примечания по декомпиляции

- jadx 1.5.1 + `--show-bad-code --comments-level debug`: все методы распакованы,
  включая огромный `ListaBridge.dispatch` (560 строк switch по hash) и
  `SileroNeuralBackend.synthesizeStream`.
- `resources.arsc`, бинарный `AndroidManifest.xml`, `R.java` — см. также
  `AndroidManifest.xml` (текстовая декодировка) и набор `lista-binaries`.
- Классы `ai.onnxruntime.*`, `com.k2fsa.sherpa.onnx.*`, `com.github.olga_yakovleva.rhvoice.*`
  — это штатный код зависимостей (Java-API нативных библиотек), не код приложения.
