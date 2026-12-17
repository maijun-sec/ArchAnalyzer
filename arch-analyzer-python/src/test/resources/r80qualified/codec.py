class Codec:
    "The codec of the shop."

    def __init__(self):
        import packer
        self.engine = packer.PackerCompressor()

    def size(self):
        return self.engine.unused_data
