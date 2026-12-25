"""Extract and validate the embedded Lite model without opening any network connections."""
import hashlib
import json
import os
import sys
import tempfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent
item = json.loads((root / 'assets' / 'models.json').read_text(encoding='utf8'))[0]
if len(sys.argv) != 2:
    sys.exit('Usage: python3 prepare.py /path/to/SK-NEXORA-v1.1.apk')
target = root / 'lite.gguf'
with zipfile.ZipFile(sys.argv[1]) as archive:
    if archive.getinfo('assets/lite.gguf').file_size != item['size']:
        sys.exit('Wrong Lite model size')
    digest = hashlib.sha256()
    with tempfile.NamedTemporaryFile(dir=root, delete=False) as file:
        temp = Path(file.name)
        try:
            with archive.open('assets/lite.gguf') as model:
                for chunk in iter(lambda: model.read(256 * 1024), b''):
                    file.write(chunk)
                    digest.update(chunk)
            if digest.hexdigest() != item['hash']:
                sys.exit('Lite model verification failed')
            file.close()
            os.replace(temp, target)
        finally:
            temp.unlink(missing_ok=True)
print('Verified Lite weights are ready for the build.')
