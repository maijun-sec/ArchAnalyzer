/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.core.model;

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The wording of a gap is one vocabulary for all the frontends.
 *
 * <p>The frontends decide what a gap is - that is what the language allows
 * them to know - but they do not write the wording of it: the kind of the
 * reference says it, and the core says it in one place. These tests hold
 * that rule, so that a missing attribute reads the same in a Java project
 * and in a Go one.
 */
class GapReasonTest {

    @Test
    @DisplayName("every kind of reference has a wording of its own")
    void everyKindHasAWording() {
        Set<String> texts = new HashSet<>();
        for (ReferenceKind kind : ReferenceKind.values()) {
            GapReason reason = GapReason.of(kind);
            assertNotNull(reason, "no wording for " + kind);
            assertNotNull(reason.text());
            assertFalse(reason.text().isBlank(), "the wording of " + kind + " is empty");
            texts.add(reason.text());
        }
        assertEquals(ReferenceKind.values().length, texts.size(),
                "two kinds share one wording: " + texts);
    }

    @Test
    @DisplayName("the model writes the wording of the kind, not one of its own")
    void theModelWritesTheWordingOfTheKind() {
        SystemModel model = new SystemModel("test");
        model.countUnresolved(ReferenceKind.TYPE, "A.java", 1, "Missing");
        model.countUnresolved(ReferenceKind.FIELD, "A.java", 2, "missing");
        model.countUnresolved(ReferenceKind.CALL, "A.java", 3, "doIt");
        model.countUnresolved(ReferenceKind.INHERIT, "A.java", 4, "Base");

        List<UnresolvedReference> samples = model.unresolvedSamples();
        assertEquals(4, samples.size());
        assertEquals(GapReason.TYPE.text(), samples.get(0).reason());
        assertEquals(GapReason.FIELD.text(), samples.get(1).reason());
        assertEquals(GapReason.CALL.text(), samples.get(2).reason());
        assertEquals(GapReason.INHERIT.text(), samples.get(3).reason());
    }

    @Test
    @DisplayName("the wording of a gap that comes from a file is the wording of the core")
    void theWordingOfAGapFromAFileIsTheWordingOfTheCore() {
        // A frontend that speaks in its own words: the core does not take
        // the wording over, it writes its own.
        ModelJson.Document document = new ModelJson.Document(ModelJson.VERSION,
                "test", "java", CommentStyle.C_LIKE,
                List.of(), List.of(), List.of(),
                new ModelJson.ReferencesDto(1, 1,
                        List.of(new ModelJson.ReferenceCountDto("TYPE", 1, 0, 1)),
                        List.of(new ModelJson.UnresolvedReferenceDto("TYPE", "A.java", 12, "Missing",
                                "a wording that a frontend wrote"))));

        SystemModel back = ModelImporter.importModel(document);
        assertEquals(1, back.unresolvedSamples().size());
        assertEquals(GapReason.TYPE.text(), back.unresolvedSamples().get(0).reason(),
                "the wording of the core did not replace the one of the frontend");
    }
}
