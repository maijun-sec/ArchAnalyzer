/**
 * The constructs that are decision points.
 */
class Decisions {

    fun guarded(value: Int, other: Int): Int {
        if (value > 0 && other > 0) {
            return value
        }
        return other
    }

    fun chosen(value: Int): Int {
        return if (value > 0) 1 else 0
    }

    fun counted(value: Int): Int {
        return when (value) {
            1 -> 10
            2 -> 20
            else -> 0
        }
    }

    fun guardedByTry(value: Int): Int {
        return try {
            if (value < 0) {
                throw IllegalArgumentException("negative")
            }
            value
        } catch (error: IllegalArgumentException) {
            -1
        } catch (other: RuntimeException) {
            -2
        }
    }
}
