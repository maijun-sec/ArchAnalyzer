/**
 * The identity of a user, as the module hands it out.
 */
module.exports = async (npm, opts) => {
    return opts.name;
};
