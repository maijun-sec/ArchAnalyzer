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

package io.github.maijunsec.archanalyzer.core.impact;

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reach of a change.
 *
 * <p>A change touches files, and the files hold entities, and the entities
 * have dependents. The tests pin down that the entities of the changed files
 * are found, that the entities that use them are reached, and that the
 * distance says how far the change travels.
 */
class ChangeImpactTest {

    @Test
    @DisplayName("the entities of the changed files are found")
    void theEntitiesOfTheChangedFilesAreFound() {
        ChangeImpact impact = ChangeImpact.of(model(), List.of("alpha/Alpha.java"));

        assertEquals(List.of("alpha/Alpha.java"), impact.changedFiles(),
                "the file of the change is named");
        assertTrue(impact.changed().size() >= 2,
                "the type and its method are in the changed file: " + impact.changed());
        for (ChangeImpact.Hit hit : impact.changed()) {
            assertEquals(0, hit.distance(), "a changed entity is at distance zero");
        }
    }

    @Test
    @DisplayName("the entities that use a changed one are reached")
    void theEntitiesThatUseAChangedOneAreReached() {
        ChangeImpact impact = ChangeImpact.of(model(), List.of("alpha/Alpha.java"));

        ChangeImpact.Hit app = hit(impact, "com.example.app.App");
        assertEquals(1, app.distance(),
                "the app type uses the core type, so it is one step away");
        assertEquals("com.example.app", app.pkg(), "the package is named");
    }

    @Test
    @DisplayName("the distance grows along the chain of the users")
    void theDistanceGrowsAlongTheChain() {
        ChangeImpact impact = ChangeImpact.of(model(), List.of("alpha/Alpha.java"));

        assertEquals(1, hit(impact, "com.example.app.App").distance(),
                "the app uses the core, so it is one step away");
        assertEquals(2, hit(impact, "com.example.beta.Beta").distance(),
                "the beta uses the app, so it is two steps away");
        assertEquals(2, impact.maxDistance(), "the longest reach is two steps");
    }

    @Test
    @DisplayName("a file the model does not have reaches nothing")
    void aFileTheModelDoesNotHaveReachesNothing() {
        ChangeImpact impact = ChangeImpact.of(model(), List.of("nowhere/Nothing.java"));

        assertTrue(impact.changed().isEmpty(), "no entity was changed");
        assertTrue(impact.impacted().isEmpty(), "nothing was reached");
        assertEquals(0, impact.packages(), "no package was reached");
    }

    @Test
    @DisplayName("the file of the change is found even when the paths differ")
    void theFileOfTheChangeIsFoundEvenWhenThePathsDiffer() {
        ChangeImpact impact = ChangeImpact.of(model(),
                List.of("arch-analyzer-core/src/main/java/alpha/Alpha.java"));

        assertTrue(impact.changed().size() >= 2,
                "the file of the repository is the file of the model: " + impact.changed());
    }

    @Test
    @DisplayName("the packages the change reaches are counted")
    void thePackagesTheChangeReachesAreCounted() {
        ChangeImpact impact = ChangeImpact.of(model(), List.of("alpha/Alpha.java"));

        assertEquals(3, impact.packages(),
                "the change reaches the package of the change and the two that use it");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The reach of an entity of the impact. */
    private static ChangeImpact.Hit hit(ChangeImpact impact, String fqn) {
        for (ChangeImpact.Hit hit : impact.impacted()) {
            if (hit.fqn().equals(fqn)) {
                return hit;
            }
        }
        throw new AssertionError("the change does not reach " + fqn);
    }

    /**
     * Three types in three files: the app uses the core, and the beta uses
     * the app.
     */
    private static SystemModel model() {
        SystemModel model = new SystemModel("impact-fixture", "java", CommentStyle.C_LIKE);
        TypeNode core = type(model, "com.example.core", "Core", "alpha/Alpha.java");
        TypeNode app = type(model, "com.example.app", "App", "app/App.java");
        TypeNode beta = type(model, "com.example.beta", "Beta", "beta/Beta.java");
        model.addRelation(new Relation(RelationKind.CALL, app, core));
        model.addRelation(new Relation(RelationKind.REFER, beta, app));
        return model;
    }

    /** A type in a package of its own, in the given file. */
    private static TypeNode type(SystemModel model, String fqn, String name, String file) {
        PackageNode pkg = new PackageNode(fqn, fqn.substring(fqn.lastIndexOf('.') + 1),
                PackageNode.Kind.PACKAGE, null, file, 1, 40);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, file, 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, file, 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
