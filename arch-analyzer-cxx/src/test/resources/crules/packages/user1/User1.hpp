#pragma once

#include "../top/Top.hpp"

// A package that depends on the top one.

class User1 {
public:
    int use(Top& top) {
        return top.one();
    }
};
