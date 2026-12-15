#pragma once

// The other half of the cycle.
//
//
// The two packages call each other, which is what a cycle of the package
// graph is made of.

class Right {
public:
    int counter;

    int value(int argument);

    int amount(int argument) {
        return argument;
    }
};
