def build():
    from base import Base

    class Derived(Base):
        def go(self):
            return self.greet()

    return Derived()


def build_renamed():
    from base import Base as Renamed

    class Derived(Renamed):
        pass

    return Derived()


def build_generic():
    from gen import Gen, Item

    class Derived(Gen[Item]):
        pass

    return Derived()
