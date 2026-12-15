#pragma once

// The parent that carries state.
//
//
// The child that uses nothing of its parent:
// ancestors = 1, inherited_fields = 1, inherited_used = 0 and
// inherited_ops_used = 0. The criterion of the rule is ancestors >= 1 and
// inherited_fields > 0 and inherited_used == 0 and inherited_ops_used == 0.

class RichParent {
public:
    int secret;

    int work() {
        return 1;
    }
};

class Refuser : public RichParent {
public:
    int own() {
        return 2;
    }
};
