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

/**
 * The kind of an entity, as the model names it.
 *
 * <p>The model holds four kinds of entity, and a reader of a report or of an
 * answer wants to know which one a row is about. The naming lives in one
 * place, so that the report, the insight query and the change impact all
 * call the same thing the same way.
 */
public final class EntityKinds {

    private EntityKinds() {
    }

    /**
     * The kind of an entity.
     *
     * @param entity the entity to name
     * @return the kind of the entity, as the model names it
     */
    public static String of(ModelEntity entity) {
        if (entity instanceof TypeNode type) {
            return type.kind().name();
        }
        if (entity instanceof BehaviouralNode member) {
            return member.owner() == null ? "FUNCTION" : "METHOD";
        }
        if (entity instanceof StructuralNode) {
            return "FIELD";
        }
        if (entity instanceof PackageNode pkg) {
            return pkg.kind().name();
        }
        return "ENTITY";
    }
}
