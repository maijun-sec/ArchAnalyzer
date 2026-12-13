package com.example.unused

import java.util.HashMap

/**
 * A file that declares no type at all.
 *
 * The import binds a name that the file never mentions, but a file without
 * a type has nowhere to keep that fact, so nothing is reported.
 */
fun describe(): String {
    return "a file of top level functions"
}
