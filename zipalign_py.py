#!/usr/bin/env python3
"""Pure-Python 4-byte APK zipalign (keeps STORED entries aligned; 4096-byte for .so).
Ensures resources.arsc is uncompressed and 4-byte aligned for Android 11+ (API 30+)."""
import struct
import sys
import zipfile

def align_apk(src_path, dst_path):
    entries = []
    with zipfile.ZipFile(src_path, 'r') as zin:
        for info in zin.infolist():
            data = zin.read(info.filename)
            compress = info.compress_type
            # resources.arsc MUST be STORED (uncompressed) on Android 11+
            if info.filename == 'resources.arsc':
                compress = zipfile.ZIP_STORED
            entries.append((info, data, compress))

    import zlib
    cd_records = []
    with open(dst_path, 'wb') as out:
        for info, orig_data, compress in entries:
            fname_bytes = info.filename.encode('utf-8')
            crc = zlib.crc32(orig_data) & 0xffffffff
            if compress == zipfile.ZIP_DEFLATED:
                comp_obj = zlib.compressobj(9, zlib.DEFLATED, -15)
                comp_data = comp_obj.compress(orig_data) + comp_obj.flush()
            else:
                comp_data = orig_data

            local_offset = out.tell()
            extra = b''
            if compress == zipfile.ZIP_STORED:
                align = 4096 if info.filename.endswith('.so') else 4
                data_start = local_offset + 30 + len(fname_bytes)
                pad = (align - (data_start % align)) % align
                if pad:
                    extra = b'\x00' * pad
                # double-check alignment
                assert (local_offset + 30 + len(fname_bytes) + len(extra)) % align == 0

            # Local File Header (no data descriptor -> bit 3 = 0)
            flags = 0x0800  # UTF-8 filename
            lfh = struct.pack(
                '<IHHHHHIIIHH',
                0x04034b50,
                20,
                flags,
                compress,
                0, 0,  # time, date
                crc,
                len(comp_data),
                len(orig_data),
                len(fname_bytes),
                len(extra),
            )
            out.write(lfh)
            out.write(fname_bytes)
            out.write(extra)
            out.write(comp_data)

            # Central Directory Header
            cdh = struct.pack(
                '<IHHHHHHIIIHHHHHII',
                0x02014b50,
                20, 20,
                flags,
                compress,
                0, 0,
                crc,
                len(comp_data),
                len(orig_data),
                len(fname_bytes),
                0,  # extra len in CD
                0,  # comment len
                0,  # disk
                0,  # internal attrs
                0,  # external attrs
                local_offset,
            )
            cd_records.append(cdh + fname_bytes)

        cd_offset = out.tell()
        cd_blob = b''.join(cd_records)
        out.write(cd_blob)
        eocd = struct.pack(
            '<IHHHHIIH',
            0x06054b50,
            0, 0,
            len(cd_records),
            len(cd_records),
            len(cd_blob),
            cd_offset,
            0,
        )
        out.write(eocd)

    # Verify alignment
    with open(dst_path, 'rb') as f:
        buf = f.read()
    with zipfile.ZipFile(dst_path, 'r') as zchk:
        for zi in zchk.infolist():
            if zi.compress_type == zipfile.ZIP_STORED:
                off = zi.header_offset
                _, _, _, _, _, _, _, _, _, fn_len, ex_len = struct.unpack_from('<IHHHHHIIIHH', buf, off)
                data_off = off + 30 + fn_len + ex_len
                align = 4096 if zi.filename.endswith('.so') else 4
                assert data_off % align == 0, f'{zi.filename} misaligned: {data_off}'
                print(f'ALIGNED OK ({align}B): {zi.filename} @ offset {data_off}')

if __name__ == '__main__':
    align_apk(sys.argv[1], sys.argv[2])
