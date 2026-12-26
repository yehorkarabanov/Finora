# /// script
# requires-python = ">=3.11"
# dependencies = ["opencv-python-headless", "numpy", "pillow", "scipy"]
# ///
"""Draws Nora's closed eyelids, so that she can blink.

    uv run scripts/nora/eyes.py                       all drawings
    uv run scripts/nora/eyes.py shy_hello shy_explain only these
    uv run scripts/nora/eyes.py look.png shy_explain  also a picture to check: open and closed, three times as large

For each drawing it finds both eyes, paints skin over them with the blush and shading around, draws a closed lash line and
writes app/src/main/res/drawable-nodpi/nora_<personality>_<pose>_eyes.webp: 264 x 116 pixels, laid over the drawing with the
top left corner at (410, 290), transparent wherever nothing changes.

A new drawing needs a line in SETTINGS only if the check picture shows something to put right: the mood comes from the
personality, the place of the lashes from the open eye. If her eyes are closed already, add it to CLOSED. See docs/nora.md.
"""
import sys
from dataclasses import dataclass
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw
from scipy.sparse import coo_matrix
from scipy.sparse.linalg import spsolve

DRAWINGS = Path(__file__).resolve().parents[2] / "app/src/main/res/drawable-nodpi"

# The patch in the frame of the drawings, and the larger part that is looked at to make it. All coordinates in this file
# are pixels of the whole drawing (1141 x 910).
PATCH = (410, 290, 674, 406)
VIEW = (400, 280, 684, 420)
SCALE = 8  # lines are drawn this much larger, then made small, for smooth edges

# How the closed line runs in each mood: how far its outer and its inner end lie above its lowest point, in the picture's left
# eye and in the right one (which is seen from the side and is narrower). Below zero it is an arc upwards, eyes shut in laughter.
MOODS = {
    "calm": ((13, 15), (13, 9)),
    "worried": ((11, 19), (11, 12)),
    "stern": ((15, 8), (17, 5)),
    "laughing": ((-11, -13), (-10, -17)),
}
MOOD_OF = {"shy": "worried", "tsundere": "stern", "playful": "stern"}  # the others are calm


@dataclass
class Eyes:
    """What the script can't guess about a drawing."""
    mood: str = ""         # one of MOODS, if not the one of her personality
    left: tuple = (0, 0)   # moves the closed line in the picture's left eye, by so much to the right and down
    right: tuple = (0, 0)  # the same in the right eye
    weight: float = 7.0    # how thick the lash line is at its thickest
    only: str = ""         # "left" or "right", when the other eye is closed already
    wipe: tuple = ()       # more to clean (tears, loose lashes), as strokes (from x, y, to x, y, radius)
    keep: tuple = ()       # what must not be touched, as strokes too
    again: tuple = ()      # lines that cross the eye and are drawn again in front of it: (thickness, points to go through)
    lens: float = 0        # glasses: the row where the right lens begins, with hair behind it


SETTINGS = {
    "classic_phone": Eyes(wipe=((511, 338, 519, 341, 2.2),)),
    "classic_receipt": Eyes(wipe=((456, 332, 461, 333, 1.6),)),
    "deredere_hello": Eyes(
        wipe=((461, 370, 477, 369, 9), (621, 361, 634, 361, 7)),
        again=((1.3, ((497, 299.4), (501, 299.6), (506, 300.3), (512, 302), (518.5, 305.6), (523, 309.5))),)),
    "playful_done": Eyes(mood="laughing", weight=9, only="right", wipe=((623, 355, 631, 359, 4),)),
    "playful_hello": Eyes(
        lens=344, keep=((428, 382, 464, 391, 6), (556, 381, 581, 372, 4.5), (585.5, 375, 587, 380, 2.5)), again=(
            (2.1, ((466.7, 395), (466.9, 387), (468.5, 379.9), (471.9, 373), (478, 364.7), (485.3, 358.9), (493, 355.5), (502, 353.6),
                   (511, 352.8), (520, 353), (526, 353.6), (530.1, 354.5), (536.1, 356.9), (541.2, 359.7), (545.5, 363), (549.1, 367.1),
                   (551.8, 371.6))),
            (1.9, ((588.2, 390), (587.9, 380), (589.3, 370.8), (593.5, 361.9), (599.5, 354.4), (607, 349.4), (615, 346.5), (624, 344.5),
                   (631, 344), (636, 344.4)))),
    ),
    "playful_show": Eyes(wipe=(
        (499, 326, 509, 327, 4), (509, 327, 518, 331, 3), (586, 337, 590, 332, 3.5), (590, 331, 604, 322, 4), (618, 309, 628, 324, 5))),
    "shy_done": Eyes(wipe=((459, 366, 471, 366, 7), (508, 360, 516, 360, 5), (622, 358, 630, 358, 6))),
    "shy_hello": Eyes(wipe=((511, 323, 512.5, 323.5, 2.2), (460, 382, 470, 382, 9), (499, 378, 511, 377, 6), (619, 376, 627, 376, 7))),
    "shy_show": Eyes(wipe=((621, 357, 632, 361, 4),)),
    "tsundere_done": Eyes(mood="worried"),
    "tsundere_hello": Eyes(wipe=((619, 316, 626, 322, 3.5),)),
}
CLOSED = {"classic_done", "deredere_done", "tsundere_show"}  # drawn with closed eyes: no patch


