#pragma once

// A type that holds data and nothing else.
//
//
// Three public attributes, the constructor and one ordinary member:
// noa = 3, nom_nonacc = 2 and wmc_sub = 2. The criterion of the rule is
// noa >= 3 and nom_nonacc <= 2 and wmc_sub <= 3.

class DataCarrier {
public:
    int first;
    int second;
    int third;

    DataCarrier() : first(1), second(2), third(3) {}

    int describe() {
        return 1;
    }
};
