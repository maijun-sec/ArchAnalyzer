/**
 * The state that the packages of the project share.
 *
 * The variables stand at the file scope, so they belong to no type: they are
 * the global variables of the package.
 */

/**
 * The counter that every package of the project counts with.
 */
export const sharedCounter = 0;

/**
 * The total that the packages of the project add up.
 *
 * Nothing reads it, so no member of the project accesses it.
 */
export let sharedTotal = 0;
