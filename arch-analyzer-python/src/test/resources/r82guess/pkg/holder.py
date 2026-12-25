class Holder:

    def keep(self, item):
        self.last = item
        # The type of "item" is the one the call sites gave, and the
        # model does not know whether the caller hands another object:
        # the read of "label" is not a gap of the model.
        return item.label
