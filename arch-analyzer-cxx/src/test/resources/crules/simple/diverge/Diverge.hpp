#pragma once

// A type that five clients ask for different things.
//
//
// nom = 8 and client_classes = 5. The criterion of the rule is nom >= 8
// and client_classes >= 5.

class DivergeTarget {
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

class Client1 {
public:
    int ask(DivergeTarget& target) {
        return target.member1();
    }
};

class Client2 {
public:
    int ask(DivergeTarget& target) {
        return target.member2();
    }
};

class Client3 {
public:
    int ask(DivergeTarget& target) {
        return target.member3();
    }
};

class Client4 {
public:
    int ask(DivergeTarget& target) {
        return target.member4();
    }
};

class Client5 {
public:
    int ask(DivergeTarget& target) {
        return target.member5();
    }
};
