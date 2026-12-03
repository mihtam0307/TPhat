#!/usr/bin/env python3
"""
Tạo ảnh chữ (glyph atlas) cho TPhat từ các phông TTF (OFL) -> src/main/resources/assets/tphat/glyph/

Vì sao: bản cũ nhờ Minecraft tự đọc file TTF (provider "ttf"). Trên launcher điện thoại / một số máy, bước này
lỗi âm thầm và chữ rơi về phông pixel mặc định. Giờ chữ được vẽ bằng ảnh nướng sẵn của chính mod nên giống nhau
ở mọi máy và đủ dấu tiếng Việt.

Mỗi phông gồm:
  <tên>.json   số đo từng chữ (đơn vị em) + vị trí chữ trong 3 trang ảnh
  <tên>_a.png  trang cỡ nhỏ (em = 32 px)       -> chữ nhỏ trên màn hình
  <tên>_b.png  trang cỡ lớn (em = 56 px)       -> chữ lớn / lời 3D
  <tên>_g.png  trang quầng sáng (em = 20 px, đã làm mờ) -> quầng sáng, bóng mềm

Chạy:  python3 tools/bake_glyphs.py        (cần Pillow)
"""
import json
import math
import os
import sys
import unicodedata

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
FONT_DIR = os.path.join(ROOT, "src/main/resources/assets/tphat/font")
SRC_DIR = os.path.join(HERE, "fontsrc")
OUT_DIR = os.path.join(ROOT, "src/main/resources/assets/tphat/glyph")

EM_A, EM_B, EM_G = 32, 56, 20
PAD_A, PAD_B = 3, 4
SIGMA_G = EM_G * 0.11
PAD_G = int(math.ceil(SIGMA_G * 3)) + 1
ATLAS_W = {"a": 512, "b": 1024, "g": 256}
LEVELS = 24  # số mức độ trong của ảnh: ít mức -> PNG nhỏ hơn nhiều, mắt không phân biệt được

# (tên, file chính, file dự phòng cho chữ thiếu)
FONTS = [
    ("ui_inter", "font:ui_inter.ttf", None),
    ("lyric", "font:lyric.ttf", None),
    ("ui_roboto", "font:ui_roboto.ttf", None),
    ("ui_lora", "font:ui_lora.ttf", None),
    ("lf_worksans", "font:lf_worksans.ttf", None),
    ("lf_bricolage", "font:lf_bricolage.ttf", None),
    ("lf_bigshoulders", "font:lf_bigshoulders.ttf", None),
    ("lf_smooch", "font:lf_smooch.ttf", None),
    ("lf_crimson_italic", "font:lf_crimson_italic.ttf", None),
    ("lf_lora_bolditalic", "font:lf_lora_bolditalic.ttf", None),
    ("lf_plexserif", "font:lf_plexserif.ttf", None),
    ("lf_tektur", "font:lf_tektur.ttf", None),
    ("lf_jura", "font:lf_jura.ttf", None),
    ("lf_arsenalsc", "font:lf_arsenalsc.ttf", None),
    ("lf_jbmono", "font:lf_jbmono.ttf", None),
    ("lf_nationalpark", "font:lf_nationalpark.ttf", None),
    ("lf_pacifico", "font:lf_pacifico.ttf", None),
    ("lf_lobster", "font:lf_lobster.ttf", None),
    # phông lấy theo LyricsFlow / ShowTheLyrics (thiếu dấu tiếng Việt thì mượn phông dự phòng)
    ("g_poppins", "src:poppins.ttf", "src:montserrat_bold.ttf"),
    ("g_comfortaa", "src:comfortaa.ttf", None),
    ("g_quicksand", "src:quicksand.ttf", None),
    ("g_montserratb", "src:montserrat_bold.ttf", None),
    ("g_playfairb", "src:playfair_bold.ttf", None),
    ("g_fredoka", "src:fredoka.ttf", "src:comfortaa.ttf"),
    ("g_righteous", "src:righteous.ttf", "src:montserrat_bold.ttf"),
    ("g_bebas", "src:bebas.ttf", "src:montserrat_bold.ttf"),
    ("g_outfit", "src:outfit_bold.ttf", "src:montserrat_bold.ttf"),
    ("g_courgette", "src:courgette.ttf", "font:lf_pacifico.ttf"),
    ("g_kaushan", "src:kaushan.ttf", "font:lf_pacifico.ttf"),
    ("g_yellowtail", "src:yellowtail.ttf", "font:lf_pacifico.ttf"),
    # Bổ sung font tham khảo từ LyricsFlow / ShowTheLyrics (bù dấu tiếng Việt bằng Montserrat).
    ("g_caveatbrush", "src:caveatbrush.ttf", "src:montserrat_bold.ttf"),
    ("g_damion", "src:damion.ttf", "src:montserrat_bold.ttf"),
    ("g_grandhotel", "src:grandhotel.ttf", "src:montserrat_bold.ttf"),
    ("g_marck", "src:marck.ttf", "src:montserrat_bold.ttf"),
    ("g_norican", "src:norican.ttf", "src:montserrat_bold.ttf"),
    ("g_syne", "src:syne.ttf", "src:montserrat_bold.ttf"),
    ("g_yesteryear", "src:yesteryear.ttf", "src:montserrat_bold.ttf"),
    ("g_comicrelief", "src:comic_relief.ttf", "src:montserrat_bold.ttf"),
    ("g_eaglelake", "src:eagle_lake.ttf", "src:montserrat_bold.ttf"),
    ("g_pressstart", "src:press_start.ttf", "src:montserrat_bold.ttf"),
]

