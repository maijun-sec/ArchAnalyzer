const BaseCmd = require('./base-cmd.js');

/**
 * The command that installs, which holds the work of the base.
 */
class Install extends BaseCmd {
    exec(args) {
        return args;
    }
}

module.exports = Install;
