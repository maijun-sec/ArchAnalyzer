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

package io.github.maijunsec.archanalyzer.core.city;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The geometry of a city.
 *
 * <p>The drawing is computed on the server, so the page is the same in every
 * browser, can be archived as it is and can be printed. The rules of the
 * layout are simple:
 *
 * <ul>
 *   <li>the buildings of a district stand in a grid, the biggest ones
 *       first, and the height of a building is the lines of code it holds,
 *       measured against the biggest building of the city;</li>
 *   <li>the width of a building is the number of the members of the type it
 *       stands for, measured against the widest one of the city;</li>
 *   <li>the districts stand in a grid of their own, and the roads between
 *       them go from the ground of one to the ground of the other.</li>
 * </ul>
 *
 * <p>A district that holds more buildings than the page can show keeps the
 * biggest ones and the rest is summed up into one block, so that a project
 * with a thousand types in one package still draws.
 */
public final class CityLayout {

    /** How many buildings one district shows before the rest is summed up. */
    public static final int MAX_BUILDINGS_PER_DISTRICT = 40;

    /** The width of the place a building stands in. */
    private static final double CELL_WIDTH = 34;
    /** The height of the place a building stands in. */
    private static final double CELL_HEIGHT = 66;
    /** The room around the buildings of a district. */
    private static final double DISTRICT_PADDING = 16;
    /** The room between two districts. */
    private static final double DISTRICT_GAP = 30;
    /** The room the name of a district takes. */
    private static final double LABEL_BAND = 22;
    /** The most districts that stand next to each other. */
    private static final int MAX_DISTRICT_COLUMNS = 8;
    /** The shortest building. */
    private static final double MIN_BUILDING_HEIGHT = 5;
    /** The tallest building. */
    private static final double MAX_BUILDING_HEIGHT = 56;
    /** The narrowest building. */
    private static final double MIN_BUILDING_WIDTH = 9;
    /** The widest building. */
    private static final double MAX_BUILDING_WIDTH = 26;

    private CityLayout() {
    }

    /**
     * A building with its place on the page.
     *
     * @param id         the name of the entity the building stands for
     * @param name       the short name of it
     * @param kind       the kind of it
     * @param x          where the left side of it is
     * @param y          where the ground of it is
     * @param width      how wide it is
     * @param height     how high it is
     * @param heightValue the value of the measure the height is bound to
     * @param widthValue  the value of the measure the width is bound to
     * @param colourValue the value of the measure the colour is bound to
     * @param defects    the defects that were found in it
     * @param aggregate  whether it stands for a sum of other buildings
     * @param aggregated how many buildings it stands for
     */
    public record BuildingBox(String id,
                               String name,
                               String kind,
                               double x,
                               double y,
                               double width,
                               double height,
                               double heightValue,
                               double widthValue,
                               double colourValue,
                               int defects,
                               boolean aggregate,
                               int aggregated) {
    }

    /**
     * A district with its place on the page.
     *
     * @param id       the name of the district
     * @param name     the short name of it
     * @param x        where the left side of it is
     * @param y        where the top of it is
     * @param width    how wide it is
     * @param height   how high it is
     * @param buildings the buildings that stand in it
     * @param loc      the lines of code the district holds
     * @param defects  the defects that were found in it
     */
    public record DistrictBox(String id,
                               String name,
                               double x,
                               double y,
                               double width,
                               double height,
                               List<BuildingBox> buildings,
                               int loc,
                               int defects) {
        public DistrictBox {
            buildings = List.copyOf(buildings);
        }
    }

    /**
     * A road with its place on the page.
     *
     * @param from   the district the road starts at
     * @param to     the district the road ends at
     * @param weight the number of the relations behind the road
     * @param kind   the kind of those relations
     * @param x1     where the road starts
     * @param y1     how high that is
     * @param x2     where the road ends
     * @param y2     how high that is
     */
    public record Road(String from,
                       String to,
                       int weight,
                       String kind,
                       double x1,
                       double y1,
                       double x2,
                       double y2) {
    }

    /**
     * The whole drawing.
     *
     * @param districts the districts with their places
     * @param roads     the roads with their places
     * @param width     how wide the drawing is
     * @param height    how high the drawing is
     * @param buildings how many buildings the drawing holds
     * @param omitted   how many buildings were summed up into a block
     */
    public record Drawing(List<DistrictBox> districts,
                          List<Road> roads,
                          double width,
                          double height,
                          int buildings,
                          int omitted) {
    }

    /**
     * How many districts stand next to each other.
     *
     * <p>A city of many districts is drawn wider than it is high, so that it
     * fits the page of the browser and the districts are read at a readable
     * size instead of a thumbnail of the whole picture.
     *
     * @param districts the number of the districts of the city
     * @return the number of the columns
     */
    private static int districtColumns(int districts) {
        int columns = (int) Math.ceil(Math.sqrt(districts * 2.0));
        return Math.max(2, Math.min(MAX_DISTRICT_COLUMNS, columns));
    }