REF_XH = 0.534  # chiều cao chữ thường của Montserrat: chuẩn để các phông có cỡ nhìn gần bằng nhau


def charset():
    cps = set(range(0x20, 0x7F))
    cps |= set(range(0xA0, 0x100))
    cps |= {0x102, 0x103, 0x110, 0x111, 0x128, 0x129, 0x168, 0x169, 0x1A0, 0x1A1, 0x1AF, 0x1B0}
    cps |= set(range(0x1EA0, 0x1EFA))
    cps |= set(map(ord, "‘’‚“”„–—…•·♪♫♥★☆→←↑↓°™©®€₫×÷±≈≠≤≥∞√"))
    return sorted(cps)


def resolve(spec):
    kind, name = spec.split(":", 1)
    return os.path.join(FONT_DIR if kind == "font" else SRC_DIR, name)


class Face:
    def __init__(self, path):
        self.path = path
        self.tt = TTFont(path, lazy=True)
        self.cmap = self.tt.getBestCmap()
        self.upm = self.tt["head"].unitsPerEm
        os2 = self.tt["OS/2"]
        xh = getattr(os2, "sxHeight", 0) or 0
        cap = getattr(os2, "sCapHeight", 0) or 0
        self.xh = xh / self.upm if xh else 0.5
        self.cap = cap / self.upm if cap else 0.7
        hhea = self.tt["hhea"]
        self.asc = hhea.ascent / self.upm
        self.desc = -hhea.descent / self.upm
        self.cache = {}

    def font(self, px):
        f = self.cache.get(px)
        if f is None:
            f = ImageFont.truetype(self.path, px, layout_engine=ImageFont.Layout.BASIC)
            self.cache[px] = f
        return f

    def has(self, cp):
        return cp in self.cmap

    def advance_em(self, ch):
        return self.font(1000).getlength(ch) / 1000.0


class Packer:
    def __init__(self, width):
        self.w = width
        self.x = self.y = self.rowh = 0
        self.items = []

    def add(self, img):
        w, h = img.size
        if self.x + w > self.w:
            self.x = 0
            self.y += self.rowh + 1
            self.rowh = 0
        pos = (self.x, self.y)
        self.x += w + 1
        self.rowh = max(self.rowh, h)
        self.items.append((img, pos))
        return pos

    def save(self, path):
        h = self.y + self.rowh + 1
        alpha = Image.new("L", (self.w, max(h, 2)), 0)
        for img, pos in self.items:
            alpha.paste(img.getchannel("A"), pos)
        # nén: chỉ giữ LEVELS mức độ trong, lưu dạng bảng màu (trắng + độ trong) -> PNG nhỏ
        step = 255.0 / (LEVELS - 1)
        q = alpha.point(lambda a: int(round(round(a / step) * step)))
        idx = alpha.point(lambda a: int(round(a / step)))
        pal = Image.new("P", alpha.size)
        pal.putdata(list(idx.getdata()))
        pal.putpalette([255, 255, 255] * 256)
        trans = bytes(min(255, int(round(i * step))) for i in range(LEVELS)) + bytes([255] * (256 - LEVELS))
        pal.save(path, optimize=True, transparency=trans)
        return alpha.size


