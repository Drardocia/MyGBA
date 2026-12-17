import struct
# Minimal ARM program: enable GBA sound and play a 440 Hz square wave on channel 1, then loop forever.
writes = [(0x84,0x0080),(0x80,0xFF77),(0x82,0x0002),(0x60,0x0000),(0x62,0xF080),(0x64,0x8000|1750)]
rom = bytearray(0x400)
rom[0:4] = struct.pack('<I',0xEA00002E)          # b 0x080000C0
rom[0xA0:0xAC] = b'TONETEST\0\0\0\0'; rom[0xAC:0xB0]=b'TEST'; rom[0xB0:0xB2]=b'01'; rom[0xB2]=0x96
code=[0xE3A00301]                                  # mov r0,#0x04000000
base=0xC0
n=len(writes)
pool_start = base + 4 + n*8 + 4                    # after code + final branch
for i,(off,val) in enumerate(writes):
    addr = base + 4 + i*8
    pool = pool_start + i*4
    imm = pool - (addr+8)
    code.append(0xE59F1000 | imm)                  # ldr r1,[pc,#imm]
    h,l = off>>4, off&0xF
    code.append(0xE1C010B0 | (h<<8) | l)           # strh r1,[r0,#off]
code.append(0xEAFFFFFE)                            # b .
for i,c in enumerate(code): rom[base+4*i:base+4*i+4]=struct.pack('<I',c)
for i,(off,val) in enumerate(writes): rom[pool_start+i*4:pool_start+i*4+4]=struct.pack('<I',val)
# header checksum
rom[0xBD] = (-sum(rom[0xA0:0xBD]) - 0x19) & 0xFF
open('tone.gba','wb').write(rom)
print('rom ok', len(rom))
