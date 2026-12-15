#pragma once

// The parent the two siblings share.
//
//
// The body below is written twice, once in each sibling: the duplication
// between the siblings is eleven lines, so the criterion of the rule is
// dup_lines_sibling >= 10.

class Base {
public:
    int shared() {
        return 0;
    }
};

class SiblingOne : public Base {
public:
    int compute(int start) {
        int step1 = start + 1;
        int step2 = step1 + 1;
        int step3 = step2 + 1;
        int step4 = step3 + 1;
        int step5 = step4 + 1;
        int step6 = step5 + 1;
        int step7 = step6 + 1;
        int step8 = step7 + 1;
        int step9 = step8 + 1;
        return step9;
    }
};

class SiblingTwo : public Base {
public:
    int compute(int start) {
        int step1 = start + 1;
        int step2 = step1 + 1;
        int step3 = step2 + 1;
        int step4 = step3 + 1;
        int step5 = step4 + 1;
        int step6 = step5 + 1;
        int step7 = step6 + 1;
        int step8 = step7 + 1;
        int step9 = step8 + 1;
        return step9;
    }
};
