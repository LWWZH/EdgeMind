"""Generate docs/assets/img/og-image.png (1200x630) and
docs/readme/social-preview.png (1280x640) from the studio screenshots.

Inputs (relative to repo root):
  docs/assets/img/{text,audio,visual}-studio.webp
  docs/assets/img/logo-reversed.png
Run:  python docs/readme/make-social-cards.py   (requires Pillow)
"""
import os
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
BG = (14, 21, 22)
TEXT = (220, 228, 229)
MUTED = (159, 184, 184)
ACCENT = (76, 216, 219)
PILL_BG = (22, 34, 36)
PILL_LINE = (43, 60, 62)


def font(bold, size):
    name = "segoeuib.ttf" if bold else "segoeui.ttf"
    p = Path(os.environ.get("WINDIR", r"C:\Windows")) / "Fonts" / name
    if not p.exists():
        p = p.parent / ("arialbd.ttf" if bold else "arial.ttf")
    return ImageFont.truetype(str(p), size)


def rounded(img, rad):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, img.width, img.height], radius=rad, fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def make(W, H, path):
    img = Image.new("RGB", (W, H), BG)
    s = W / 1200.0

    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse(
        [W * 0.55, H * 0.35, W * 1.25, H * 1.5], fill=(0, 105, 109, 55))
    img = Image.alpha_composite(img.convert("RGBA"), glow).convert("RGB")
    d = ImageDraw.Draw(img)

    # three studio screenshots, right side, slight overlap
    shots = ["text-studio.webp", "audio-studio.webp", "visual-studio.webp"]
    ph_h = int(H * 0.80)
    ph_w = int(ph_h * 720 / 1506)
    total_w = ph_w * 3 - int(ph_w * 0.35) * 2
    x0 = W - total_w - int(28 * s)
    y0 = (H - ph_h) // 2
    for i, name in enumerate(shots):
        shot = Image.open(ROOT / "docs/assets/img" / name).convert("RGB")
        shot = rounded(shot.resize((ph_w, ph_h), Image.LANCZOS), int(26 * s))
        x = x0 + i * (ph_w - int(ph_w * 0.35))
        plate = Image.new("RGBA", (ph_w + 4, ph_h + 4), (0, 0, 0, 0))
        ImageDraw.Draw(plate).rounded_rectangle(
            [0, 0, ph_w + 3, ph_h + 3], radius=int(28 * s),
            outline=PILL_LINE + (255,), width=max(2, int(3 * s)))
        img.paste(plate, (x - 2, y0 - 2), plate)
        img.paste(shot, (x, y0), shot)
    d = ImageDraw.Draw(img)

    # left text block
    lx = int(56 * s)
    logo = Image.open(ROOT / "docs/assets/img/logo-reversed.png").convert("RGBA")
    ls = int(78 * s)
    logo = logo.resize((ls, ls), Image.LANCZOS)
    img.paste(logo, (lx, int(52 * s)), logo)
    d.text((lx + ls + int(18 * s), int(52 * s) + int(8 * s)), "EdgeMind",
           font=font(True, int(52 * s)), fill=TEXT)

    ly = int(185 * s)
    d.text((lx, ly), "Your AI,", font=font(True, int(56 * s)), fill=TEXT)
    d.text((lx, ly + int(66 * s)), "entirely on", font=font(True, int(56 * s)), fill=TEXT)
    d.text((lx, ly + int(132 * s)), "your phone.", font=font(True, int(56 * s)), fill=ACCENT)

    sy = ly + int(224 * s)
    d.text((lx, sy), "Chat · transcribe · speak",
           font=font(False, int(26 * s)), fill=MUTED)
    d.text((lx, sy + int(36 * s)), "Create images — offline.",
           font=font(False, int(26 * s)), fill=MUTED)

    py = sy + int(104 * s)
    px = lx
    for lab in ["100% on-device", "Android · arm64", "MIT"]:
        f = font(True, int(22 * s))
        pw = int(d.textlength(lab, font=f) + 36 * s)
        ph = int(42 * s)
        d.rounded_rectangle([px, py, px + pw, py + ph], radius=ph // 2,
                            fill=PILL_BG, outline=PILL_LINE, width=2)
        d.text((px + int(18 * s), py + int(8 * s)), lab, font=f, fill=TEXT)
        px += pw + int(14 * s)

    img.save(path, optimize=True)
    print(path, img.size)


if __name__ == "__main__":
    make(1200, 630, ROOT / "docs/assets/img/og-image.png")
    make(1280, 640, ROOT / "docs/readme/social-preview.png")
