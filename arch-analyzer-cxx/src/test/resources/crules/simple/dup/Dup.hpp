#pragma once

// Two types that write the same ten lines.
//
//
// The block of ten lines is written twice, so the duplication is eleven
// lines: the ten lines of the body and the line that declares the member.
// The criterion of the rule is dup_lines >= 10.
//
// The sibling sample writes the same lines as well, so the two packages
// write the same block: the criterion of the external duplication is
// dup_lines_package >= 10.

class CopyPaste {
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

class CopyAgain {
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
