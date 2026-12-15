#include "../capsules/Capsules.hpp"

// The god class.
//
// It reads ten attributes of five unrelated classes in every one of its
// seventeen members, and it owns no attribute of its own: afd = 10 and
// tcc = 0. Every member decides three times, so the weighted count of the
// methods is sixty-eight. The criterion of the god class is
// wmc >= 47 and afd > 5 and tcc < 0.333, and the criterion of the god
// class of inFusion is woc > 65 and tcc < 0.333 and cpfd >= 3; the
// capsules live in another package, so cpfd = 5.
//
// The criterion of the long parameter list is one step looser than the one
// of the other languages: five parameters are not a long list in C and
// C++, so the members of the god class are not reported.

class GodClass {
public:
    int member1(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member2(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member3(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member4(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member5(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member6(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member7(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member8(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member9(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member10(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member11(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member12(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member13(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member14(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member15(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member16(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
    int member17(const First& first, const Second& second,
               const Third& third, const Fourth& fourth, const Fifth& fifth) {
        int result = first.one + first.two + second.one + second.two
                + third.one + third.two + fourth.one + fourth.two
                + fifth.one + fifth.two;
        if (result > 0) {
            result = result + 1;
        }
        if (result > 1) {
            result = result + 1;
        }
        if (result > 2) {
            result = result + 1;
        }
        return result;
    }
};

// The client that keeps the god class from being a speculative generality.
//
// It calls thirteen of the seventeen members, so that four of them are
// left uncalled and the criterion of the speculative generality - five
// uncalled members - does not hold.

class GodClient {
public:
    int use(const First& first, const Second& second, const Third& third,
            const Fourth& fourth, const Fifth& fifth) {
        GodClass god;
        int result = 0;
        result = result + god.member1(first, second, third, fourth, fifth);
        result = result + god.member2(first, second, third, fourth, fifth);
        result = result + god.member3(first, second, third, fourth, fifth);
        result = result + god.member4(first, second, third, fourth, fifth);
        result = result + god.member5(first, second, third, fourth, fifth);
        result = result + god.member6(first, second, third, fourth, fifth);
        result = result + god.member7(first, second, third, fourth, fifth);
        result = result + god.member8(first, second, third, fourth, fifth);
        result = result + god.member9(first, second, third, fourth, fifth);
        result = result + god.member10(first, second, third, fourth, fifth);
        result = result + god.member11(first, second, third, fourth, fifth);
        result = result + god.member12(first, second, third, fourth, fifth);
        result = result + god.member13(first, second, third, fourth, fifth);
        return result;
    }
};
