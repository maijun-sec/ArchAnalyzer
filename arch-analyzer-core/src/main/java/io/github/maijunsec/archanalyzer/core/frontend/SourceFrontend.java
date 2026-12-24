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

package io.github.maijunsec.archanalyzer.core.frontend;

import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.nio.file.Path;
import java.util.List;

/**
 * The contract every language frontend implements.
 *
 * <p>A frontend does exactly one job: read sources in one language and project them
 * onto the language-agnostic intermediate model. It must not compute metrics, apply
 * rules or make quality judgements - those belong to the core so that every language
 * gets identical semantics.
 *
 * <p>Implementations are discovered through {@link java.util.ServiceLoader}, so a new
 * language only needs a module on the classpath plus a service registration file.
 */
public interface SourceFrontend {

    /** Stable identifier, for example "java" or "cxx". */
    String languageId();

    /** Human readable name for reports. */
    String displayName();

    /**
     * Parses the requested sources and returns the populated model.
     *
     * @throws FrontendException when the sources cannot be read at all
     */
    SystemModel parse(ParseRequest request);

    /**
     * The detection strategies that fit the language of this frontend.
     *
     * <p>Every frontend ships its own rule set, because the thresholds and the
     * conditions of a criterion depend on the conventions of the language. A
     * team that wants its own thresholds passes a rule file to the command
     * line instead, and then this set is not used at all.
     *
     * <p>An empty list means that the frontend has no opinion, and that the
     * rules of the core are used.
     */
    default List<Rule> defaultRules() {
        return List.of();
    }

    /**
     * The detection strategies of this frontend, resolved against a baseline.
     *
     * <p>The baseline holds the named thresholds that the conditions of the
     * rules refer to. A frontend that ships its own rule file resolves those
     * references against the baseline it is given, so that the same criteria
     * can be run with another set of numbers - the academic one, or the one a
     * team calibrated for its own project.
     *
     * <p>The default implementation ignores the baseline, which is right for a
     * frontend whose rules carry no reference.
     *
     * @param baseline the thresholds the conditions are resolved against
     * @return the rules of this frontend
     */
    default List<Rule> defaultRules(Baseline baseline) {
        return defaultRules();
    }

    /**
     * The comment syntax of the language of this frontend.
     *
     * <p>The size of a member and the shape of its lines depend on what
     * counts as a comment. A frontend says which one its language uses, so
     * that the model it writes can be read without guessing.
     *
     * @return the comment style of the language
     */
    default CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /** Convenience for building a model for a single directory tree. */
    default SystemModel parseDirectory(Path root) {
        return parse(ParseRequest.ofSources(List.of(root)));
    }
}
