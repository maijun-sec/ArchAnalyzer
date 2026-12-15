package shotgun

/**
 * A type that reads two attributes of the shared one.
 */
class Reader2 {

    fun read(shared: Shared): Int {
        return shared.first + shared.second
    }
}
