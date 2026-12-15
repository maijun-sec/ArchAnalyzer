#pragma once

// A type that holds only static helpers.
//
//
// nom = 3, nstatic = 3 and noa = 0. The criterion of the rule is nom >= 3
// and nstatic == nom and noa == 0.

class Helpers {
public:
    static int one() {
        return 1;
    }

    static int two() {
        return 2;
    }

    static int three() {
        return 3;
    }
};
