package app.lista.reader;

import ai.onnxruntime.TensorInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.os.Build;
import android.webkit.JavascriptInterface;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class ListaBridge {
    private final MainActivity activity;
    private final BackupManager backup;
    private final ListaDb db;
    private final BookEngine engine;
    private final ExecutorService executor;
    private final BookStorage storage;
    private final TtsController tts;

    public ListaBridge(MainActivity mainActivity, ListaDb listaDb, BookStorage bookStorage, BookEngine bookEngine, BackupManager backupManager, TtsController ttsController, ExecutorService executorService) {
        this.activity = mainActivity;
        this.db = listaDb;
        this.storage = bookStorage;
        this.engine = bookEngine;
        this.backup = backupManager;
        this.tts = ttsController;
        this.executor = executorService;
    }

    @JavascriptInterface
    public void callAsync(final String callbackId, final String action, final String argsJson) {
        this.executor.execute(new Runnable() {
            @Override
            public void run() {
                String response;
                try {
                    JSONObject args = argsJson == null || argsJson.isEmpty() ? new JSONObject() : new JSONObject(argsJson);
                    response = IoUtils.okJson(ListaBridge.this.dispatch(action, args));
                } catch (Throwable error) {
                    ListaBridge.this.db.logDiag("error", "bridge_" + action,
                            error.getClass().getSimpleName() + ": " + error.getMessage());
                    response = IoUtils.errJson(error.getMessage() != null ? error.getMessage() : "Ошибка выполнения");
                }
                ListaBridge.this.activity.evalJs("window.ListaApp && window.ListaApp.onBridgeReply(" + IoUtils.safeJsonString(callbackId) + ", " + response + ");");
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code restructure failed: missing block: B:336:0x023e, code lost:
    
        if (r33.equals("getFootnote") == false) goto L4;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public Object dispatch(String str, JSONObject jSONObject) throws Exception {
        String str2;
        String str3;
        str.hashCode();
        char c = 1;
        switch (str.hashCode()) {
            case -2143433425:
                if (str.equals("deleteAllLibraryData")) {
                    c = 0;
                    break;
                }
                c = 65535;
                break;
            case -1822027050:
                break;
            case -1780815491:
                if (str.equals("listHighlights")) {
                    c = 2;
                    break;
                }
                c = 65535;
                break;
            case -1780272548:
                if (str.equals("getStorageUsage")) {
                    c = 3;
                    break;
                }
                c = 65535;
                break;
            case -1380654986:
                if (str.equals("getDiagnostics")) {
                    c = 4;
                    break;
                }
                c = 65535;
                break;
            case -1275531022:
                if (str.equals("batchUpdateCollections")) {
                    c = 5;
                    break;
                }
                c = 65535;
                break;
            case -1251003220:
                if (str.equals("listBooks")) {
                    c = 6;
                    break;
                }
                c = 65535;
                break;
            case -1107295599:
                if (str.equals("ensureSampleBook")) {
                    c = 7;
                    break;
                }
                c = 65535;
                break;
            case -1065477430:
                if (str.equals("saveProgress")) {
                    c = '\b';
                    break;
                }
                c = 65535;
                break;
            case -1033547006:
                if (str.equals("verifyBook")) {
                    c = '\t';
                    break;
                }
                c = 65535;
                break;
            case -1018334217:
                if (str.equals("setDiagnosticsEnabled")) {
                    c = '\n';
                    break;
                }
                c = 65535;
                break;
            case -759238347:
                if (str.equals("clearCache")) {
                    c = 11;
                    break;
                }
                c = 65535;
                break;
            case -710999887:
                if (str.equals("searchBook")) {
                    c = '\f';
                    break;
                }
                c = 65535;
                break;
            case -612001757:
                if (str.equals("setTtsVoiceConfig")) {
                    c = '\r';
                    break;
                }
                c = 65535;
                break;
            case -505175981:
                if (str.equals("openBook")) {
                    c = 14;
                    break;
                }
                c = 65535;
                break;
            case -463781334:
                if (str.equals("setBookCollections")) {
                    c = 15;
                    break;
                }
                c = 65535;
                break;
            case -296461486:
                if (str.equals("updateBook")) {
                    c = 16;
                    break;
                }
                c = 65535;
                break;
            case -75652257:
                if (str.equals("getBook")) {
                    c = 17;
                    break;
                }
                c = 65535;
                break;
            case -47598591:
                if (str.equals("deleteBookmark")) {
                    c = 18;
                    break;
                }
                c = 65535;
                break;
            case -3330537:
                if (str.equals("listCollections")) {
                    c = 19;
                    break;
                }
                c = 65535;
                break;
            case 42575115:
                if (str.equals("getTtsInfo")) {
                    c = 20;
                    break;
                }
                c = 65535;
                break;
            case 84222138:
                if (str.equals("createCollection")) {
                    c = 21;
                    break;
                }
                c = 65535;
                break;
            case 101013321:
                if (str.equals("deleteHighlight")) {
                    c = 22;
                    break;
                }
                c = 65535;
                break;
            case 524305899:
                if (str.equals("updateHighlight")) {
                    c = 23;
                    break;
                }
                c = 65535;
                break;
            case 867197189:
                if (str.equals("recordSession")) {
                    c = 24;
                    break;
                }
                c = 65535;
                break;
            case 977365029:
                if (str.equals("batchDeleteBooks")) {
                    c = 25;
                    break;
                }
                c = 65535;
                break;
            case 1031098615:
                if (str.equals("addBookmark")) {
                    c = 26;
                    break;
                }
                c = 65535;
                break;
            case 1032795817:
                if (str.equals("deleteCollection")) {
                    c = 27;
                    break;
                }
                c = 65535;
                break;
            case 1149471007:
                if (str.equals("clearDiagnostics")) {
                    c = 28;
                    break;
                }
                c = 65535;
                break;
            case 1205926435:
                if (str.equals("getInitialState")) {
                    c = 29;
                    break;
                }
                c = 65535;
                break;
            case 1275478783:
                if (str.equals("listBookmarks")) {
                    c = 30;
                    break;
                }
                c = 65535;
                break;
            case 1331264303:
                if (str.equals("ttsTestSample")) {
                    c = 31;
                    break;
                }
                c = 65535;
                break;
            case 1370232000:
                if (str.equals("saveSettings")) {
                    c = ' ';
                    break;
                }
                c = 65535;
                break;
            case 1617381303:
                if (str.equals("saveHighlight")) {
                    c = '!';
                    break;
                }
                c = 65535;
                break;
            case 1617626751:
                if (str.equals("cancelScanSession")) {
                    c = '\"';
                    break;
                }
                c = 65535;
                break;
            case 1696327522:
                if (str.equals("confirmScanImport")) {
                    c = '#';
                    break;
                }
                c = 65535;
                break;
            case 1734167676:
                if (str.equals("renameCollection")) {
                    c = '$';
                    break;
                }
                c = 65535;
                break;
            case 1742670090:
                if (str.equals("estimateBackup")) {
                    c = '%';
                    break;
                }
                c = 65535;
                break;
            case 1764058932:
                if (str.equals("deleteBook")) {
                    c = '&';
                    break;
                }
                c = 65535;
                break;
            case 1775876119:
                if (str.equals("getChapter")) {
                    c = '\'';
                    break;
                }
                c = 65535;
                break;
            case 1874697895:
                if (str.equals("deleteAllBookmarks")) {
                    c = '(';
                    break;
                }
                c = 65535;
                break;
            case 1965583081:
                if (str.equals("getStats")) {
                    c = ')';
                    break;
                }
                c = 65535;
                break;
            case -1022226700:
                if (str.equals("ocrPdf")) {
                    c = 42;
                    break;
                }
                c = 65535;
                break;
            case 1044348865:
                if (str.equals("deleteTranscript")) {
                    c = 43;
                    break;
                }
                c = 65535;
                break;
            case 802280058:
                if (str.equals("getTranscriptInfo")) {
                    c = 44;
                    break;
                }
                c = 65535;
                break;
            case -1259502024:
                if (str.equals("getPdfPageText")) {
                    c = 45;
                    break;
                }
                c = 65535;
                break;
            default:
                c = 65535;
                break;
        }
        switch (c) {
            case 0:
                boolean optBoolean = jSONObject.optBoolean("clearStats", false);
                this.engine.invalidateCache(null);
                this.storage.deleteAllBookFiles();
                this.db.deleteAllBooksAndBookmarks(optBoolean);
                this.db.logDiag("info", "library_cleared", "stats=" + optBoolean);
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put("storageBytes", this.storage.calculateAppStorageBytes());
                jSONObject2.put("collections", this.db.listCollectionsJson());
                jSONObject2.put("stats", this.db.getStatsSummary());
                return jSONObject2;
            case 1:
                return this.engine.getFootnote(jSONObject.optString("bookId"), jSONObject.optString("noteId"));
            case 2:
                return this.db.listHighlights(jSONObject.optString("bookId", ""));
            case 3:
                return Long.valueOf(this.storage.calculateAppStorageBytes());
            case 4:
                JSONObject jSONObject3 = new JSONObject();
                jSONObject3.put("enabled", this.db.isDiagnosticsEnabled());
                jSONObject3.put("count", this.db.countDiag());
                jSONObject3.put("events", this.db.listDiag());
                return jSONObject3;
            case 5:
                ArrayList arrayList = new ArrayList();
                JSONArray optJSONArray = jSONObject.optJSONArray("bookIds");
                if (optJSONArray != null) {
                    for (int i = 0; i < optJSONArray.length(); i++) {
                        String optString = optJSONArray.optString(i, "");
                        if (!optString.isEmpty()) {
                            arrayList.add(optString);
                        }
                    }
                }
                this.db.batchUpdateCollections(arrayList, jSONObject.optString("collectionId", ""), jSONObject.optString("mode", "add"));
                JSONObject jSONObject4 = new JSONObject();
                jSONObject4.put("books", this.db.listBooksJson());
                jSONObject4.put("collections", this.db.listCollectionsJson());
                return jSONObject4;
            case 6:
                return this.db.listBooksJson();
            case 7:
                return this.engine.ensureSampleBook();
            case TensorInfo.MAX_DIMENSIONS /* 8 */:
                this.db.saveProgress(jSONObject.optString("bookId"), jSONObject.optInt("unit", 0), jSONObject.optDouble("unitProgress", 0.0d), jSONObject.optDouble("overallProgress", 0.0d), jSONObject.optBoolean("markOpened", false));
                return true;
            case '\t':
                return Boolean.valueOf(this.storage.verifyBookAvailable(jSONObject.optString("bookId")));
            case '\n':
                this.db.setSetting("diagnosticsEnabled", jSONObject.optBoolean("enabled") ? "1" : "0");
                return Integer.valueOf(this.db.countDiag());
            case 11:
                this.engine.invalidateCache(null);
                this.storage.clearTempCache();
                return Long.valueOf(this.storage.calculateAppStorageBytes());
            case '\f':
                return this.engine.searchInBook(jSONObject.optString("bookId"), jSONObject.optString("query"));
            case '\r':
                if (jSONObject.has("engineMode")) {
                    str2 = null;
                    str3 = jSONObject.optString("engineMode", null);
                } else {
                    str2 = null;
                    str3 = null;
                }
                JSONObject configureVoice = this.tts.configureVoice(str3, jSONObject.has("voiceId") ? jSONObject.optString("voiceId", str2) : null, jSONObject.has("roleMode") ? Boolean.valueOf(jSONObject.optBoolean("roleMode", false)) : null, jSONObject.has("pitch") ? Float.valueOf((float) jSONObject.optDouble("pitch", 1.0d)) : null);
                this.db.setSetting("rTtsEngine", configureVoice.optString("engineMode", "builtin"));
                this.db.setSetting("rTtsVoice", configureVoice.optString("voiceId", ""));
                this.db.setSetting("rTtsRoleMode", configureVoice.optBoolean("roleMode", false) ? "true" : "false");
                this.db.setSetting("rTtsPitch", String.valueOf(configureVoice.optDouble("pitch", 1.0d)));
                return configureVoice;
            case 14:
                return this.engine.openBookDescriptor(jSONObject.optString("bookId"));
            case 15:
                ArrayList arrayList2 = new ArrayList();
                JSONArray optJSONArray2 = jSONObject.optJSONArray("collectionIds");
                if (optJSONArray2 != null) {
                    for (int i2 = 0; i2 < optJSONArray2.length(); i2++) {
                        arrayList2.add(optJSONArray2.optString(i2));
                    }
                }
                this.db.setBookCollections(jSONObject.optString("bookId"), arrayList2);
                return this.db.listCollectionsJson();
            case 16:
                String optString2 = jSONObject.optString("bookId");
                ContentValues contentValues = new ContentValues();
                if (jSONObject.has("title")) {
                    contentValues.put("title", jSONObject.optString("title", "").trim());
                }
                if (jSONObject.has("author")) {
                    contentValues.put("author", jSONObject.optString("author", "").trim());
                }
                if (jSONObject.has("series")) {
                    contentValues.put("series", jSONObject.optString("series", "").trim());
                }
                if (jSONObject.has("seriesIndex")) {
                    contentValues.put("series_index", Double.valueOf(jSONObject.optDouble("seriesIndex", 0.0d)));
                }
                if (jSONObject.has("genresText")) {
                    contentValues.put("genres", jSONObject.optString("genresText", "").trim());
                }
                if (jSONObject.has("description")) {
                    contentValues.put("description", jSONObject.optString("description", "").trim());
                }
                if (jSONObject.has("status")) {
                    String optString3 = jSONObject.optString("status", "unread");
                    contentValues.put("status", optString3);
                    if ("finished".equals(optString3)) {
                        contentValues.put("finished_at", Long.valueOf(System.currentTimeMillis()));
                        contentValues.put("overall_progress", Double.valueOf(1.0d));
                    } else if ("unread".equals(optString3)) {
                        contentValues.put("overall_progress", Double.valueOf(0.0d));
                        contentValues.put("current_unit", (Integer) 0);
                        contentValues.put("unit_progress", Double.valueOf(0.0d));
                    }
                }
                if (jSONObject.has("favorite")) {
                    contentValues.put("favorite", Integer.valueOf(jSONObject.optBoolean("favorite") ? 1 : 0));
                }
                if (jSONObject.has("rating")) {
                    contentValues.put("rating", Integer.valueOf(Math.max(0, Math.min(5, jSONObject.optInt("rating", 0)))));
                }
                if (jSONObject.has("markdownEnabled")) {
                    contentValues.put("markdown_enabled", Integer.valueOf(jSONObject.optBoolean("markdownEnabled") ? 1 : 0));
                    this.engine.invalidateCache(optString2);
                }
                if (jSONObject.has("rtlMode")) {
                    contentValues.put("rtl_mode", Integer.valueOf(jSONObject.optBoolean("rtlMode") ? 1 : 0));
                }
                if (contentValues.size() > 0) {
                    this.db.updateBookFields(optString2, contentValues);
                }
                return this.db.getBookJson(optString2);
            case 17:
                return this.db.getBookJson(jSONObject.optString("bookId"));
            case 18:
                this.db.deleteBookmark(jSONObject.optString("id"));
                return true;
            case 19:
                return this.db.listCollectionsJson();
            case 20:
                return this.tts.getInfoJson();
            case 21:
                JSONObject createCollection = this.db.createCollection(jSONObject.optString("name"), jSONObject.optString("color", "sage"));
                if (createCollection != null) {
                    return createCollection;
                }
                throw new Exception("Полка с таким названием уже существует");
            case 22:
                this.db.deleteHighlight(jSONObject.optString("id"));
                return true;
            case 23:
                this.db.updateHighlight(jSONObject.optString("id"), jSONObject.has("note") ? jSONObject.optString("note") : null, jSONObject.has("color") ? jSONObject.optString("color") : null);
                return true;
            case 24:
                this.db.recordReadingSession(jSONObject.optString("bookId"), jSONObject.optInt("seconds", 0), jSONObject.optInt("pages", 0));
                return true;
            case 25:
                ArrayList arrayList3 = new ArrayList();
                JSONArray optJSONArray3 = jSONObject.optJSONArray("bookIds");
                if (optJSONArray3 != null) {
                    for (int i3 = 0; i3 < optJSONArray3.length(); i3++) {
                        String optString4 = optJSONArray3.optString(i3, "");
                        if (!optString4.isEmpty()) {
                            arrayList3.add(optString4);
                            this.engine.invalidateCache(optString4);
                            this.storage.deleteBookFiles(optString4);
                        }
                    }
                }
                int batchDeleteBooks = this.db.batchDeleteBooks(arrayList3);
                this.db.logDiag("info", "books_batch_deleted", "count=" + batchDeleteBooks);
                JSONObject jSONObject5 = new JSONObject();
                jSONObject5.put("removed", batchDeleteBooks);
                jSONObject5.put("storageBytes", this.storage.calculateAppStorageBytes());
                jSONObject5.put("collections", this.db.listCollectionsJson());
                jSONObject5.put("stats", this.db.getStatsSummary());
                return jSONObject5;
            case 26:
                return this.db.addBookmark(null, jSONObject.optString("bookId"), jSONObject.optInt("unitIndex", 0), jSONObject.optDouble("unitProgress", 0.0d), jSONObject.optDouble("overallProgress", 0.0d), jSONObject.optString("label", ""), jSONObject.optString("excerpt", ""), 0L);
            case 27:
                this.db.deleteCollection(jSONObject.optString("id"));
                return this.db.listCollectionsJson();
            case 28:
                this.db.clearDiag();
                return 0;
            case 29:
                this.engine.upgradeSampleBookIfLegacy();
                JSONObject jSONObject6 = new JSONObject();
                jSONObject6.put("books", this.db.listBooksJson());
                jSONObject6.put("collections", this.db.listCollectionsJson());
                jSONObject6.put("settings", this.db.getAllSettings());
                jSONObject6.put("stats", this.db.getStatsSummary());
                jSONObject6.put("diagEnabled", this.db.isDiagnosticsEnabled());
                jSONObject6.put("diagCount", this.db.countDiag());
                jSONObject6.put("storageBytes", this.storage.calculateAppStorageBytes());
                jSONObject6.put("device", buildDeviceInfo());
                jSONObject6.put("ttsInfo", this.tts.getInfoJson());
                return jSONObject6;
            case 30:
                return this.db.listBookmarks(jSONObject.optString("bookId", ""));
            case 31:
                this.tts.speakSample();
                return true;
            case ' ':
                Iterator<String> keys = jSONObject.keys();
                while (keys.hasNext()) {
                    String next = keys.next();
                    this.db.setSetting(next, jSONObject.optString(next, ""));
                }
                return true;
            case '!':
                return this.db.saveHighlight(jSONObject.optString("id", ""), jSONObject.optString("bookId"), jSONObject.optInt("unitIndex", 0), jSONObject.optString("unitTitle", ""), jSONObject.optString("quote", ""), jSONObject.optString("prefix", ""), jSONObject.optString("suffix", ""), jSONObject.optString("note", ""), jSONObject.optString("color", "sage"), jSONObject.optDouble("overallProgress", 0.0d), 0L);
            case '\"':
                this.activity.cancelPendingScan(jSONObject.optString("scanId", ""));
                return true;
            case '#':
                String optString5 = jSONObject.optString("scanId", "");
                ArrayList arrayList4 = new ArrayList();
                JSONArray optJSONArray4 = jSONObject.optJSONArray("indices");
                if (optJSONArray4 != null) {
                    for (int i4 = 0; i4 < optJSONArray4.length(); i4++) {
                        arrayList4.add(Integer.valueOf(optJSONArray4.optInt(i4, -1)));
                    }
                }
                return Boolean.valueOf(this.activity.confirmPendingScanImport(optString5, arrayList4));
            case '$':
                if (!this.db.renameCollection(jSONObject.optString("id"), jSONObject.optString("name"), jSONObject.optString("color", ""))) {
                    throw new Exception("Не удалось переименовать полку");
                }
                return this.db.listCollectionsJson();
            case '%':
                return this.backup.estimateBackupSize();
            case '&':
                String optString6 = jSONObject.optString("bookId");
                this.engine.invalidateCache(optString6);
                this.storage.deleteBookFiles(optString6);
                this.db.deleteBook(optString6);
                this.db.logDiag("info", "book_deleted", "");
                return Long.valueOf(this.storage.calculateAppStorageBytes());
            case '\'':
                return this.engine.getChapterHtml(jSONObject.optString("bookId"), jSONObject.optInt("index", 0));
            case '(':
                int deleteAllBookmarks = this.db.deleteAllBookmarks();
                this.db.logDiag("info", "bookmarks_cleared", "count=" + deleteAllBookmarks);
                JSONObject jSONObject7 = new JSONObject();
                jSONObject7.put("removed", deleteAllBookmarks);
                jSONObject7.put("stats", this.db.getStatsSummary());
                return jSONObject7;
            case ')':
                return this.db.getStatsSummary();
            case 42:
                return this.engine.startOcrTranscript(jSONObject.optString("bookId"));
            case 43:
                return this.engine.deleteTranscript(jSONObject.optString("bookId"));
            case 44:
                return this.engine.getTranscriptInfo(jSONObject.optString("bookId"));
            case 45:
                return this.engine.getPdfPageText(jSONObject.optString("bookId"), jSONObject.optInt("page", -1));
            default:
                throw new Exception("Неизвестный метод: " + str);
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:10:0x0020, code lost:
    
        if (r2.isEmpty() != false) goto L9;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private JSONObject buildDeviceInfo() throws Exception {
        String version = "1.6.0";
        try {
            String packageVersion = this.activity.getPackageManager().getPackageInfo(this.activity.getPackageName(), 0).versionName;
            if (packageVersion != null && !packageVersion.isEmpty()) {
                version = packageVersion;
            }
        } catch (Exception ignored) {
        }
        JSONObject info = new JSONObject();
        info.put("appVersion", version);
        info.put("packageName", this.activity.getPackageName());
        info.put("model", Build.MANUFACTURER + " " + Build.MODEL);
        info.put("androidVersion", Build.VERSION.RELEASE);
        info.put("sdkInt", Build.VERSION.SDK_INT);
        return info;
    }

    @JavascriptInterface
    public void recordSessionSync(String str, int i, int i2) {
        try {
            this.db.recordReadingSession(str, i, i2);
        } catch (Throwable unused) {
        }
    }

    @JavascriptInterface
    public void setSelectionMenuSuppressed(boolean z) {
        this.activity.setSelectionMenuSuppressed(z);
    }

    @JavascriptInterface
    public void appReady() {
        this.activity.onWebAppReady();
    }

    @JavascriptInterface
    public void pickFiles(String str) {
        this.activity.launchFilePicker(str);
    }

    @JavascriptInterface
    public void pickFolder() {
        this.activity.launchFolderPicker();
    }

    @JavascriptInterface
    public void exportBackup(boolean z) {
        this.activity.launchExportBackup(z);
    }

    @JavascriptInterface
    public void importBackup() {
        this.activity.launchImportBackup();
    }

    @JavascriptInterface
    public void exportDiagnostics() {
        this.activity.launchExportDiagnostics();
    }

    @JavascriptInterface
    public void applySystemBars(String str, String str2, boolean z) {
        this.activity.applySystemBars(str, str2, z);
    }

    @JavascriptInterface
    public void setImmersive(boolean z) {
        this.activity.setImmersiveMode(z);
    }

    @JavascriptInterface
    public void setBrightness(float f) {
        this.activity.setWindowBrightness(f);
    }

    @JavascriptInterface
    public void setKeepScreenOn(boolean z) {
        this.activity.setKeepScreenOn(z);
    }

    @JavascriptInterface
    public void setOrientation(String str) {
        this.activity.setOrientationLock(str);
    }

    @JavascriptInterface
    public void setReaderState(boolean z, boolean z2, boolean z3) {
        this.activity.setReaderInputState(z, z2, z3);
    }

    @JavascriptInterface
    public void haptic(String str) {
        this.activity.performHaptic(str);
    }

    @JavascriptInterface
    public void shareText(final String str, final String str2) {
        if (str == null || str.trim().isEmpty()) {
            return;
        }
        this.activity.runOnUiThread(new Runnable() { // from class: app.lista.reader.ListaBridge.2
            @Override // java.lang.Runnable
            public void run() {
                try {
                    Intent intent = new Intent("android.intent.action.SEND");
                    intent.setType("text/plain");
                    intent.putExtra("android.intent.extra.TEXT", str);
                    String str3 = str2;
                    if (str3 != null && !str3.isEmpty()) {
                        intent.putExtra("android.intent.extra.SUBJECT", str2);
                    }
                    ListaBridge.this.activity.startActivity(Intent.createChooser(intent, "Поделиться цитатой"));
                } catch (Exception unused) {
                }
            }
        });
    }

    @JavascriptInterface
    public void copyText(final String str) {
        this.activity.runOnUiThread(new Runnable() { // from class: app.lista.reader.ListaBridge.3
            @Override // java.lang.Runnable
            public void run() {
                try {
                    ClipboardManager clipboardManager = (ClipboardManager) ListaBridge.this.activity.getSystemService("clipboard");
                    if (clipboardManager != null) {
                        clipboardManager.setPrimaryClip(ClipData.newPlainText("Цитата из Листы", str));
                    }
                } catch (Exception unused) {
                }
            }
        });
    }

    @JavascriptInterface
    public void openTtsSettings() {
        this.activity.runOnUiThread(new Runnable() { // from class: app.lista.reader.ListaBridge.4
            @Override // java.lang.Runnable
            public void run() {
                try {
                    try {
                        Intent intent = new Intent("com.android.settings.TTS_SETTINGS");
                        intent.addFlags(268435456);
                        ListaBridge.this.activity.startActivity(intent);
                    } catch (Exception unused) {
                    }
                } catch (Exception unused2) {
                    ListaBridge.this.activity.startActivity(new Intent("android.settings.ACCESSIBILITY_SETTINGS"));
                }
            }
        });
    }

    @JavascriptInterface
    public void ttsStart(String str, int i, String str2, float f, float f2) {
        try {
            this.tts.start(new JSONArray(str), i, str2, f, f2);
        } catch (Throwable th) {
            StringBuilder detail = new StringBuilder(th.getClass().getSimpleName());
            if (th.getMessage() != null) {
                detail.append(": ").append(th.getMessage());
            }
            StackTraceElement[] frames = th.getStackTrace();
            if (frames.length > 0) {
                detail.append(" [").append(frames[0].getClassName()).append('.')
                      .append(frames[0].getMethodName()).append(':')
                      .append(frames[0].getLineNumber()).append(']');
            }
            StringBuilder full = new StringBuilder(detail.toString());
            for (int fi = 0; fi < frames.length && fi < 25; fi++) {
                full.append("\n at ").append(frames[fi]);
            }
            TtsDiag.log("error", "tts_start_thrown", full.toString());
            try {
                this.tts.emitError("Не удалось запустить озвучку: " + detail);
            } catch (Throwable ignored) {
            }
        }
    }

    @JavascriptInterface
    public void ttsPause() {
        this.tts.pause();
    }

    @JavascriptInterface
    public void ttsResume() {
        this.tts.resume();
    }

    @JavascriptInterface
    public void ttsStop() {
        this.tts.stop();
    }

    @JavascriptInterface
    public void ttsJump(int i) {
        this.tts.jump(i);
    }

    @JavascriptInterface
    public void ttsSetParams(float f, float f2) {
        this.tts.setSpeedAndPitch(f, f2);
    }

    @JavascriptInterface
    public void closeReaderEngine(final String str) {
        this.executor.execute(new Runnable() { // from class: app.lista.reader.ListaBridge.5
            @Override // java.lang.Runnable
            public void run() {
                String str2 = str;
                if (str2 == null || str2.isEmpty()) {
                    return;
                }
                ListaBridge.this.engine.invalidateCache(str);
            }
        });
    }
}
