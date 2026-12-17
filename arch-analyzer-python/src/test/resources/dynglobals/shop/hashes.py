"""The hashes of the shop."""

ALGORITHMS = ('md5', 'sha1', 'sha256')

for _algorithm in ALGORITHMS:
    # The module binds a global under every name that the literal holds.
    globals()[_algorithm] = None


def digest(data):
    """The digest of the data."""
    return data
