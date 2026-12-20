#pragma once

// A type that hands out every attribute it has and that has no
// behaviour at all.
//
// Twelve public attributes and no member: noa = npa = 12 and nom = 0.
// The criterion of the rule of the exposed state is noa == npa and
// nom <= 2 and npa >= 3.

class Exposed {
public:
    int alpha;
    int beta;
    int gamma;
    int delta;
    int epsilon;
    int zeta;
    int eta;
    int theta;
    int iota;
    int kappa;
    int lumen;
    int mu;
};
