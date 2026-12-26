from pkg.handler import MockHandler
from pkg.opener import OpenerDirector


def add_ordered_mock_handlers(opener, meth_spec):
    handlers = []
    for meths in meth_spec:
        h = MockHandler(meths)
        h.add_parent(opener)
        handlers.append(h)
    return handlers


def test_handled():
    o = OpenerDirector()
    handlers = add_ordered_mock_handlers(o, [["http_open"]])
    print(o.calls)
