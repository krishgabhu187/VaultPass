#!/usr/bin/env python3
"""Pure-Python 4x (2x2)-supersampled flagship logo generator for VaultPass.
Dual-facet 3D Sapphire & Cyan Hex-Shield with obsidian vault core, titanium bevel & glowing keyhole."""
import math
import os
import struct
import zlib

OUT_RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "res")
DENSITIES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}

def clamp01(t):
    return 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)

def lerpf(a, b, t):
    t = clamp01(t)
    return a + (b - a) * t

def blend(bg, fg, alpha):
    a = clamp01(alpha)
    return (
        bg[0] + (fg[0] - bg[0]) * a,
        bg[1] + (fg[1] - bg[1]) * a,
        bg[2] + (fg[2] - bg[2]) * a,
    )

def sd_polygon(px, py, pts):
    """Exact signed distance to a closed 2D polygon (negative = inside)."""
    n = len(pts)
    d = float("inf")
    s = 1.0
    for i in range(n):
        ax, ay = pts[i]
        bx, by = pts[(i + 1) % n]
        ex, ey = bx - ax, by - ay
        wx, wy = px - ax, py - ay
        proj = clamp01((wx * ex + wy * ey) / (ex * ex + ey * ey + 1e-12))
        dx, dy = wx - ex * proj, wy - ey * proj
        d = min(d, dx * dx + dy * dy)
        c1 = py >= ay
        c2 = py < by
        c3 = ex * wy > ey * wx
        if (c1 and c2 and c3) or (not c1 and not c2 and not c3):
            s = -s
    return s * math.sqrt(d)

def sd_rounded_box(px, py, bx, by, r):
    qx = abs(px) - bx + r
    qy = abs(py) - by + r
    return math.hypot(max(qx, 0.0), max(qy, 0.0)) + min(max(qx, qy), 0.0) - r

# Architectural faceted Hex-Shield coordinates (normalized [-1, 1])
OUTER_SHIELD = [
    (0.0, -0.60),
    (0.50, -0.43),
    (0.50, -0.02),
    (0.41, 0.25),
    (0.24, 0.46),
    (0.0, 0.62),
    (-0.24, 0.46),
    (-0.41, 0.25),
    (-0.50, -0.02),
    (-0.50, -0.43),
]

INNER_SHIELD = [(x * 0.72, y * 0.72 + 0.01) for (x, y) in OUTER_SHIELD]

def sd_keyhole(px, py):
    # Sleek upper ring/head + tapered architectural stem
    d_head = math.hypot(px, py + 0.065) - 0.125
    stem = [
        (-0.048, 0.01),
        (0.048, 0.01),
        (0.088, 0.255),
        (-0.088, 0.255),
    ]
    d_stem = sd_polygon(px, py, stem)
    return min(d_head, d_stem)

