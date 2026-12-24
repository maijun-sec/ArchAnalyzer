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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The channels of the city.
 *
 * <p>A city is a polymetric view: the height of a building, the width of a
 * building, the colour of a building and the place of a building in its
 * district are channels, and every channel is bound to a measure of the run.
 * The tests pin down where the numbers come from: the value of the bound
 * measure is the number of the building, the defects are read in the classes
 * of the tool and every other measure is read in the quarters of the city.
 */
class CityChannelsTest {

    @Test
    @DisplayName("the channels are bound to the measures of the run")
    void theChannelsAreBoundToTheMeasuresOfTheRun() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE,
                new City.Channels("NOM", "LOC", "LOC", "LOC"));

        City.Building alpha = building(city, "com.example.alpha.Alpha");
        assertEquals(2.0, alpha.height(),
                "the height is the number of the methods of the type");
        assertEquals(10.0, alpha.width(),
                "the width is the lines of code of the type");
        assertEquals(10.0, alpha.colour(),
                "the colour is the lines of code as well");
        assertEquals(10.0, alpha.order(),
                "the order is the lines of code as well");
    }

    @Test
    @DisplayName("the defaults keep the city as it was")
    void theDefaultsKeepTheCityAsItWas() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE);

        City.Building alpha = building(city, "com.example.alpha.Alpha");
        assertEquals(10.0, alpha.height(),
                "the height is the lines of code of the type");
        assertEquals(2.0, alpha.width(),
                "the width is the number of the members of the type");
        assertEquals(0.0, alpha.colour(),
                "the colour is the number of the defects of the type");
        assertEquals(0, city.colourClass(alpha.colour()),
                "a type without defects is in the first class");
    }

    @Test
    @DisplayName("the defects are read in the classes of the tool")
    void theDefectsAreReadInTheClassesOfTheTool() {
        City city = City.of(CityFixture.analysis(), City.Level.PACKAGE);

        City.Building alpha = building(city, "com.example.alpha.Alpha");
        assertEquals(2.0, alpha.colour(),
                "the alpha type holds two members and both are long enough");
        assertEquals(1, city.colourClass(alpha.colour()),
                "one or two defects are the second class");
        assertEquals(1, city.colourClass(
                        building(city, "com.example.beta.Beta").colour()),
                "the beta type holds one defect and is in the second class as well");
    }

    @Test
    @DisplayName("another measure is read in the quarters of the city")
    void anotherMeasureIsReadInTheQuartersOfTheCity() {
        City city = City.of(CityFixture.clean(), City.Level.PACKAGE,
                new City.Channels("LOC", "members", "LOC", "LOC"));

        int alpha = city.colourClass(building(city, "com.example.alpha.Alpha").colour());
        int beta = city.colourClass(building(city, "com.example.beta.Beta").colour());
        assertTrue(alpha > beta,
                "the type with the most lines of code is in a higher class");
    }

    @Test
    @DisplayName("the values that are equal share their class")
    void theValuesThatAreEqualShareTheirClass() {
        City city = City.of(CityFixture.skewed(), City.Level.PACKAGE,
                new City.Channels("LOC", "members", "LOC", "LOC"));

        int first = city.colourClass(building(city, "com.example.skewed.Type0").colour());
        int second = city.colourClass(building(city, "com.example.skewed.Type1").colour());
        int biggest = city.colourClass(building(city, "com.example.skewed.Type4").colour());

        assertEquals(first, second,
                "the values that are equal share their class");
        assertEquals(0, first,
                "the types that hold the smallest value stay in the lowest class");
        assertTrue(biggest > first,
                "the type that holds the biggest value is in a higher class");
    }

    @Test
    @DisplayName("the city offers the measures of the run")
    void theCityOffersTheMeasuresOfTheRun() {
        assertTrue(City.offeredMeasures().contains(City.Channels.MEMBERS),
                "the members are offered");
        assertTrue(City.offeredMeasures().contains(City.Channels.DEFECTS),
                "the defects are offered");
        assertTrue(City.offeredMeasures().contains("LOC"),
                "the lines of code are offered");
        assertTrue(City.offeredMeasures().contains("CYCLO"),
                "the complexity is offered");
        assertTrue(City.isOffered("tcc"),
                "the names are matched without regard to their case");
        assertTrue(!City.isOffered("NOT_A_MEASURE"),
                "a measure nobody knows is not offered");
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
