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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city of a system.
 *
 * <p>The city puts the size of the parts of a system and the number of their
 * defects in one picture. The tests pin down where the numbers come from:
 * the lines of code of a building are the lines of the members of the type
 * it stands for, the colour of a building is the number of the defects that
 * were found in it, and the roads are the dependencies of the model.
 */
class CityTest {

    @Test
    @DisplayName("the districts are the packages and the buildings are the types")
    void theDistrictsAreThePackagesAndTheBuildingsTheTypes() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE);

        assertEquals(2, city.districts().size(), "the two packages of the model");
        assertEquals("alpha", city.districts().get(0).name(), "the first district");
        assertEquals(1, city.districts().get(0).buildings().size(),
                "the alpha package holds one type");
        assertEquals("com.example.alpha.Alpha",
                city.districts().get(0).buildings().get(0).fqn(), "the type is named");
        assertEquals(City.Level.PACKAGE, city.level(), "the level of the city");
    }

    @Test
    @DisplayName("the height of a building is the lines of code of its type")
    void theHeightOfABuildingIsTheLinesOfCodeOfItsType() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE);

        City.Building alpha = building(city, "com.example.alpha.Alpha");
        assertEquals(10.0, alpha.height(), "the alpha type holds three and seven lines");
        assertEquals(2.0, alpha.width(), "the alpha type holds two members");
        assertEquals(15, city.linesOfCode(), "the city holds the lines of both types");
    }

    @Test
    @DisplayName("the defects of a type count the defects of its members")
    void theDefectsOfATypeCountTheDefectsOfItsMembers() {
        City city = City.of(CityFixture.analysis(), City.Level.PACKAGE);

        assertEquals(2, building(city, "com.example.alpha.Alpha").defects(),
                "both members of the alpha type are long enough");
        assertEquals(1, building(city, "com.example.beta.Beta").defects(),
                "the member of the beta type is long enough");
        assertEquals(3, city.defects(), "the city holds the three defects of the run");
    }

    @Test
    @DisplayName("the roads are the dependencies between the packages")
    void theRoadsAreTheDependenciesBetweenThePackages() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE);

        assertEquals(1, city.roads().size(), "the model holds one dependency");
        City.Road road = city.roads().get(0);
        assertEquals("com.example.beta", road.from(), "the road starts at the beta package");
        assertEquals("com.example.alpha", road.to(), "the road ends at the alpha package");
        assertEquals(1, road.weight(), "one relation is behind the road");
    }

    @Test
    @DisplayName("the type level puts the types in the districts")
    void theTypeLevelPutsTheTypesInTheDistricts() {
        City city = City.of(CityFixture.clean(), City.Level.TYPE);

        assertEquals(2, city.districts().size(), "the two types of the model");
        City.District alpha = city.districts().get(0);
        assertEquals("Alpha", alpha.name(), "the district is the type");
        assertEquals(2, alpha.buildings().size(), "the alpha type holds two members");
        assertEquals("run", alpha.buildings().get(0).name(), "the building is the member");
        assertEquals(3.0, alpha.buildings().get(0).height(), "the member holds three lines");
    }

    @Test
    @DisplayName("the level of the city is read from its name")
    void theLevelOfTheCityIsReadFromItsName() {
        assertEquals(City.Level.PACKAGE, City.Level.parse("package"), "the package level");
        assertEquals(City.Level.TYPE, City.Level.parse("TYPE"), "the name is not case sensitive");
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> City.Level.parse("city"));
        assertTrue(refused.getMessage().contains("unknown level"),
                "the console says why: " + refused.getMessage());
    }

    @Test
    @DisplayName("a city of nothing is empty")
    void aCityOfNothingIsEmpty() {
        City city = City.empty(City.Level.PACKAGE);

        assertTrue(city.districts().isEmpty(), "there is no district");
        assertTrue(city.roads().isEmpty(), "there is no road");
        assertEquals(0, city.linesOfCode(), "there is no code");
        assertTrue(city.worstDistrict() == null, "there is no worst district");
    }

    /** The building of an entity in a city. */
    private static City.Building building(City city, String fqn) {
        for (City.District district : city.districts()) {
            for (City.Building building : district.buildings()) {
                if (building.fqn().equals(fqn)) {
                    return building;
                }
            }
        }
        throw new AssertionError("no building for " + fqn + " in " + city.districts());
    }
}
