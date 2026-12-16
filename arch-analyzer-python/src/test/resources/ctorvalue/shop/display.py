import os

from . import models


class Window:
    def __init__(self, order: models.Order | str, screen: models.Screen) -> None:
        # The window holds the path of the drawing and not the order: the
        # constructor gives the attribute something else, and the parameter
        # says nothing about it.
        self.order = os.path.join("orders", "drawing")
        # The order under another name: the constructor gives the attribute
        # the parameter, and the name of the attribute is not the name of
        # the parameter.
        self.window = order
        # The screen of the window, or another one: the parameter may be
        # what the attribute holds.
        self.screen = screen if screen is not None else models.Screen()

    def show(self) -> None:
        self.order.paint()
        self.window.total()
        self.screen.paint()


class Frame:
    def __init__(self, order: models.Order) -> None:
        # The frame holds the order itself: the parameter describes the
        # attribute that carries the same name.
        self.order = order

    def show(self) -> None:
        self.order.total()
