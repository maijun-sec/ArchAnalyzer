#pragma once

// A type with members that nobody calls.
//
//
// nom = 8 and unused_members = 8. The criterion of the rule is nom >= 8 and
// unused_members >= 5.

class Speculative {
public:
    int member1() {
        return 1;
    }

    int member2() {
        return 2;
    }

    int member3() {
        return 3;
    }

    int member4() {
        return 4;
    }

    int member5() {
        return 5;
    }

    int member6() {
        return 6;
    }

    int member7() {
        return 7;
    }

    int member8() {
        return 8;
    }
};
