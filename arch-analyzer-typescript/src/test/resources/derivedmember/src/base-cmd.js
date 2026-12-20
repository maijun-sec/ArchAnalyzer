/**
 * The base of the commands, which leaves the work to its children.
 */
class BaseCmd {
    run(args) {
        return this.exec(args);
    }
}

module.exports = BaseCmd;
