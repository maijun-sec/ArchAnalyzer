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

package io.github.maijunsec.archanalyzer.core.architecture;

import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.List;

/**
 * The names a project declares, and the packages they cover.
 *
 * <p>A declared name covers the package itself and the packages below it, so
 * that a project can say "com.example.order" and mean the whole subtree of
 * that package. The rule is the same for the services, the databases and the
 * layers of the design, and it lives in one place so that the three of them
 * cannot drift apart.
 */
final class DeclaredPackages {

    private DeclaredPackages() {
    }

    /**
     * Whether one of the declared names covers the package.
     *
     * @param declared   the names the project declared
     * @param packageFqn the FQN of the package of the model
     * @return true when the package belongs to one of the names
     */
    static boolean covers(List<String> declared, String packageFqn) {
        for (String name : declared) {
            if (name.equals(packageFqn) || packageFqn.startsWith(name + ".")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the model has a package the declared name covers.
     *
     * @param model    the model of the system
     * @param declared the name the project declared
     * @return true when the model holds such a package
     */
    static boolean matchesAny(SystemModel model, String declared) {
        for (PackageNode pkg : model.packages()) {
            if (pkg.fqn().equals(declared) || pkg.fqn().startsWith(declared + ".")) {
                return true;
            }
        }
        return false;
    }
}
