# /// script
# requires-python = ">=3.11"
# dependencies = ["opencv-python-headless", "numpy", "pillow"]
# ///
"""Turns a generated picture of Nora into a drawing for the app.

    uv run scripts/nora/cut.py <picture> <personality> <pose>
    uv run scripts/nora/cut.py ~/Downloads/shy1.jpeg shy hello

It takes out the flat magenta background, lays her face exactly where it is in every other drawing (docs/nora/reference.png)
and writes app/src/main/res/drawable-nodpi/nora_<personality>_<pose>.webp. For the pose "hello" it also makes the avatar.
At the end it says which line to add to NoraDrawings.kt. See docs/nora.md.
"""
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "app/src/main/res/drawable-nodpi"

# The first drawing of her, 875 units wide, gives all measures. Where it lies in the reference picture:
REF_SCALE, REF_X, REF_Y = 1275 / 1140, 22, 90
# The frame every drawing is saved in (Nora.kt has the same numbers), and pixels per unit.
X0, Y0, X1, Y1 = -200, -70, 1430, 1230
PX = 0.7
MINT = (0, 229, 153, 255)


def cut_out(image):
    """Alpha and clean colours: magenta is red and blue above green, and nothing on her is."""
    background = np.median(image[2:12].reshape(-1, 3), axis=0)
    magenta = np.minimum(image[..., 2], image[..., 0]) - image[..., 1]
    full = min(background[2], background[0]) - background[1]
    if full < 0.7:
        sys.exit("The background is not flat magenta (#FF00FF): generate the picture again.")
    alpha = np.where(magenta < 0.10, 1, 1 - np.clip((magenta / full - 0.08) / 0.80, 0, 1))
    a = alpha[..., None]
    colour = np.clip(np.where(a > 0.03, (image - (1 - a) * background) / np.maximum(a, 0.03), 0), 0, 1)
    # What is left of the background on the outline.
    rim = cv2.dilate((alpha < 0.98).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0
    limit = colour[..., 1] + 0.04
    tinted = rim & (np.minimum(colour[..., 2], colour[..., 0]) > limit)
    for channel in (0, 2):
        colour[..., channel] = np.where(tinted, np.minimum(colour[..., channel], limit), colour[..., channel])
    return alpha.astype(np.float32), colour.astype(np.float32)


def on_grey(alpha, colour):
    return ((colour * alpha[..., None] + 0.5 * (1 - alpha[..., None])) * 255).astype(np.uint8)


def align(reference, picture):
    """The similarity that takes units to the picture's pixels, found by her hair and face."""
    sift = cv2.SIFT_create(6000, contrastThreshold=0.01)

    def features(alpha, colour):
        mask = np.where(alpha > 0.5, 255, 0).astype(np.uint8)
        mask[int(mask.shape[0] * 0.64):] = 0
        return sift.detectAndCompute(cv2.cvtColor(on_grey(alpha, colour), cv2.COLOR_BGR2GRAY), mask)

    (k1, d1), (k2, d2) = features(*reference), features(*picture)
    good = [m for m, n in cv2.BFMatcher().knnMatch(d1, d2, k=2) if m.distance < 0.78 * n.distance]
    units = np.float32([((k1[m.queryIdx].pt[0] - REF_X) / REF_SCALE, (k1[m.queryIdx].pt[1] - REF_Y) / REF_SCALE) for m in good])
    pixels = np.float32([k2[m.trainIdx].pt for m in good])
    cv2.setRNGSeed(1)  # the same picture always gives the same drawing
    matrix, inliers = cv2.estimateAffinePartial2D(units, pixels, ransacReprojThreshold=4, maxIters=20000, confidence=0.999)
    found = 0 if inliers is None else int(inliers.sum())
    if found < 20:
        sys.exit(f"Her face was not found ({found} matches): it differs too much from the reference.")
    return np.vstack([matrix, [0, 0, 1]]), found


def frame(alpha, colour, matrix, fill=True):
    bottom = (alpha.shape[0] - matrix[1, 2]) / matrix[1, 1]
    if fill and bottom < Y1:  # drawn closer: a little larger, so that she reaches the lower edge
        zoom = (Y1 - Y0) / (bottom - Y0)
        matrix = matrix @ np.array([[1 / zoom, 0, 437 * (1 - 1 / zoom)], [0, 1 / zoom, Y0 * (1 - 1 / zoom)], [0, 0, 1]])
    to_picture = matrix @ np.array([[1 / PX, 0, X0], [0, 1 / PX, Y0], [0, 0, 1]])
    source = np.dstack([colour * alpha[..., None], alpha])
    shrink = 1 / np.hypot(to_picture[0, 0], to_picture[1, 0])
    if shrink < 0.9:  # an area filter first, or thin strands of hair break up
        source = cv2.resize(source, None, fx=shrink, fy=shrink, interpolation=cv2.INTER_AREA)
        to_picture = np.diag([shrink, shrink, 1.0]) @ to_picture
    size = (round((X1 - X0) * PX), round((Y1 - Y0) * PX))
    out = cv2.warpAffine(source, to_picture[:2], size, flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP)
    a = np.clip(out[..., 3:], 0, 1)
    rgb = np.where(a > 0.01, out[..., :3] / np.maximum(a, 0.01), 0)[..., ::-1]
    return Image.fromarray(np.round(np.clip(np.dstack([rgb, a]), 0, 1) * 255).astype(np.uint8), "RGBA")


def fit(reference, drawing, name, x, y, width, height, search=26):
    """Whether the closed eyes or the open mouth can be laid over [drawing], and how far they have to move."""
    grey = lambda rgba: cv2.cvtColor(np.asarray(rgba)[..., :3], cv2.COLOR_RGB2GRAY)
    left, top = round((x - X0) * PX), round((y - Y0) * PX)
    w, h = round(width * PX), round(height * PX)
    part = grey(reference)[top:top + h, left:left + w]
    around = grey(drawing)[top - search:top + h + search, left - search:left + w + search]
    _, score, _, at = cv2.minMaxLoc(cv2.matchTemplate(around, part, cv2.TM_CCOEFF_NORMED))
    dx, dy = round((at[0] - search) / PX), round((at[1] - search) / PX)
    return f", {name} = IntOffset({dx}, {dy})" if score > 0.78 else ""


def load(path):
    image = cv2.imdecode(np.fromfile(path, np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        sys.exit(f"Not a picture: {path}")
    return cut_out(image.astype(np.float32) / 255)


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    path, personality, pose = Path(sys.argv[1]).expanduser(), sys.argv[2].lower(), sys.argv[3].lower()
    reference, picture = load(ROOT / "docs/nora/reference.png"), load(path)
    alpha = picture[0]
    if (alpha[:, -3:] > 0.5).mean() > 0.02 or (alpha[:, :3] > 0.5).mean() > 0.02:
        print("Warning: an arm is cut off by the side of the picture; it will show as a straight edge.")
    matrix, found = align(reference, picture)
    drawing = frame(*picture, matrix)
    name = f"nora_{personality}_{pose}"
    drawing.save(OUT / f"{name}.webp", quality=86, method=6, alpha_quality=95)
    if pose == "hello" and personality != "classic":  # the classic one has the face of the icon
        side = round(735 * PX)
        left, top = round((129 - X0) * PX), round((51 - Y0) * PX)
        avatar = Image.new("RGBA", (side, side), MINT)
        avatar.alpha_composite(drawing.crop((left, top, left + side, top + side)))
        avatar.convert("RGB").resize((264, 264), Image.LANCZOS).save(OUT / f"nora_{personality}_avatar.webp", quality=90, method=6)
    first = frame(*reference, np.array([[REF_SCALE, 0, REF_X], [0, REF_SCALE, REF_Y], [0, 0, 1]]), fill=False)
    shifts = fit(first, drawing, "blink", 410, 395, 320, 75) + fit(first, drawing, "talk", 545, 540, 150, 70)
    print(f"{name}.webp ({found} matches). In NoraDrawings.kt, under {personality.upper()}:")
    print(f"        NoraPose.{pose.upper()} to NoraDrawing(R.drawable.{name}{shifts}),")


main()
