#pragma once

// A type that only forwards.
//
//
// Both members call exactly one method of another type and touch no data:
// delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
// delegations >= nom - 1.

class Target {
public:
    int one() {
        return 1;
    }

    int two() {
        return 2;
    }
};

class Forwarder {
public:
    int first(Target& target) {
        return target.one();
    }

    int second(Target& target) {
        return target.two();
    }
};
