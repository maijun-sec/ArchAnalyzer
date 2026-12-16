from .other import Resolver as RLResolver


class Order:
    def total(self):
        return 1


def read(resolver: RLResolver[Order]):
    resolver.resolve(1)
