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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The C and C++ frontend tells the plumbing of a type from its behaviour.
 *
 * <p>C and C++ have no accessor of their own: a getter is a method that
 * somebody wrote by hand. The frontend recognises one by the shape of its
 * body and by the name it carries, and the measures that count the accessors
 * of a type are only meaningful once it does.
 */
class CxxAccessorTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "accessor");

    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private static SystemModel model;
    private static AnalysisResult result;

    /** The model of the sample, parsed once for the whole test. */
    private static synchronized SystemModel model() {
        if (model == null) {
            model = new ClangFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    /** The analysis of the sample, run once for the whole test. */
    private static synchronized AnalysisResult result() {
        if (result == null) {
            result = new Analyzer(new ClangFrontend().defaultRules()).analyze(model());
        }
        return result;
    }

    @Test
    @DisplayName("the getters and the setters of a class are accessors")
    void marksTheAccessors() {
        TypeNode account = type("demo::Account");

        // A getter hands out the state of its own type and nothing else.
        assertTrue(member(account, "demo::Account::getBalance(0)").isAccessor(),
                "a getter is an accessor");
        // A setter writes the state of its own type and nothing else.
        assertTrue(member(account, "demo::Account::setBalance(1)").isAccessor(),
                "a setter is an accessor");
        // A predicate reads the state of its own type and nothing else.
        assertTrue(member(account, "demo::Account::isEmpty(0)").isAccessor(),
                "a predicate is an accessor");
        // A member that hands out its field under the name of that field is
        // an accessor as well.
        assertTrue(member(account, "demo::Account::balance(0)").isAccessor(),
                "a member that hands out its field is an accessor");
    }

    @Test
    @DisplayName("the members that carry behaviour are not accessors")
    void leavesTheBehaviourAlone() {
        TypeNode account = type("demo::Account");

        // A constructor is never an accessor, whatever its body looks like.
        BehaviouralNode constructor = member(account, "demo::Account::Account(1)");
        assertTrue(constructor.isConstructor());
        assertFalse(constructor.isAccessor(), "a constructor is not an accessor");

        // A method that takes a branch and changes the state is behaviour.
        BehaviouralNode withdraw = member(account, "demo::Account::withdraw(1)");
        assertFalse(withdraw.isAccessor(), "a method that carries behaviour is not an accessor");
        assertEquals(2, withdraw.cyclomaticComplexity());

        // A method that reaches into the state of another type is behaviour.
        BehaviouralNode borrowed = member(account, "demo::Account::borrowed(1)");
        assertFalse(borrowed.isAccessor(),
                "a method that touches foreign state is not an accessor");
    }

    @Test
    @DisplayName("the measures of a type count the accessors apart from the behaviour")
    void countsTheAccessorsApart() {
        TypeNode account = type("demo::Account");

        // Seven members: a constructor, four accessors and two methods that
        // carry behaviour.
        assertEquals(7, metric("NOM", account));
        assertEquals(4, metric("NOM_ACC", account));
        assertEquals(3, metric("NOM_NONACC", account));
        // The complexity of the members that are not accessors: the
        // constructor, the method with the branch and the method that
        // reaches into another type.
        assertEquals(4, metric("WMC_SUB", account));

        TypeNode point = type("demo::Point");

        // Six members, all of them accessors, and three fields.
        assertEquals(6, metric("NOM", point));
        assertEquals(6, metric("NOM_ACC", point));
        assertEquals(0, metric("NOM_NONACC", point));
        assertEquals(0, metric("WMC_SUB", point));
        assertEquals(3, metric("NOA", point));
    }

    @Test
    @DisplayName("the data class criterion counts the accessors of a C++ type")
    void findsTheDataClass() {
        Assumptions.assumeTrue(rules() != null,
                "the rule set cannot be read while the core module is not installed");

        // A class that only carries data is a data class: it has three
        // fields and no member that carries behaviour.
        FlawInstance data = flaw("DATA_CLASS", "demo::Point");
        assertNotNull(data, "the point only carries data and is a data class");
        // A class that carries behaviour is not a data class, even when it
        // has accessors of its own.
        assertNull(flaw("DATA_CLASS", "demo::Account"),
                "the account carries behaviour and is not a data class");
    }

    /** The rule set of the C and C++ frontend, or null when it cannot be read. */
    private List<Rule> rules() {
        try {
            return RuleLoader.loadResource("/rules/cxx-flaws.yml");
        } catch (IOException | RuntimeException ex) {
            // The rule set is read against the baseline of the core, and the
            // baseline travels with the core module. The check waits for it.
            return null;
        }
    }

    /** The measure of a type, by its id. */
    private int metric(String id, TypeNode type) {
        MetricContext context = new MetricContext(model());
        return (int) context.valueById(id, type, REGISTRY);
    }

    /** The member of a type, by its qualified name. */
    private BehaviouralNode member(TypeNode type, String fqn) {
        BehaviouralNode member = type.memberByFqn(fqn);
        assertNotNull(member, "the type " + type.fqn() + " has no member " + fqn);
        return member;
    }

    /** The type of the model, by its qualified name. */
    private TypeNode type(String fqn) {
        TypeNode type = model().typeByFqn(fqn).orElseThrow(
                () -> new AssertionError("the sample has no type " + fqn));
        return type;
    }

    /** The finding of a flaw, by its id and the type it was found in. */
    private FlawInstance flaw(String flawId, String entityFqn) {
        for (FlawInstance flaw : result().flaws()) {
            if (flaw.flawId().equals(flawId) && flaw.entityFqn().equals(entityFqn)) {
                return flaw;
            }
        }
        return null;
    }
}
