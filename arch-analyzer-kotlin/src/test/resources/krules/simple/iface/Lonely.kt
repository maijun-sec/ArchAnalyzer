package iface

/**
 * An interface that nobody uses.
 *
 * is_interface = 1, fanin = 0 and nom = 1. The criterion of the rule is
 * is_interface == 1 and fanin == 0 and nom >= 1.
 */
interface Lonely {

    fun one(): Int
}
