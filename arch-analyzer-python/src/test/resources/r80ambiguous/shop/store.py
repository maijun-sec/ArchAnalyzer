class File:
    "A file of the shop."

    def write(self, data):
        self.data = data


class Store:
    "The store of the shop."

    def __init__(self, file):
        self.file = file

    def open(self):
        self.file = File()

    def close(self):
        self.file = None

    def size(self):
        return self.file.size