def disc(size):
    return cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (size, size))


def edge_of_face(rgb, left):
    """Where the outline of the hair begins in each row, on the [left] or on the right of the face. The lashes hide it in some
    rows: there it follows the curve of the others."""
    height, width = rgb.shape[:2]
    light = rgb.mean(2)
    skin = (rgb[..., 0] > 200) & (rgb[..., 0] - rgb[..., 2] > 20) & (rgb[..., 1] > 110)
    step = 1 if left else -1
    rows, x = [], []
    for y in range(52 if left else 30, 128):
        for c in range(5, 110) if left else range(width - 40, 170, -1):
            if skin[y, c] and skin[y, c + step]:
                while light[y, c] > 110:  # back over the light rim of the face
                    c -= step
                rows.append(y)
                inner = light[y, c + step]
                x.append(c + step - step * (inner - 110) / (inner - light[y, c]))
                break
    rows, x = np.array(rows), np.array(x, float)
    pick, best, every = np.random.default_rng(1), np.zeros(len(rows), bool), np.arange(30, 128)
    for _ in range(600):
        some = pick.choice(len(rows), 4, replace=False)
        if np.ptp(rows[some]) < 45:
            continue
        curve = np.polyfit(rows[some], x[some], 3)
        fits = np.abs(np.polyval(curve, rows) - x) < 1.3
        if fits.sum() > best.sum() and np.ptp(np.polyval(curve, every)) < 24:
            best = fits
    curve = np.polyval(np.polyfit(rows[best], x[best], 3), np.arange(height))
    off = np.convolve(np.pad(x[best] - curve[rows[best]], 2, "edge"), np.ones(5) / 5, "valid")
    return curve + np.interp(np.arange(height), rows[best], off)


def grown(seed, within, steps):
    for _ in range(steps):
        seed = cv2.dilate(seed, disc(3)) & within
    return seed


def find_eye(rgb, face, zone):
    """The eyeball with its lashes: everything there that is not skin and hangs together with the green."""
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    light = rgb.mean(2)
    white = ((r - b < 22) & (light > 150) & face & zone).astype(np.uint8)
    green = (g - r > 10) & (light > 40) & face & zone
    eye = (((light < 140) & face & zone) | (white > 0) | green).astype(np.uint8)
    # Thin lines (the crease of the lid, the nose) may touch the lashes: only what is thick counts, and what is close to it.
    core = cv2.morphologyEx(eye, cv2.MORPH_OPEN, disc(5))
    count, parts = cv2.connectedComponents(core)
    size = np.bincount(parts[green & (core > 0)], minlength=count)
    if size.max() < 40:
        return None
    core = (parts == size.argmax()).astype(np.uint8)
    eye = grown(core, eye, 9)
    eye |= grown(eye, white | eye, 26)
    count, parts = cv2.connectedComponents(1 - eye)
    return ((eye > 0) | (parts != parts[0, 0])).astype(np.uint8)


def fill(rgb, unknown, domain):
    """Colours for [unknown] that run on smoothly from the pixels around it, as far as [domain] goes."""
    number = -np.ones(unknown.shape, int)
    todo = unknown & domain
    number[todo] = np.arange(todo.sum())
    ys, xs = np.nonzero(todo)
    n = len(ys)
    diagonal = np.full(n, 1e-9)
    right = np.zeros((n, 3))
    rows, cols = [], []
    for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        y, x = np.clip(ys + dy, 0, unknown.shape[0] - 1), np.clip(xs + dx, 0, unknown.shape[1] - 1)
        inside = domain[y, x]
        diagonal += inside
        inner = inside & todo[y, x]
        rows.append(np.flatnonzero(inner))
        cols.append(number[y, x][inner])
        known = inside & ~todo[y, x]
        right[known] += rgb[y, x][known]
    rows, cols = np.concatenate(rows), np.concatenate(cols)
    system = coo_matrix((-np.ones(len(rows)), (rows, cols)), (n, n)).tocsr()
    system.setdiag(diagonal)
    out = rgb.copy()
    out[todo] = spsolve(system.tocsc(), right).reshape(n, 3)
    return out


