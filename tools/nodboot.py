# Usage: python3 -I nodboot.py in.apk out_unsigned.apk
# Sets every android:directBootAware=true to false in the binary AndroidManifest.xml.
import struct, sys, zipfile
src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
m = bytearray(zin.read('AndroidManifest.xml'))
ATTR = 0x01010505
off = 8; resmap = []; changed = 0
while off < len(m):
    ctype, hsize, csize = struct.unpack_from('<HHI', m, off)
    if ctype == 0x0180:
        n = (csize - hsize) // 4
        resmap = list(struct.unpack_from('<%dI' % n, m, off + hsize))
    elif ctype == 0x0102:
        ext = off + 16  # after ResXMLTree_node header
        attrStart, attrSize, attrCount = struct.unpack_from('<HHH', m, ext + 8)
        a0 = ext + attrStart
        for i in range(attrCount):
            a = a0 + i * attrSize
            name = struct.unpack_from('<I', m, a + 4)[0]
            dtype = m[a + 15]; data = struct.unpack_from('<I', m, a + 16)[0]
            if name < len(resmap) and resmap[name] == ATTR and dtype == 0x12 and data != 0:
                struct.pack_into('<I', m, a + 16, 0); changed += 1
    off += csize
print('directBootAware flipped:', changed)
with zipfile.ZipFile(dst, 'w') as zout:
    for info in zin.infolist():
        if info.filename.startswith('META-INF/') and info.filename.split('/')[-1].split('.')[-1] in ('SF', 'RSA', 'DSA', 'EC', 'MF'):
            continue
        data = bytes(m) if info.filename == 'AndroidManifest.xml' else zin.read(info.filename)
        zi = zipfile.ZipInfo(info.filename, info.date_time)
        zi.compress_type = info.compress_type; zi.external_attr = info.external_attr
        zout.writestr(zi, data)
