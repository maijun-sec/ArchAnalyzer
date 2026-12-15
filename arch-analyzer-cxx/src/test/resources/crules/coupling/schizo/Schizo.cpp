#include "Helpers.hpp"

// The schizophrenic class.
//
// It talks to eleven different types and owns no attribute of its own:
// cbo = 12 and tcc = 0. The criterion of the rule is tcc < 0.2 and
// cbo > 10.

class Schizophrenic {
public:
    int toOne(const HelperOne& helper) {
        return helper.one();
    }
    int toTwo(const HelperTwo& helper) {
        return helper.one();
    }
    int toThree(const HelperThree& helper) {
        return helper.one();
    }
    int toFour(const HelperFour& helper) {
        return helper.one();
    }
    int toFive(const HelperFive& helper) {
        return helper.one();
    }
    int toSix(const HelperSix& helper) {
        return helper.one();
    }
    int toSeven(const HelperSeven& helper) {
        return helper.one();
    }
    int toEight(const HelperEight& helper) {
        return helper.one();
    }
    int toNine(const HelperNine& helper) {
        return helper.one();
    }
    int toTen(const HelperTen& helper) {
        return helper.one();
    }
    int toEleven(const HelperEleven& helper) {
        return helper.one();
    }
};

// The client that keeps the schizophrenic class from being a speculative
// generality: it calls seven of the eleven members, so that four of them
// are left uncalled.

class SchizoClient {
public:
    int use() {
        Schizophrenic schizophrenic;
        int result = 0;
        result = result + schizophrenic.toOne(HelperOne());
        result = result + schizophrenic.toTwo(HelperTwo());
        result = result + schizophrenic.toThree(HelperThree());
        result = result + schizophrenic.toFour(HelperFour());
        result = result + schizophrenic.toFive(HelperFive());
        result = result + schizophrenic.toSix(HelperSix());
        result = result + schizophrenic.toSeven(HelperSeven());
        return result;
    }
};
