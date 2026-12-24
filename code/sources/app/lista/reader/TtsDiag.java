package app.lista.reader;

/**
 * Lightweight TTS/OCR diagnostics sink. Forwards events to the app's
 * diagnostics journal (Settings → Журнал диагностики) when a database is
 * attached. Never throws; safe to call from any thread.
 */
public final class TtsDiag {
    private static volatile ListaDb db;

    private TtsDiag() {
    }

    public static void attach(ListaDb listaDb) {
        db = listaDb;
    }

    public static void log(String level, String event, String detail) {
        ListaDb d = db;
        if (d == null) {
            return;
        }
        try {
            d.logDiag(level, event, detail == null ? "" : detail);
        } catch (Throwable ignored) {
        }
    }
}
