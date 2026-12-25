from .holder import Holder
from .node import Node


def use(thing):
    holder = Holder()
    # The call sites of "keep" do not agree on the type of the
    # parameter: one of them says that it is a node, and the other one
    # says nothing about it.
    holder.keep(Node())
    holder.keep(thing)
    return holder.last
