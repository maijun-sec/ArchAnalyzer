#pragma once

// One half of a cycle.
//
//
// The package of a C or C++ type is the directory of the first file that
// names it, so this half does not name the other one: the two halves are
// wired together in the wiring directory, which the frontend reads after
// both of them.
//
// This package depends on the other one and the other one depends on this
// one, so the package graph holds a cycle of two packages.

class Left {
public:
    int counter;

    int value(int argument);

    int amount(int argument) {
        return argument;
    }
};
