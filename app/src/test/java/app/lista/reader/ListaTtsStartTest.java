package app.lista.reader;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.Assert.*;

/**
 * Reproduces the "Вслух" silent-stuck report: pressing play must either
 * start the pipeline (events flow) or surface a visible error event.
 * A synchronous throw from TtsController.start() used to be swallowed by
 * ListaBridge.ttsStart's empty catch, leaving the UI optimistic forever.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaTtsStartTest {

    private Context ctx;
    private ListaDb db;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
    }

    @Test
    public void startNeverThrowsSynchronously() {
        final List<JSONObject> events = new CopyOnWriteArrayList<>();
        TtsController tts = new TtsController(ctx, db, new TtsController.Listener() {
            @Override
            public void onTtsEvent(JSONObject jSONObject) {
                events.add(jSONObject);
            }
        });

        JSONArray paras = new JSONArray();
        paras.put("— Здравствуйте! — сказала Наталья. — Как дела?");
        paras.put("В 1945 году закончилась война, и 9 мая наступил мир.");
        StringBuilder longPara = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longPara.append("Он шёл по длинной улице и думал о том, как всё сложно устроено в жизни человека. ");
        }
        paras.put(longPara.toString());
        paras.put("Что будет дальше? Не знаю... Впрочем, посмотрим!");

        try {
            tts.start(paras, 0, "ru", 1.0f, 1.0f);
        } catch (Throwable t) {
            fail("TtsController.start threw synchronously (was silently swallowed): " + t);
        }

        // On the JVM there are no native ONNX libs, so the offline path must
        // fail loudly through the event channel — never stay silent.
        // First run may extract bundled model assets, so allow ample time.
        long deadline = System.currentTimeMillis() + 60000;
        while (events.isEmpty() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ignored) {
            }
        }
        assertFalse(
                "no TTS events after start(): silent stall (the reported bug)",
                events.isEmpty());

        tts.shutdown();
    }
}
