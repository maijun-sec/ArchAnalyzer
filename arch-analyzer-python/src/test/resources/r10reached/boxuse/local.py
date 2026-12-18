"""The module that imports the widget in the body of a method."""


class Builder:
    """The builder that builds a widget."""

    def build(self):
        """Builds a widget."""
        from box import Widget
        widget = Widget()
        return widget.render()
