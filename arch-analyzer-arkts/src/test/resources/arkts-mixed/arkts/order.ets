import { Pricing } from '../typescript/pricing';

/**
 * The ArkTS half of the mixed project.
 *
 * The file reaches into a type that is written in a TypeScript file, so the
 * import has to be resolved to a file that is not written in the language of
 * the file that imports it.
 */
export struct Order {
    quantity: number = 1;
    pricing: Pricing = new Pricing(3);

    total(): number {
        return this.pricing.priceOf(this.quantity);
    }
}
