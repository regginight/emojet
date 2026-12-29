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
FEATURE_TEXT = {
    "fr": ("Maintenez un emoji,", "il s’écrit en rafale !"),
    "en": ("Hold an emoji,", "it types in a burst!"),
    "de": ("Emoji gedrückt halten,", "und die Salve startet!"),
    "es": ("Mantén pulsado un emoji", "¡y sale en ráfaga!"),
    "it": ("Tieni premuta un’emoji", "e parte la raffica!"),
    "pt": ("Segure um emoji", "e ele sai em rajada!"),
    "nl": ("Houd een emoji ingedrukt", "voor een salvo!"),
}


def feature_graphic(lang: str):
    W, H = 1024, 500
    img = Image.new("RGB", (W, H), ORANGE)
    d = ImageDraw.Draw(img)
    for y in range(H):  # léger dégradé
        t = y / H
        d.line([(0, y), (W, y)], fill=(255, int(143 + 50 * t), int(0 + 40 * t)))
    d.text((60, 70), "Emojet", font=font(FONT_BOLD, 92), fill=DARK)
    d.text((64, 190), FEATURE_TEXT[lang][0], font=font(FONT_REG, 40), fill=DARK)
    d.text((64, 242), FEATURE_TEXT[lang][1], font=font(FONT_BOLD, 40), fill=DARK)
    sizes = [110, 96, 82, 68, 56]
    x = 560
    for i, sz in enumerate(sizes):
        e = emoji("😂", sz)
        img.paste(e, (x, 395 - sz // 2), e)
        x += sz - 6
    suffix = "" if lang == "fr" else f"-{lang}"
    img.save(STORE / f"feature-graphic-1024x500{suffix}.png")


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
    for y, text, face, size in ((140, title, FONT_BOLD, 64), (240, subtitle, FONT_REG, 38)):
        while d.textlength(text, font=font(face, size)) > W - 80:   # titre long : lettres plus petites
            size -= 2
        d.text((W // 2, y), text, font=font(face, size), fill=DARK, anchor="mm")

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
            ("fr_fresco", "Écrivez en GÉANT", "Mots et dessins faits d'emojis", "J'ai raté mon bus…|😂|mdr", False),
            ("fr_secret", "Message secret", "Codé en emojis, à lire entre amis", "Tu prépares quoi ?|🤫", True),
            ("fr_my_emojis_panel", "Créez vos emojis", "Visage, photo, dessin, accessoires", "Trop belle ta photo !|😍", False),
            ("fr_look_sunset", "À votre goût", "Fond, police, couleurs, touches", "On se voit ce soir ?|❤️", False),
            ("fr_look_galaxy", "13 thèmes, 13 polices", "Et votre photo en fond d'écran", "Joyeux anniversaire !!|🎉", True),
            ("fr_glide", "Glissez, c'est écrit", "Suggestions et correction, sans Internet", "C'est mon jour !|🎂|Joyeux ", False),
            ("fr_keyboard_dark", "Zéro donnée collectée", "Aucun accès Internet. Jamais.", "Bien arrivé ?|👍", True),
        ],
        "en": [
            ("emoji_burst_light", "Hold it. Burst it!", "Repeat any emoji without tapping", "Did you see the video?|😂", False),
            ("fresco", "Write it GIANT", "Words and drawings made of emojis", "I missed my bus…|😂|lol", False),
            ("secret", "Secret message", "Coded in emojis, to read among friends", "What are you up to?|🤫", True),
            ("my_emojis_panel", "Create your own", "Face, photo, drawing, accessories", "Love your picture!|😍", False),
            ("look_sunset", "Make it yours", "Wallpaper, font, colours, keys", "See you tonight?|❤️", False),
            ("look_galaxy", "13 themes, 13 fonts", "And your photo as wallpaper", "Happy birthday!!|🎉", True),
            ("glide", "Glide to type", "Suggestions and correction, offline", "It's my big day!|🎂|Happy ", False),
            ("keyboard_dark", "Zero data collected", "No Internet access. Ever.", "Home safe?|👍", True),
        ],
        "de": [
            ("de_emoji_burst_light", "Halten. Los geht’s!", "Emojis als Salve, ohne zu tippen", "Hast du das Video gesehen?|😂", False),
            ("de_fresco", "Schreib es RIESIG", "Wörter und Bilder aus Emojis", "Mein Bus ist weg…|😂|lol", False),
            ("de_secret", "Geheime Nachricht", "Aus Emojis, für Freunde lesbar", "Was hast du vor?|🤫", True),
            ("de_my_emojis_panel", "Eigene Emojis", "Gesicht, Foto, Zeichnung, Accessoires", "Tolles Foto von dir!|😍", False),
            ("de_look_sunset", "Ganz dein Stil", "Hintergrund, Schrift, Farben, Tasten", "Sehen wir uns heute?|❤️", False),
            ("de_look_galaxy", "13 Designs, 13 Schriften", "Und dein Foto als Hintergrund", "Alles Gute!!|🎉", True),
            ("de_glide", "Wischen statt tippen", "Vorschläge und Korrektur, offline", "Heute ist mein Tag!|🎂|Alles Gute zum ", False),
            ("de_keyboard_dark", "Keine Datensammlung", "Kein Internetzugriff. Niemals.", "Gut angekommen?|👍", True),
        ],
        "es": [
            ("es_emoji_burst_light", "Mantén pulsado. ¡Ya!", "Emojis en ráfaga, sin tocar mil veces", "¿Has visto el vídeo?|😂", False),
            ("es_fresco", "Escríbelo GIGANTE", "Palabras y dibujos hechos de emojis", "He perdido el bus…|😂|jaja", False),
            ("es_secret", "Mensaje secreto", "En emojis, para leer entre amigos", "¿Qué estás tramando?|🤫", True),
            ("es_my_emojis_panel", "Crea tus emojis", "Cara, foto, dibujo, accesorios", "¡Qué foto tan bonita!|😍", False),
            ("es_look_sunset", "A tu gusto", "Fondo, fuente, colores, teclas", "¿Nos vemos esta tarde?|❤️", False),
            ("es_look_galaxy", "13 temas, 13 fuentes", "Y tu foto de fondo", "¡¡Muchas felicidades!!|🎉", True),
            ("es_glide", "Desliza y se escribe", "Sugerencias y corrección, sin Internet", "¡Hoy es mi día!|🎂|Feliz ", False),
            ("es_keyboard_dark", "Cero datos recopilados", "Sin acceso a Internet. Nunca.", "¿Has llegado bien?|👍", True),
        ],
        "it": [
            ("it_emoji_burst_light", "Tieni premuto. Via!", "Emoji a raffica, senza toccare mille volte", "Hai visto il video?|😂", False),
            ("it_fresco", "Scrivilo GIGANTE", "Parole e disegni fatti di emoji", "Ho perso il bus…|😂|ahah", False),
            ("it_secret", "Messaggio segreto", "In emoji, da leggere tra amici", "Che cosa prepari?|🤫", True),
            ("it_my_emojis_panel", "Crea le tue emoji", "Viso, foto, disegno, accessori", "Che bella foto!|😍", False),
            ("it_look_sunset", "Come piace a te", "Sfondo, carattere, colori, tasti", "Ci vediamo stasera?|❤️", False),
            ("it_look_galaxy", "13 temi, 13 caratteri", "E la tua foto come sfondo", "Tantissimi auguri!!|🎉", True),
            ("it_glide", "Scorri e si scrive", "Suggerimenti e correzione, offline", "Oggi è il mio giorno!|🎂|Buon ", False),
            ("it_keyboard_dark", "Zero dati raccolti", "Nessun accesso a Internet. Mai.", "Tutto bene il viaggio?|👍", True),
        ],
        "pt": [
            ("pt_emoji_burst_light", "Segure. E lá vai!", "Emojis em rajada, sem tocar mil vezes", "Você viu o vídeo?|😂", False),
            ("pt_fresco", "Escreva GIGANTE", "Palavras e desenhos feitos de emojis", "Perdi o ônibus…|😂|kkk", False),
            ("pt_secret", "Mensagem secreta", "Em emojis, para ler entre amigos", "O que você está tramando?|🤫", True),
            ("pt_my_emojis_panel", "Crie seus emojis", "Rosto, foto, desenho, acessórios", "Que foto linda!|😍", False),
            ("pt_look_sunset", "Com a sua cara", "Fundo, fonte, cores, teclas", "Vamos nos ver hoje?|❤️", False),
            ("pt_look_galaxy", "13 temas, 13 fontes", "E sua foto como fundo", "Parabéns!!|🎉", True),
            ("pt_glide", "Deslize e está escrito", "Sugestões e correção, sem Internet", "Hoje é o meu dia!|🎂|Feliz ", False),
            ("pt_keyboard_dark", "Zero dados coletados", "Sem acesso à Internet. Nunca.", "Chegou bem?|👍", True),
        ],
        "nl": [
            ("nl_emoji_burst_light", "Vasthouden. En gaan!", "Emoji's als salvo, zonder tikken", "Heb je de video gezien?|😂", False),
            ("nl_fresco", "Schrijf het REUSACHTIG", "Woorden en tekeningen van emoji's", "Bus gemist…|😂|lol", False),
            ("nl_secret", "Geheim bericht", "Van emoji's, leesbaar voor vrienden", "Wat ben je van plan?|🤫", True),
            ("nl_my_emojis_panel", "Maak eigen emoji's", "Gezicht, foto, tekening, accessoires", "Wat een mooie foto!|😍", False),
            ("nl_look_sunset", "Helemaal jouw stijl", "Achtergrond, letters, kleuren, toetsen", "Zie ik je vanavond?|❤️", False),
            ("nl_look_galaxy", "13 thema's, 13 letters", "En je foto als achtergrond", "Gefeliciteerd!!|🎉", True),
            ("nl_glide", "Schuif en het staat er", "Suggesties en correctie, offline", "Vandaag is mijn dag!|🎂|Fijne ", False),
            ("nl_keyboard_dark", "Nul gegevens verzameld", "Geen internettoegang. Nooit.", "Goed aangekomen?|👍", True),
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
    for language in FEATURE_TEXT:
        feature_graphic(language)
    screenshots()
    print("Visuels générés dans", STORE)
