#pragma once

#include "../top/Top.hpp"

// A package that depends on the top one.

class User3 {
public:
    int use(Top& top) {
        return top.one();
    }
};
