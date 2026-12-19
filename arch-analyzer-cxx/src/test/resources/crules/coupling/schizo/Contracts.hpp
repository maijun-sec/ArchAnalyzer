#pragma once

#include "Helpers.hpp"

// The two contracts the schizophrenic class fulfils: each of them
// promises to forward the work to a helper.

class ContractOne {
public:
    virtual int contractOne(const HelperOne& helper) const = 0;
};

class ContractTwo {
public:
    virtual int contractTwo(const HelperTwo& helper) const = 0;
};
