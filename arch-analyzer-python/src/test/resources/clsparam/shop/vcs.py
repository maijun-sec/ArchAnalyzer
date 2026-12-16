class VersionControl:
    name: str

    @classmethod
    def label(cls) -> str:
        return cls.name


class Registry:
    def register(self, cls: type[VersionControl]) -> None:
        print(cls.name)
