package lambda

/**
 * The item of the sample.
 */
class Item(val id: String, val name: String)

/**
 * The basket of the sample: it walks over the items it holds.
 */
class Basket(val items: List<Item>) {

    /**
     * The identifiers of the items.
     *
     * The parameter of the lambda is not written down, so the compiler has
     * to infer it from the elements of the list.
     */
    fun ids(): List<String> = items.map { it.id }

    /**
     * The names of the items, with the parameter written down.
     */
    fun names(): List<String> = items.map { item -> item.name }
}
