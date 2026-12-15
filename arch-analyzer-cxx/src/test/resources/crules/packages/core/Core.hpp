#pragma once

// The core package: the type that every other package reaches for.
//
//
// The package holds no abstraction of its own and one package depends on
// it, so it breaks the stable abstraction principle.

class Core {
public:
    int one() {
        return 1;
    }
};