def bezier(p0, p1, p2, p3, t):
    t = t[:, None]
    p0, p1, p2, p3 = (np.asarray(p, float) for p in (p0, p1, p2, p3))
    return (1 - t) ** 3 * p0 + 3 * (1 - t) ** 2 * t * p1 + 3 * (1 - t) * t ** 2 * p2 + t ** 3 * p3


def stroke(canvas, points, widths):
    """A line that is [widths] thick along the way, its thickness laid to both sides."""
    along = np.gradient(points, axis=0)
    along /= np.linalg.norm(along, axis=1, keepdims=True) + 1e-9
    across = np.stack([-along[:, 1], along[:, 0]], 1) * np.asarray(widths)[:, None] / 2
    shape = np.vstack([points + across, (points - across)[::-1]])
    shape = (shape - np.array(VIEW[:2]) + 0.5) * SCALE - 0.5
    cv2.fillPoly(canvas, [np.round(shape * 16).astype(np.int32)], 255, cv2.LINE_AA, 4)


def through(points, steps=24):
    """A smooth curve through all [points]."""
    p = np.asarray(points, float)
    p = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    t = np.linspace(0, 1, steps, endpoint=False)
    parts = [bezier(b, b + (c - a) / 6, c - (d - b) / 6, c, t) for a, b, c, d in zip(p, p[1:], p[2:], p[3:])]
    return np.vstack(parts + [p[-2:-1]])


def lash_line(canvas, outer, low, inner, weight):
    """The closed lash line, pointed at the outer corner, soon at its thickest, then thinner and thinner towards the nose."""
    side = np.sign(inner[0] - outer[0])  # 1 in the left eye, -1 in the right one
    width = inner[0] - outer[0]
    y = (8 * low[1] - outer[1] - inner[1]) / 6
    lean = (low[0] - (outer[0] + inner[0]) / 2) * 1.1
    line = lambda t: bezier(outer, (outer[0] + width * 0.28 + lean, y), (outer[0] + width * 0.74 + lean, y), inner, np.asarray(t, float))
    t = np.linspace(0, 1, 120)
    widths = weight * np.interp(t, [0, 0.05, 0.14, 0.28, 0.45, 0.7, 0.9, 1], [0.05, 0.40, 0.82, 1.0, 0.92, 0.60, 0.30, 0.12])
    widths = np.convolve(np.pad(widths, 6, "edge"), np.ones(13) / 13, "valid")
    stroke(canvas, line(t), widths)
    # The lashes leave the line outwards and bend away from the lid.
    size = 0.5 + 0.5 * min(1.0, abs(width) / 90)
    bulge = 1 if low[1] > outer[1] else -1  # an arc upwards has them on its upper side
    for at, length in ((0.16, 9.5), (0.275, 13.0), (0.38, 10.5)):
        root, before = line([at, at - 0.05])
        out = (before - root) / np.linalg.norm(before - root)
        down = np.array([-out[1], out[0]]) * -side * bulge
        root = root + down * weight * 0.12
        tip = root + (out * 0.72 + down * 0.70) * length * size
        bend = root + (out * 0.60 + down * 0.18) * length * size
        s = np.linspace(0, 1, 24)
        stroke(canvas, bezier(root, root * 0.4 + bend * 0.6, bend, tip, s), (4.0 * (1 - s) ** 0.85 + 0.3) * (0.4 + 0.6 * size))


def strokes(lines, shape):
    """A mask of [lines] with round ends: from x, y, to x, y, radius."""
    mask = np.zeros(shape, np.uint8)
    for x0, y0, x1, y1, radius in lines:
        ends = [tuple(round((v + 0.5) * 16) for v in (x - VIEW[0], y - VIEW[1])) for x, y in ((x0, y0), (x1, y1))]
        for t in np.linspace(0, 1, 25):
            at = [round(a + (b - a) * t) for a, b in zip(*ends)]
            cv2.circle(mask, at, round(radius * 16), 1, -1, cv2.LINE_8, 4)
    return mask


