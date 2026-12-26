class MockHandler:
    """A handler that records what it is asked to do."""

    def __init__(self, methods):
        self.methods = methods

    def add_parent(self, parent):
        # The attribute holds the opener, and the calls of the opener are
        # written through it.
        self.parent = parent
        self.parent.calls = []
