#pragma once

// The type the chain of calls walks over.
//
//
class Leaf {
public:
    Leaf& next() {
        return *this;
    }

    int value() {
        return 1;
    }
};

// A method that walks a chain of seven calls.
//
// The chain is seven links long: the six calls of next and the call of
// value at the end of it. The criterion of the rule is chain_length >= 5.
//
// The chain is written on seven lines, because the parser of C and C++
// gives every call of a line its own identity, and a chain that is written
// on one line is broken after its second link.

class Chained {
public:
    Leaf leaf;

    int length() {
        return leaf.next()
            .next()
            .next()
            .next()
            .next()
            .next()
            .value();
    }
};