def closed_line(eye, light, edge, left, mood, move):
    """Where the lashes lie when the eye is closed: a little above the lower lid, for a large eye more than for a small one."""
    ys, xs = np.nonzero(eye)
    ball = np.nonzero((cv2.erode(eye, disc(3)) > 0) & (light > 170))[1]
    corner = ys[xs <= xs.min() + 2 if left else xs >= xs.max() - 2].mean()
    inner_x = ball.max() + 1 if left else ball.min() - 1
    middle = np.abs(xs - (ball.min() + ball.max()) / 2) < 12
    lid = np.percentile([ys[middle & (xs == x)].max() for x in np.unique(xs[middle])], 40)
    low_y = lid - 2 - 0.45 * max(0, lid - corner - 12)
    if mood == "laughing":
        low_y = lid - 19
    outer_up, inner_up = MOODS[mood][0 if left else 1]
    outer_y = low_y - outer_up
    outer_x = edge[round(outer_y)] + (0 if left else 9)
    low_x = outer_x + (inner_x - outer_x) * (0.46 if left else 0.52)
    points = np.array([(outer_x, outer_y), (low_x, low_y), (inner_x, low_y - inner_up)], float)
    return points + VIEW[:2] + move


def clear_outline(rgb, skin, edge, side, top, bottom, lash_y, glass):
    """The lashes reach over the outline of the hair. In the rows [top] to [bottom], where they do, the outline is drawn on from
    what is above and below, and the hair behind it gets its colour back. Changes [skin] and returns where."""
    height, width = rgb.shape[:2]
    # Positions across the outline: -5 is still the face, 0 the beginning of the line, 5 the hair.
    offsets = np.arange(-5, 7)

    def across(rows):
        rows = np.arange(*rows, dtype=np.float32).clip(0, height - 1)
        x = edge[rows.astype(int)][:, None] + offsets[None] * side
        return cv2.remap(rgb.astype(np.float32), x.astype(np.float32), np.repeat(rows[:, None], len(offsets), 1), cv2.INTER_LINEAR).mean(0)

    above = across((top - 4, top))
    below = above if glass else across((bottom + 1, bottom + 5))
    changed = np.zeros((height, width), bool)
    u = (np.arange(width)[None] - edge[:, None]) * side
    ink = above[6:8].mean(0)
    shade = (above[2].mean() - above.mean(1)) / (above[2].mean() - ink.mean())
    for y in range(top, bottom):
        t = (y - top + 0.5) / (bottom - top)
        line = above * (1 - t) + below * t
        here = (u[y] > -2.5) & (u[y] < 6)
        drawn = np.array([np.interp(u[y, here], offsets, line[:, c]) for c in range(3)]).T
        # On the side of the face only the dark of the line counts, over the skin that is there now.
        dark = np.clip(np.interp(u[y, here], offsets, shade), 0, 1)[:, None]
        inside = np.flatnonzero(u[y] < -1)
        cheek = skin[y, np.clip(np.flatnonzero(here), inside.min(), inside.max())]
        skin[y, here] = np.where(u[y, here][:, None] < 1.5, cheek * (1 - dark) + ink * dark, drawn)
        changed[y, here] = True
        if y >= lash_y and not glass:  # the light rim of the cheek begins under the lashes
            rim = (u[y] > -5) & (u[y] < 1)
            glow = np.array([np.interp(u[y, rim], offsets, below[:, c]) for c in range(3)]).T
            by = np.where(glow.mean(1) > skin[y, rim].mean(1), min(1, (y - lash_y + 1) / 5), 0)[:, None]
            skin[y, rim] = glow * by + skin[y, rim] * (1 - by)
            changed[y, rim] = True
    # Behind the outline: the lashes are much darker than the hair there. A strand further on is as dark.
    rows = np.arange(height)[:, None]
    light = rgb.mean(2)
    hair = np.median(light[(u >= 7) & (u < 15) & (rows >= top) & (rows < bottom)])
    dark = (light < 0.62 * hair) | (rgb[..., 1] < 22) & (rgb[..., 1] <= rgb[..., 0] + 9)
    lash = dark & (u >= 4) & (u < 15) & (rows >= top - 12) & (rows < bottom + 3)
    lash = cv2.dilate(grown((lash & (u < 6) & (rows >= top)).astype(np.uint8), lash.astype(np.uint8), 14), disc(3)) > 0
    lash &= u >= 5
    skin[:] = fill(skin, lash, u >= 3)
    return changed | lash


