"""Release integrity checks. Pass the APK as the only argument."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile
import struct
root = Path(__file__).resolve().parents[1]
with zipfile.ZipFile(sys.argv[1]) as z:
    assert not z.testzip()
    files=z.namelist()
    assert len(files)==len(set(files))
    assert not any(s.endswith(('.p12','.keystore','pass.txt','.jks')) for s in files)
    for item in (root/'assets').rglob('*'):
        if item.is_file():
            assert item.read_bytes()==z.read(item.relative_to(root).as_posix()),item
    assert z.read('assets/logo.webp')==z.read('res/drawable-nodpi-v4/nexora.webp')
    assert hashlib.sha256(z.read('assets/logo.webp')).hexdigest()=='c3db874dcc86449b4712357fe75b37fc7a84a8935b8177328ae0a911398d04d4'
    assert z.getinfo('assets/lite.gguf').compress_type==zipfile.ZIP_STORED
    model=json.loads(z.read('assets/models.json'))[0]
    assert z.getinfo('assets/lite.gguf').file_size==model['size']
    with z.open('assets/lite.gguf') as data:
        h=hashlib.sha256()
        for chunk in iter(lambda:data.read(262144),b''):h.update(chunk)
        assert h.hexdigest()==model['hash']
    for abi in ['arm64-v8a','x86_64']:
        name='lib/'+abi+'/libnexora.so'
        data=z.read(name)
        assert data==(root/name).read_bytes()
        for sym in (b'infer',b'cancel'):assert b'Java_com_sk_nexora_Engine_'+sym in data
        assert data[:5]==b'\x7fELF\x02'
        offset,=struct.unpack_from('<Q',data,32)
        size,count=struct.unpack_from('<HH',data,54)
        for n in range(count):
            start=offset+size*n
            if struct.unpack_from('<I',data,start)[0]==1:
                assert struct.unpack_from('<Q',data,start+48)[0]>=16384
    print('APK contents OK. Original icon, offline assets, Lite model, Android JNI symbols and 16 KB ELF alignment match.')
