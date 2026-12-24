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

package io.github.maijunsec.archanalyzer.core.report;

import io.github.maijunsec.archanalyzer.core.architecture.DesignTopology;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.impact.ChangeImpact;

/**
 * What the run knows besides the analysis itself.
 *
 * <p>The analysis says what the code does. These are the three things it is
 * held against: the services and the databases the project declares, the
 * design the project intends, and the reach of the change that was asked
 * about.
 *
 * @param services the services and the databases the project declares
 * @param design   the design the project declares
 * @param impact   what a range of commits reaches, null when the run did not
 *                 ask about a change
 */
public record ReportFacts(ServiceTopology services,
                          DesignTopology design,
                          ChangeImpact impact) {

    public ReportFacts {
        services = services == null ? ServiceTopology.empty() : services;
        design = design == null ? DesignTopology.empty() : design;
    }

    /** The facts of a run that declares nothing and asks nothing. */
    public static ReportFacts empty() {
        return new ReportFacts(ServiceTopology.empty(), DesignTopology.empty(), null);
    }
}
