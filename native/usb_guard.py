"""Reproduce the single-instruction USB error fix on this ARMv7 build only."""
import hashlib, sys
from pathlib import Path

OEM = '859c55941dc0eb7c6a01c72ee94b00f55eed43ce5b2ab4d152bc62957f3a4c77'
BRANCH = 0x1c580

def guard(original):
    if hashlib.sha256(original).hexdigest() != OEM or original[BRANCH:BRANCH+2] != b'\x70\xd1':
        raise ValueError('Unexpected native camera library')
    # libUsbRead: bne -> b 0x1c664. Handle -1 like the other failed
    # command transfers. Log, unlock libBulk_mutex and return -1. The
    # special case tried to detach a Java-owned thread and close the
    # shared handle while the caller still had pending reads.
    result = bytearray(original)
    result[BRANCH+1] = 0xe0
    return bytes(result)

if __name__ == '__main__':
    lib = Path(sys.argv[1])/'lib/armeabi-v7a/libuvccamera-lib.so'
    data = lib.read_bytes()
    if data[BRANCH:BRANCH+2] == b'\x70\xe0':
        if data != guard(data[:BRANCH+1] + b'\xd1' + data[BRANCH+2:]):
            raise ValueError('Unexpected patched camera library')
    else:
        lib.write_bytes(guard(data))
    print(hashlib.sha256(lib.read_bytes()).hexdigest())
