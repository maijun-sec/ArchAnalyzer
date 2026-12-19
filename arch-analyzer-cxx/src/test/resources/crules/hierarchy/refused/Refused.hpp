#pragma once

// The parent that carries state.
//
//
// The child that uses nothing of its parent:
// ancestors = 1, inherited_members = 2 and inherited_refused = 2. The share
// of the inherited members that are neither used nor overridden is 1.0, and the
// criterion of the rule is ancestors >= 1 and inherited_members > 0 and
// inherited_refused / inherited_members > 0.5.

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

// The parent that carries behaviour only.
class MethodParent {
public:
    int work() {
        return 1;
    }
};

// The child that inherits the operations of its parent and uses
// none of them: ancestors = 1, inherited_members = 1 and
// inherited_refused = 1. The share of the inherited members that
// are neither used nor overridden is 1.0, and the criterion of the
// rule is ancestors >= 1 and inherited_members > 0 and
// inherited_refused / inherited_members > 0.5.
class MethodRefuser : public MethodParent {
public:
    int own() {
        return 2;
    }
};
