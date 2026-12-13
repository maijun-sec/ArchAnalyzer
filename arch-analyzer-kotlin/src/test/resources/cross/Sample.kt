package cross

/**
 * The Kotlin side of the pair of samples that the cross language test
 * compares.
 *
 * The class carries the same members, the same statements and the same
 * control structures as its Java counterpart, so that every measure that
 * does not depend on the conventions of a language has to come out equal.
 *
 * The sample is given a collaborator, calls into it and reads its state.
 * That is the coupling the two languages have to count the same way.
 */
class Sample {

    private var counter: Int = 0
    private var other: Int = 0

    constructor() {
        counter = 0
        other = 0
    }

    fun run(helper: Helper, first: Int, second: Int, third: Int): Int {
        var result = 0
        if (first > 0) {
            if (second > 0) {
                result = first + second
            } else {
                result = first - second
            }
        } else {
            result = 0
        }
        result = result + counter
        result = result + helper.add(third)
        result = result + helper.total
        return result
    }

    fun step() {
        counter = counter + 1
    }
}

/**
 * The collaborator of the sample: the type the sample calls into and whose
 * state it reads.
 *
 * It stands in the file of the sample, so that both sides of the pair hold the
 * same two types in one file.
 */
class Helper {

    var total: Int = 0

    constructor() {
        total = 0
    }

    fun add(amount: Int): Int {
        total = total + amount
        return total
    }
}
