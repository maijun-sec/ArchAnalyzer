import { Schizophrenic } from './Schizophrenic';
import { HelperEight, HelperNine, HelperTen, HelperEleven } from './Helpers';

/**
 * The second client of the schizophrenic class: it calls the three members
 * that the first client leaves alone.
 */
class SchizoClientTwo {

    public use(): number {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toEight(new HelperEight());
        result = result + schizophrenic.toNine(new HelperNine());
        result = result + schizophrenic.toTen(new HelperTen());
        return result;
    }
}

/**
 * The third client of the schizophrenic class: it calls the last member
 * that the first two clients leave alone.
 */
class SchizoClientThree {

    public use(): number {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toEleven(new HelperEleven());
        return result;
    }
}
