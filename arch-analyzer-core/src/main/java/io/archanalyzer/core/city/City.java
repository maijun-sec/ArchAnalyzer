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

package io.archanalyzer.core.city;

import io.archanalyzer.core.analysis.AnalysisResult;
import io.archanalyzer.core.detection.FlawInstance;
import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.ModelEntity;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.Relation;
import io.archanalyzer.core.model.StructuralNode;
import io.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The system as a city.
 *
 * <p>A table of packages and a table of types say what the system holds, and
 * the dependency map says how the parts of it lean on each other. Neither of
 * them says how big the parts are and how good they are at the same time: a
 * reader has to hold the size of a package and the number of its defects in
 * their head at the same moment.
 *
 * <p>The city puts the two together in one picture. A district is a package
 * (or a type, when the city is drawn one level deeper), a building is a type
 * (or a member of a type), the height of a building is the lines of code it
 * holds and its colour is the number of the defects that were found in it.
 * The roads between the districts are the dependencies of the model.
 *
 * <p>The city is built from the analysis, so the numbers on the buildings are
 * the numbers of the run: nothing is computed twice and nothing is guessed.
 */
public final class City {

    /** The level the city is drawn on. */
    public enum Level {
        /** The districts are the packages and the buildings are the types. */
        PACKAGE("package"),
        /** The districts are the types and the buildings are their members. */
        TYPE("type");

        private final String id;

        Level(String id) {
            this.id = id;
        }

        /** The name of the level on the command line. */
        public String id() {
            return id;
        }

