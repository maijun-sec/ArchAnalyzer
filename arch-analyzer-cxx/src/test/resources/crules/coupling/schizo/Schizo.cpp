#include "Contracts.hpp"

// The schizophrenic class.
//
// It talks to eleven different types and owns no attribute of its own:
// cbo = 12 and tcc = 0. It fulfils two contracts, and three client
// classes use it. The criterion of the rule is
// tcc < 0.2 and nif > 1 and client_classes > 2.

class Schizophrenic : public ContractOne, public ContractTwo {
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
    int contractOne(const HelperOne& helper) const override {
        return helper.one();
    }
    int contractTwo(const HelperTwo& helper) const override {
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


// The second client of the schizophrenic class: it calls the three members
// that the first client leaves alone.

class SchizoClientTwo {
public:
    int use() {
        Schizophrenic schizophrenic;
        int result = 0;
        result = result + schizophrenic.toEight(HelperEight());
        result = result + schizophrenic.toNine(HelperNine());
        result = result + schizophrenic.toTen(HelperTen());
        return result;
    }
};

// The third client of the schizophrenic class: it calls the last member
// that the first two clients leave alone.

class SchizoClientThree {
public:
    int use() {
        Schizophrenic schizophrenic;
        int result = 0;
        result = result + schizophrenic.toEleven(HelperEleven());
        return result;
    }
};
