"""Repairs by hand for single pictures of Nora, mostly an arm that the generator let run out of the picture. cut.py calls
repair() for every drawing, right before it saves it. All coordinates are pixels of the drawing (1141 x 910)."""
import cv2
import numpy as np
from PIL import Image

INK = (0.055, 0.02, 0.06)  # the outlines are not quite black
SCALE = 4  # masks are drawn this much larger, for smooth edges


def premultiplied(drawing):
    image = np.asarray(drawing).astype(np.float32) / 255
    return np.dstack([image[..., :3] * image[..., 3:], image[..., 3:]])


def straight(image):
    alpha = np.clip(image[..., 3:], 0, 1)
    rgb = np.where(alpha > 0.004, image[..., :3] / np.maximum(alpha, 0.004), 0)
    return Image.fromarray(np.round(np.clip(np.dstack([rgb, alpha]), 0, 1) * 255).astype(np.uint8), "RGBA")


def draw(image, points, width, colour):
    """A line through [points], pointed at neither end, over [image]."""
    p = np.vstack([2 * points[0] - points[1], points, 2 * points[-1] - points[-2]])
    t = np.linspace(0, 1, 16, endpoint=False)[:, None]
    curve = [b + ((c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - 3 * c + d - a) * t ** 3) / 2
             for a, b, c, d in zip(p, p[1:], p[2:], p[3:])]
    mask = np.zeros((image.shape[0] * SCALE, image.shape[1] * SCALE), np.uint8)
    curve = np.round((np.vstack(curve + [points[-1:]]) + 0.5) * SCALE * 16).astype(np.int32)
    cv2.polylines(mask, [curve], False, 255, round(width * SCALE), cv2.LINE_AA, 4)
    alpha = (cv2.resize(mask, image.shape[1::-1], interpolation=cv2.INTER_AREA).astype(np.float32) / 255)[..., None]
    image[:] = image * (1 - alpha) + np.array([*colour, 1], np.float32) * alpha


def polygon(points, shape):
    mask = np.zeros((shape[0] * SCALE, shape[1] * SCALE), np.uint8)
    cv2.fillPoly(mask, [np.round((np.array(points, float) + 0.5) * SCALE * 16).astype(np.int32)], 255, cv2.LINE_AA, 4)
    return cv2.resize(mask, shape[1::-1], interpolation=cv2.INTER_AREA).astype(np.float32) / 255


def bend(pairs):
    """The smoothest bending of the plane that takes each second point of [pairs] to the first one (a thin plate spline)."""
    there, here = (np.array(side, float) for side in zip(*pairs))
    kernel = lambda d2: np.where(d2 > 0, d2 * np.log(np.maximum(d2, 1e-12)), 0)
    n = len(here)
    distances = ((here[:, None] - here[None]) ** 2).sum(-1)
    flat = np.hstack([np.ones((n, 1)), here])
    system = np.block([[kernel(distances) + 20 * np.eye(n), flat], [flat.T, np.zeros((3, 3))]])
    weights = np.linalg.solve(system, np.vstack([there, np.zeros((3, 2))]))
    return lambda p: kernel(((p[:, None] - here[None]) ** 2).sum(-1)) @ weights[:n] + np.hstack([np.ones((len(p), 1)), p]) @ weights[n:]


# deredere_done: where the points of her complete fist, on the left, belong in the fist that is cut off at x = 767.
FISTS = (
    ((256, 510), (734, 512)), ((246, 513.7), (744, 514.6)), ((236, 523.5), (754.5, 522.5)), ((227, 533.4), (764, 529.2)),
    ((216, 545.8), (776, 537.6)), ((206, 557.5), (787, 545.8)), ((197, 572), (798, 558)), ((197.5, 585), (800.5, 570)), ((210, 619), (798, 603)),
    ((224, 657.5), (792, 641)), ((235.5, 690), (787, 676)), ((237.5, 703), (786, 689)), ((234, 727), (790.5, 722)),
    ((250, 550), (740, 542.9)), ((237, 560), (757, 550.1)), ((224.5, 564.5), (770, 552)), ((265, 573), (748, 571)), ((281, 594), (741, 593)),
    ((305, 772), (737, 757)), ((280, 764), (755, 748.4)), ((260, 751.5), (770.5, 737.3)), ((245, 740), (782, 728.7)),
    ((314.5, 820), (731, 796)), ((280, 804), (756, 783.4)), ((268, 794.7), (766, 775.1)), ((250, 779), (779, 764.9)), ((222, 749), (799, 747)), ((228, 720.5), (795.5, 716)),
    ((213, 738), (806, 737)), ((205, 766), (812.5, 764)), ((195, 808), (822.5, 806)), ((183, 857), (836, 862)), ((170, 909), (851, 930)),
    ((299, 830), (745, 805)), ((293, 870), (757, 855)), ((285, 906), (771, 914)), ((324, 909), (741, 925)),
)
# The outer side of her left arm from the elbow up: there the shoulder is behind it, further up there is nothing.
ARM = ((168, 912), (175.2, 881), (181.2, 857), (187.2, 833), (193.2, 808), (198.2, 787), (203.2, 766), (208.2, 745), (211.2, 737.2), (220, 734.6),
       (222.5, 733), (226.2, 719.3), (232.8, 717.2), (234.8, 711), (235.4, 700), (233.4, 690.6), (229, 678.8), (222.3, 658), (212, 660),
       (180, 600), (180, 540), (240, 495), (345, 495), (345, 912))


