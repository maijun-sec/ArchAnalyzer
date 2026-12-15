// The excessive class and the targets it forwards to.
//
// It talks to twenty-one different types and owns no attribute of
// its own: cbo = 22 and tcc = 0. The criterion of the rule is
// tcc < 0.2 and cbo > 10, and the criterion of the excessive
// coupling is cbo > 20.

class TargetOne {
public:
    int one() const {
        return 1;
    }
};

class TargetTwo {
public:
    int one() const {
        return 1;
    }
};

class TargetThree {
public:
    int one() const {
        return 1;
    }
};

class TargetFour {
public:
    int one() const {
        return 1;
    }
};

class TargetFive {
public:
    int one() const {
        return 1;
    }
};

class TargetSix {
public:
    int one() const {
        return 1;
    }
};

class TargetSeven {
public:
    int one() const {
        return 1;
    }
};

class TargetEight {
public:
    int one() const {
        return 1;
    }
};

class TargetNine {
public:
    int one() const {
        return 1;
    }
};

class TargetTen {
public:
    int one() const {
        return 1;
    }
};

class TargetEleven {
public:
    int one() const {
        return 1;
    }
};

class TargetTwelve {
public:
    int one() const {
        return 1;
    }
};

class TargetThirteen {
public:
    int one() const {
        return 1;
    }
};

class TargetFourteen {
public:
    int one() const {
        return 1;
    }
};

class TargetFifteen {
public:
    int one() const {
        return 1;
    }
};

class TargetSixteen {
public:
    int one() const {
        return 1;
    }
};

class TargetSeventeen {
public:
    int one() const {
        return 1;
    }
};

class TargetEighteen {
public:
    int one() const {
        return 1;
    }
};

class TargetNineteen {
public:
    int one() const {
        return 1;
    }
};

class TargetTwenty {
public:
    int one() const {
        return 1;
    }
};

class TargetTwentyOne {
public:
    int one() const {
        return 1;
    }
};

class Excessive {
public:
    int toOne(const TargetOne& target) {
        return target.one();
    }
    int toTwo(const TargetTwo& target) {
        return target.one();
    }
    int toThree(const TargetThree& target) {
        return target.one();
    }
    int toFour(const TargetFour& target) {
        return target.one();
    }
    int toFive(const TargetFive& target) {
        return target.one();
    }
    int toSix(const TargetSix& target) {
        return target.one();
    }
    int toSeven(const TargetSeven& target) {
        return target.one();
    }
    int toEight(const TargetEight& target) {
        return target.one();
    }
    int toNine(const TargetNine& target) {
        return target.one();
    }
    int toTen(const TargetTen& target) {
        return target.one();
    }
    int toEleven(const TargetEleven& target) {
        return target.one();
    }
    int toTwelve(const TargetTwelve& target) {
        return target.one();
    }
    int toThirteen(const TargetThirteen& target) {
        return target.one();
    }
    int toFourteen(const TargetFourteen& target) {
        return target.one();
    }
    int toFifteen(const TargetFifteen& target) {
        return target.one();
    }
    int toSixteen(const TargetSixteen& target) {
        return target.one();
    }
    int toSeventeen(const TargetSeventeen& target) {
        return target.one();
    }
    int toEighteen(const TargetEighteen& target) {
        return target.one();
    }
    int toNineteen(const TargetNineteen& target) {
        return target.one();
    }
    int toTwenty(const TargetTwenty& target) {
        return target.one();
    }
    int toTwentyOne(const TargetTwentyOne& target) {
        return target.one();
    }
};

// The client that calls seventeen of the twenty-one members, so that four
// of them are left uncalled and the criterion of the speculative
// generality - five uncalled members - does not hold.

class ExcessiveClient {
public:
    int use() {
        Excessive excessive;
        int result = 0;
        result = result + excessive.toOne(TargetOne());
        result = result + excessive.toTwo(TargetTwo());
        result = result + excessive.toThree(TargetThree());
        result = result + excessive.toFour(TargetFour());
        result = result + excessive.toFive(TargetFive());
        result = result + excessive.toSix(TargetSix());
        result = result + excessive.toSeven(TargetSeven());
        result = result + excessive.toEight(TargetEight());
        result = result + excessive.toNine(TargetNine());
        result = result + excessive.toTen(TargetTen());
        result = result + excessive.toEleven(TargetEleven());
        result = result + excessive.toTwelve(TargetTwelve());
        result = result + excessive.toThirteen(TargetThirteen());
        result = result + excessive.toFourteen(TargetFourteen());
        result = result + excessive.toFifteen(TargetFifteen());
        result = result + excessive.toSixteen(TargetSixteen());
        result = result + excessive.toSeventeen(TargetSeventeen());
        return result;
    }
};
