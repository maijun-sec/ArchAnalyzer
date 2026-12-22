#pragma once

#include "../callee1/CalleeOne.hpp"
#include "../callee2/CalleeTwo.hpp"
#include "../callee3/CalleeThree.hpp"
#include "../callee4/CalleeFour.hpp"
#include "../callee5/CalleeFive.hpp"

// The schizophrenic module of the sample.
//
// Five packages use it (the five callers) and it uses five packages (the five
// callees), so ca = 5 and ce = 5 and its instability is one half. The criterion
// of the schizophrenic module is ca >= 5 and ce >= 5.
//
// The class holds five members and delegates none of them: the delegation
// count is zero and the member count is five, so the criterion of the middle
// man (nom >= 2 and delegations >= nom - 1) does not hold.
//
// Three of the five members read the state of the class, so three of the ten
// pairs of members are related and its cohesion is three tenths: the criterion
// of the schizophrenic class (tcc < 0.2 and client_classes > 2) does not hold
// either.

class Center {
public:
    // The state that the three members that count read.
    int counter = 0;

    // The member that talks to the first three of the five packages the module uses.
    int one(CalleeOne& callee, CalleeTwo& second, CalleeThree& third) {
        return callee.value() + second.amount() + third.total();
    }

    // The member that talks to the fourth and the fifth of the five packages.
    int two(CalleeFour& callee, CalleeFive& other) {
        return callee.figure() + other.count();
    }

    // The member that counts the packages the module uses.
    int count() {
        return counter + 5;
    }

    // The member that counts the packages that use the module.
    int size() {
        return counter + 17;
    }

    // The member that counts the packages on both sides.
    int total() {
        return counter + 23;
    }

};
