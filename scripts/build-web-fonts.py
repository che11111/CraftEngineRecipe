#!/usr/bin/env python3
"""使用 Java 版启动器安装的官方资源生成 CER 网页可选字体。"""
import argparse
import base64
import hashlib
import io
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from PIL import Image


EM = 1024
PIXEL = EM // 8


def outline(rows, width, unit, ascent):
    pen = TTGlyphPen(None)
    for y, row in enumerate(rows):
        x = 0
        while x < width:
            if not row & (1 << (width - 1 - x)):
                x += 1
                continue
            end = x + 1
            while end < width and row & (1 << (width - 1 - end)):
                end += 1
            left, right = round(x * unit), round(end * unit)
            top, bottom = round(ascent - y * unit), round(ascent - (y + 1) * unit)
            pen.moveTo((left, bottom))
            pen.lineTo((left, top))
            pen.lineTo((right, top))
            pen.lineTo((right, bottom))
            pen.closePath()
            x = end
    return pen.glyph()


def save_font(path, label, glyphs, copyright_line):
    builder = FontBuilder(EM, isTTF=True)
    cmap = {c: 'u%04X' % c for c in sorted(glyphs)}
    builder.setupGlyphOrder(['.notdef', *cmap.values()])
    builder.setupCharacterMap(cmap)
    blank = TTGlyphPen(None).glyph()
    builder.setupGlyf({'.notdef': blank, **{cmap[c]: g for c, (g, _) in glyphs.items()}})
    builder.setupHorizontalMetrics({'.notdef': (EM, 0), **{
        cmap[c]: (advance, getattr(g, 'xMin', 0)) for c, (g, advance) in glyphs.items()}})
    builder.setupHorizontalHeader(ascent=7 * PIXEL, descent=-PIXEL)
    builder.setupNameTable({'familyName': label, 'styleName': 'Regular', 'fullName': label,
                            'psName': label.replace(' ', ''), 'copyright': copyright_line,
                            'uniqueFontIdentifier': label, 'version': 'Version 1.0'})
    builder.setupOS2(sTypoAscender=7 * PIXEL, sTypoDescender=-PIXEL,
                     usWinAscent=10 * PIXEL, usWinDescent=3 * PIXEL)
    builder.setupPost(keepGlyphNames=False)
    builder.font.flavor = 'woff2'
    builder.save(path)


def read_asset(directory, objects, key):
    meta = objects[key]
    digest = meta['hash']
    path = directory / 'assets' / 'objects' / digest[:2] / digest
    content = path.read_bytes()
    if hashlib.sha1(content).hexdigest() != digest:
        raise ValueError('Unexpected asset checksum: ' + str(path))
    return content


def build_atlas(client, output):
    glyphs = {}
    spacing = json.loads(client.read('assets/minecraft/font/include/space.json'))
    for provider in spacing['providers']:
        for character, advance in provider.get('advances', {}).items():
            glyphs[ord(character)] = TTGlyphPen(None).glyph(), round(advance * PIXEL)
    config = json.loads(client.read('assets/minecraft/font/include/default.json'))
    for provider in config['providers']:
        if provider['type'] != 'bitmap':
            continue
        asset = provider['file'].split(':', 1)[-1]
        with Image.open(io.BytesIO(client.read('assets/minecraft/textures/' + asset))) as img:
            alpha = img.convert('RGBA').getchannel('A')
        grid = provider['chars']
        height, width = alpha.height // len(grid), alpha.width // len(grid[0])
        unit = provider.get('height', 8) * PIXEL / height
        ascent = provider['ascent'] * PIXEL
        for row, chars in enumerate(grid):
            for col, character in enumerate(chars):
                cp = ord(character)
                if not cp or cp in glyphs:
                    continue
                left, top = col * width, row * height
                pixels = alpha.crop((left, top, left + width, top + height))
                bounds = pixels.getbbox()
                if not bounds:
                    continue
                rows = [sum(int(pixels.getpixel((x, y)) > 0) << (width - 1 - x)
                            for x in range(width)) for y in range(height)]
                glyphs[cp] = (outline(rows, width, unit, ascent),
                              (int(bounds[2] * unit / PIXEL + .5) + 1) * PIXEL)
    save_font(output / 'atlas.woff2', 'CER Game Atlas', glyphs,
              'Bitmap glyphs from the Minecraft Java Edition client, Mojang Studios.')
    return set(glyphs)


