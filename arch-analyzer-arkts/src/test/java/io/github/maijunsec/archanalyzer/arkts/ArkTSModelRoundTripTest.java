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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The model of an ArkTS project survives the trip through the form the core
 * reads.
 */
class ArkTSModelRoundTripTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts");

    private static final Path GLOBALS = Path.of("src", "test", "resources", "globals");

    @Test
    @DisplayName("every measure of every entity survives the trip")
    void everyMeasureSurvives() {
        SystemModel original = new ArkTSFrontend()
                .parse(ParseRequest.ofSources(List.of(SAMPLE)));
        ArkTSRoundTrip.assertEveryMeasureSurvives(original);
    }

    @Test
    @DisplayName("the visibility and the returned type survive the trip")
    void keepsTheVisibilityAndTheReturnedType() {
        SystemModel original = new ArkTSFrontend()
                .parse(ParseRequest.ofSources(List.of(SAMPLE)));
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        // A component of ArkTS states no access level, and the default of
        // the language is public.
        BehaviouralNode getOrders = reloaded.typeByFqn("components.OrderPanel").orElseThrow()
                .memberByFqn("components.OrderPanel.getOrders(0)");
        assertEquals(Visibility.PUBLIC, getOrders.visibility());

        // A declaration that states a keyword keeps it on the way.
        BehaviouralNode refresh = reloaded.typeByFqn("components.CounterView").orElseThrow()
                .memberByFqn("components.CounterView.refresh(0)");
        assertEquals(Visibility.PRIVATE, refresh.visibility());

        // The type that a member gives back is a fact of its own: the panel
        // hands the orders of the shop back to the screen.
        assertEquals("model.Order", getOrders.returnTypeFqn());
    }

    @Test
    @DisplayName("the accesses to the global data survive the trip")
    void keepsTheGlobalAccesses() {
        SystemModel original = new ArkTSFrontend()
                .parse(ParseRequest.ofSources(List.of(GLOBALS)));
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        // The edge that says that a member reads a global variable is there.
        List<Relation> edges = reloaded.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.GLOBAL_ACCESS)
                .toList();
        assertEquals(3, edges.size(), "the accesses to the global data were lost");
        assertTrue(edges.stream().anyMatch(relation ->
                        relation.source().fqn().equals("app.Service.total(0)")
                                && relation.target().fqn().equals("state.counter")),
                "the access to the global of the other package was lost: " + edges);

        // The global variable is still a field of its package, and it still
        // belongs to no type.
        StructuralNode counter = reloaded.packageByFqn("state").orElseThrow().fields().stream()
                .filter(field -> field.fqn().equals("state.counter"))
                .findFirst().orElseThrow();
        assertNull(counter.owner());
    }
}
