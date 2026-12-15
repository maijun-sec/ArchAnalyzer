#pragma once

// The three types whose state the method of the other file reaches into.
//
//
class First {
public:
    int one;
    int two;
    int three;
    int four;
};

class Second {
public:
    int one;
    int two;
    int three;
    int four;
};

class Third {
public:
    int one;
    int two;
    int three;
    int four;
};

// A method that reaches into three types and into twelve attributes.
//
// atfd = 12 and fdp = 3. The criterion of the rule is atfd > 10 and
// fdp <= 3, and the method is a feature envy as well, because it reads
// nothing of its own class.

class Intensive {
public:
    int total(const First& first, const Second& second, const Third& third) {
        return first.one + first.two + first.three + first.four
             + second.one + second.two + second.three + second.four
             + third.one + third.two + third.three + third.four;
    }
};
