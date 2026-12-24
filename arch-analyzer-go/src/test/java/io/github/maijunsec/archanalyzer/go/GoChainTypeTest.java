package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chain that goes through a call.
 *
 * <p>A call does not write its type down, but the declaration of the callee
 * does: {@code MakeReport(c).head} reads a field of the type that
 * {@code MakeReport} declares it returns. Without that, the read of the
 * field produced no edge and the measures of the member that reads it were
 * too small.
 */
class GoChainTypeTest {

    private static final Path CHAIN = Path.of("src", "test", "resources", "chain");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(CHAIN)));
    }

    @Test
    @DisplayName("a field read through the result of a call reaches the field")
    void theFieldThroughACallIsReached() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "chain.UseChain(1)", "chain.Report.head"),
                "the read of the field through the call is missing");
    }

    @Test
    @DisplayName("a local that holds the result of a call has the type of the result")
    void theLocalThatHoldsACallHasItsType() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "chain.UseChain(1)", "chain.Report.tail"),
                "the read of the field through the local is missing");
    }

    @Test
    @DisplayName("nothing of the sample is left unresolved")
    void nothingIsUnresolved() {
        SystemModel model = model();
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    /** Whether the model holds an edge of a kind between two entities. */
    private static boolean hasRelation(SystemModel model,
                                       RelationKind kind,
                                       String source,
                                       String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