# The middle of the outline there. It is drawn again, because bending makes it thinner than the lines around it.
OUTLINES = (
    ((234, 525.7), (227, 533.4), (216, 545.8), (206, 557.5), (199.5, 566), (196.8, 575), (197.5, 585), (203, 600), (210, 619), (224, 657.5),
     (231, 677), (235.5, 690), (237.4, 703), (234.5, 725)),
    ((235, 719.5), (228.5, 720.5), (225.5, 730), (221.5, 748)),
    ((221, 737), (213, 738.5), (209.8, 746), (205, 766), (200, 787), (195, 808), (189, 833), (183, 857), (177, 881), (170, 909)),
)


def deredere_done(drawing):
    """The fist on the right ends at the side of the picture: what is missing comes from the other one, mirrored."""
    image = premultiplied(drawing)
    arm = image * polygon(ARM, image.shape)[..., None]
    left, top, right, bottom = 740, 500, 870, 910
    y, x = np.mgrid[top:bottom, left:right].astype(float)
    at = bend(FISTS)(np.stack([x.ravel(), y.ravel()], 1)).reshape(*x.shape, 2).astype(np.float32)
    donor = cv2.remap(arm, at[..., 0], at[..., 1], cv2.INTER_CUBIC)
    donor = np.clip(donor, 0, 1)
    new = np.clip((x - 757) / 6, 0, 1)[..., None]
    image[top:bottom, left:right] = image[top:bottom, left:right] * (1 - new) + donor * new
    back = bend([(there, here) for here, there in FISTS])
    for line in OUTLINES:
        draw(image, back(np.array(line, float)), 3.7, INK)
    return straight(image)


SUIT, MINT = (0.165, 0.16, 0.18), (0.40, 0.58, 0.56)
# Sleeves whose outline runs into the side of the picture at x = 767, low on the right: the lines as they go on from there, as
# (width, points), and the light strip along them, as a shape. The first line is the outline: the suit is filled up to it.
SLEEVES = {
    "shy_show": (
        ((4.0, ((758, 833), (762, 841.6), (765.6, 851), (769, 861), (772.4, 872), (775.6, 884), (778.4, 896), (781.5, 914))),),
        ((760, 856), (763, 851), (767.4, 867.5), (770.5, 880), (774, 898), (769.3, 887.5), (766, 878)),
    ),
    "shy_done": (((6.4, ((757, 868), (760, 877), (763.6, 889), (767.2, 900), (771, 914))),), ()),
    "playful_done": (
        ((4.0, ((757, 833), (761.2, 843), (765, 853), (769, 864), (773, 876), (776.8, 889), (780, 901), (783, 914))),
         (3.8, ((757.3, 860), (761.7, 870), (765.8, 880), (769.6, 889.5), (773.2, 900), (777, 914)))),
        ((759, 877), (761, 874), (765.2, 884), (771, 899), (766, 891)),
    ),
}


def finish_sleeve(drawing, lines, strip):
    """Draws the last part of a sleeve that is cut off in a straight line."""
    image = premultiplied(drawing)
    new = np.zeros_like(image)
    outline = lines[0][1]
    fill = polygon((*outline, (750, 914), (750, outline[0][1])), image.shape)[..., None]
    new += np.array([*SUIT, 1], np.float32) * fill
    if strip:
        light = polygon(strip, image.shape)[..., None]
        new = new * (1 - light) + np.array([*MINT, 1], np.float32) * light
    for width, points in reversed(lines):
        draw(new, np.array(points, float), width, INK)
    side = np.clip((np.arange(image.shape[1]) - 762) / 3, 0, 1)[None, :, None]
    side = side * (np.arange(image.shape[0]) >= outline[0][1])[:, None, None]
    return straight(image * (1 - side) + new * side)


REPAIRED = {"deredere_done", *SLEEVES}


def repair(name, drawing):
    if name == "deredere_done":
        return deredere_done(drawing)
    return finish_sleeve(drawing, *SLEEVES[name]) if name in SLEEVES else drawing


def paint(image, points, colour):
    mask = polygon(points, image.shape)[..., None]
    image[:] = image * (1 - mask) + np.array(colour, np.float32) * mask


def without_hands(personality, drawing):
    """For the avatar: of a hand near her face the circle would only leave a finger tip that nobody recognizes."""
    if personality not in ("deredere", "playful"):
        return drawing
    image = premultiplied(drawing)
    if personality == "deredere":
        paint(image, ((524, 610), (532, 569), (541, 561), (549, 551), (570, 544.5), (640, 544.5), (640, 610)), (0, 0, 0, 0))
        paint(image, ((522, 562), (538.5, 562), (538.5, 610), (522, 610)), (0.85, 0.55, 0.54, 1))
        draw(image, np.array(((539.5, 556), (539, 570), (538, 590)), float), 3.7, INK)
    else:  # the finger at her glasses stays, the thumb goes: there the hair runs on
        top, bottom, columns = 463, 496, slice(652, 677)
        t = np.linspace(0, 1, bottom - top)[:, None, None]
        image[top:bottom, columns] = image[top - 1, columns] * (1 - t) + image[bottom, columns] * t
        paint(image, ((677, 465), (700, 474), (740, 540), (677, 540)), (0, 0, 0, 0))
        paint(image, ((677, 462), (699, 464), (716, 496), (701, 489), (687, 475)), (0.06, 0.07, 0.09, 1))
        draw(image, np.array(((675.5, 461), (676.5, 478), (676, 498)), float), 3.7, INK)
    return straight(image)
