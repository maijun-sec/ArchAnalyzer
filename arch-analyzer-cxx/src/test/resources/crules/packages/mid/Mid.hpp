#pragma once

#include "../core/Core.hpp"

// The middle package: it depends on the core one.
//
// Two of its three members forward to the core type and touch no data, so
// delegations = 2 and nom = 3. The third one builds a core type of its own
// before it calls it, so it calls two methods and is no pure delegation.
// The criterion of the rule is nom >= 2 and delegations >= nom - 1.
//
// The package depends on one package and one package depends on it, so its
// instability is one divided by two.

class Mid {
public:
    int one(Core& core) {
        return core.one();
    }

    int two(Core& core) {
        return core.one();
    }

    int value() {
        Core core;
        return core.one();
    }
};
