"""Test the actual Thumb libUsbRead code path offline using Unicorn 2.x."""
from pathlib import Path
import sys
from struct import pack, unpack_from
sys.path.insert(0, str(Path(__file__).resolve().parent))
from usb_guard import guard, BRANCH
from unicorn import Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_HOOK_CODE
from unicorn.arm_const import *

def run(binary, transfer):
    m = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
    m.mem_map(0, 0x200000)
    m.mem_write(0, binary)
    # Model the dynamic linker's data relocations referenced in this function.
    def relocate(literal, pc, target):
        offset = unpack_from('<I', binary, literal)[0]
        m.mem_write(pc+4+offset, pack('<I',target))
    relocate(0x1c7d4,0x1c438,0x110000)
    relocate(0x1c850,0x1c7b0,0x110000)
    relocate(0x1c7d8,0x1c46c,0x110004)
    relocate(0x1c84c,0x1c7a2,0x110004)
    relocate(0x1c7ec,0x1c574,0x110008)
    relocate(0x1c818,0x1c666,0x110008)
    m.reg_write(UC_ARM_REG_C1_C0_2,0xf<<20)
    m.reg_write(UC_ARM_REG_FPEXC,1<<30)
    m.reg_write(UC_ARM_REG_SP,0x190000)
    m.reg_write(UC_ARM_REG_LR,0x180001)
    for reg, val in zip([UC_ARM_REG_R0,UC_ARM_REG_R1,UC_ARM_REG_R2,UC_ARM_REG_R3],
                        [0x150000,0x380,0x160000,512]):
        m.reg_write(reg,val)
    calls = []
    def stub(uc,addr,size,context):
        if addr == 0x180000:
            uc.emu_stop()
        if not (0x1a000 <= addr < 0x1b000): return
        calls.append(addr)
        if addr == 0x1a200: # DetachCurrentThread on a caller owned by Java
            uc.emu_stop()
            return
        result = 0
        if addr == 0x1a1d0:
            result = transfer[calls.count(addr)-1]
        elif addr == 0x1a1dc:
            result = 0x110010
        elif addr not in (0x1a1a0,0x1a23c,0x1a1ac,0x1a1b8,0x1a1c4,0x1a1e8):
            raise AssertionError(hex(addr))
        uc.reg_write(UC_ARM_REG_R0,result & 0xffffffff)
        uc.reg_write(UC_ARM_REG_PC,uc.reg_read(UC_ARM_REG_LR))
    m.hook_add(UC_HOOK_CODE,stub)
    m.emu_start(0x1c425,0x180000,count=1200)
    if 0x1a200 in calls: return 'detach'
    assert m.reg_read(UC_ARM_REG_PC) == 0x180000
    assert calls.count(0x1a1a0)==calls.count(0x1a23c)==1
    assert calls.count(0x1a1d0)==len(transfer)
    return m.reg_read(UC_ARM_REG_R0)

patched=(Path(sys.argv[1])/'lib/armeabi-v7a/libuvccamera-lib.so').read_bytes()
original=patched[:BRANCH+1]+b'\xd1'+patched[BRANCH+2:]
assert guard(original)==patched
assert run(original,[-1])=='detach'
for case in ([-1],[-4],[-7],[0,-1],[0,-7],[0,0,-7],[0,0,0]):
    actual=run(patched,case)
    if case!=[-1]: assert actual==run(original,case)
    assert actual == (512 if case==[0,0,0] else case[-1]&0xffffffff if len(case)>1 else 0xffffffff), (case,actual)
    print('libUsbRead',case,'=>',hex(actual),'unlocked')
