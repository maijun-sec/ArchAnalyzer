package core

import plugin.Plugin

/**
 * The core of the shop.
 *
 * The package depends on the plugin, and the plugin is less stable than the
 * core: it is the unstable dependency of the sample.
 */
class Core {

    private val plugin: Plugin = Plugin()

    /**
     * Runs the core.
     */
    fun run(): String {
        return plugin.run()
    }
}
