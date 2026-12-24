"""Local checks without a tablet or network connection."""
from pathlib import Path
import sys
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root))
if __name__=='__main__':
    import build
    build.tests()
    out=build.build/'check-device-sources'
    out.mkdir(parents=True,exist_ok=True)
    build.run(build.javac,'-encoding','UTF-8','--release','8','-classpath',build.platform,'-d',out,
              *sorted((root/'src').glob('*.java')),*sorted((root/'tests/device').glob('*.java')))
    print("PASS: Android production and isolated test sources compiled locally")
