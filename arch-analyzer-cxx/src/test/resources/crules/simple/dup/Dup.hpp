#pragma once

// Two types that write the same ten lines.
//
//
// The block of ten lines is written twice, so the duplication is eleven
// lines: the ten lines of the body and the line that declares the member.
// The criterion of the rule is dup_lines >= 10.

class CopyPaste {
public:
    int first(int start) {
        int v1 = start * 1;
        int v2 = v1 * 2;
        int v3 = v2 * 3;
        int v4 = v3 * 4;
        int v5 = v4 * 5;
        int v6 = v5 * 6;
        int v7 = v6 * 7;
        int v8 = v7 * 8;
        int v9 = v8 * 9;
        return v9;
    }
};

class CopyAgain {
public:
    int first(int start) {
        int v1 = start * 1;
        int v2 = v1 * 2;
        int v3 = v2 * 3;
        int v4 = v3 * 4;
        int v5 = v4 * 5;
        int v6 = v5 * 6;
        int v7 = v6 * 7;
        int v8 = v7 * 8;
        int v9 = v8 * 9;
        return v9;
    }
};