def render_glyph(face, ch, em, pad, scale=1.0):
    """Trả về (ảnh L, ox, oy) hoặc None nếu chữ trống. ox, oy = lệch của góc trên-trái ảnh so với gốc bút (đường nền)."""
    px = max(1, int(round(em * scale)))
    font = face.font(px)
    x0, y0, x1, y1 = font.getbbox(ch, anchor="ls")
    if x1 <= x0 or y1 <= y0:
        return None
    w, h = x1 - x0 + 2 * pad, y1 - y0 + 2 * pad
    im = Image.new("L", (w, h), 0)
    ImageDraw.Draw(im).text((pad - x0, pad - y0), ch, font=font, fill=255, anchor="ls")
    return im, x0 - pad, y0 - pad


def bake_font(name, main_spec, fb_spec):
    main = Face(resolve(main_spec))
    fb = Face(resolve(fb_spec)) if fb_spec else None
    syms = [Face(resolve("src:montserrat_bold.ttf")), Face(resolve("src:dejavu_bold.ttf"))]  # dấu gạch, tiền tệ, mũi tên... mà phông chính không có
    mul = max(0.72, min(1.32, REF_XH / max(0.3, main.xh)))
    fb_scale = (main.xh / fb.xh) if fb else 1.0
    packs = {k: Packer(w) for k, w in ATLAS_W.items()}
    glyphs = {}
    missing = 0
    for cp in charset():
        ch = chr(cp)
        face, extra = main, 1.0
        blank = main.has(cp) and not ch.isspace() and cp not in (0xA0, 0xAD) and render_glyph(main, ch, EM_A, 1) is None
        if not main.has(cp) or blank:  # chữ không có, hoặc có trong bảng nhưng hình trống (phông đã cắt bớt)
            if fb is not None and fb.has(cp) and render_glyph(fb, ch, EM_A, 1) is not None:
                face, extra = fb, fb_scale
            elif any(f.has(cp) and render_glyph(f, ch, EM_A, 1) is not None for f in syms):
                face = next(f for f in syms if f.has(cp) and render_glyph(f, ch, EM_A, 1) is not None)
                extra = main.xh / face.xh
            else:
                missing += 1
                continue
        adv = face.advance_em(ch) * extra
        row = [int(round(adv * 1000))]
        for key, em, pad in (("a", EM_A, PAD_A), ("b", EM_B, PAD_B)):
            r = render_glyph(face, ch, em, pad, extra)
            if r is None:
                row += [0, 0, 0, 0, 0, 0]
                continue
            im, ox, oy = r
            rgba = Image.new("RGBA", im.size, (255, 255, 255, 0))
            rgba.putalpha(im)
            u, v = packs[key].add(rgba)
            row += [u, v, im.size[0], im.size[1], ox, oy]
        r = render_glyph(face, ch, EM_G, PAD_G, extra)
        if r is None:
            row += [0, 0, 0, 0, 0, 0]
        else:
            im, ox, oy = r
            blur = im.filter(ImageFilter.GaussianBlur(SIGMA_G))
            blur = blur.point(lambda a: min(255, int(a * 1.8)))
            rgba = Image.new("RGBA", blur.size, (255, 255, 255, 0))
            rgba.putalpha(blur)
            u, v = packs["g"].add(rgba)
            row += [u, v, blur.size[0], blur.size[1], ox, oy]
        glyphs[str(cp)] = row
    sizes = {}
    for key, pk in packs.items():
        sizes[key] = pk.save(os.path.join(OUT_DIR, f"{name}_{key}.png"))
    meta = {
        "mul": round(mul, 3),
        "cap": round(main.cap, 3),
        "xh": round(main.xh, 3),
        "asc": round(main.asc, 3),
        "desc": round(main.desc, 3),
        "emA": EM_A, "emB": EM_B, "emG": EM_G, "padG": PAD_G,
        "sizes": {k: list(v) for k, v in sizes.items()},
        "g": glyphs,
    }
    with open(os.path.join(OUT_DIR, f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump(meta, f, separators=(",", ":"))
    return missing, sizes


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    only = set(sys.argv[1:])
    total = 0
    for name, a, b in FONTS:
        if only and name not in only:
            continue
        miss, sizes = bake_font(name, a, b)
        sz = sum(os.path.getsize(os.path.join(OUT_DIR, f"{name}_{k}.png")) for k in "abg")
        total += sz
        print(f"{name:22s} thiếu {miss:3d} chữ  trang {sizes['a']} {sizes['b']} {sizes['g']}  {sz // 1024} KB")
    print("Tổng PNG:", total // 1024, "KB")


if __name__ == "__main__":
    main()
