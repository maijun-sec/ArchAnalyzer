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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

/**
 * Discovers the available language frontends.
 *
 * <p>Frontends register themselves through {@link ServiceLoader}, so adding a new
 * language requires no change anywhere in the core, the CLI or the report writers.
 *
 * <p>A frontend that cannot be loaded does not take the others down with it. A
 * frontend lives in its own jar and brings its own dependencies, and a
 * dependency that is missing from the path makes its class unloadable. Since
 * the frontends are found with the service loader, such a failure would
 * otherwise break the whole command line - the languages that are present
 * would become unusable because of a language that is absent. Therefore every
 * frontend is loaded on its own, and a frontend that fails is reported
 * instead of being allowed to stop the others.
 */
public final class FrontendRegistry {

    private static final Map<String, SourceFrontend> FRONTENDS = new LinkedHashMap<>();

    /** The frontends that could not be loaded, with the reason why. */
    private static final Map<String, String> BROKEN = new LinkedHashMap<>();

    /** How many frontends may fail in a row before the search is given up. */
    private static final int MAX_CONSECUTIVE_FAILURES = 64;

    static {
        load();
    }

    private FrontendRegistry() {
    }

    /** Loads every frontend that can be loaded, and remembers the others. */
    private static void load() {
        java.util.Iterator<SourceFrontend> providers =
                ServiceLoader.load(SourceFrontend.class).iterator();
        int failures = 0;
        while (failures < MAX_CONSECUTIVE_FAILURES) {
            SourceFrontend frontend = null;
            try {
                if (!providers.hasNext()) {
                    break;
                }
                frontend = providers.next();
            } catch (ServiceConfigurationError error) {
                // The provider was consumed, so the search moves on.
                failures++;
                BROKEN.put(describe(error), error.getMessage() == null
                        ? "the frontend could not be loaded"
                        : error.getMessage());
                continue;
            }
            failures = 0;
            if (frontend != null) {
                FRONTENDS.put(frontend.languageId(), frontend);
            }
        }
    }

    /** The name of the frontend that could not be loaded. */
    private static String describe(ServiceConfigurationError error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return "unknown";
        }
        int colon = message.indexOf(':');
        return colon > 0 ? message.substring(0, colon) : message;
    }

    /** All registered frontends, keyed by language id. */
    public static Map<String, SourceFrontend> all() {
        return Map.copyOf(FRONTENDS);
    }

    /** The frontend for a language id, if one is registered. */
    public static Optional<SourceFrontend> find(String languageId) {
        return Optional.ofNullable(FRONTENDS.get(languageId));
    }

    /** The single frontend to use, or the only one when exactly one is registered. */
    public static Optional<SourceFrontend> resolve(String requestedLanguage) {
        if (requestedLanguage != null && !requestedLanguage.isBlank()) {
            return find(requestedLanguage);
        }
        if (FRONTENDS.size() == 1) {
            return Optional.of(FRONTENDS.values().iterator().next());
        }
        return Optional.empty();
    }

    /** Human readable summary of the registered frontends. */
    public static String describe() {
        List<String> lines = new ArrayList<>();
        FRONTENDS.forEach((id, frontend) ->
                lines.add("  " + id + " -> " + frontend.displayName()));
        if (!BROKEN.isEmpty()) {
            lines.add("  (could not be loaded:)");
            BROKEN.forEach((id, reason) ->
                    lines.add("  " + id + " -> " + reason));
        }
        return lines.isEmpty() ? "  (none registered)" : String.join("\n", lines);
    }
}
