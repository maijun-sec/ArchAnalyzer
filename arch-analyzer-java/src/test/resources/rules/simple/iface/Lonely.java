package rules.simple.iface;

/**
 * An interface that nobody implements and nobody calls.
 *
 * is_interface = 1, fanin = 0 and nom = 1. The criterion of the rule is
 * is_interface == 1 and fanin == 0 and nom >= 1.
 */
public interface Lonely {

    void doWork();
}
