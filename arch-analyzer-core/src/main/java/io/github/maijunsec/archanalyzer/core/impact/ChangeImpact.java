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

import io.github.maijunsec.archanalyzer.core.model.EntityKinds;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a change reaches.
 *
 * <p>A change touches files, the files hold entities, and the entities have
 * dependents: the methods that call a changed method, the types that use a
 * changed type. This class follows that road from the changed files to
 * everything the change can reach, and says how far the reach is.
 *
 * <p>The distance is the number of steps: an entity that was changed is at
 * distance zero, an entity that uses it is at distance one, and an entity
 * that uses that one is at distance two. The distance is what a team needs
 * to choose the tests of a change: the entities that are close to it are the
 * ones that break first.
 */
public final class ChangeImpact {

    /**
     * An entity the change reaches.
     *
     * @param fqn      the name of the entity
     * @param kind     the kind of the entity
     * @param file     the file the entity is declared in
     * @param pkg      the package the entity belongs to
     * @param distance how far the change reaches it: zero for an entity that
     *                 was changed, one for an entity that uses it, and so on
     */
    public record Hit(String fqn,
                      String kind,
                      String file,
                      String pkg,
                      int distance) {
    }

    private final List<String> changedFiles;
    private final List<Hit> changed;
    private final List<Hit> impacted;

    private ChangeImpact(List<String> changedFiles, List<Hit> changed, List<Hit> impacted) {
        this.changedFiles = List.copyOf(changedFiles);
        this.changed = List.copyOf(changed);
        this.impacted = List.copyOf(impacted);
    }

    /** The impact of a change that touched nothing. */
    public static ChangeImpact empty() {
        return new ChangeImpact(List.of(), List.of(), List.of());
    }

    /**
     * The reach of a change that touched the given files.
     *
     * @param model        the model of the system
     * @param changedFiles the files the change touched
     * @return the entities the change reaches
     */
    public static ChangeImpact of(SystemModel model, Collection<String> changedFiles) {
        Set<String> wanted = new LinkedHashSet<>();
        if (changedFiles != null) {
            for (String file : changedFiles) {
                if (file == null) {
                    continue;
                }
                String normalized = file.replace('\\', '/').trim();
                if (!normalized.isEmpty()) {
                    wanted.add(normalized);
                }
            }
        }

        List<Hit> changed = new ArrayList<>();
        Set<ModelEntity> changedEntities = new LinkedHashSet<>();
        for (ModelEntity entity : model.entities()) {
            String file = entity.sourceFile();
            if (file == null) {
                continue;
            }
            String normalized = file.replace('\\', '/');
            for (String wantedFile : wanted) {
                if (sameFile(normalized, wantedFile)) {
                    changed.add(hit(entity, 0));
                    changedEntities.add(entity);
                    break;
                }
            }
        }

        Map<ModelEntity, List<ModelEntity>> dependents = new LinkedHashMap<>();
        for (Relation relation : model.relations()) {
            dependents.computeIfAbsent(relation.target(), key -> new ArrayList<>())
                    .add(relation.source());
        }

        Map<ModelEntity, Integer> distance = new LinkedHashMap<>();
        Deque<ModelEntity> queue = new ArrayDeque<>();
        for (ModelEntity entity : changedEntities) {
            distance.put(entity, 0);
            queue.add(entity);
        }
        while (!queue.isEmpty()) {
            ModelEntity entity = queue.poll();
            int next = distance.get(entity) + 1;
            for (ModelEntity dependent : dependents.getOrDefault(entity, List.of())) {
                if (distance.containsKey(dependent)) {
                    continue;
                }
                distance.put(dependent, next);
                queue.add(dependent);
            }
        }

        List<Hit> impacted = new ArrayList<>();
        for (Map.Entry<ModelEntity, Integer> entry : distance.entrySet()) {
            if (entry.getValue() == 0) {
                continue;
            }
            impacted.add(hit(entry.getKey(), entry.getValue()));
        }
        impacted.sort(Comparator.comparingInt(Hit::distance).thenComparing(Hit::fqn));
        changed.sort(Comparator.comparing(Hit::fqn));

        return new ChangeImpact(new ArrayList<>(wanted), changed, impacted);
    }

    /** The files the change touched. */
    public List<String> changedFiles() {
        return changedFiles;
    }

    /** The entities that the change touched. */
    public List<Hit> changed() {
        return changed;
    }

    /** The entities the change reaches, the closest ones first. */
    public List<Hit> impacted() {
        return impacted;
    }

    /** The number of packages the change reaches. */
    public int packages() {
        Set<String> packages = new LinkedHashSet<>();
        for (Hit hit : changed) {
            packages.add(hit.pkg());
        }
        for (Hit hit : impacted) {
            packages.add(hit.pkg());
        }
        return packages.size();
    }

    /** The longest reach of the change. */
    public int maxDistance() {
        int longest = 0;
        for (Hit hit : impacted) {
            longest = Math.max(longest, hit.distance());
        }
        return longest;
    }

    /** Whether the change reached nothing at all. */
    public boolean isEmpty() {
        return changed.isEmpty() && impacted.isEmpty();
    }

    // ---- the helpers --------------------------------------------------------

    /** The reach of an entity. */
    private static Hit hit(ModelEntity entity, int distance) {
        String pkg = io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph.nodeIdOf(
                entity, io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph.Level.PACKAGE);
        String file = entity.sourceFile() == null ? "" : entity.sourceFile();
        return new Hit(entity.fqn(), EntityKinds.of(entity), file,
                pkg == null ? "" : pkg, distance);
    }

    /**
     * Whether a file of the model is the file of the change.
     *
     * <p>The model knows a file by its path inside the project, and the
     * change knows it by its path inside the repository. The two are the
     * same file when one of them ends with the other.
     */
    private static boolean sameFile(String modelFile, String changedFile) {
        if (modelFile.equals(changedFile)) {
            return true;
        }
        return modelFile.endsWith("/" + changedFile)
                || changedFile.endsWith("/" + modelFile);
    }
}
