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
 * The analysed system as a whole, seen as one entity.
 *
 * <p>Some properties only make sense for the entire system: how much code it
 * holds, how complex it is on average, how much of it is duplicated, how
 * abstract it is. The system is not a type and not a package, so it needs an
 * entity of its own for the metric engine and the rule engine to be able to
 * work on it.
 *
 * <p>The entity is a view of the model, not a copy of it: the values are read
 * from the model when they are asked for.
 */
public final class SystemEntity implements ModelEntity {

    private final SystemModel model;

    public SystemEntity(SystemModel model) {
        this.model = model;
    }

    /** The model this view belongs to. */
    public SystemModel model() { return model; }

    @Override public String fqn() { return model.name(); }
    @Override public String simpleName() { return model.name(); }
    @Override public String sourceFile() { return null; }
    @Override public int startLine() { return -1; }
    @Override public int endLine() { return -1; }
    @Override public PackageNode owningPackage() { return null; }

    @Override
    public String toString() { return "system " + model.name(); }
}
