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

package io.archanalyzer.core.model;

import io.archanalyzer.core.frontend.CommentStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The counts of the references have to survive the contract.
 *
 * <p>The contract is what an out-of-process frontend writes, so the counts per
 * kind of reference and the list of the references that were not found have
 * to come back unchanged. A file that states only the two figures of an older
 * version is still read.
 */
class ReferenceCountTest {

    @Test
    @DisplayName("the counts per kind survive the round trip")
    void theCountsPerKindSurviveTheRoundTrip() {
        SystemModel model = new SystemModel("test");
        model.countReference(ReferenceKind.TYPE, true);
        model.countReference(ReferenceKind.TYPE, true);
        model.countReference(ReferenceKind.FIELD, true);
        // countUnresolved counts the reference as well and keeps where it
        // stands, so the reference is only counted once.
        model.countUnresolved(ReferenceKind.FIELD, "A.java", 12, "missing",
                "the attribute is not one of the attributes of the project");

        SystemModel back = ModelImporter.importModel(ModelExporter.export(model));

        assertEquals(4, back.totalReferences());
        assertEquals(1, back.unresolvedReferences());
        assertEquals(2, back.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(2, back.referenceCounts(ReferenceKind.TYPE).resolved());
        assertEquals(0, back.referenceCounts(ReferenceKind.TYPE).unresolved());
        assertEquals(2, back.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(1, back.referenceCounts(ReferenceKind.FIELD).resolved());
        assertEquals(1, back.referenceCounts(ReferenceKind.FIELD).unresolved());
        assertEquals(0.5, back.resolutionRatio(ReferenceKind.FIELD), 1e-9);
    }

    @Test
    @DisplayName("the references that were not found survive the round trip")
    void theUnresolvedReferencesSurviveTheRoundTrip() {
        SystemModel model = new SystemModel("test");
        model.countUnresolved(ReferenceKind.CALL, "B.java", 7, "doIt",
                "the member is not one of the members of the project");

        SystemModel back = ModelImporter.importModel(ModelExporter.export(model));

        assertEquals(1, back.unresolvedSamples().size());
        UnresolvedReference sample = back.unresolvedSamples().get(0);
        assertEquals(ReferenceKind.CALL, sample.kind());
        assertEquals("B.java", sample.file());
        assertEquals(7, sample.line());
        assertEquals("doIt", sample.symbol());
    }

    @Test
    @DisplayName("a file that states no kind of reference is still read")
    void anOlderFileIsStillRead() {
        ModelJson.Document document = new ModelJson.Document(2, "old", "java",
                CommentStyle.C_LIKE, List.of(), List.of(), List.of(),
                new ModelJson.ReferencesDto(12, 3));

        SystemModel model = ModelImporter.importModel(document);

        assertEquals(12, model.totalReferences());
        assertEquals(3, model.unresolvedReferences());
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).total());
    }

    @Test
    @DisplayName("the list of the unresolved references is bounded")
    void theListOfTheUnresolvedReferencesIsBounded() {
        SystemModel model = new SystemModel("test");
        for (int i = 0; i < SystemModel.MAX_UNRESOLVED_SAMPLES + 10; i++) {
            model.countUnresolved(ReferenceKind.TYPE, "A.java", i, "name" + i, "not found");
        }

        assertEquals(SystemModel.MAX_UNRESOLVED_SAMPLES, model.unresolvedSamples().size());
        assertEquals(10, model.unresolvedSampleOverflow());
        assertEquals(SystemModel.MAX_UNRESOLVED_SAMPLES + 10, model.totalReferences());
    }

    @Test
    @DisplayName("a kind that was looked for is told apart from one that was not")
    void aKindThatWasLookedForIsToldApartFromOneThatWasNot() {
        SystemModel model = new SystemModel("test");
        assertFalse(model.countsReferenceKind(ReferenceKind.TYPE));

        model.declareReferenceKind(ReferenceKind.TYPE);
        assertTrue(model.countsReferenceKind(ReferenceKind.TYPE));
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).total());
        assertFalse(model.countsReferenceKind(ReferenceKind.FIELD));

        // The declaration travels with the model, so that a model that is
        // read back says the same about what was looked for.
        SystemModel back = ModelImporter.importModel(ModelExporter.export(model));
        assertTrue(back.countsReferenceKind(ReferenceKind.TYPE));
        assertFalse(back.countsReferenceKind(ReferenceKind.FIELD));
    }

    @Test
    @DisplayName("the counts of a kind add up to the counts of the model")
    void theCountsOfTheKindsAddUp() {
        SystemModel model = new SystemModel("test");
        model.countReference(ReferenceKind.TYPE, true);
        model.countReference(ReferenceKind.FIELD, true);
        model.countUnresolved(ReferenceKind.CALL, "A.java", 1, "x", "not found");

        int total = 0;
        int missed = 0;
        for (Map.Entry<ReferenceKind, SystemModel.ReferenceCounts> entry
                : model.referenceCounts().entrySet()) {
            total += entry.getValue().total();
            missed += entry.getValue().unresolved();
        }
        assertEquals(model.totalReferences(), total);
        assertEquals(model.unresolvedReferences(), missed);
        assertTrue(model.resolutionRatio() > 0.6);
    }

    @Test
    @DisplayName("the counts of the kinds can be set at once")
    void theCountsOfTheKindsCanBeSetAtOnce() {
        Map<ReferenceKind, SystemModel.ReferenceCounts> counts = new LinkedHashMap<>();
        counts.put(ReferenceKind.TYPE,
                new SystemModel.ReferenceCounts(ReferenceKind.TYPE, 4, 3, 1));

        SystemModel model = new SystemModel("test");
        model.setReferenceCounts(counts);

        assertEquals(4, model.totalReferences());
        assertEquals(1, model.unresolvedReferences());
        assertEquals(0.75, model.resolutionRatio(ReferenceKind.TYPE), 1e-9);
    }
}
