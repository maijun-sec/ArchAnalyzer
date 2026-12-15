package rules.coupling.god;

import rules.coupling.capsules.First;
import rules.coupling.capsules.Fifth;
import rules.coupling.capsules.Fourth;
import rules.coupling.capsules.Second;
import rules.coupling.capsules.Third;

/**
 * The god class.
 *
 * It reads ten attributes of five unrelated classes in every one of its
 * seventeen members, and it owns no attribute of its own: afd = 10 and
 * tcc = 0. Every member decides three times, so the weighted count of the
 * methods is sixty-eight. The criterion of the god class is
 * wmc >= 47 and afd > 5 and tcc < 0.333, and the criterion of the god
 * class of inFusion is woc > 65 and tcc < 0.333 and cpfd >= 3; the
 * capsules live in another package, so cpfd = 5.
 */
public class GodClass {

    /**
     * The member number 1: it reads two attributes of every capsule.
     */
    public int member1(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 2: it reads two attributes of every capsule.
     */
    public int member2(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 3: it reads two attributes of every capsule.
     */
    public int member3(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 4: it reads two attributes of every capsule.
     */
    public int member4(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 5: it reads two attributes of every capsule.
     */
    public int member5(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 6: it reads two attributes of every capsule.
     */
    public int member6(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 7: it reads two attributes of every capsule.
     */
    public int member7(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 8: it reads two attributes of every capsule.
     */
    public int member8(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 9: it reads two attributes of every capsule.
     */
    public int member9(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 10: it reads two attributes of every capsule.
     */
    public int member10(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 11: it reads two attributes of every capsule.
     */
    public int member11(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 12: it reads two attributes of every capsule.
     */
    public int member12(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 13: it reads two attributes of every capsule.
     */
    public int member13(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 14: it reads two attributes of every capsule.
     */
    public int member14(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 15: it reads two attributes of every capsule.
     */
    public int member15(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 16: it reads two attributes of every capsule.
     */
    public int member16(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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

    /**
     * The member number 17: it reads two attributes of every capsule.
     */
    public int member17(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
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
}

/**
 * The client that keeps the god class from being a speculative generality.
 *
 * It calls thirteen of the seventeen members, so that four of them are left
 * uncalled and the criterion of the speculative generality - five uncalled
 * members - does not hold.
 */
class GodClient {

    public int use(First first, Second second, Third third,
                        Fourth fourth, Fifth fifth) {
        GodClass god = new GodClass();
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
}
