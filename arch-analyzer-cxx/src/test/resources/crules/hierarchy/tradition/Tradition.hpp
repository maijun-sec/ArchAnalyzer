#pragma once

// The parent whose behaviour the child takes over.
//
//
// The child that only takes the behaviour over:
//
// It replaces the one operation of the parent and adds none of its own:
// noo_superclass = 1 and nnew = 0. The criterion of the rule is
// noo_superclass >= 1 and nnew == 0.

class Parent {
public:
    int work() {
        return 1;
    }
};

class Child : public Parent {
public:
    int work() {
        return 2;
    }
};
