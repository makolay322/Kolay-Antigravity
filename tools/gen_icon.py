#!/usr/bin/env python3
"""Generate legacy 192x192 PNG launcher icon from the official Google Antigravity path in 3-theme Takimyildiz/Sicak palette."""
import math
import os
import struct
import zlib

SIZE = 192

# Exact official Google Antigravity path (viewBox 0 0 180 180), split into 6 cubic Bezier segments:
P0 = (144.248, 149.062)
BEZIERS = [
    ((144.248, 149.062), (151.748, 154.688), (162.998, 150.938), (152.685, 140.625)),
    ((152.685, 140.625), (121.748, 110.625), (128.310,  28.125), ( 89.8727, 28.125)),
    (( 89.8727, 28.125), ( 51.4352, 28.125), ( 57.9977,110.625), ( 27.0602,140.625)),
    (( 27.0602,140.625), ( 15.8102,151.875), ( 27.9977,154.688), ( 35.4977,149.062)),
    (( 35.4977,149.062), ( 64.5602,129.375), ( 62.6852, 94.6875), ( 89.8727, 94.6875)),
    (( 89.8727, 94.6875), (117.060, 94.6875), (115.185,129.375), (144.248,149.062)),
]

# Crisp constellation stars (cx, cy, radius, alpha) matching ic_launcher_bg.xml
STARS = [
    (46.0, 52.0, 1.35, 0.80),
    (146.0, 54.0, 1.50, 0.95),
    (38.0, 94.0, 1.15, 0.60),
    (152.0, 98.0, 1.25, 0.75),
]


def sample_polygon(steps_per_curve=64):
    pts = []
    for p0, p1, p2, p3 in BEZIERS:
        for i in range(steps_per_curve):
            t = i / steps_per_curve
            mt = 1.0 - t
            x = mt**3 * p0[0] + 3 * mt**2 * t * p1[0] + 3 * mt * t**2 * p2[0] + t**3 * p3[0]
            y = mt**3 * p0[1] + 3 * mt**2 * t * p1[1] + 3 * mt * t**2 * p2[1] + t**3 * p3[1]
            # Transform 180x180 SVG coordinates into 192x192 icon with comfortable padding
            pts.append((18.0 + x * (156.0 / 180.0), 18.0 + y * (156.0 / 180.0)))
    return pts


def point_in_poly(x, y, poly):
    inside = False
    n = len(poly)
    for i in range(n):
        x1, y1 = poly[i]
        x2, y2 = poly[(i + 1) % n]
        if ((y1 > y) != (y2 > y)) and (x < (x2 - x1) * (y - y1) / (y2 - y1 + 1e-12) + x1):
            inside = not inside
    return inside


def dist_to_segments(x, y, poly):
    best = 1e9
    n = len(poly)
    for i in range(n):
        ax, ay = poly[i]
        bx, by = poly[(i + 1) % n]
        vx, vy = bx - ax, by - ay
        len2 = vx * vx + vy * vy
        t = 0.0 if len2 == 0 else max(0.0, min(1.0, ((x - ax) * vx + (y - ay) * vy) / len2))
        px, py = ax + t * vx, ay + t * vy
        d2 = (x - px) ** 2 + (y - py) ** 2
        if d2 < best:
            best = d2
    return math.sqrt(best)


def lerp(a, b, t):
    return a + (b - a) * t


def blend_over(base, fg, alpha):
    if alpha <= 0.0:
        return base
    if alpha >= 1.0:
        return fg
    return (
        lerp(base[0], fg[0], alpha),
        lerp(base[1], fg[1], alpha),
        lerp(base[2], fg[2], alpha),
    )


def sky_color(y):
    # Takimyildiz deep sky vertical gradient: #16132B -> #100E1A -> #0B0A14
    t = max(0.0, min(1.0, y / SIZE))
    if t < 0.5:
        u = t * 2.0
        return (lerp(22.0, 16.0, u), lerp(19.0, 14.0, u), lerp(43.0, 26.0, u))
    u = (t - 0.5) * 2.0
    return (lerp(16.0, 11.0, u), lerp(14.0, 10.0, u), lerp(26.0, 20.0, u))


def neon_color(x, y):
    # Stroke-free 3-theme gradient: #7FD1FF -> #B6A4FF -> #E58B6C
    t = max(0.0, min(1.0, ((x - 36.0) * 0.72 + (y - 40.0) * 0.68) / 150.0))
    if t < 0.5:
        u = t * 2.0
        return (lerp(127.0, 182.0, u), lerp(209.0, 164.0, u), lerp(255.0, 255.0, u))
    u = (t - 0.5) * 2.0
    return (lerp(182.0, 229.0, u), lerp(164.0, 139.0, u), lerp(255.0, 108.0, u))


def rounded_rect_sdf(x, y, margin=8.0, radius=38.0):
    cx = SIZE / 2.0
    half = cx - margin - radius
    dx = abs(x - cx) - half
    dy = abs(y - cx) - half
    return math.hypot(max(dx, 0.0), max(dy, 0.0)) + min(max(dx, dy), 0.0) - radius


def encode_png(w, h, rgba):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    raw = bytearray()
    stride = w * 4
    for y in range(h):
        raw.append(0)
        raw.extend(rgba[y * stride : (y + 1) * stride])
    idat = zlib.compress(bytes(raw), 9)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


def main():
    poly = sample_polygon()
    xs = [p[0] for p in poly]
    ys = [p[1] for p in poly]
    min_x, max_x = int(min(xs) - 4), int(max(xs) + 4)
    min_y, max_y = int(min(ys) - 4), int(max(ys) + 4)

    out = bytearray(SIZE * SIZE * 4)

    for py in range(SIZE):
        y = py + 0.5
        base_sky = sky_color(y)
        for px in range(SIZE):
            x = px + 0.5
            rd = rounded_rect_sdf(x, y)
            bg_alpha = max(0.0, min(1.0, 0.5 - rd))
            if bg_alpha <= 0.0:
                continue

            # Soft radial ambient glow (#2EB6A4FF)
            r_dist = math.hypot(x - 96.0, y - 89.0) / 82.0
            amb = max(0.0, 1.0 - r_dist) ** 1.8
            col = blend_over(base_sky, (182.0, 164.0, 255.0), amb * 0.18)

            # Tiny crisp #ECE9FF stars
            for sx, sy, sr, sa in STARS:
                sd_star = math.hypot(x - sx, y - sy) - sr
                if sd_star < 0.7:
                    star_a = max(0.0, min(1.0, 0.6 - sd_star)) * sa
                    col = blend_over(col, (236.0, 233.0, 255.0), star_a)

            if min_x <= px <= max_x and min_y <= py <= max_y:
                inside = point_in_poly(x, y, poly)
                d = dist_to_segments(x, y, poly)
                sd = -d if inside else d
                if sd < 0.7:
                    fill_alpha = max(0.0, min(1.0, 0.7 - sd))
                    col = blend_over(col, neon_color(x, y), fill_alpha)

            idx = (py * SIZE + px) * 4
            out[idx] = max(0, min(255, int(round(col[0]))))
            out[idx + 1] = max(0, min(255, int(round(col[1]))))
            out[idx + 2] = max(0, min(255, int(round(col[2]))))
            out[idx + 3] = max(0, min(255, int(round(bg_alpha * 255.0))))

    out_path = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "drawable", "ic_launcher.png")
    with open(out_path, "wb") as f:
        f.write(encode_png(SIZE, SIZE, bytes(out)))
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes)")


if __name__ == "__main__":
    main()
