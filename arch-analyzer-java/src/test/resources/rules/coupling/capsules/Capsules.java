package rules.coupling.capsules;

/**
 * The first of the five capsules the god class reads its data from.
 *
 * Every capsule offers two attributes and every one of them is public, so
 * that the god class can reach them directly.
 */
public abstract class First {

    public int one;

    public int two;
}

/**
 * The second capsule.
 */
public abstract class Second {

    public int one;

    public int two;
}

/**
 * The third capsule.
 */
public abstract class Third {

    public int one;

    public int two;
}

/**
 * The fourth capsule.
 */
public abstract class Fourth {

    public int one;

    public int two;
}

/**
 * The fifth capsule.
 */
public abstract class Fifth {

    public int one;

    public int two;
}
