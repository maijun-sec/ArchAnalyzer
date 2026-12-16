from typing import Iterable, Optional


class Order:
    def total(self):
        return 1


def read(items: Iterable[Order], one: Optional[Order]):
    items.pop()
    one.total()
