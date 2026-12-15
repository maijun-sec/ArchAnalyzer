package utility

/**
 * A type that holds only static helpers.
 *
 * The companion object holds the three helpers, so nom = 3, nstatic = 3 and
 * noa = 0. The criterion of the rule is nom >= 3 and nstatic == nom and
 * noa == 0.
 */
class Helpers {

    companion object {

        fun one(): Int {
            return 1
        }

        fun two(): Int {
            return 2
        }

        fun three(): Int {
            return 3
        }
    }
}
