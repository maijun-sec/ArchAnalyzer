#pragma once

// The group of the parameters that always travel together.
//
//
// The pair Name and Ratio travels together in three signatures and so
// does the pair Name and Size, so there are two groups and the criterion
// of the rule is clump_params >= 2.

class Name {
public:
    int value;
};

class Ratio {
public:
    int value;
};

class Size {
public:
    int value;
};

class ClumpCarrier {
public:
    void carry(const Name& name, const Ratio& ratio, const Size& size) {}
};

class ClumpSourceOne {
public:
    void take(const Name& name, const Ratio& ratio) {}
    void give(const Name& name, const Size& size) {}
};

class ClumpSourceTwo {
public:
    void take(const Name& name, const Ratio& ratio) {}
    void give(const Name& name, const Size& size) {}
};

class ClumpSourceThree {
public:
    void take(const Name& name, const Ratio& ratio) {}
    void give(const Name& name, const Size& size) {}
};