        /**
         * The level of a name.
         *
         * @param text the name, "package" or "type"
         * @return the level
         * @throws IllegalArgumentException when the name is not a level
         */
        public static Level parse(String text) {
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("the level of the city is empty");
            }
            String wanted = text.trim().toLowerCase(Locale.ROOT);
            for (Level level : values()) {
                if (level.id.equals(wanted)) {
                    return level;
                }
            }
            throw new IllegalArgumentException("unknown level of the city: " + text
                    + " (known: package, type)");
        }
    }

    /**
     * A building of the city.
     *
     * @param fqn     the name of the entity the building stands for
     * @param name    the short name of it
     * @param kind    the kind of it: the kind of a type, or METHOD for a member
     * @param loc     the lines of code it holds
     * @param width   how wide the building is: the number of the members of a
     *                type, the number of the parameters of a member
     * @param defects the defects that were found in it
     */
    public record Building(String fqn,
                           String name,
                           String kind,
                           int loc,
                           int width,
                           int defects) {
    }

    /**
     * A district of the city.
     *
     * @param fqn       the name of the package (or of the type) of the district
     * @param name      the short name of it
     * @param buildings the buildings that stand in it
     * @param loc       the lines of code the district holds
     * @param defects   the defects that were found in it
     */
    public record District(String fqn,
                           String name,
                           List<Building> buildings,
                           int loc,
                           int defects) {
        public District {
            buildings = List.copyOf(buildings);
        }
    }

    /**
     * A road between two districts.
     *
     * @param from   the district the road starts at
     * @param to     the district the road ends at
     * @param weight the number of the relations behind the road
     * @param kind   the kind of those relations
     */
    public record Road(String from, String to, int weight, String kind) {
    }

    private final Level level;
    private final List<District> districts;
    private final List<Road> roads;
    private final int linesOfCode;
    private final int defects;

    private City(Level level,
                 List<District> districts,
                 List<Road> roads,
                 int linesOfCode,
                 int defects) {
        this.level = level;
        this.districts = List.copyOf(districts);
        this.roads = List.copyOf(roads);
        this.linesOfCode = linesOfCode;
        this.defects = defects;
    }

    /** A city of nothing. */
    public static City empty(Level level) {
        return new City(level == null ? Level.PACKAGE : level, List.of(), List.of(), 0, 0);
    }

    /**
     * The city of a run.
     *
     * @param result the analysis whose model holds the system
     * @param level  the level the city is drawn on
     * @return the city
     */
    public static City of(AnalysisResult result, Level level) {
        Level wanted = level == null ? Level.PACKAGE : level;
        if (result == null || result.model() == null) {
            return empty(wanted);
        }
        Map<String, Integer> defects = defectsByEntity(result);
        List<District> districts = wanted == Level.PACKAGE
                ? packageDistricts(result, defects)
                : typeDistricts(result, defects);
        List<Road> roads = wanted == Level.PACKAGE
                ? packageRoads(result.model().relations())
                : typeRoads(result.model().relations());
        int loc = 0;
        int found = 0;
        for (District district : districts) {
            loc += district.loc();
            found += district.defects();
        }
        return new City(wanted, districts, roads, loc, found);
    }

    /** The level the city is drawn on. */
    public Level level() {
        return level;
    }

    /** The districts of the city. */
    public List<District> districts() {
        return districts;
    }

    /** The roads between the districts. */
    public List<Road> roads() {
        return roads;
    }

    /** The lines of code the city holds. */
    public int linesOfCode() {
        return linesOfCode;
    }

    /** The defects the city holds. */
    public int defects() {
        return defects;
    }

    /** The district with the most defects, null when there is none. */
    public District worstDistrict() {
        District worst = null;
        for (District district : districts) {
            if (worst == null || district.defects() > worst.defects()) {
                worst = district;
            }
        }
        return worst;
    }

    // ---- the builders -------------------------------------------------------

    /** The districts of the packages of the model. */
    private static List<District> packageDistricts(AnalysisResult result,
                                                    Map<String, Integer> defects) {
        Map<String, List<TypeNode>> byPackage = new LinkedHashMap<>();
        for (TypeNode type : result.model().types()) {
            PackageNode pkg = type.owningPackage();
            if (pkg == null) {
                continue;
            }
            byPackage.computeIfAbsent(pkg.fqn(), key -> new ArrayList<>()).add(type);
        }
        List<District> districts = new ArrayList<>();
        for (Map.Entry<String, List<TypeNode>> entry : byPackage.entrySet()) {
            List<Building> buildings = new ArrayList<>();
            int loc = 0;
            int found = 0;
            for (TypeNode type : entry.getValue()) {
                int typeLoc = typeLoc(result, type);
                int typeDefects = typeDefects(type, defects);
                buildings.add(new Building(type.fqn(), type.simpleName(),
                        type.kind().name(), typeLoc,
                        type.members().size() + type.fields().size(), typeDefects));
                loc += typeLoc;
                found += typeDefects;
            }
            districts.add(new District(entry.getKey(), shortName(entry.getKey()),
                    buildings, loc, found));
        }
        districts.sort(Comparator.comparing(District::name)
                .thenComparing(District::fqn));
        return districts;
    }

    /** The districts of the types of the model. */
    private static List<District> typeDistricts(AnalysisResult result,
                                                 Map<String, Integer> defects) {
        List<District> districts = new ArrayList<>();
        for (TypeNode type : result.model().types()) {
            List<Building> buildings = new ArrayList<>();
            int loc = 0;
            int found = 0;
            for (BehaviouralNode member : type.members()) {
                int memberLoc = locOf(result, member.fqn(), member.loc());
                int memberDefects = defects.getOrDefault(member.fqn(), 0);
                buildings.add(new Building(member.fqn(), member.simpleName(),
                        "METHOD", memberLoc, member.parameterTypes().size(), memberDefects));
                loc += memberLoc;
                found += memberDefects;
            }
            districts.add(new District(type.fqn(), type.simpleName(),
                    buildings, loc, found + defects.getOrDefault(type.fqn(), 0)));
        }
        districts.sort(Comparator.comparing(District::name)
                .thenComparing(District::fqn));
        return districts;
    }

    /** The defects of the run, counted by the entity they were found in. */
    private static Map<String, Integer> defectsByEntity(AnalysisResult result) {
        Map<String, Integer> defects = new HashMap<>();
        for (FlawInstance flaw : result.flaws()) {
            String fqn = flaw.entityFqn();
            if (fqn != null && !fqn.isEmpty()) {
                defects.merge(fqn, 1, Integer::sum);
            }
        }
        return defects;
    }

    /** The defects of a type, with the ones of its members and its fields. */
    private static int typeDefects(TypeNode type, Map<String, Integer> defects) {
        int sum = defects.getOrDefault(type.fqn(), 0);
        for (BehaviouralNode member : type.members()) {
            sum += defects.getOrDefault(member.fqn(), 0);
        }
        for (StructuralNode field : type.fields()) {
            sum += defects.getOrDefault(field.fqn(), 0);
        }
        return sum;
    }

    /** The lines of code of a type: the lines of its members. */
    private static int typeLoc(AnalysisResult result, TypeNode type) {
        int sum = 0;
        for (BehaviouralNode member : type.members()) {
            sum += locOf(result, member.fqn(), member.loc());
        }
        return sum;
    }

    /**
     * The lines of code of an entity.
     *
     * <p>The measure of the run is the first answer; the node of the model is
     * the second one, for the entities the measure does not cover.
     */
    private static int locOf(AnalysisResult result, String fqn, int fallback) {
        Map<String, Double> metrics = result.metrics().get(fqn);
        if (metrics != null) {
            Double loc = metrics.get("LOC");
            if (loc != null && !loc.isNaN()) {
                return (int) Math.round(loc);
            }
        }
        return fallback;
    }

    /** The roads between the packages of the model. */
    private static List<Road> packageRoads(List<Relation> relations) {
        Map<String, Map<String, int[]>> roads = new LinkedHashMap<>();
        Map<String, Map<String, String>> kinds = new LinkedHashMap<>();
        for (Relation relation : relations) {
            PackageNode from = packageOf(relation.source());
            PackageNode to = packageOf(relation.target());
            if (from == null || to == null || from.fqn().equals(to.fqn())) {
                continue;
            }
            roads.computeIfAbsent(from.fqn(), key -> new LinkedHashMap<>())
                    .computeIfAbsent(to.fqn(), key -> new int[1])[0]++;
            kinds.computeIfAbsent(from.fqn(), key -> new LinkedHashMap<>())
                    .merge(to.fqn(), relation.kind().name(), City::tally);
        }
        List<Road> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, int[]>> entry : roads.entrySet()) {
            for (Map.Entry<String, int[]> edge : entry.getValue().entrySet()) {
                out.add(new Road(entry.getKey(), edge.getKey(), edge.getValue()[0],
                        kinds.get(entry.getKey()).get(edge.getKey())));
            }
        }
        out.sort(Comparator.comparing(Road::from).thenComparing(Road::to));
        return out;
    }

    /** The roads between the types of the model. */
    private static List<Road> typeRoads(List<Relation> relations) {
        Map<String, Map<String, int[]>> roads = new LinkedHashMap<>();
        Map<String, Map<String, String>> kinds = new LinkedHashMap<>();
        for (Relation relation : relations) {
            TypeNode from = typeOf(relation.source());
            TypeNode to = typeOf(relation.target());
            if (from == null || to == null || from.fqn().equals(to.fqn())) {
                continue;
            }
            roads.computeIfAbsent(from.fqn(), key -> new LinkedHashMap<>())
                    .computeIfAbsent(to.fqn(), key -> new int[1])[0]++;
            kinds.computeIfAbsent(from.fqn(), key -> new LinkedHashMap<>())
                    .merge(to.fqn(), relation.kind().name(), City::tally);
        }
        List<Road> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, int[]>> entry : roads.entrySet()) {
            for (Map.Entry<String, int[]> edge : entry.getValue().entrySet()) {
                out.add(new Road(entry.getKey(), edge.getKey(), edge.getValue()[0],
                        kinds.get(entry.getKey()).get(edge.getKey())));
            }
        }
        out.sort(Comparator.comparing(Road::from).thenComparing(Road::to));
        return out;
    }

    /** Counts the kinds of the relations of one road. */
    private static String tally(String a, String b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.equals(b) ? a : a + "," + b;
    }

    /** The package an entity belongs to. */
    private static PackageNode packageOf(ModelEntity entity) {
        if (entity instanceof TypeNode type) {
            return type.owningPackage();
        }
        if (entity instanceof BehaviouralNode member) {
            return member.owner() != null ? member.owner().owningPackage()
                    : member.owningPackage();
        }
        if (entity instanceof StructuralNode field) {
            return field.owner() != null ? field.owner().owningPackage()
                    : field.owningPackage();
        }
        if (entity instanceof PackageNode pkg) {
            return pkg;
        }
        return null;
    }

    /** The type an entity belongs to. */
    private static TypeNode typeOf(ModelEntity entity) {
        if (entity instanceof TypeNode type) {
            return type;
        }
        if (entity instanceof BehaviouralNode member) {
            return member.owner();
        }
        if (entity instanceof StructuralNode field) {
            return field.owner();
        }
        return null;
    }

    /** The last part of a name, with the parents of it kept short. */
    private static String shortName(String fqn) {
        if (fqn == null || fqn.isEmpty()) {
            return "";
        }
        int cut = fqn.lastIndexOf('.');
        return cut < 0 ? fqn : fqn.substring(cut + 1);
    }
}