def sample_pixel(nx, ny, rounded):
    if rounded:
        d_mask = math.hypot(nx, ny) - 0.96
    else:
        d_mask = sd_rounded_box(nx, ny, 0.94, 0.94, 0.42)

    if d_mask > 0.02:
        return (0, 0, 0, 0)

    # Anti-aliased outer shape alpha
    outer_a = clamp01(0.5 - d_mask / 0.018)

    # 1. Deep Titanium Obsidian diagonal gradient backdrop
    t_diag = clamp01((nx + ny + 2.0) / 4.0)
    bg = (
        lerpf(12, 7, t_diag),
        lerpf(18, 9, t_diag),
        lerpf(34, 17, t_diag),
    )

    # Top-right atmospheric sapphire nebula glow
    d_top_r = math.hypot(nx - 0.42, ny + 0.50)
    bg = blend(bg, (56, 189, 248), math.exp(-d_top_r * d_top_r * 2.4) * 0.24)

    # Bottom-left indigo depth glow
    d_bot_l = math.hypot(nx + 0.45, ny - 0.55)
    bg = blend(bg, (79, 70, 229), math.exp(-d_bot_l * d_bot_l * 2.6) * 0.18)

    # Delicate circular ambient halo directly behind shield
    d_center = math.hypot(nx, ny + 0.02)
    bg = blend(bg, (59, 130, 246), math.exp(-d_center * d_center * 3.1) * 0.30)

    # Subtle machined titanium bezel hairline border along icon edge
    border_band = math.exp(-((d_mask + 0.018) / 0.012) ** 2)
    bezel_t = clamp01(0.5 - ny * 0.5)
    bezel_col = (lerpf(148, 56, 1.0 - bezel_t), lerpf(163, 189, bezel_t), lerpf(210, 248, bezel_t))
    bg = blend(bg, bezel_col, border_band * 0.38)

    col = bg

    # 2. Soft drop shadow below shield
    d_shadow = sd_polygon(nx, ny - 0.055, OUTER_SHIELD)
    if d_shadow < 0.22:
        sh_a = clamp01((0.18 - d_shadow) / 0.26) * 0.55
        col = blend(col, (0, 2, 8), sh_a)

    # 3. Outer Dual-Facet 3D Shield
    d_outer = sd_polygon(nx, ny, OUTER_SHIELD)
    shield_a = clamp01(0.5 - d_outer / 0.014)
    if shield_a > 0.0:
        gt = clamp01((ny + 0.60) / 1.22)
        if nx < 0.0:
            # Left lit facet: Ice Sky -> Electric Sapphire
            sc = (
                lerpf(125, 37, gt),
                lerpf(211, 99, gt),
                lerpf(252, 235, gt),
            )
        else:
            # Right sculptural facet: Vivid Sapphire -> Deep Indigo Blue
            sc = (
                lerpf(59, 29, gt),
                lerpf(130, 78, gt),
                lerpf(246, 216, gt),
            )
        # Subtle crisp center ridge highlight along x=0
        ridge = math.exp(-(nx / 0.014) ** 2) * (1.0 - gt * 0.45)
        sc = blend(sc, (224, 242, 254), ridge * 0.42)
        # Glossy top-edge bevel highlight
        if d_outer > -0.045 and ny < -0.10:
            rim = clamp01((d_outer + 0.045) / 0.045) * clamp01((-ny - 0.10) / 0.45)
            sc = blend(sc, (230, 246, 255), rim * 0.65)
        col = blend(col, sc, shield_a)

    # 4. Inner Machined Obsidian Vault Core
    d_inner = sd_polygon(nx, ny, INNER_SHIELD)
    inner_a = clamp01(0.5 - d_inner / 0.012)
    if inner_a > 0.0:
        it = clamp01((ny + 0.44) / 0.90)
        ic = (
            lerpf(17, 8, it),
            lerpf(25, 11, it),
            lerpf(46, 20, it),
        )
        # Faint diagonal glass sheen across inner left vault chamber
        sheen = clamp01(1.0 - abs((nx + ny * 0.72) + 0.18) / 0.24)
        ic = blend(ic, (56, 189, 248), sheen * 0.09)
        # Subtle inner rim line
        if d_inner > -0.022:
            ic = blend(ic, (96, 165, 250), clamp01((d_inner + 0.022) / 0.022) * 0.35)
        col = blend(col, ic, inner_a)

        # 5. Luminous Cyan Glow behind Keyhole (smooth zero-edge falloff)
        d_key = sd_keyhole(nx, ny)
        if d_key < 0.30:
            dk = max(0.0, d_key)
            fade = clamp01(1.0 - dk / 0.30)
            glow_k = math.exp(-dk * dk * 42.0) * fade * fade * 0.44
            col = blend(col, (56, 189, 248), glow_k)

        # Crisp luminous Keyhole core
        key_a = clamp01(0.5 - d_key / 0.012)
        if key_a > 0.0:
            kt = clamp01((ny + 0.19) / 0.44)
            kc = (
                lerpf(224, 37, kt),
                lerpf(242, 130, kt),
                lerpf(254, 246, kt),
            )
            # Right subtle facet on keyhole for 3D cohesion
            if nx > 0.0:
                kc = blend(kc, (29, 78, 216), 0.22)
            col = blend(col, kc, key_a)

    return (
        int(round(max(0.0, min(255.0, col[0])))),
        int(round(max(0.0, min(255.0, col[1])))),
        int(round(max(0.0, min(255.0, col[2])))),
        int(round(outer_a * 255.0)),
    )

def render_icon(size, rounded=False):
    raw = bytearray()
    # 2x2 stratified supersampling (fast & silky smooth with SDF AA)
    subs = [(-0.25, -0.25), (0.25, -0.25), (-0.25, 0.25), (0.25, 0.25)]
    n = len(subs)
    for y in range(size):
        raw.append(0)
        for x in range(size):
            tr = tg = tb = ta = 0
            for ox, oy in subs:
                nx = ((x + 0.5 + ox) / size) * 2.0 - 1.0
                ny = ((y + 0.5 + oy) / size) * 2.0 - 1.0
                c = sample_pixel(nx, ny, rounded)
                tr += c[0] * c[3]
                tg += c[1] * c[3]
                tb += c[2] * c[3]
                ta += c[3]
            if ta == 0:
                raw.extend((0, 0, 0, 0))
            else:
                raw.extend((tr // ta, tg // ta, tb // ta, ta // n))
    return encode_png(size, size, bytes(raw))

def chunk(ctype, data):
    return struct.pack(">I", len(data)) + ctype + data + struct.pack(">I", zlib.crc32(ctype + data) & 0xFFFFFFFF)

def encode_png(w, h, raw_rows):
    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    idat = zlib.compress(raw_rows, 9)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")

def main():
    for folder, size in DENSITIES.items():
        d = os.path.join(OUT_RES, folder)
        os.makedirs(d, exist_ok=True)
        for name, rnd in (("ic_launcher.png", False), ("ic_launcher_round.png", True)):
            with open(os.path.join(d, name), "wb") as f:
                f.write(render_icon(size, rounded=rnd))
        print(f"Generated {folder} ({size}x{size})")

if __name__ == "__main__":
    main()
