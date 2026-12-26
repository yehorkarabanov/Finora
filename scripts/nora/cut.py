# /// script
# requires-python = ">=3.11"
# dependencies = ["opencv-python-headless", "numpy", "pillow"]
# ///
"""Turns a generated picture of Nora into a drawing for the app.

    uv run scripts/nora/cut.py <picture> <personality> <pose>
    uv run scripts/nora/cut.py ~/Downloads/shy1.jpeg shy hello

It takes out the flat magenta background, lays her face exactly where it is in every other drawing (docs/nora/reference.png)
and writes app/src/main/res/drawable-nodpi/nora_<personality>_<pose>.webp. For the pose "hello" it also makes the avatar.
At the end it says what comes next: eyes.py, mouth.py and the line for NoraDrawings.kt. See docs/nora.md.
"""
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

sys.dont_write_bytecode = True  # no __pycache__ among the scripts
from repair import REPAIRED, repair, without_hands

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "app/src/main/res/drawable-nodpi"

# The first drawing of her, 875 units wide, gives all measures. Where it lies in the reference picture:
REF_SCALE, REF_X, REF_Y = 1275 / 1140, 22, 90
# The frame every drawing is saved in (Nora.kt has the same numbers), and pixels per unit.
X0, Y0, X1, Y1 = -200, -70, 1430, 1230
PX = 0.7
# How much of her suit is stretched when the picture ends too early, in units: all of it below her chin and tie.
REACH = 330
MINT = (0, 229, 153, 255)
# The avatar, a square in units: left, top, side. The classic one, cut from the app's icon, shows her in the same size.
AVATAR = 148, 52, 700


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


def clean_rim(alpha, colour):
    """What is left of the background in the half-transparent pixels of the outline makes them green on a dark screen: they get
    the colour of the nearest solid pixel, which is the outline itself."""
    solid = alpha > 0.9
    distance, nearest = cv2.distanceTransformWithLabels((~solid).astype(np.uint8), cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
    palette = np.zeros((nearest.max() + 1, 3), np.float32)
    palette[nearest[solid]] = colour[solid]
    near = palette[nearest]
    # Threads of hair have no solid pixel: there at least the green goes.
    thread = colour.copy()
    thread[..., 1] = np.minimum(colour[..., 1], np.maximum(colour[..., 0], colour[..., 2]))
    far = np.clip((distance - 2) / 1.5, 0, 1)[..., None]
    rim = (alpha <= 0.97)[..., None].astype(np.float32)
    # Evened out along the rim, or a thread would look like a string of beads.
    even = lambda image: cv2.GaussianBlur(image, (9, 9), 1.3)
    new = even((near * (1 - far) + thread * far).astype(np.float32) * rim) / np.maximum(even(rim[..., 0]), 1e-3)[..., None]
    return np.where(rim > 0, new, colour).astype(np.float32)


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


def reach_down(out):
    """A picture drawn closer ends above the lower edge: her suit is drawn out to it, more and more towards the end."""
    height = out.shape[0]
    end = int(np.flatnonzero((out[..., 3] > 0.5).any(axis=1))[-1]) - 2  # the last row is mixed with nothing below it
    if end >= height - 3:
        return out
    start = end - round(REACH * PX)
    t = np.arange(height - start, dtype=np.float32) / (height - 1 - start)
    slack = (height - 1 - end) / (height - 1 - start)  # how much there is too little, as a part of the way
    rows = np.arange(height, dtype=np.float32)
    rows[start:] = start + (height - 1 - start) * (t - slack * t * t)
    columns = np.tile(np.arange(out.shape[1], dtype=np.float32), (height, 1))
    return cv2.remap(out, columns, np.repeat(rows[:, None], out.shape[1], 1), cv2.INTER_CUBIC)


def frame(alpha, colour, matrix):
    to_picture = matrix @ np.array([[1 / PX, 0, X0], [0, 1 / PX, Y0], [0, 0, 1]])
    source = np.dstack([colour * alpha[..., None], alpha])
    shrink = 1 / np.hypot(to_picture[0, 0], to_picture[1, 0])
    if shrink < 0.9:  # an area filter first, or thin strands of hair break up
        source = cv2.resize(source, None, fx=shrink, fy=shrink, interpolation=cv2.INTER_AREA)
        to_picture = np.diag([shrink, shrink, 1.0]) @ to_picture
    size = (round((X1 - X0) * PX), round((Y1 - Y0) * PX))
    out = cv2.warpAffine(source, to_picture[:2], size, flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP)
    out = reach_down(out)
    a = np.clip(out[..., 3:], 0, 1)
    rgb = np.where(a > 0.01, out[..., :3] / np.maximum(a, 0.01), 0)[..., ::-1]
    return Image.fromarray(np.round(np.clip(np.dstack([rgb, a]), 0, 1) * 255).astype(np.uint8), "RGBA")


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
    alpha, colour = picture
    name = f"{personality}_{pose}"
    if name not in REPAIRED and ((alpha[:, -3:] > 0.5).mean() > 0.02 or (alpha[:, :3] > 0.5).mean() > 0.02):
        print("Warning: an arm is cut off by the side of the picture. It shows as a straight edge until repair.py mends it.")
    matrix, found = align(reference, picture)
    drawing = frame(alpha, clean_rim(alpha, colour), matrix)
    drawing = repair(name, drawing)
    drawing.save(OUT / f"nora_{name}.webp", quality=86, method=6, alpha_quality=95)
    if pose == "hello" and personality != "classic":  # the classic one has the face of the icon
        left, top, side = round((AVATAR[0] - X0) * PX), round((AVATAR[1] - Y0) * PX), round(AVATAR[2] * PX)
        avatar = Image.new("RGBA", (side, side), MINT)
        avatar.alpha_composite(without_hands(personality, drawing).crop((left, top, left + side, top + side)))
        avatar.convert("RGB").resize((264, 264), Image.LANCZOS).save(OUT / f"nora_{personality}_avatar.webp", quality=90, method=6)
    print(f"nora_{name}.webp ({found} matches). Next, closed eyes and mouths, unless hers are closed or covered in it:")
    print(f"    uv run scripts/nora/eyes.py {name}")
    print(f"    uv run scripts/nora/mouth.py {name}")
    print(f"Then in NoraDrawings.kt, under {personality.upper()}:")
    print(f"        NoraPose.{pose.upper()} to NoraDrawing(R.drawable.nora_{name}, R.drawable.nora_{name}_mouth, R.drawable.nora_{name}_eyes),")


main()
