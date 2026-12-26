class Mock:

    def add_parent(self, parent):
        parent.calls = []


def setup(opener):
    mock = Mock()
    mock.add_parent(opener)
