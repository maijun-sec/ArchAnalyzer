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

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The geometry of a city.
 *
 * <p>The drawing is computed on the server, so the tests pin down that the
 * geometry says what it should: the tallest building is the one with the most
 * lines of code, the buildings stand inside their district, the districts do
 * not overlap, and a district that holds more buildings than the page can
 * show sums the rest of them up.
 */
class CityLayoutTest {

    @Test
    @DisplayName("the tallest building is the one with the most lines")
    void theTallestBuildingIsTheOneWithTheMostLines() {
        CityLayout.Drawing drawing = CityLayout.draw(
                City.of(CityFixture.clean(), City.Level.PACKAGE));

        CityLayout.BuildingBox alpha = box(drawing, "com.example.alpha.Alpha");
        CityLayout.BuildingBox beta = box(drawing, "com.example.beta.Beta");
        assertTrue(alpha.height() > beta.height(),
                "the alpha type holds ten lines and the beta type five: "
                        + alpha.height() + " against " + beta.height());
    }

    @Test
    @DisplayName("the buildings stand inside their district")
    void theBuildingsStandInsideTheirDistrict() {
        CityLayout.Drawing drawing = CityLayout.draw(
                City.of(CityFixture.clean(), City.Level.PACKAGE));

        for (CityLayout.DistrictBox district : drawing.districts()) {
            for (CityLayout.BuildingBox building : district.buildings()) {
                assertTrue(building.x() >= district.x(), "the building is inside its district");
                assertTrue(building.x() + building.width() <= district.x() + district.width(),
                        "the building does not reach out of its district");
                assertTrue(building.y() + building.height() <= district.y() + district.height(),
                        "the building does not reach out of its district");
            }
        }
    }

    @Test
    @DisplayName("the districts do not overlap")
    void theDistrictsDoNotOverlap() {
        CityLayout.Drawing drawing = CityLayout.draw(
                City.of(CityFixture.clean(), City.Level.PACKAGE));

        List<CityLayout.DistrictBox> districts = drawing.districts();
        for (int i = 0; i < districts.size(); i++) {
            for (int j = i + 1; j < districts.size(); j++) {
                CityLayout.DistrictBox one = districts.get(i);
                CityLayout.DistrictBox other = districts.get(j);
                boolean apart = one.x() + one.width() <= other.x()
                        || other.x() + other.width() <= one.x()
                        || one.y() + one.height() <= other.y()
                        || other.y() + other.height() <= one.y();
                assertTrue(apart, "the districts " + one.name() + " and " + other.name()
                        + " do not overlap");
            }
        }
    }

    @Test
    @DisplayName("the buildings of a big district are summed up")
    void theBuildingsOfABigDistrictAreSummedUp() {
        City city = City.of(new Analyzer(List.of())
                .analyze(CityFixture.bigModel(CityLayout.MAX_BUILDINGS_PER_DISTRICT + 10)),
                City.Level.PACKAGE);
        CityLayout.Drawing drawing = CityLayout.draw(city);

        assertEquals(10, drawing.omitted(), "ten buildings did not fit");
        CityLayout.DistrictBox district = drawing.districts().get(0);
        assertEquals(CityLayout.MAX_BUILDINGS_PER_DISTRICT + 1, district.buildings().size(),
                "the district holds the buildings it shows and one block");
        CityLayout.BuildingBox block = district.buildings().get(
                district.buildings().size() - 1);
        assertTrue(block.aggregate(), "the last one is the block of the rest");
        assertTrue(block.heightValue() > 0, "the block holds the buildings it stands for");
    }

    @Test
    @DisplayName("the roads connect the districts")
    void theRoadsConnectTheDistricts() {
        CityLayout.Drawing drawing = CityLayout.draw(
                City.of(CityFixture.clean(), City.Level.PACKAGE));

        assertEquals(1, drawing.roads().size(), "the model holds one dependency");
        CityLayout.Road road = drawing.roads().get(0);
        assertEquals("com.example.beta", road.from(), "the road starts at the beta package");
        assertEquals("com.example.alpha", road.to(), "the road ends at the alpha package");
        assertTrue(road.x1() != road.x2() || road.y1() != road.y2(),
                "the road goes somewhere");
    }

    /** The building of an entity in a drawing. */
    private static CityLayout.BuildingBox box(CityLayout.Drawing drawing, String fqn) {
        for (CityLayout.DistrictBox district : drawing.districts()) {
            for (CityLayout.BuildingBox building : district.buildings()) {
                if (building.id().equals(fqn)) {
                    return building;
                }
            }
        }
        throw new AssertionError("no building for " + fqn);
    }
}
