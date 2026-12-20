const { Hidden } = require('../domain/hidden');

/**
 * The page that reaches a name the module does not hand out.
 */
class Page {
    render() {
        const hidden = new Hidden();
        return hidden.total();
    }
}

module.exports = { Page };