def build_unicode(archive, provider, used, output):
    overrides = [(ord(o['from']), ord(o['to']), o['left'], o['right'])
                 for o in provider['size_overrides']]
    blocks = {}
    for name in archive.namelist():
        if not name.endswith('.hex'):
            continue
        with archive.open(name) as stream:
            for line in stream:
                key, bitmap = line.strip().split(b':')
                cp = int(key, 16)
                if cp > 0xffff or cp < 32 or cp in used or 0xd800 <= cp <= 0xdfff:
                    continue
                blocks.setdefault(cp // 4096, {})[cp] = bitmap
    for block, entries in sorted(blocks.items()):
        glyphs = {}
        for cp, bitmap in entries.items():
            digits = len(bitmap) // 16
            rows = [int(bitmap[y * digits:(y + 1) * digits], 16) for y in range(16)]
            extent = 0
            for row in rows:
                extent |= row
            if not extent:
                continue
            width = digits * 4
            left = width - extent.bit_length()
            right = width - (extent & -extent).bit_length()
            for start, end, override_left, override_right in overrides:
                if start <= cp <= end:
                    left, right = override_left, override_right
                    break
            span = right - left + 1
            # 部分八列字形使用十六列的固定中日韩字符步进宽度。
            padding = max(0, right + 1 - width)
            shift = max(0, width - right - 1)
            cropped = [((row << padding) >> shift) & ((1 << span) - 1) for row in rows]
            glyphs[cp] = (outline(cropped, span, PIXEL // 2, 7 * PIXEL), (span // 2 + 1) * PIXEL)
        if glyphs:
            save_font(output / ('unicode-%x.woff2' % block), 'CER Game Hex %X' % block, glyphs,
                      'GNU Unifont contributors. See FONT-LICENSE.txt.')


def ranges(chars):
    intervals = []
    for cp in sorted(chars):
        if intervals and intervals[-1][1] + 1 == cp:
            intervals[-1][1] = cp
        else:
            intervals.append([cp, cp])
    return ','.join(f'U+{a:X}-{b:X}' for a, b in intervals)


def write_stylesheet(font_dir, atlas_chars, target):
    with target.open('w', encoding='ascii') as css:
        for path in sorted(font_dir.glob('*.woff2')):
            if path.stem == 'atlas':
                coverage = ranges(atlas_chars)
            else:
                start = int(path.stem.split('-')[1], 16) * 4096
                # 字符区段重叠时，让图集字体优先用于其自身的字形。
                coverage = ranges(set(range(start, start + 4096)) - atlas_chars)
            data = base64.b64encode(path.read_bytes()).decode('ascii')
            css.write("@font-face{font-family:'CER Game';font-style:normal;font-weight:400;"
                      f"font-display:swap;unicode-range:{coverage};"
                      f"src:url(data:font/woff2;base64,{data}) format('woff2');}}\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--minecraft-dir', required=True, type=Path, help='Java launcher game directory')
    parser.add_argument('--version', required=True, help='Installed client version, e.g. 26.3')
    parser.add_argument('--client', type=Path, help='Override the path to the matching client JAR')
    parser.add_argument('--output', type=Path, required=True, help='Output directory (extdata/cer_web_plugin/fonts)')
    args = parser.parse_args()
    version = args.minecraft_dir / 'versions' / args.version
    manifest = json.loads((version / (args.version + '.json')).read_text())
    index = manifest['assetIndex']['id'] + '.json'
    objects = json.loads((args.minecraft_dir / 'assets' / 'indexes' / index).read_text())['objects']
    config = json.loads(read_asset(args.minecraft_dir, objects, 'minecraft/font/include/unifont.json'))
    provider = next(p for p in config['providers'] if p['type'] == 'unihex' and not p.get('filter'))
    asset = 'minecraft/' + provider['hex_file'].split(':')[-1]
    args.output.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory() as temporary:
        generated = Path(temporary)
        with ZipFile(args.client or version / (args.version + '.jar')) as client:
            used = build_atlas(client, generated)
        with ZipFile(io.BytesIO(read_asset(args.minecraft_dir, objects, asset))) as archive:
            build_unicode(archive, provider, used, generated)
            (args.output / 'FONT-LICENSE.txt').write_bytes(archive.read('LICENSE.txt'))
        write_stylesheet(generated, used, args.output / 'fonts.css')
    (args.output / 'FONT-SOURCES.txt').write_text(
        f'Minecraft Java Edition {args.version}, official launcher asset index {index}.\n'
        'atlas.woff2 uses bitmap glyphs from assets/minecraft/font/include/default.json '
        'in the client JAR. Source: Mojang Studios. https://www.minecraft.net/usage-guidelines\n'
        f'unicode-*.woff2 derives from {asset}, SHA-1 {objects[asset]["hash"]}. '
        'Source: GNU Unifont contributors. https://unifoundry.com/unifont/\n'
        'The bundled FONT-LICENSE.txt is the full notice distributed with that font archive.\n',
        encoding='utf-8')


if __name__ == '__main__':
    main()
