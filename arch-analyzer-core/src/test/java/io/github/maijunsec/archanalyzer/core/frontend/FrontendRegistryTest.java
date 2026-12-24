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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A frontend that cannot be loaded must not take the others down with it.
 *
 * <p>The service registration of this test names a class that does not exist,
 * which is what a frontend with a missing dependency looks like to the service
 * loader. The frontend that is there has to be found anyway.
 */
class FrontendRegistryTest {

    @Test
    @DisplayName("a frontend that cannot be loaded does not stop the others")
    void aBrokenFrontendDoesNotStopTheOthers() {
        assertTrue(FrontendRegistry.find("registry-test").isPresent(),
                "the frontend that is there is found");
        String summary = FrontendRegistry.describe();
        assertTrue(summary.contains("registry-test"),
                "the summary names the frontend that works: " + summary);
        assertTrue(summary.contains("MissingFrontend"),
                "the summary names the frontend that could not be loaded: " + summary);
    }
}