def soft(mask, by):
    return np.clip(cv2.GaussianBlur(mask.astype(float), (0, 0), by), 0, 1)


def wider(mask, size):
    return cv2.dilate(mask.astype(np.uint8), disc(size)) > 0


def new_skin(rgb, face, erase, wiped, kept):
    """The face without the eyes: its colours, and how much of them covers the drawing. The crease of the lid, the nose and the
    hatching of the blush stay."""
    light = rgb.mean(2)
    # Plain skin, blushing or not, is always this red; shadows and lines are less, and highlights are not red at all.
    tinted = (rgb[..., 0] < 238) | (rgb[..., 0] - rgb[..., 2] < 30)
    first = fill(rgb, wider(erase, 9) | wider(tinted & face, 3), face)
    plain = cv2.medianBlur(first.clip(0, 255).astype(np.uint8), 21).astype(float).mean(2)

    # Lines stay, crumbs of the lower lashes go.
    count, parts = cv2.connectedComponents(((light < plain - 16) & face & ~wider(erase, 3)).astype(np.uint8), connectivity=8)
    near, around = wider(erase, 5), wider(erase, 13)
    lines = np.zeros_like(face)
    erase = erase.copy()
    for i in range(1, count):
        part = parts == i
        if part.sum() >= 12 and (part & ~near).sum() > 0.6 * part.sum():
            lines |= part
        elif not (part & ~around).any():
            erase |= part
    # Tips of lashes in the shadow of the lid are greyer than the shadow: it shows again where they were.
    grey = (rgb[..., 0] < 236) & (rgb[..., 0] - rgb[..., 1] < 48) & face
    tips = (grown(erase.copy(), (grey | (erase > 0)).astype(np.uint8), 3) > 0) & (erase == 0)
    tips = wider(tips, 3) & (kept == 0)
    mended = fill(rgb, tips | (erase > 0), face)

    # The colour comes only from plain skin around: not from lines, shadows or highlights.
    odd = ((np.abs(light - plain) > 7) | tinted) & face
    skin = fill(rgb, wider(erase | wiped, 9) | wider(odd, 5), face)
    stay = wider(lines & ~tips & (wiped == 0), 3)
    cover = soft(wider(erase, 7), 0.9) * (1 - soft(stay, 0.6))
    # A shadow that ended at the lashes fades out instead of being cut off.
    shadow = soft(wider(tinted & (plain - light < 75) & ~stay, 3), 0.6)
    cover = np.maximum(cover, soft(wider(erase, 11), 2.5) * shadow) * face
    cover = np.maximum(cover, soft(wiped, 0.6) * face) * (1 - soft(kept, 0.6))
    under = np.clip(soft(tips, 0.6) * 1.3, 0, 1) * face * (1 - cover)
    both = np.maximum(cover + under, 1e-6)[..., None]
    skin = np.where(both > 0.004, (skin * cover[..., None] + mended * under[..., None]) / both, skin)
    return skin, cover + under, erase


