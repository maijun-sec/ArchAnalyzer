package rules.simple.imports;

import java.util.ArrayList;
import java.util.List;

/**
 * A file with two imports that it never uses.
 *
 * unused_imports = 2, and the criterion of the rule is unused_imports >= 1.
 */
public class ImportHolder {

    public int value() {
        return 1;
    }
}
