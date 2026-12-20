const getIdentity = require('../utils/get-identity.js');

/**
 * The command that asks who the user is.
 */
class Whoami {
    async run() {
        return getIdentity(null, { name: 'mai' });
    }
}

module.exports = Whoami;
