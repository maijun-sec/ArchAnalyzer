#pragma once

#include "../mid/Mid.hpp"

// The top package: it depends on the middle one and three packages depend
// on it.
//
// Its instability is one divided by four, and the package it depends on is
// the one that is half as stable, so the stable dependency principle is
// broken as well.

class Top {
public:
    int one() {
        Mid mid;
        return mid.value();
    }
};
