package construction

/**
 * The collaborator of the sample.
 */
class Service {

    /**
     * Starts the service.
     */
    fun start() {
    }
}

/**
 * The holder of the sample: it wires its collaborators while it is built.
 */
class Holder {

    /**
     * The service of the holder, built with it.
     */
    private val service: Service = Service()

    /**
     * The service of the holder, built when it is read the first time.
     */
    val lazyService: Service by lazy { Service() }

    /**
     * Starts the service while the holder is built.
     */
    init {
        service.start()
    }
}