    /**
     * The geometry of a city.
     *
     * @param city the city to draw
     * @return the drawing
     */
    public static Drawing draw(City city) {
        if (city == null) {
            return new Drawing(List.of(), List.of(), 0, 0, 0, 0);
        }

        double maxHeight = 1;
        double maxWidth = 1;
        for (City.District district : city.districts()) {
            for (City.Building building : district.buildings()) {
                maxHeight = Math.max(maxHeight, building.height());
                maxWidth = Math.max(maxWidth, building.width());
            }
        }

        List<DistrictBox> districts = new ArrayList<>();
        int omitted = 0;
        int buildingCount = 0;

        // The districts are laid out in rows. The width of a row is the width
        // of its widest district, and the height of a row is the height of
        // its tallest one.
        List<City.District> ordered = new ArrayList<>(city.districts());
        int districtColumns = districtColumns(ordered.size());
        double cursorX = DISTRICT_PADDING;
        double cursorY = DISTRICT_PADDING;
        double rowHeight = 0;
        int inRow = 0;

        for (City.District district : ordered) {
            List<City.Building> buildings = new ArrayList<>(district.buildings());
            buildings.sort(Comparator.comparingDouble(City.Building::order).reversed()
                    .thenComparing(City.Building::name));

            List<City.Building> shown = new ArrayList<>();
            double restHeight = 0;
            double restWidth = 0;
            double restColour = 0;
            double restOrder = 0;
            int restDefects = 0;
            int rest = 0;
            for (City.Building building : buildings) {
                if (shown.size() < MAX_BUILDINGS_PER_DISTRICT) {
                    shown.add(building);
                } else {
                    rest++;
                    restHeight += building.height();
                    restWidth += building.width();
                    restColour += building.colour();
                    restOrder += building.order();
                    restDefects += building.defects();
                }
            }
            if (rest > 0) {
                omitted += rest;
                shown.add(new City.Building(district.fqn() + "#more",
                        "+" + rest + " more", "AGGREGATE",
                        restHeight, restWidth, restColour, restOrder, restDefects));
            }

            int columns = (int) Math.ceil(Math.sqrt(shown.size()));
            columns = Math.max(1, Math.min(columns, 12));
            int rows = (int) Math.ceil(shown.size() / (double) columns);

            double districtWidth = columns * CELL_WIDTH + 2 * DISTRICT_PADDING;
            double districtHeight = rows * CELL_HEIGHT + LABEL_BAND + 2 * DISTRICT_PADDING;

            if (inRow >= districtColumns) {
                cursorX = DISTRICT_PADDING;
                cursorY += rowHeight + DISTRICT_GAP;
                rowHeight = 0;
                inRow = 0;
            }

            List<BuildingBox> boxes = new ArrayList<>();
            for (int i = 0; i < shown.size(); i++) {
                City.Building building = shown.get(i);
                int column = i % columns;
                int row = i / columns;
                double cellX = cursorX + DISTRICT_PADDING + column * CELL_WIDTH;
                double cellY = cursorY + DISTRICT_PADDING + LABEL_BAND + row * CELL_HEIGHT;
                double height = MIN_BUILDING_HEIGHT
                        + (MAX_BUILDING_HEIGHT - MIN_BUILDING_HEIGHT)
                        * (building.height() / maxHeight);
                double width = MIN_BUILDING_WIDTH
                        + (MAX_BUILDING_WIDTH - MIN_BUILDING_WIDTH)
                        * (building.width() / maxWidth);
                boxes.add(new BuildingBox(building.fqn(), building.name(), building.kind(),
                        cellX + (CELL_WIDTH - width) / 2, cellY + CELL_HEIGHT - height,
                        width, height, building.height(), building.width(), building.colour(),
                        building.defects(),
                        "AGGREGATE".equals(building.kind()), rest));
            }
            buildingCount += shown.size();

            districts.add(new DistrictBox(district.fqn(), district.name(),
                    cursorX, cursorY, districtWidth, districtHeight, boxes,
                    district.loc(), district.defects()));
            rowHeight = Math.max(rowHeight, districtHeight);
            cursorX += districtWidth + DISTRICT_GAP;
            inRow++;
        }

        double width = DISTRICT_PADDING;
        double height = DISTRICT_PADDING;
        for (DistrictBox district : districts) {
            width = Math.max(width, district.x() + district.width() + DISTRICT_PADDING);
            height = Math.max(height, district.y() + district.height() + DISTRICT_PADDING);
        }

        Map<String, DistrictBox> byId = new LinkedHashMap<>();
        for (DistrictBox district : districts) {
            byId.put(district.id(), district);
        }
        List<Road> roads = new ArrayList<>();
        for (City.Road road : city.roads()) {
            DistrictBox from = byId.get(road.from());
            DistrictBox to = byId.get(road.to());
            if (from == null || to == null) {
                continue;
            }
            roads.add(new Road(road.from(), road.to(), road.weight(), road.kind(),
                    from.x() + from.width() / 2, from.y() + from.height(),
                    to.x() + to.width() / 2, to.y() + to.height()));
        }

        return new Drawing(districts, roads, width, height, buildingCount, omitted);
    }
}
