#!/usr/bin/env python3
"""
Génère tous les visuels du Play Store et les icônes « legacy » (Android 7.x).

Prérequis :
    pip install pillow
    ./gradlew testDebugUnitTest --tests '*ScreenshotTest*'   # produit app/build/screenshots/*.png
    Police couleur Noto Color Emoji (Linux : paquet fonts-noto-color-emoji)

Usage (depuis la racine du projet) :
    python3 scripts/generate_store_assets.py

Sorties :
    store/icon-512.png                     icône haute résolution (Play Console)
    store/feature-graphic-1024x500.png     bannière (Play Console)
    store/screenshots/fr/*.png             captures téléphone 1080x1920 (FR)
    store/screenshots/en/*.png             captures téléphone 1080x1920 (EN)
    app/src/main/res/mipmap-*/ic_launcher(_round).png   icônes Android 7.0 / 7.1
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "app" / "build" / "screenshots"
STORE = ROOT / "store"

ORANGE = (255, 143, 0)
AMBER = (255, 200, 61)
DARK = (31, 31, 31)
BROWN = (93, 64, 55)
WHITE = (255, 255, 255)

FONT_BOLD = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
]
FONT_REG = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
]
EMOJI_FONT = "/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf"


def font(candidates, size):
    for c in candidates:
        if Path(c).exists():
            return ImageFont.truetype(c, size)
    return ImageFont.load_default()


def emoji(ch: str, size: int) -> Image.Image:
    """Rend un emoji couleur (Noto n'existe qu'en 109 px : on rend puis on redimensionne)."""
    f = ImageFont.truetype(EMOJI_FONT, 109)
    img = Image.new("RGBA", (160, 160), (0, 0, 0, 0))
    ImageDraw.Draw(img).text((80, 80), ch, font=f, embedded_color=True, anchor="mm")
    img = img.crop(img.getbbox())
    return img.resize((size, size), Image.LANCZOS)


# ---------------------------------------------------------------------------
# Icône : même dessin que res/drawable/ic_launcher_foreground.xml (grille 108)
# ---------------------------------------------------------------------------
def draw_icon(size: int, round_shape: bool = False, full_bleed: bool = False) -> Image.Image:
    s = 4  # sur-échantillonnage pour l'anticrénelage
    W = size * s
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if full_bleed:
        d.rectangle([0, 0, W, W], fill=ORANGE)
    elif round_shape:
        d.ellipse([0, 0, W - 1, W - 1], fill=ORANGE)
    else:
        d.rounded_rectangle([0, 0, W - 1, W - 1], radius=W * 0.18, fill=ORANGE)
    # Le dessin adaptatif (zone utile 72/108) est agrandi pour remplir l'icône.
    scale, off = W / 72.0, -18.0

    def p(v):
        return (v + off) * scale

    def layer(draw_fn):
        """Dessine sur un calque séparé puis le compose (vraie transparence)."""
        nonlocal img
        over = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        draw_fn(ImageDraw.Draw(over))
        img = Image.alpha_composite(img, over)

    layer(lambda o: o.rounded_rectangle([p(26), p(37), p(82), p(79)], radius=8 * scale, fill=(0, 0, 0, 51)))
    layer(lambda o: o.rounded_rectangle([p(26), p(34), p(82), p(76)], radius=8 * scale, fill=WHITE))
    layer(lambda o: o.ellipse([p(59), p(44), p(81), p(66)], fill=AMBER + (85,)))
    layer(lambda o: o.ellipse([p(52), p(44), p(74), p(66)], fill=AMBER + (153,)))

    def face(o):
        o.ellipse([p(38), p(43), p(62), p(67)], fill=AMBER, outline=(224, 160, 0), width=int(scale))
        o.ellipse([p(43.7), p(49.7), p(47.3), p(53.3)], fill=BROWN)
        o.ellipse([p(52.7), p(49.7), p(56.3), p(53.3)], fill=BROWN)
        o.chord([p(43.5), p(50.5), p(56.5), p(63.5)], start=0, end=180, fill=BROWN)

    layer(face)
    return img.resize((size, size), Image.LANCZOS)


def legacy_mipmaps():
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for name, px in densities.items():
        out = ROOT / "app" / "src" / "main" / "res" / f"mipmap-{name}"
        out.mkdir(parents=True, exist_ok=True)
        draw_icon(px).save(out / "ic_launcher.png")
        draw_icon(px, round_shape=True).save(out / "ic_launcher_round.png")


def play_icon():
    # Google Play applique lui-même l'arrondi : l'icône doit être pleine (sans transparence).
    draw_icon(512, full_bleed=True).convert("RGB").save(STORE / "icon-512.png")


# ---------------------------------------------------------------------------
# Bannière 1024 x 500
# ---------------------------------------------------------------------------
def feature_graphic():
    W, H = 1024, 500
    img = Image.new("RGB", (W, H), ORANGE)
    d = ImageDraw.Draw(img)
    for y in range(H):  # léger dégradé
        t = y / H
        d.line([(0, y), (W, y)], fill=(255, int(143 + 50 * t), int(0 + 40 * t)))
    d.text((60, 70), "Emojet", font=font(FONT_BOLD, 92), fill=DARK)
    d.text((64, 190), "Maintenez un emoji,", font=font(FONT_REG, 40), fill=DARK)
    d.text((64, 242), "il s’écrit en rafale !", font=font(FONT_BOLD, 40), fill=DARK)
    sizes = [110, 96, 82, 68, 56]
    x = 560
    for i, sz in enumerate(sizes):
        e = emoji("😂", sz)
        img.paste(e, (x, 395 - sz // 2), e)
        x += sz - 6
    img.save(STORE / "feature-graphic-1024x500.png")


# ---------------------------------------------------------------------------
# Captures téléphone 1080 x 1920 : titre + fausse conversation + vrai clavier
# ---------------------------------------------------------------------------
def phone_screenshot(keyboard_png: Path, title: str, subtitle: str, bubble: str, out: Path, dark: bool):
    W, H = 1080, 1920
    bg = (27, 28, 30) if dark else (245, 245, 247)
    fg = (241, 243, 244) if dark else DARK
    img = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(img)

    # Bandeau titre
    d.rectangle([0, 0, W, 360], fill=ORANGE)
    d.text((W // 2, 140), title, font=font(FONT_BOLD, 64), fill=DARK, anchor="mm")
    d.text((W // 2, 240), subtitle, font=font(FONT_REG, 38), fill=DARK, anchor="mm")

    # Clavier réel (rendu par ScreenshotTest), redimensionné à la largeur
    kb = Image.open(keyboard_png).convert("RGB")
    kb = kb.resize((W, int(kb.height * W / kb.width)), Image.LANCZOS)
    img.paste(kb, (0, H - kb.height))

    # Bulles de discussion
    top = 420
    bubble_bg = (58, 59, 63) if dark else WHITE
    d.rounded_rectangle([60, top, 700, top + 120], radius=40, fill=bubble_bg)
    d.text((100, top + 60), bubble.split("|")[0], font=font(FONT_REG, 40), fill=fg, anchor="lm")

    # Message envoyé : une rangée d'emojis répétés
    y2 = top + 170
    row_w = 8 * 78 + 60
    d.rounded_rectangle([W - 60 - row_w, y2, W - 60, y2 + 130], radius=40, fill=ORANGE)
    e = emoji(bubble.split("|")[1], 70)
    for i in range(8):
        img.paste(e, (W - 60 - row_w + 30 + i * 78, y2 + 30), e)

    # Champ de saisie juste au-dessus du clavier
    fy = H - kb.height - 140
    d.rounded_rectangle([40, fy, W - 40, fy + 110], radius=55, fill=bubble_bg, outline=(200, 200, 200))
    typed = bubble.split("|")[2:]
    if typed:   # texte en cours de frappe, celui qu'affiche la capture du clavier
        d.text((85, fy + 55), typed[0] + "|", font=font(FONT_REG, 40), fill=fg, anchor="lm")
    else:
        e2 = emoji(bubble.split("|")[1], 54)
        for i in range(5):
            img.paste(e2, (80 + i * 60, fy + 28), e2)
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)


def screenshots():
    sets = {
        "fr": [
            ("fr_emoji_burst_light", "Maintenez. Ça part !", "Un emoji en rafale, sans tapoter", "Tu as vu la vidéo ?|😂", False),
            ("fr_my_emojis_panel", "Créez vos emojis", "Visage, photo, dessin, accessoires", "Trop belle ta photo !|😍", False),
            ("fr_look_sunset", "À votre goût", "Fond, police, couleurs, touches", "On se voit ce soir ?|❤️", False),
            ("fr_look_galaxy", "13 thèmes, 13 polices", "Et votre photo en fond d'écran", "Joyeux anniversaire !!|🎉", True),
            ("fr_text_styles", "Écrivez avec style", "Gras, italique, script, bulles…", "Bon courage pour demain|💪", False),
            ("fr_suggestions", "Vos mots, plus vite", "Suggestions en français, sans Internet", "C'est mon jour !|🎂|Joyeux anniv", False),
            ("fr_skin_tone_per_emoji", "Une teinte par emoji", "Glissez vers le haut sur l'emoji", "Bravo pour ton match !|👍🏾", False),
            ("fr_keyboard_dark", "Zéro donnée collectée", "Aucun accès Internet. Jamais.", "Bien arrivé ?|👍", True),
        ],
        "en": [
            ("emoji_burst_light", "Hold it. Burst it!", "Repeat any emoji without tapping", "Did you see the video?|😂", False),
            ("my_emojis_panel", "Create your own", "Face, photo, drawing, accessories", "Love your picture!|😍", False),
            ("look_sunset", "Make it yours", "Wallpaper, font, colours, keys", "See you tonight?|❤️", False),
            ("look_galaxy", "13 themes, 13 fonts", "And your photo as wallpaper", "Happy birthday!!|🎉", True),
            ("text_styles", "Write with style", "Bold, italic, script, bubbles…", "Good luck tomorrow|💪", False),
            ("suggestions", "Type faster", "Word suggestions, no Internet needed", "It's my big day!|🎂|Happy birth", False),
            ("skin_tone_per_emoji", "A tone for each emoji", "Swipe up on the emoji", "Great game today!|👍🏾", False),
            ("keyboard_dark", "Zero data collected", "No Internet access. Ever.", "Home safe?|👍", True),
        ],
    }
    for lang, items in sets.items():
        for old in (STORE / "screenshots" / lang).glob("*.png"):
            old.unlink()   # noms et ordre changent d'une version à l'autre
        for i, (src, title, sub, bubble, dark) in enumerate(items, 1):
            png = SHOTS / f"{src}.png"
            if not png.exists():
                print(f"!! {png} manquant : lancez d'abord ScreenshotTest")
                continue
            phone_screenshot(png, title, sub, bubble, STORE / "screenshots" / lang / f"{i:02d}_{src}.png", dark)


if __name__ == "__main__":
    STORE.mkdir(exist_ok=True)
    legacy_mipmaps()
    play_icon()
    feature_graphic()
    screenshots()
    print("Visuels générés dans", STORE)