def make(name):
    s = SETTINGS.get(name, Eyes())
    mood = s.mood or MOOD_OF.get(name.split("_")[0], "calm")
    drawing = Image.open(DRAWINGS / f"nora_{name}.webp").convert("RGBA")
    rgb = np.asarray(drawing.crop(VIEW)).astype(float)[..., :3]
    height, width = rgb.shape[:2]
    light = rgb.mean(2)
    edges = {"left": edge_of_face(rgb, True), "right": edge_of_face(rgb, False)}
    columns = np.arange(width)[None]
    face = (columns > edges["left"][:, None] + 0.8) & (columns < edges["right"][:, None] - 0.8)

    erase = np.zeros((height, width), np.uint8)
    lashes, again = (np.zeros((height * SCALE, width * SCALE), np.uint8) for _ in range(2))
    crossed = []  # where the lashes reach over the outline of the hair
    for side, (start, end) in {"left": (5, 140), "right": (165, 250)}.items():
        if s.only and s.only != side:
            continue
        left, edge = side == "left", edges[side]
        zone = np.zeros_like(face)
        zone[24:112, start:end] = True
        eye = find_eye(rgb, face, zone)
        if eye is None:
            sys.exit(f"{name}: no open eye found on the {side}. Closed already? Then add it to CLOSED, or use only=.")
        erase |= eye
        points = closed_line(eye, light, edge, left, mood, getattr(s, side))
        lash_line(lashes, *points, s.weight if left else s.weight * 0.86)
        ys, xs = np.nonzero(eye & (light < 60))
        rows = ys[np.abs(xs - edge[ys]) < 3]
        if len(rows):
            outer_y = points[0][1] - VIEW[1]
            glass = 0 if left or not s.lens else round(s.lens - VIEW[1] - 1)
            bottom = glass or max(rows.max() + 5, round(outer_y) + 9)
            crossed.append((edge, -1 if left else 1, rows.min() - 4, bottom, outer_y + 8, glass))
    wiped, kept = strokes(s.wipe, erase.shape), strokes(s.keep, erase.shape)
    erase &= face & (kept == 0)
    for thick, points in s.again:
        line = through(points)
        pointed = np.clip(np.linspace(0, 6, len(line)), 0.4, 1) if thick < 1.5 else 1  # a crease begins thin
        stroke(again, line, thick * pointed * np.ones(len(line)))

    skin, cover, erase = new_skin(rgb, face, erase, wiped, kept)
    for places in crossed:
        cover = np.maximum(cover, soft(clear_outline(rgb, skin, *places), 0.6))

    small = lambda canvas: cv2.resize(canvas, (width, height), interpolation=cv2.INTER_AREA).astype(float) / 255
    ink = np.median(rgb[(erase > 0) & (light < 45)], axis=0)
    lash = small(lashes)
    if s.lens:  # the hair is behind the glass
        lash *= columns < edges["right"][:, None]
    layers = [(lash, ink)]
    if s.again:
        line = small(again) * np.clip(cover * 3, 0, 1)
        layers.append((line, ink if s.lens else np.median(rgb[(line > 0.5) & (light < 170)], axis=0)))
    alpha, colour = cover, skin * cover[..., None]
    for layer, its in layers:
        colour = colour * (1 - layer[..., None]) + its * layer[..., None]
        alpha = alpha + layer - alpha * layer
    # The colour goes on under the transparent part, so that the soft edge stays clean when it is scaled.
    out = np.where(alpha[..., None] > 0.004, colour / np.maximum(alpha, 1e-6)[..., None], skin)
    x, y = PATCH[0] - VIEW[0], PATCH[1] - VIEW[1]
    # A lash that reaches out of the patch fades at its side instead of ending in a straight line.
    inside = np.zeros((height, width), np.uint8)
    inside[y:y + PATCH[3] - PATCH[1], x:x + PATCH[2] - PATCH[0]] = 1
    alpha = alpha * np.clip((cv2.distanceTransform(inside, cv2.DIST_L2, 5) - 1) / 4, 0, 1)
    patch = np.dstack([out, alpha * 255]).round().clip(0, 255).astype(np.uint8)
    patch = Image.fromarray(patch, "RGBA").crop((x, y, x + PATCH[2] - PATCH[0], y + PATCH[3] - PATCH[1]))
    file = DRAWINGS / f"nora_{name}_eyes.webp"
    patch.save(file, quality=92, method=6, alpha_quality=100)
    print(f"{file.name} {file.stat().st_size / 1024:.1f} KB")


def look(names, file):
    """Every drawing with open and with closed eyes, to compare."""
    x0, y0, x1, y1 = 400, 262, 684, 432
    width, height = (x1 - x0) * 3, (y1 - y0) * 3
    sheet = Image.new("RGB", (width * 2, height * len(names)))
    for row, name in enumerate(names):
        drawing = Image.open(DRAWINGS / f"nora_{name}.webp").convert("RGBA")
        for column in range(2):
            face = Image.new("RGBA", drawing.size, (18, 19, 20, 255))
            face.alpha_composite(drawing)
            if column:
                face.alpha_composite(Image.open(DRAWINGS / f"nora_{name}_eyes.webp").convert("RGBA"), PATCH[:2])
            sheet.paste(face.crop((x0, y0, x1, y1)).resize((width, height), Image.LANCZOS).convert("RGB"), (column * width, row * height))
        ImageDraw.Draw(sheet).text((8, row * height + 6), name, fill=(120, 190, 255), font_size=22)
    sheet.save(file)


def main():
    names = [n for n in sys.argv[1:] if not n.endswith(".png")] or sorted(
        f.stem[5:] for f in DRAWINGS.glob("nora_*_*.webp") if not f.stem.endswith(("_eyes", "_mouth", "_avatar", "_closed", "_talk")))
    for name in [n for n in names if n in CLOSED]:
        print(f"{name}: her eyes are closed already")
        names.remove(name)
    for name in names:
        make(name)
    for file in [n for n in sys.argv[1:] if n.endswith(".png")]:
        look(names, file)


main()
