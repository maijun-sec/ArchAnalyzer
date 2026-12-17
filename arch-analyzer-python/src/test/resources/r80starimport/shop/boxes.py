from _native import *


def unpack(data):
    "Unpacks the data with the decompressor of the standard library."
    decomp = Decompressor()
    return decomp.unused_data
