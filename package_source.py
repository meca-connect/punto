"""Create only the local source archive. No device operations."""
from pathlib import Path
import os,zipfile
from factory import sources
os.chdir(Path(__file__).resolve().parent)
include=list(sources())
with zipfile.ZipFile('dist/Punto-source.zip','w',zipfile.ZIP_DEFLATED) as z:
 for p in sorted(include):z.write(p,'Punto/'+p.as_posix())
with zipfile.ZipFile('dist/Punto-source.zip') as z:
 assert z.testzip() is None
 assert all(z.read('Punto/'+p.as_posix())==p.read_bytes() for p in include)
 assert all('/.tools/' not in n and '/build/' not in n and not n.endswith(('.pun','.secret','.p12')) for n in z.namelist())
 print(len(include),'source and documentation files verified')
with zipfile.ZipFile('dist/Punto.apk') as z:
 dex=z.read('classes.dex')
 assert b'PuntoCheck' not in dex and b'PanelSmoke' not in dex and b'AstraSession' not in dex
 assert all(name in dex for name in (b'ActionFeed', b'InkRegions', b'UpdateQueue', b'ActionPages', b'prepareErase'))
 assert not any(t in dex for t in [b'UsbBridge',b'DebugShare',b'Workbench',b'CanvasAnswer',b'LocalServerSocket',b'Calculator'])
 assert 'assets/punto-debug-until' not in z.namelist()
 print('Verified simplified package without debug sharing, experimental tools or probe')
