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

package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The global variables that a body names.
 *
 * <p>The names are read from the tree of the body and not from the text of
 * the file. A name that only stands in a comment or in a string is not a
 * name of the program, and Go code names its constants in both all the time.
 * The shadowing rule is the one of the other languages: a local variable or
 * a parameter of the same name hides the global.
 */
class GoGlobalMentionTest {

    private static final Path COMMENTS = Path.of("src", "test", "resources", "comments");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(COMMENTS)));
    }

    @Test
    @DisplayName("a global that is only named in a comment is not read")
    void aNameInACommentIsNoRead() {
        SystemModel model = model();
        assertFalse(hasRelation(model, "comments.Commented(0)", "comments.Limit"),
                "the global was counted although the body only names it in a comment");
    }

    @Test
    @DisplayName("a global that is only named in a string is not read")
    void aNameInAStringIsNoRead() {
        SystemModel model = model();
        assertFalse(hasRelation(model, "comments.Quoted(0)", "comments.Limit"),
                "the global was counted although the body only names it in a string");
    }

    @Test
    @DisplayName("a global that is read is read")
    void aRealReadIsRecorded() {
        SystemModel model = model();
        assertTrue(hasRelation(model, "comments.Real(0)", "comments.Limit"),
                "the global that the body reads is missing");
    }

    /** Whether the model holds a global access edge between two entities. */
    private static boolean hasRelation(SystemModel model, String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.GLOBAL_ACCESS
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
