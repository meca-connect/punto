"""Optional ARM smoke test on Windows. Execute native code from the signed APK in Unicorn."""
from pathlib import Path
from io import BytesIO
import zipfile, ctypes, sys, struct, random
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/'.tools/emulation'))
from elftools.elf.elffile import ELFFile
import unicorn as uc
import unicorn.arm_const as a
import unicorn.arm64_const as b

host=ctypes.WinDLL(str(root/'build/lib/host/punto.dll'))
fn=host.Java_mx_punto_Ink_sample
fn.argtypes=[ctypes.c_void_p,ctypes.c_void_p,ctypes.c_int64]+[ctypes.c_int32]*4
fn.restype=ctypes.c_int64

def test(apk,abi):
    wide=abi=='arm64-v8a'
    elf=ELFFile(BytesIO(apk.read('lib/'+abi+'/libpunto.so')))
    assert elf['e_machine']==('EM_AARCH64' if wide else 'EM_ARM')
    assert elf['e_type']=='ET_DYN'
    sym=elf.get_section_by_name('.dynsym').get_symbol_by_name('Java_mx_punto_Ink_sample')[0]
    assert sym['st_info']['bind']=='STB_GLOBAL'
    cpu=uc.Uc(uc.UC_ARCH_ARM64 if wide else uc.UC_ARCH_ARM,uc.UC_MODE_ARM)
    base,sp,stop=0x100000,0x1d0000,0x1e0000
    cpu.mem_map(base,0x100000)
    for seg in elf.iter_segments():
        if seg['p_type']=='PT_LOAD':
            assert seg['p_align']>=16384
            cpu.mem_write(base+seg['p_vaddr'],seg.data())
    start=base+sym['st_value']
    rng=random.Random(27)
    prev=0
    for i in range(1200):
        if i%100==0:prev=0
        flags=(i//100)%2 | (2 if i%100==99 else 0)
        x,y,p=rng.randrange(-16,22600),rng.randrange(-16,28000),rng.randrange(-10,1120)
        if i%4==2:x,y=(prev&1048575)+1,((prev>>20)&1048575)+2
        if wide:
            cpu.reg_write(b.UC_ARM64_REG_SP,sp);cpu.reg_write(b.UC_ARM64_REG_LR,stop)
            for n,v in enumerate((0,0,prev,x,y,p,flags)):
                cpu.reg_write(getattr(b,'UC_ARM64_REG_X'+str(n)),v & ((1<<64)-1))
        else:
            cpu.reg_write(a.UC_ARM_REG_SP,sp);cpu.reg_write(a.UC_ARM_REG_LR,stop)
            cpu.reg_write(a.UC_ARM_REG_R0,0);cpu.reg_write(a.UC_ARM_REG_R1,0)
            cpu.reg_write(a.UC_ARM_REG_R2,prev & 0xffffffff)
            cpu.reg_write(a.UC_ARM_REG_R3,prev>>32)
            cpu.mem_write(sp,struct.pack('<iiii',x,y,p,flags))
        cpu.emu_start(start,stop,count=2000)
        if wide:
            result=cpu.reg_read(b.UC_ARM64_REG_X0)
            assert cpu.reg_read(b.UC_ARM64_REG_PC)==stop
        else:
            result=cpu.reg_read(a.UC_ARM_REG_R0) | (cpu.reg_read(a.UC_ARM_REG_R1)<<32)
            assert cpu.reg_read(a.UC_ARM_REG_PC)==stop
        expected=fn(None,None,prev,x,y,p,flags)
        assert result==expected,(i,result,expected)
        prev=result
    print('PASS',abi,'1200 pen/eraser samples from packaged ARM code match Windows JNI output')
with zipfile.ZipFile(root/'dist/Punto.apk') as apk:
    for abi in ('arm64-v8a','armeabi-v7a'):test(apk,abi)
