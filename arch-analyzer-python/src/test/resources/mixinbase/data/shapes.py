"""The shapes of the shop, and the mixin they share."""

from ext import thing


class ShapeMixin:
    """A mixin: it names no base class at all."""

    def size(self):
        """Reads a member the mixin itself does not declare."""
        return self.label

    def paint(self):
        """Calls a method the mixin itself does not declare."""
        return self.render()


class Widget(ShapeMixin, thing.Base):
    """A widget: it names the mixin and a base the model does not hold."""

    def width(self):
        """Reads the member the mixin reads."""
        return self.label
