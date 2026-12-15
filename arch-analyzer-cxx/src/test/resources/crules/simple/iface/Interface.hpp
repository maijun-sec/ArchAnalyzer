#pragma once

// A type that nobody uses.
//
//
// is_abstract = 1, fanin = 0 and nom = 1. The criterion of the rule is
// is_abstract == 1 and fanin == 0 and nom >= 1.

class Lonely {
public:
    virtual int one() = 0;
};
