package app.lista.reader;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import app.lista.reader.BookEngine;
import app.lista.reader.BookStorage;
import app.lista.reader.TtsController;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class MainActivity extends Activity {
    private static final byte[] NO_THUMB_SENTINEL = new byte[0];
    private static final int REQ_EXPORT_BACKUP_JSON = 1003;
    private static final int REQ_EXPORT_BACKUP_ZIP = 1004;
    private static final int REQ_EXPORT_DIAG = 1006;
    private static final int REQ_IMPORT_BACKUP = 1005;
    private static final int REQ_PICK_FILES = 1001;
    private static final int REQ_PICK_FOLDER = 1002;
    public static final String START_URL = "https://appassets.lista.app/index.html";
    public static final String VIRTUAL_HOST = "appassets.lista.app";
    private BackupManager backupManager;
    private ExecutorService bridgeExecutor;
    private ListaDb db;
    private BookEngine engine;
    private ExecutorService importExecutor;
    private PdfHandler pdfHandler;
    private BookStorage storage;
    private TtsController ttsController;
    private WebView webView;
    private boolean webAppReady = false;
    private volatile boolean readerActive = false;
    private volatile boolean suppressSelectionMenu = true;
    private boolean volumeKeysEnabled = true;
    private boolean volumeKeysInverted = false;
    private boolean immersiveActive = false;
    private boolean currentDarkBars = false;
    private long lastBackPress = 0;
    private String pendingRelinkBookId = null;
    private final List<PendingImport> pendingExternalIntents = new ArrayList();
    private final Object scanLock = new Object();
    private volatile PendingScanSession activeScanSession = null;

    private static final class ScanCandidate {
        final boolean alreadyImported;
        final String folder;
        final String format;
        final String name;
        final long size;
        final Uri uri;

        ScanCandidate(Uri uri, String str, String str2, long j, String str3, boolean z) {
            this.uri = uri;
            this.name = str;
            this.format = str2;
            this.size = j;
            this.folder = str3;
            this.alreadyImported = z;
        }
    }

    private static final class PendingScanSession {
        final int flags;
        final boolean fromFolder;
        final List<ScanCandidate> items;
        final String scanId;
        final LinkedHashMap<Integer, byte[]> thumbCache = new LinkedHashMap<Integer, byte[]>(32, 0.75f, true) { // from class: app.lista.reader.MainActivity.PendingScanSession.1
            @Override // java.util.LinkedHashMap
            protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> entry) {
                return size() > 64;
            }
        };

        PendingScanSession(String str, int i, boolean z, List<ScanCandidate> list) {
            this.scanId = str;
            this.flags = i;
            this.fromFolder = z;
            this.items = list;
        }
    }

    private static final class PendingImport {
        final boolean autoOpenSingle;
        final int flags;
        final List<Uri> uris;

        PendingImport(List<Uri> list, int i, boolean z) {
            this.uris = list;
            this.flags = i;
            this.autoOpenSingle = z;
        }
    }

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code restructure failed: missing block: B:25:0x00e2, code lost:
    
        if (r0.equals("sepia") == false) goto L10;
     */
    @Override // android.app.Activity
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    protected void onCreate(Bundle bundle) {
        String str;
        super.onCreate(bundle);
        ListaDb listaDb = new ListaDb(this);
        this.db = listaDb;
        this.storage = new BookStorage(this, listaDb);
        PdfHandler pdfHandler = new PdfHandler();
        this.pdfHandler = pdfHandler;
        this.engine = new BookEngine(this.db, this.storage, pdfHandler, new PdfTextReader(this, pdfHandler));
        this.engine.setEventListener(new BookEngine.EventListener() {
            @Override
            public void onEvent(String type, JSONObject payload) {
                MainActivity.this.emitNativeEvent(type, payload);
            }
        });
        this.backupManager = new BackupManager(this, this.db, this.storage);
        char c = 3;
        this.bridgeExecutor = Executors.newFixedThreadPool(3);
        this.importExecutor = Executors.newFixedThreadPool(2);
        this.ttsController = new TtsController(this, this.db, new TtsController.Listener() { // from class: app.lista.reader.MainActivity.1
            @Override // app.lista.reader.TtsController.Listener
            public void onTtsEvent(JSONObject jSONObject) {
                MainActivity.this.emitNativeEvent("tts", jSONObject);
            }
        });
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        ListaWebView listaWebView = new ListaWebView(this);
        this.webView = listaWebView;
        listaWebView.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        this.webView.setOverScrollMode(2);
        boolean z = false;
        this.webView.setHorizontalScrollBarEnabled(false);
        this.webView.setVerticalScrollBarEnabled(false);
        configureWebView(this.webView);
        this.webView.addJavascriptInterface(new ListaBridge(this, this.db, this.storage, this.engine, this.backupManager, this.ttsController, this.bridgeExecutor), "ListaBridge");
        frameLayout.addView(this.webView);
        setContentView(frameLayout);
        String setting = this.db.getSetting("appTheme", "");
        if (setting.isEmpty()) {
            setting = (getResources().getConfiguration().uiMode & 48) == 32 ? "dark" : "light";
        }
        setting.hashCode();
        switch (setting.hashCode()) {
            case -1413862040:
                if (setting.equals("amoled")) {
                    c = 0;
                    break;
                }
                c = 65535;
                break;
            case 3075958:
                if (setting.equals("dark")) {
                    c = 1;
                    break;
                }
                c = 65535;
                break;
            case 106434956:
                if (setting.equals("paper")) {
                    c = 2;
                    break;
                }
                c = 65535;
                break;
            case 109324790:
                break;
            case 1671380268:
                if (setting.equals("discord")) {
                    c = 4;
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
                str = "#000000";
                z = true;
                break;
            case 1:
                str = "#151D18";
                z = true;
                break;
            case 2:
                str = "#F0EADB";
                break;
            case 3:
                str = "#E6DAC1";
                break;
            case 4:
                str = "#1E1F22";
                z = true;
                break;
            default:
                str = "#F6F5F1";
                break;
        }
        applySystemBars(str, str, z);
        queueExternalIntent(getIntent());
        this.webView.loadUrl(START_URL);
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        queueExternalIntent(intent);
        if (this.webAppReady) {
            flushPendingIntents();
        }
    }

    private void configureWebView(WebView webView) {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setTextZoom(100);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(-1);
        if (Build.VERSION.SDK_INT >= 26) {
            settings.setSafeBrowsingEnabled(false);
        }
        webView.setWebChromeClient(new WebChromeClient() { // from class: app.lista.reader.MainActivity.2
            @Override // android.webkit.WebChromeClient
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                if (consoleMessage == null || consoleMessage.messageLevel() != ConsoleMessage.MessageLevel.ERROR) {
                    return true;
                }
                MainActivity.this.db.logDiag("error", "js_error",
                        "line=" + consoleMessage.lineNumber() + " " + consoleMessage.message());
                return true;
            }
        });
        webView.setWebViewClient(new WebViewClient() { // from class: app.lista.reader.MainActivity.3
            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView webView2, String str) {
                super.onPageFinished(webView2, str);
                MainActivity.this.getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor(MainActivity.this.currentDarkBars ? "#151D18" : "#F6F5F1")));
            }

            @Override // android.webkit.WebViewClient
            public WebResourceResponse shouldInterceptRequest(WebView webView2, WebResourceRequest webResourceRequest) {
                Uri url = webResourceRequest.getUrl();
                return (url == null || !MainActivity.VIRTUAL_HOST.equals(url.getHost())) ? MainActivity.this.emptyResponse(403, "Offline Only") : MainActivity.this.handleVirtualRequest(url);
            }

            @Override // android.webkit.WebViewClient
            public boolean shouldOverrideUrlLoading(WebView webView2, WebResourceRequest webResourceRequest) {
                Uri url = webResourceRequest.getUrl();
                if (url != null && MainActivity.VIRTUAL_HOST.equals(url.getHost())) {
                    return false;
                }
                if (url == null) {
                    return true;
                }
                if (!"http".equals(url.getScheme()) && !"https".equals(url.getScheme()) && !"mailto".equals(url.getScheme())) {
                    return true;
                }
                try {
                    MainActivity.this.startActivity(new Intent("android.intent.action.VIEW", url));
                    return true;
                } catch (Exception unused) {
                    return true;
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public WebResourceResponse handleVirtualRequest(Uri uri) {
        String substring;
        String path = uri.getPath();
        if (path == null || path.equals("/") || path.isEmpty()) {
            path = "/index.html";
        }
        if (path.contains("..")) {
            return emptyResponse(403, "Forbidden");
        }
        try {
            if (path.startsWith("/cover/")) {
                File coverFile = this.storage.getCoverFile(path.substring(7));
                if (coverFile != null && coverFile.exists()) {
                    HashMap hashMap = new HashMap();
                    hashMap.put("Cache-Control", "max-age=86400");
                    return new WebResourceResponse("image/jpeg", null, 200, "OK", hashMap, new FileInputStream(coverFile));
                }
                return emptyResponse(404, "No Cover");
            }
            String str = "max-age=3600";
            if (path.startsWith("/pdf/")) {
                String substring2 = path.substring(5);
                int indexOf = substring2.indexOf(47);
                if (indexOf <= 0) {
                    return emptyResponse(400, "Bad PDF path");
                }
                String substring3 = substring2.substring(0, indexOf);
                int parseInt = Integer.parseInt(substring2.substring(indexOf + 1));
                String queryParameter = uri.getQueryParameter("w");
                int i = 1080;
                if (queryParameter != null) {
                    try {
                        i = Integer.parseInt(queryParameter);
                    } catch (Exception unused) {
                    }
                }
                boolean equals = "1".equals(uri.getQueryParameter("thumb"));
                byte[] renderPdfPage = this.engine.renderPdfPage(substring3, parseInt, i, equals);
                HashMap hashMap2 = new HashMap();
                if (!equals) {
                    str = "max-age=600";
                }
                hashMap2.put("Cache-Control", str);
                return new WebResourceResponse("image/jpeg", null, 200, "OK", hashMap2, new ByteArrayInputStream(renderPdfPage));
            }
            if (path.startsWith("/scan-thumb/")) {
                String substring4 = path.substring(12);
                int indexOf2 = substring4.indexOf(47);
                if (indexOf2 <= 0) {
                    return emptyResponse(400, "Bad scan thumb path");
                }
                byte[] loadPendingScanThumb = loadPendingScanThumb(substring4.substring(0, indexOf2), Integer.parseInt(substring4.substring(indexOf2 + 1)));
                if (loadPendingScanThumb != null && loadPendingScanThumb.length != 0) {
                    HashMap hashMap3 = new HashMap();
                    hashMap3.put("Cache-Control", "max-age=600");
                    return new WebResourceResponse("image/jpeg", null, 200, "OK", hashMap3, new ByteArrayInputStream(loadPendingScanThumb));
                }
                return emptyResponse(404, "No Preview");
            }
            if (path.startsWith("/asset/")) {
                String encodedPath = uri.getEncodedPath();
                if (encodedPath != null && encodedPath.startsWith("/asset/")) {
                    substring = encodedPath.substring(7);
                } else {
                    substring = path.substring(7);
                }
                int indexOf3 = substring.indexOf(47);
                if (indexOf3 <= 0) {
                    return emptyResponse(400, "Bad asset path");
                }
                BookEngine.AssetStream openBookAsset = this.engine.openBookAsset(substring.substring(0, indexOf3), substring.substring(indexOf3 + 1));
                HashMap hashMap4 = new HashMap();
                hashMap4.put("Cache-Control", "max-age=3600");
                return new WebResourceResponse(openBookAsset.mime, isTextMime(openBookAsset.mime) ? "UTF-8" : null, 200, "OK", hashMap4, openBookAsset.stream);
            }
            String str2 = "www" + path;
            InputStream open = getAssets().open(str2);
            String guessMime = guessMime(str2);
            HashMap hashMap5 = new HashMap();
            hashMap5.put("Cache-Control", "no-cache");
            return new WebResourceResponse(guessMime, isTextMime(guessMime) ? "UTF-8" : null, 200, "OK", hashMap5, open);
        } catch (Throwable unused2) {
            return emptyResponse(404, "Not Found");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public WebResourceResponse emptyResponse(int i, String str) {
        return new WebResourceResponse("text/plain", "UTF-8", i, str, null, new ByteArrayInputStream(new byte[0]));
    }

    /* JADX WARN: Removed duplicated region for block: B:12:0x0054  */
    /* JADX WARN: Removed duplicated region for block: B:23:0x006f A[ORIG_RETURN, RETURN] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private void queueExternalIntent(Intent intent) {
        ArrayList parcelableArrayListExtra;
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        ArrayList arrayList = new ArrayList();
        boolean z = false;
        if ("android.intent.action.VIEW".equals(action) && intent.getData() != null) {
            arrayList.add(intent.getData());
        } else {
            if ("android.intent.action.SEND".equals(action)) {
                Uri uri = (Uri) intent.getParcelableExtra("android.intent.extra.STREAM");
                if (uri != null) {
                    arrayList.add(uri);
                }
            } else if ("android.intent.action.SEND_MULTIPLE".equals(action) && (parcelableArrayListExtra = intent.getParcelableArrayListExtra("android.intent.extra.STREAM")) != null) {
                arrayList.addAll(parcelableArrayListExtra);
            }
            if (arrayList.isEmpty()) {
                synchronized (this.pendingExternalIntents) {
                    this.pendingExternalIntents.add(new PendingImport(arrayList, intent.getFlags(), z));
                }
                intent.setAction("android.intent.action.MAIN");
                return;
            }
            return;
        }
        z = true;
        if (arrayList.isEmpty()) {
        }
    }

    public void onWebAppReady() {
        this.webAppReady = true;
        flushPendingIntents();
    }

    private void flushPendingIntents() {
        synchronized (this.pendingExternalIntents) {
            if (this.pendingExternalIntents.isEmpty()) {
                return;
            }
            ArrayList<PendingImport> arrayList = new ArrayList(this.pendingExternalIntents);
            this.pendingExternalIntents.clear();
            for (PendingImport pendingImport : arrayList) {
                runImportBatch(pendingImport.uris, pendingImport.flags, "", null, pendingImport.autoOpenSingle);
            }
        }
    }

    public void launchFilePicker(final String str) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.4
            @Override // java.lang.Runnable
            public void run() {
                MainActivity mainActivity = MainActivity.this;
                String str2 = str;
                mainActivity.pendingRelinkBookId = (str2 == null || str2.isEmpty()) ? null : str;
                Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
                intent.addCategory("android.intent.category.OPENABLE");
                intent.setType("*/*");
                intent.putExtra("android.intent.extra.ALLOW_MULTIPLE", MainActivity.this.pendingRelinkBookId == null);
                intent.addFlags(65);
                try {
                    MainActivity.this.startActivityForResult(intent, MainActivity.REQ_PICK_FILES);
                } catch (Exception unused) {
                    Toast.makeText(MainActivity.this, "Не найден системный выбор файлов", 0).show();
                }
            }
        });
    }

    public void launchFolderPicker() {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.5
            @Override // java.lang.Runnable
            public void run() {
                Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT_TREE");
                intent.addFlags(65);
                try {
                    MainActivity.this.startActivityForResult(intent, MainActivity.REQ_PICK_FOLDER);
                } catch (Exception unused) {
                    Toast.makeText(MainActivity.this, "Выбор папки не поддерживается на этом устройстве", 0).show();
                }
            }
        });
    }

    public void launchExportBackup(final boolean z) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.6
            @Override // java.lang.Runnable
            public void run() {
                String format = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                Intent intent = new Intent("android.intent.action.CREATE_DOCUMENT");
                intent.addCategory("android.intent.category.OPENABLE");
                if (z) {
                    intent.setType("application/zip");
                    intent.putExtra("android.intent.extra.TITLE", "lista-backup-" + format + ".zip");
                    MainActivity.this.startActivityForResult(intent, MainActivity.REQ_EXPORT_BACKUP_ZIP);
                    return;
                }
                intent.setType("application/json");
                intent.putExtra("android.intent.extra.TITLE", "lista-backup-" + format + ".json");
                MainActivity.this.startActivityForResult(intent, MainActivity.REQ_EXPORT_BACKUP_JSON);
            }
        });
    }

    public void launchImportBackup() {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.7
            @Override // java.lang.Runnable
            public void run() {
                Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
                intent.addCategory("android.intent.category.OPENABLE");
                intent.setType("*/*");
                intent.putExtra("android.intent.extra.MIME_TYPES", new String[]{"application/zip", "application/json", "application/octet-stream"});
                MainActivity.this.startActivityForResult(intent, MainActivity.REQ_IMPORT_BACKUP);
            }
        });
    }

    public void launchExportDiagnostics() {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.8
            @Override // java.lang.Runnable
            public void run() {
                String format = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                Intent intent = new Intent("android.intent.action.CREATE_DOCUMENT");
                intent.addCategory("android.intent.category.OPENABLE");
                intent.setType("application/json");
                intent.putExtra("android.intent.extra.TITLE", "lista-diagnostics-" + format + ".json");
                MainActivity.this.startActivityForResult(intent, MainActivity.REQ_EXPORT_DIAG);
            }
        });
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i2 != -1 || intent == null) {
            this.pendingRelinkBookId = null;
            return;
        }
        int flags = intent.getFlags();
        if (i == REQ_PICK_FILES) {
            String str = this.pendingRelinkBookId;
            this.pendingRelinkBookId = null;
            ArrayList arrayList = new ArrayList();
            ClipData clipData = intent.getClipData();
            if (clipData != null) {
                for (int i3 = 0; i3 < clipData.getItemCount(); i3++) {
                    Uri uri = clipData.getItemAt(i3).getUri();
                    if (uri != null) {
                        arrayList.add(uri);
                    }
                }
            } else if (intent.getData() != null) {
                arrayList.add(intent.getData());
            }
            if (arrayList.isEmpty()) {
                return;
            }
            if (str == null && arrayList.size() >= 2) {
                runPickedFilesPreview(arrayList, flags);
                return;
            } else {
                runImportBatch(arrayList, flags, "", str, false);
                return;
            }
        }
        if (i == REQ_PICK_FOLDER && intent.getData() != null) {
            Uri data = intent.getData();
            this.storage.tryPersistReadPermission(data, flags);
            runFolderScan(data, flags);
            return;
        }
        if (i == REQ_EXPORT_BACKUP_JSON && intent.getData() != null) {
            runBackupExport(intent.getData(), false);
            return;
        }
        if (i == REQ_EXPORT_BACKUP_ZIP && intent.getData() != null) {
            runBackupExport(intent.getData(), true);
            return;
        }
        if (i == REQ_IMPORT_BACKUP && intent.getData() != null) {
            runBackupImport(intent.getData());
        } else {
            if (i != REQ_EXPORT_DIAG || intent.getData() == null) {
                return;
            }
            final Uri data2 = intent.getData();
            this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.9
                @Override // java.lang.Runnable
                public void run() {
                    JSONObject jSONObject = new JSONObject();
                    try {
                        MainActivity.this.backupManager.exportDiagnostics(data2);
                        jSONObject.put("ok", true);
                        jSONObject.put("message", "Журнал диагностики сохранён");
                    } catch (Exception e) {
                        try {
                            jSONObject.put("ok", false);
                            jSONObject.put("message", e.getMessage());
                        } catch (Exception unused) {
                        }
                    }
                    MainActivity.this.emitNativeEvent("toast", jSONObject);
                }
            });
        }
    }

    private void runImportBatch(final List<Uri> list, final int i, final String str, final String str2, final boolean z) {
        this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.10
            @Override // java.lang.Runnable
            public void run() {
                int size = list.size();
                boolean z2 = false;
                MainActivity.this.emitImportProgress(0, size, str2 != null ? "Обновляю связь с файлом…" : "Добавляю книги…");
                String str3 = "";
                String str4 = "";
                String str5 = str4;
                int i2 = 0;
                int i3 = 0;
                int i4 = 0;
                int i5 = 0;
                int i6 = 0;
                while (i2 < size) {
                    int i7 = i2 + 1;
                    MainActivity.this.emitImportProgress(i7, size, "Обработка файла " + i7 + " из " + size + "…");
                    BookEngine.ImportOutcome importUri = MainActivity.this.engine.importUri((Uri) list.get(i2), i, str, str2);
                    if (importUri.error != null && !importUri.skipped) {
                        i5++;
                        str5 = importUri.error;
                    } else if (importUri.skipped) {
                        i4++;
                        str5 = importUri.error;
                    } else if (importUri.duplicate) {
                        i6++;
                        str4 = importUri.bookId;
                    } else if (importUri.bookId != null) {
                        i3++;
                        str4 = importUri.bookId;
                    }
                    i2 = i7;
                }
                JSONObject jSONObject = new JSONObject();
                try {
                    jSONObject.put("added", i3);
                    jSONObject.put("duplicates", i6);
                    jSONObject.put("skipped", i4);
                    jSONObject.put("failed", i5);
                    jSONObject.put("relinked", str2 != null && i3 > 0);
                    jSONObject.put("lastBookId", str4);
                    if (z && size == 1 && !str4.isEmpty()) {
                        z2 = true;
                    }
                    jSONObject.put("autoOpen", z2);
                    if (str5 != null) {
                        str3 = str5;
                    }
                    jSONObject.put("lastError", str3);
                    jSONObject.put("books", MainActivity.this.db.listBooksJson());
                    jSONObject.put("storageBytes", MainActivity.this.storage.calculateAppStorageBytes());
                } catch (Exception unused) {
                }
                MainActivity.this.emitNativeEvent("importDone", jSONObject);
            }
        });
    }

    private static boolean formatSupportsThumbProbe(String str) {
        return "pdf".equals(str) || "epub".equals(str) || "fb2".equals(str) || "fb2.zip".equals(str) || "cbz".equals(str) || "image".equals(str);
    }

    private static String stripBookExtension(String str) {
        if (str == null) {
            return "Книга";
        }
        String trim = str.trim();
        if (trim.toLowerCase(Locale.ROOT).endsWith(".fb2.zip")) {
            trim = trim.substring(0, trim.length() - 8);
        } else {
            int lastIndexOf = trim.lastIndexOf(46);
            if (lastIndexOf > 0) {
                trim = trim.substring(0, lastIndexOf);
            }
        }
        String trim2 = trim.replace('_', ' ').trim();
        return trim2.isEmpty() ? str : trim2;
    }

    private byte[] loadPendingScanThumb(String str, int i) {
        PendingScanSession pendingScanSession = this.activeScanSession;
        byte[] bArr = null;
        if (pendingScanSession == null || !pendingScanSession.scanId.equals(str) || i < 0 || i >= pendingScanSession.items.size()) {
            return null;
        }
        synchronized (this.scanLock) {
            byte[] bArr2 = pendingScanSession.thumbCache.get(Integer.valueOf(i));
            if (bArr2 != null) {
                if (bArr2 != NO_THUMB_SENTINEL) {
                    bArr = bArr2;
                }
                return bArr;
            }
            ScanCandidate scanCandidate = pendingScanSession.items.get(i);
            if (!formatSupportsThumbProbe(scanCandidate.format)) {
                return null;
            }
            byte[] renderPreviewThumbJpeg = this.storage.renderPreviewThumbJpeg(scanCandidate.uri, scanCandidate.format);
            synchronized (this.scanLock) {
                if (this.activeScanSession == pendingScanSession) {
                    pendingScanSession.thumbCache.put(Integer.valueOf(i), (renderPreviewThumbJpeg == null || renderPreviewThumbJpeg.length <= 0) ? NO_THUMB_SENTINEL : renderPreviewThumbJpeg);
                }
            }
            return renderPreviewThumbJpeg;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void emitScanPickerSession(String str, boolean z, int i, List<ScanCandidate> list) {
        Collections.sort(list, new Comparator<ScanCandidate>() { // from class: app.lista.reader.MainActivity.11
            /* JADX DEBUG: Method merged with bridge method: compare(Ljava/lang/Object;Ljava/lang/Object;)I */
            @Override // java.util.Comparator
            public int compare(ScanCandidate scanCandidate, ScanCandidate scanCandidate2) {
                if (scanCandidate.alreadyImported != scanCandidate2.alreadyImported) {
                    return scanCandidate.alreadyImported ? 1 : -1;
                }
                return scanCandidate.name.compareToIgnoreCase(scanCandidate2.name);
            }
        });
        String str2 = "sc-" + System.currentTimeMillis();
        PendingScanSession pendingScanSession = new PendingScanSession(str2, i, z, list);
        synchronized (this.scanLock) {
            this.activeScanSession = pendingScanSession;
        }
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("scanId", str2);
            if (str == null || str.isEmpty()) {
                str = "Найденные книги";
            }
            jSONObject.put("title", str);
            jSONObject.put("source", z ? "folder" : "files");
            jSONObject.put("preselectAll", !z);
            JSONArray jSONArray = new JSONArray();
            for (int i2 = 0; i2 < list.size(); i2++) {
                ScanCandidate scanCandidate = list.get(i2);
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put("idx", i2);
                jSONObject2.put("name", scanCandidate.name);
                jSONObject2.put("title", stripBookExtension(scanCandidate.name));
                jSONObject2.put("format", scanCandidate.format);
                jSONObject2.put("size", scanCandidate.size);
                jSONObject2.put("folder", scanCandidate.folder);
                jSONObject2.put("alreadyImported", scanCandidate.alreadyImported);
                jSONObject2.put("hasThumbProbe", formatSupportsThumbProbe(scanCandidate.format));
                jSONArray.put(jSONObject2);
            }
            jSONObject.put("items", jSONArray);
            jSONObject.put("total", list.size());
        } catch (Exception unused) {
        }
        emitNativeEvent("folderScanReady", jSONObject);
    }

    private void runPickedFilesPreview(final List<Uri> list, final int i) {
        this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.12
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.emitImportProgress(0, 0, "Подготавливаю список файлов…");
                ArrayList arrayList = new ArrayList();
                int i2 = 0;
                for (int i3 = 0; i3 < list.size(); i3++) {
                    Uri uri = (Uri) list.get(i3);
                    BookStorage.UriMeta queryUriMeta = MainActivity.this.storage.queryUriMeta(uri);
                    String detectFormat = IoUtils.detectFormat(queryUriMeta.fileName, queryUriMeta.mimeType);
                    if (detectFormat.isEmpty()) {
                        i2++;
                    } else {
                        arrayList.add(new ScanCandidate(uri, queryUriMeta.fileName, detectFormat, queryUriMeta.fileSize, "", (MainActivity.this.db.findBookIdBySourceUri(uri.toString()) == null && MainActivity.this.db.findBookIdByFileNameAndSize(queryUriMeta.fileName, queryUriMeta.fileSize) == null) ? false : true));
                    }
                }
                if (!arrayList.isEmpty()) {
                    MainActivity.this.emitScanPickerSession("Выбранные файлы", false, i, arrayList);
                    return;
                }
                JSONObject jSONObject = new JSONObject();
                try {
                    jSONObject.put("added", 0);
                    jSONObject.put("duplicates", 0);
                    jSONObject.put("skipped", i2);
                    jSONObject.put("failed", 0);
                    jSONObject.put("lastError", "Среди выбранных файлов нет поддерживаемых форматов");
                    jSONObject.put("books", MainActivity.this.db.listBooksJson());
                } catch (Exception unused) {
                }
                MainActivity.this.emitNativeEvent("importDone", jSONObject);
            }
        });
    }

    private void runFolderScan(final Uri uri, final int i) {
        this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.13
            @Override // java.lang.Runnable
            public void run() {
                int i2;
                boolean z;
                ArrayList arrayList;
                boolean z2 = false;
                MainActivity.this.emitImportProgress(0, 0, "Сканирую папку…");
                List<BookStorage.ScannedFile> scanDocumentTree = MainActivity.this.storage.scanDocumentTree(uri);
                if (scanDocumentTree.isEmpty()) {
                    JSONObject jSONObject = new JSONObject();
                    try {
                        jSONObject.put("added", 0);
                        jSONObject.put("duplicates", 0);
                        jSONObject.put("skipped", 0);
                        jSONObject.put("failed", 0);
                        jSONObject.put("folderEmpty", true);
                        jSONObject.put("books", MainActivity.this.db.listBooksJson());
                    } catch (Exception unused) {
                    }
                    MainActivity.this.emitNativeEvent("importDone", jSONObject);
                    return;
                }
                ArrayList arrayList2 = new ArrayList(scanDocumentTree.size());
                int i3 = 0;
                while (i3 < scanDocumentTree.size()) {
                    BookStorage.ScannedFile scannedFile = scanDocumentTree.get(i3);
                    String detectFormat = IoUtils.detectFormat(scannedFile.name, scannedFile.mime);
                    if (detectFormat.isEmpty()) {
                        arrayList = arrayList2;
                        i2 = i3;
                    } else {
                        if (MainActivity.this.db.findBookIdBySourceUri(scannedFile.uri.toString()) == null) {
                            i2 = i3;
                            if (MainActivity.this.db.findBookIdByFileNameAndSize(scannedFile.name, scannedFile.size) == null) {
                                z = z2;
                                arrayList = arrayList2;
                                arrayList.add(new ScanCandidate(scannedFile.uri, scannedFile.name, detectFormat, scannedFile.size, scannedFile.folder, z));
                            }
                        } else {
                            i2 = i3;
                        }
                        z = true;
                        arrayList = arrayList2;
                        arrayList.add(new ScanCandidate(scannedFile.uri, scannedFile.name, detectFormat, scannedFile.size, scannedFile.folder, z));
                    }
                    i3 = i2 + 1;
                    arrayList2 = arrayList;
                    z2 = false;
                }
                ArrayList arrayList3 = arrayList2;
                if (!arrayList3.isEmpty()) {
                    MainActivity.this.emitScanPickerSession(MainActivity.this.storage.extractTreeFolderLabel(uri), true, i, arrayList3);
                    return;
                }
                JSONObject jSONObject2 = new JSONObject();
                try {
                    jSONObject2.put("added", 0);
                    jSONObject2.put("duplicates", 0);
                    jSONObject2.put("skipped", 0);
                    jSONObject2.put("failed", 0);
                    jSONObject2.put("folderEmpty", true);
                    jSONObject2.put("books", MainActivity.this.db.listBooksJson());
                } catch (Exception unused2) {
                }
                MainActivity.this.emitNativeEvent("importDone", jSONObject2);
            }
        });
    }

    public boolean confirmPendingScanImport(String str, List<Integer> list) {
        synchronized (this.scanLock) {
            if (this.activeScanSession != null && (str == null || str.isEmpty() || str.equals(this.activeScanSession.scanId))) {
                final PendingScanSession pendingScanSession = this.activeScanSession;
                this.activeScanSession = null;
                pendingScanSession.thumbCache.clear();
                final ArrayList arrayList = new ArrayList();
                if (list != null) {
                    boolean[] zArr = new boolean[pendingScanSession.items.size()];
                    Iterator<Integer> it = list.iterator();
                    while (it.hasNext()) {
                        int intValue = it.next().intValue();
                        if (intValue >= 0 && intValue < pendingScanSession.items.size() && !zArr[intValue]) {
                            zArr[intValue] = true;
                            arrayList.add(pendingScanSession.items.get(intValue));
                        }
                    }
                }
                if (arrayList.isEmpty()) {
                    return true;
                }
                this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.14
                    @Override // java.lang.Runnable
                    public void run() {
                        int size = arrayList.size();
                        int i = 0;
                        MainActivity.this.emitImportProgress(0, size, "Импортирую выбранные книги…");
                        String str2 = "";
                        String str3 = "";
                        String str4 = str3;
                        int i2 = 0;
                        int i3 = 0;
                        int i4 = 0;
                        int i5 = 0;
                        while (i < size) {
                            ScanCandidate scanCandidate = (ScanCandidate) arrayList.get(i);
                            i++;
                            MainActivity.this.emitImportProgress(i, size, "Импорт " + i + " из " + size + "…");
                            BookEngine.ImportOutcome importUri = MainActivity.this.engine.importUri(scanCandidate.uri, pendingScanSession.flags, scanCandidate.folder, null);
                            if (importUri.error != null && !importUri.skipped) {
                                i4++;
                                str4 = importUri.error;
                            } else if (importUri.skipped) {
                                i3++;
                                str4 = importUri.error;
                            } else if (importUri.duplicate) {
                                i5++;
                                str3 = importUri.bookId;
                            } else if (importUri.bookId != null) {
                                i2++;
                                str3 = importUri.bookId;
                            }
                        }
                        JSONObject jSONObject = new JSONObject();
                        try {
                            jSONObject.put("added", i2);
                            jSONObject.put("duplicates", i5);
                            jSONObject.put("skipped", i3);
                            jSONObject.put("failed", i4);
                            jSONObject.put("folderScan", pendingScanSession.fromFolder);
                            jSONObject.put("lastBookId", str3);
                            if (str4 != null) {
                                str2 = str4;
                            }
                            jSONObject.put("lastError", str2);
                            jSONObject.put("books", MainActivity.this.db.listBooksJson());
                            jSONObject.put("storageBytes", MainActivity.this.storage.calculateAppStorageBytes());
                        } catch (Exception unused) {
                        }
                        MainActivity.this.emitNativeEvent("importDone", jSONObject);
                    }
                });
                return true;
            }
            return false;
        }
    }

    public void cancelPendingScan(String str) {
        synchronized (this.scanLock) {
            if (this.activeScanSession != null && (str == null || str.isEmpty() || str.equals(this.activeScanSession.scanId))) {
                this.activeScanSession.thumbCache.clear();
                this.activeScanSession = null;
            }
        }
    }

    private void runBackupExport(final Uri uri, final boolean z) {
        this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.15
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.emitImportProgress(0, 0, z ? "Собираю ZIP-архив библиотеки…" : "Сохраняю резервную копию…");
                JSONObject jSONObject = new JSONObject();
                try {
                    JSONObject exportBackup = MainActivity.this.backupManager.exportBackup(uri, z);
                    jSONObject.put("ok", true);
                    jSONObject.put("action", "export");
                    jSONObject.put("summary", exportBackup);
                } catch (Exception e) {
                    try {
                        jSONObject.put("ok", false);
                        jSONObject.put("action", "export");
                        jSONObject.put("error", e.getMessage());
                    } catch (Exception unused) {
                    }
                }
                MainActivity.this.emitNativeEvent("backupDone", jSONObject);
            }
        });
    }

    private void runBackupImport(final Uri uri) {
        this.importExecutor.execute(new Runnable() { // from class: app.lista.reader.MainActivity.16
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.emitImportProgress(0, 0, "Восстанавливаю из резервной копии…");
                JSONObject jSONObject = new JSONObject();
                try {
                    JSONObject importBackup = MainActivity.this.backupManager.importBackup(uri);
                    jSONObject.put("ok", true);
                    jSONObject.put("action", "import");
                    jSONObject.put("summary", importBackup);
                    jSONObject.put("books", MainActivity.this.db.listBooksJson());
                    jSONObject.put("collections", MainActivity.this.db.listCollectionsJson());
                    jSONObject.put("settings", MainActivity.this.db.getAllSettings());
                    jSONObject.put("stats", MainActivity.this.db.getStatsSummary());
                    jSONObject.put("storageBytes", MainActivity.this.storage.calculateAppStorageBytes());
                } catch (Exception e) {
                    try {
                        jSONObject.put("ok", false);
                        jSONObject.put("action", "import");
                        jSONObject.put("error", e.getMessage());
                    } catch (Exception unused) {
                    }
                }
                MainActivity.this.emitNativeEvent("backupDone", jSONObject);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void emitImportProgress(int i, int i2, String str) {
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("current", i);
            jSONObject.put("total", i2);
            jSONObject.put("text", str);
        } catch (Exception unused) {
        }
        emitNativeEvent("importProgress", jSONObject);
    }

    public void applySystemBars(final String str, final String str2, boolean z) {
        this.currentDarkBars = z;
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.17
            @Override // java.lang.Runnable
            public void run() {
                try {
                    int parseColor = Color.parseColor(str);
                    int parseColor2 = Color.parseColor(str2);
                    Window window = MainActivity.this.getWindow();
                    window.addFlags(Integer.MIN_VALUE);
                    window.setStatusBarColor(parseColor);
                    window.setNavigationBarColor(parseColor2);
                    if (MainActivity.this.webView != null) {
                        MainActivity.this.webView.setBackgroundColor(parseColor);
                    }
                    MainActivity.this.updateSystemUiFlags(window.getDecorView());
                } catch (Exception unused) {
                }
            }
        });
    }

    public void setImmersiveMode(boolean z) {
        this.immersiveActive = z;
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.18
            @Override // java.lang.Runnable
            public void run() {
                MainActivity mainActivity = MainActivity.this;
                mainActivity.updateSystemUiFlags(mainActivity.getWindow().getDecorView());
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateSystemUiFlags(View view) {
        int i = this.immersiveActive ? 4358 : 256;
        if (!this.currentDarkBars) {
            i |= 8192;
            if (Build.VERSION.SDK_INT >= 26) {
                i |= 16;
            }
        }
        view.setSystemUiVisibility(i);
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z && this.immersiveActive) {
            updateSystemUiFlags(getWindow().getDecorView());
        }
    }

    public void setWindowBrightness(final float f) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.19
            @Override // java.lang.Runnable
            public void run() {
                WindowManager.LayoutParams attributes = MainActivity.this.getWindow().getAttributes();
                float f2 = f;
                if (f2 < 0.0f) {
                    attributes.screenBrightness = -1.0f;
                } else {
                    attributes.screenBrightness = Math.max(0.02f, Math.min(1.0f, f2));
                }
                MainActivity.this.getWindow().setAttributes(attributes);
            }
        });
    }

    public void setKeepScreenOn(final boolean z) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.20
            @Override // java.lang.Runnable
            public void run() {
                if (z) {
                    MainActivity.this.getWindow().addFlags(128);
                } else {
                    MainActivity.this.getWindow().clearFlags(128);
                }
            }
        });
    }

    public void setOrientationLock(final String str) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.21
            @Override // java.lang.Runnable
            public void run() {
                int i;
                if ("portrait".equals(str)) {
                    i = 7;
                } else {
                    i = "landscape".equals(str) ? 6 : -1;
                }
                MainActivity.this.setRequestedOrientation(i);
            }
        });
    }

    public void setReaderInputState(boolean z, boolean z2, boolean z3) {
        this.readerActive = z;
        this.volumeKeysEnabled = z2;
        this.volumeKeysInverted = z3;
        if (!z) {
            this.suppressSelectionMenu = false;
        } else {
            this.suppressSelectionMenu = true;
        }
    }

    public void setSelectionMenuSuppressed(boolean z) {
        this.suppressSelectionMenu = z;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean shouldSuppressSystemSelectionMenu() {
        return this.readerActive && this.suppressSelectionMenu;
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onActionModeStarted(ActionMode actionMode) {
        super.onActionModeStarted(actionMode);
        if (!shouldSuppressSystemSelectionMenu() || actionMode == null) {
            return;
        }
        try {
            Menu menu = actionMode.getMenu();
            if (menu != null) {
                menu.clear();
            }
        } catch (Throwable unused) {
        }
    }

    private final class ListaWebView extends WebView {
        ListaWebView(Context context) {
            super(context);
        }

        @Override // android.view.View
        public ActionMode startActionMode(ActionMode.Callback callback) {
            if (callback != null && MainActivity.this.shouldSuppressSystemSelectionMenu()) {
                return super.startActionMode(wrapEmptyCallback(callback));
            }
            return super.startActionMode(callback);
        }

        @Override // android.view.View
        public ActionMode startActionMode(ActionMode.Callback callback, int i) {
            if (callback != null && MainActivity.this.shouldSuppressSystemSelectionMenu()) {
                return super.startActionMode(wrapEmptyCallback2(callback), i);
            }
            return super.startActionMode(callback, i);
        }

        private ActionMode.Callback wrapEmptyCallback(final ActionMode.Callback callback) {
            return new ActionMode.Callback() { // from class: app.lista.reader.MainActivity.ListaWebView.1
                @Override // android.view.ActionMode.Callback
                public boolean onCreateActionMode(ActionMode actionMode, Menu menu) {
                    callback.onCreateActionMode(actionMode, menu);
                    if (menu == null) {
                        return true;
                    }
                    menu.clear();
                    return true;
                }

                @Override // android.view.ActionMode.Callback
                public boolean onPrepareActionMode(ActionMode actionMode, Menu menu) {
                    if (menu == null) {
                        return false;
                    }
                    menu.clear();
                    return false;
                }

                @Override // android.view.ActionMode.Callback
                public boolean onActionItemClicked(ActionMode actionMode, MenuItem menuItem) {
                    return callback.onActionItemClicked(actionMode, menuItem);
                }

                @Override // android.view.ActionMode.Callback
                public void onDestroyActionMode(ActionMode actionMode) {
                    callback.onDestroyActionMode(actionMode);
                }
            };
        }

        private ActionMode.Callback2 wrapEmptyCallback2(final ActionMode.Callback callback) {
            return new ActionMode.Callback2() { // from class: app.lista.reader.MainActivity.ListaWebView.2
                @Override // android.view.ActionMode.Callback
                public boolean onCreateActionMode(ActionMode actionMode, Menu menu) {
                    callback.onCreateActionMode(actionMode, menu);
                    if (menu == null) {
                        return true;
                    }
                    menu.clear();
                    return true;
                }

                @Override // android.view.ActionMode.Callback
                public boolean onPrepareActionMode(ActionMode actionMode, Menu menu) {
                    if (menu == null) {
                        return false;
                    }
                    menu.clear();
                    return false;
                }

                @Override // android.view.ActionMode.Callback
                public boolean onActionItemClicked(ActionMode actionMode, MenuItem menuItem) {
                    return callback.onActionItemClicked(actionMode, menuItem);
                }

                @Override // android.view.ActionMode.Callback
                public void onDestroyActionMode(ActionMode actionMode) {
                    callback.onDestroyActionMode(actionMode);
                }

                @Override // android.view.ActionMode.Callback2
                public void onGetContentRect(ActionMode actionMode, View view, Rect rect) {
                    if (rect != null) {
                        rect.set(0, -1000, 0, -1000);
                    }
                }
            };
        }
    }

    public void performHaptic(final String str) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.22
            @Override // java.lang.Runnable
            public void run() {
                if (MainActivity.this.webView == null) {
                    return;
                }
                MainActivity.this.webView.performHapticFeedback("medium".equals(str) ? 0 : 4, 2);
            }
        });
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyDown(int i, KeyEvent keyEvent) {
        if (this.readerActive && this.volumeKeysEnabled) {
            if (i == 25) {
                evalJs("window.ListaApp && window.ListaApp.onVolumeTurn('" + (this.volumeKeysInverted ? "prev" : "next") + "');");
                return true;
            }
            if (i == 24) {
                evalJs("window.ListaApp && window.ListaApp.onVolumeTurn('" + (this.volumeKeysInverted ? "next" : "prev") + "');");
                return true;
            }
        }
        return super.onKeyDown(i, keyEvent);
    }

    @Override // android.app.Activity, android.view.KeyEvent.Callback
    public boolean onKeyUp(int i, KeyEvent keyEvent) {
        if (this.readerActive && this.volumeKeysEnabled && (i == 25 || i == 24)) {
            return true;
        }
        return super.onKeyUp(i, keyEvent);
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        WebView webView = this.webView;
        if (webView != null && this.webAppReady) {
            webView.evaluateJavascript("(window.ListaApp && window.ListaApp.onBackPressed) ? window.ListaApp.onBackPressed() : false", new ValueCallback<String>() { // from class: app.lista.reader.MainActivity.23
                /* JADX DEBUG: Method merged with bridge method: onReceiveValue(Ljava/lang/Object;)V */
                @Override // android.webkit.ValueCallback
                public void onReceiveValue(String str) {
                    if ("true".equals(str)) {
                        return;
                    }
                    MainActivity.this.handleDoubleBackExit();
                }
            });
        } else {
            handleDoubleBackExit();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void handleDoubleBackExit() {
        long currentTimeMillis = System.currentTimeMillis();
        if (currentTimeMillis - this.lastBackPress < 1800) {
            finish();
        } else {
            this.lastBackPress = currentTimeMillis;
            Toast.makeText(this, "Нажмите «Назад» ещё раз для выхода", 0).show();
        }
    }

    public void emitNativeEvent(String str, JSONObject jSONObject) {
        evalJs("window.ListaApp && window.ListaApp.onNativeEvent(" + IoUtils.safeJsonString(str) + ", " + (jSONObject == null ? "{}" : jSONObject.toString()) + ");");
    }

    public void evalJs(final String str) {
        runOnUiThread(new Runnable() { // from class: app.lista.reader.MainActivity.24
            @Override // java.lang.Runnable
            public void run() {
                if (MainActivity.this.webView != null) {
                    MainActivity.this.webView.evaluateJavascript(str, null);
                }
            }
        });
    }

    public static String guessMime(String str) {
        String lowerCase = str.toLowerCase(Locale.ROOT);
        return (lowerCase.endsWith(".html") || lowerCase.endsWith(".htm") || lowerCase.endsWith(".xhtml")) ? "text/html" : lowerCase.endsWith(".css") ? "text/css" : lowerCase.endsWith(".js") ? "application/javascript" : lowerCase.endsWith(".json") ? "application/json" : lowerCase.endsWith(".svg") ? "image/svg+xml" : lowerCase.endsWith(".png") ? "image/png" : (lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg")) ? "image/jpeg" : lowerCase.endsWith(".webp") ? "image/webp" : lowerCase.endsWith(".gif") ? "image/gif" : lowerCase.endsWith(".bmp") ? "image/bmp" : lowerCase.endsWith(".woff2") ? "font/woff2" : lowerCase.endsWith(".ttf") ? "font/ttf" : "application/octet-stream";
    }

    public static boolean isTextMime(String str) {
        return str.startsWith("text/") || str.equals("application/javascript") || str.equals("application/json") || str.equals("image/svg+xml");
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        if (this.webAppReady) {
            evalJs("window.ListaApp && window.ListaApp.onAppResume && window.ListaApp.onAppResume();");
        }
    }

    @Override // android.app.Activity
    protected void onPause() {
        super.onPause();
        if (this.webAppReady) {
            evalJs("window.ListaApp && window.ListaApp.onAppPause && window.ListaApp.onAppPause();");
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        cancelPendingScan(null);
        TtsController ttsController = this.ttsController;
        if (ttsController != null) {
            ttsController.shutdown();
        }
        PdfHandler pdfHandler = this.pdfHandler;
        if (pdfHandler != null) {
            pdfHandler.close();
        }
        ExecutorService executorService = this.bridgeExecutor;
        if (executorService != null) {
            executorService.shutdownNow();
        }
        ExecutorService executorService2 = this.importExecutor;
        if (executorService2 != null) {
            executorService2.shutdownNow();
        }
        ListaDb listaDb = this.db;
        if (listaDb != null) {
            listaDb.close();
        }
        WebView webView = this.webView;
        if (webView != null) {
            webView.destroy();
            this.webView = null;
        }
        super.onDestroy();
    }
}
