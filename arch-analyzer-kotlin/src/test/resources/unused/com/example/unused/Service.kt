package com.example.unused

import java.text.*
import java.util.ArrayList as Boxes
import java.util.Collections.sort
import java.util.HashMap
import java.util.List

/**
 * A service that uses the imports it declares and leaves one of them alone.
 *
 * The one that is left alone binds a name that the file never mentions, and
 * it is therefore the unnecessary coupling of the file. The wildcard binds
 * names that cannot be enumerated, and the import of a member binds a
 * member whose use cannot be decided here: neither of them is reported.
 */
class Service {

    /**
     * The names that the service knows.
     */
    fun names(): List<String> {
        val names = Boxes<String>()
        names.add("one")
        names.add("two")
        return names
    }
}
