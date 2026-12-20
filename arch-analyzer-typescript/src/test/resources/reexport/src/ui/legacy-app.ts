import Legacy = require('../domain/legacy');

/**
 * The page that reads a legacy record.
 */
export function legacyPage(): number {
    const legacy = new Legacy();
    return legacy.total();
}
