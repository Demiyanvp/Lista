package app.lista.reader;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Device report: "Ошибка встроенного диктора: length=5; index=5" and
 * "Attempt to get length of null array" while reading an English exercise
 * page (digits, dashes, Latin words). Runs the exact screenshot text through
 * every pure-Java synthesis stage that precedes ONNX — any throw here is the
 * device bug, with a full stack in the failure message.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaSynthTextTest {

    private Context ctx;

    private static final String[] TEXTS = {
            "Упр. 3 — 1 cried, 2 glitters, 3 yelped, 4 endure, 5 praised, 6 softened, 7 whispered.",
            "Упр. 4 — 1 motionless, 2 monstrous, 3 wonderful, 4 amazement, 5 confident, 6 triumphantly.",
            "Упр. 5 — 1 at, 2 on, 3 in, 4 at, 5 in, 6 on.",
            "Упр. 6 — 1 swamps, 2 track, 3 clearing, 4 thuds, 5 marvellous, 6 trunks.",
            "Упр. 1 — Подписать по рисунку: roots (корни, внизу), trunk (ствол), bark (кора), branches (ветви), leaves (листва).",
            "Упр. 2 — 1 convert, 2 obtain, 3 grow, 4 absorb, 5 store.",
            "Упр. 3 — Соотнести: 1–f (tropical–rainforests), 2–a (coral–reef), 3–g (breeding–grounds), 4–e (cough–mixture), 5–d (crystal–clear), 6–b (forest–floor), 7–c (tree–bark).",
            "1. tropical rainforests — Without tropical rainforests, the Earth cannot support life as we know it.",
            "1. tropical rainforests — Without tropical rainforests, the Earth cannot support life as we know it. 2. coral reefs — Coral reefs are often called the rainforests of the sea.",
            "Упр. 3 — 1 cried, 2 glitters, 3 yelped, 4 endure, 5 praised, 6 softened, 7 whispered. Упр. 4 — 1 motionless, 2 monstrous.",
            "Что будет дальше? Не знаю... Впрочем, посмотрим! Упр. 5 — 1 at, 2 on, 3 in.",
            "Соотнеси: 5–d (crystal–clear), 6–b (forest–floor), 7–c (tree–bark)."
    };

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
    }

    @Test
    public void numberNormalizationNeverThrowsOnExerciseText() {
        for (String t : TEXTS) {
            try {
                String out = RussianNumberNormalizer.normalize(t);
                assertNotNull("normalize returned null for: " + t, out);
            } catch (Throwable e) {
                fail("RussianNumberNormalizer threw for [" + t + "]: " + stack(e));
            }
        }
    }

    @Test
    public void stressProcessorNeverThrowsOnExerciseText() {
        RussianStressProcessor.ensureLoaded(ctx);
        for (String t : TEXTS) {
            try {
                String out = RussianStressProcessor.process(ctx, t, false);
                assertNotNull("process returned null for: " + t, out);
            } catch (Throwable e) {
                fail("RussianStressProcessor threw for [" + t + "]: " + stack(e));
            }
        }
    }

    @Test
    public void segmentationNeverThrowsOnExerciseText() {
        DialogueSegmenter seg = new DialogueSegmenter();
        List<String> paragraphs = Arrays.asList(TEXTS);
        try {
            seg.prepareChapter(paragraphs, false, "narrator");
        } catch (Throwable e) {
            fail("prepareChapter threw: " + stack(e));
        }
        for (int i = 0; i < TEXTS.length; i++) {
            String t = TEXTS[i];
            try {
                String norm = DialogueSegmenter.normalizeText(t);
                assertNotNull(norm);
                if (DialogueSegmenter.isSpeakable(norm)) {
                    List<DialogueSegmenter.Segment> segments =
                            seg.segmentAt(i, norm, false, "narrator", 400);
                    assertNotNull("segments null for: " + t, segments);
                }
            } catch (Throwable e) {
                fail("segmentAt threw for [" + t + "]: " + stack(e));
            }
        }
    }

    private static String stack(Throwable e) {
        StringBuilder sb = new StringBuilder(String.valueOf(e));
        for (StackTraceElement f : e.getStackTrace()) {
            sb.append("\n at ").append(f);
        }
        if (e.getCause() != null) {
            sb.append("\n caused by ").append(e.getCause());
        }
        return sb.toString();
    }
}
