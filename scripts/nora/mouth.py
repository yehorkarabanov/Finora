# /// script
# requires-python = ">=3.11"
# dependencies = ["opencv-python-headless", "numpy", "pillow"]
# ///
"""Draws the mouths Nora speaks with.

    uv run scripts/nora/mouth.py                               all drawings
    uv run scripts/nora/mouth.py classic_hello shy_explain     only these
    uv run scripts/nora/mouth.py look.png shy_explain          also a picture to check: as drawn, SHUT, SMALL, WIDE, ROUND

For every drawing app/src/main/res/drawable-nodpi/nora_<personality>_<pose>.webp it writes nora_<personality>_<pose>_mouth.webp:
four mouths side by side, SHUT, SMALL, WIDE and ROUND, each to be laid over the drawing at the same place. The old mouth is
taken off her face, and the new ones are drawn from the lines in MOODS in the manner of the drawings.

A new drawing needs a line in DRAWINGS only if the guess is not good: the mood comes from the personality, the corners of the
mouth and how far it is open from the picture. Look at the check picture to decide. The sizes are explained in docs/nora.md.
"""
import sys
from dataclasses import dataclass, replace
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
DRAWABLES = ROOT / "app/src/main/res/drawable-nodpi"

# One mouth in the frame of a drawing (Nora.kt has the same numbers).
LEFT, TOP, WIDTH, HEIGHT = 484, 396, 184, 136
SHAPES = ("shut", "small", "wide", "round")
FINE = 6  # shapes are drawn this many times larger and made smaller, for smooth lines

INK = (27, 4, 7)
THIN_INK = (40, 9, 13)  # lines inside the mouth
DARK = (92, 37, 46)
TONGUE, TONGUE_SHADE = (225, 127, 122), (178, 89, 94)
TEETH, TEETH_SHADE = (244, 249, 252), (190, 183, 199)
UPPER_LIP, LOWER_LIP = (238, 172, 164), (248, 184, 170)
SHINE = (255, 246, 240)
CHIN, CHIN_LINE = (212, 149, 141), (128, 68, 66)
# The shadow under the lower lip, upper and lower edge, 1 wide: below a smile, and below lips that are pressed or turned down.
CHIN_DOWN = [(-0.5, 0), (0, 0.06), (0.5, -0.1)], [(-0.5, 0), (-0.36, 0.12), (-0.1, 0.23), (0.16, 0.2), (0.36, 0.06), (0.5, -0.1)]
CHIN_UP = ([(-0.5, 0.34), (-0.3, 0.06), (0.04, -0.1), (0.32, -0.02), (0.5, 0.24)],
           [(-0.5, 0.34), (-0.26, 0.25), (0.04, 0.17), (0.04, 0.17), (0.12, 0.36), (0.12, 0.36), (0.19, 0.16), (0.5, 0.24)])


@dataclass
class Shape:
    """One mouth: lines through points, in the pixels of the cell (184 x 136) of the drawing the mood was made for."""
    upper: list = None  # upper lip, from her right corner (left in the picture) to the other one
    lower: list = None  # lower lip, the same way; none if the mouth is a single line
    ring: list = None  # instead of both: a round mouth, clockwise from the upper left; with a corner if it ends where it starts
    teeth: list = None  # lower edge of the upper teeth
    teeth_shade: float = 0  # the teeth are in shade left of this
    lower_teeth: list = None  # upper edge of the lower teeth
    tongue: list = None  # upper edge of the tongue
    fang: list = None  # three points of a tooth that peeps out between closed lips
    marks: tuple = ()  # more lines: (points, thicknesses)
    upper_ink: tuple = (3.4, 2.4, 2.0, 2.0, 2.4, 3.0, 1.3)  # thickness along the line
    lower_ink: tuple = (3.2, 2.4, 2.0, 1.4, 1.6, 2.4, 3.2, 3.0, 1.3)
    ring_ink: tuple = (2.3, 2.2, 2.4, 2.6, 2.2, 1.5, 1.9, 2.4)
    lip: tuple = (5, 10)  # how thick the colour of the upper and the lower lip is
    shine: tuple = ()  # light on the lower lip: x, y, width
    chin: tuple = ()  # shadow under the lower lip: x, y, width, how thick it is (below 0: like an arch), and how much it rises


@dataclass
class Mood:
    left: tuple  # corners of the mouth these points belong to
    right: tuple
    shut: Shape
    small: Shape
    wide: Shape
    round: Shape


SMIRK_CORNER = ([(33, 41), (36.5, 37.6), (43, 35.8)], (2.0, 3.4, 1.2))
GRIN_CORNER = ([(10.5, 57), (14, 53), (21, 51.2)], (1.8, 4.2, 1.0))
LAUGH_CORNERS = (([(8, 53), (10.5, 49.8), (15.5, 48.3)], (2.0, 3.6, 1.2)), ([(103, 46.2), (110.5, 45.4)], (2.4, 1.6)))

MOODS = {
    # classic: composed, her right corner stays up
    "smirk": Mood(
        (32, 40), (131, 40),
        shut=Shape(
            upper=[(37, 40), (50, 45.2), (70, 48.2), (90, 49.6), (108, 49.4), (122, 46), (130.5, 40)],
            upper_ink=(4.0, 3.0, 2.4, 1.6, 1.4, 2.4, 2.4), marks=(SMIRK_CORNER,), lip=(6, 13), shine=(102, 57, 17), chin=(104, 68.5, 17, 1)),
        small=Shape(
            upper=[(37, 40), (50, 44.6), (70, 47), (92, 47.6), (112, 46), (130.5, 40)],
            lower=[(38, 41), (50, 50.5), (66, 57.2), (86, 60), (104, 58.6), (118, 51.5), (130.5, 40)],
            teeth=[(42, 42), (52, 49), (68, 53), (90, 54), (106, 52.4), (117, 45)], teeth_shade=54,
            marks=(SMIRK_CORNER,), lip=(5, 11), shine=(92, 66, 13), chin=(97, 75.5, 18, 0.75)),
        wide=Shape(
            upper=[(37, 40), (50, 44.2), (70, 46.2), (92, 46.8), (112, 45.6), (130.5, 40)],
            lower=[(38, 41), (45, 53), (58, 66), (76, 75.5), (93, 77.5), (108, 71.5), (117.5, 57.5), (124, 46), (130.5, 40)],
            teeth=[(42, 42), (50, 50.5), (62, 53.5), (90, 54.8), (110, 53.4), (118, 45)], teeth_shade=54,
            tongue=[(50, 65), (62, 61.5), (78, 61.5), (94, 66.5), (105, 76)],
            marks=(SMIRK_CORNER,), lip=(5, 10), shine=(86, 83, 11), chin=(92, 91, 20, 0.85)),
        round=Shape(
            ring=[(64, 45), (75, 47.6), (88, 46.8), (100, 47.6), (107.6, 55), (106.4, 65), (98.4, 72.4), (87, 73.6), (76, 69), (68.4, 59), (64, 45)],
            teeth=[(66, 46), (72, 51.8), (84, 53.2), (98, 52.6), (107, 46)],
            tongue=[(70, 67.6), (82, 63.6), (95, 65), (105, 71)],
            marks=(([(62, 46.6), (64.2, 43.2), (68.2, 42)], (1.2, 2.6, 0.9)),),
            ring_ink=(2.6, 2.3, 2.3, 2.5, 2.6, 2.2, 1.5, 1.8, 2.3, 2.6),
            lip=(5, 9), shine=(89, 80, 10), chin=(92, 88, 17, 0.8))),

    # deredere: laughs, big shapes
    "laugh": Mood(
        (7, 52), (110, 45),
        shut=Shape(
            upper=[(9.5, 50.5), (22, 57.2), (42, 62.6), (65, 63.4), (86, 59.4), (100, 52.4), (109.5, 44.4)],
            upper_ink=(4.0, 3.0, 2.4, 1.6, 1.5, 2.4, 2.4),
            marks=LAUGH_CORNERS[:1], lip=(6, 12), shine=(72, 71, 16), chin=(74, 82.5, 21, 1)),
        small=Shape(
            upper=[(10, 50), (30, 47.8), (55, 45), (80, 45), (100, 46.4), (109, 46)],
            lower=[(10, 50), (13.5, 59), (25, 70.5), (43, 79.5), (62, 82), (79, 78.5), (92, 69), (102, 56.5), (109, 46)],
            teeth=[(13, 51), (25, 57.5), (45, 60), (70, 60), (89, 58), (97, 54), (101, 46)], teeth_shade=24,
            tongue=[(24, 74), (38, 68.6), (54, 67.8), (71, 71.6), (84, 80)],
            marks=LAUGH_CORNERS, lip=(5, 10), shine=(66, 87.5, 12), chin=(70, 95.5, 22, 1.2)),
        wide=Shape(
            upper=[(10, 50), (30, 47), (55, 43.6), (80, 43.4), (100, 46), (109, 46)],
            lower=[(10, 50), (10, 60), (18, 77), (35, 97), (56, 110), (72, 111), (87, 101), (97, 82), (104.5, 60), (109, 46)],
            teeth=[(13, 51), (25, 56), (45, 58.6), (70, 59), (89, 57), (97, 53), (100.5, 45)], teeth_shade=24,
            tongue=[(18, 80), (30, 75), (48, 73.4), (66, 77.5), (80, 87), (89, 101)],
            marks=LAUGH_CORNERS, lip=(5, 10), shine=(66, 116, 12), chin=(68, 123, 23, 1.2)),
        round=Shape(
            ring=[(43, 51), (59, 46.6), (76, 47.4), (87, 55.5), (86.5, 70), (77.5, 82), (63.5, 86), (49, 81), (39, 69.5), (37, 58)],
            teeth=[(38, 52), (47, 57), (62, 58.6), (78, 57.4), (87.6, 49)], teeth_shade=45,
            tongue=[(38, 75), (51, 69.5), (66, 71), (80, 80)],
            lip=(5, 9), shine=(67, 91.5, 10), chin=(70, 99, 18, 1.1))),

    # playful: a lopsided grin, her right corner much higher
    "grin": Mood(
        (10, 55), (115, 59),
        shut=Shape(
            upper=[(14.5, 54.5), (29, 62), (50, 67.2), (74, 68.8), (94, 67), (106, 63), (115, 57)],
            upper_ink=(4.4, 3.2, 2.4, 1.6, 1.5, 2.4, 2.0),
            marks=(GRIN_CORNER,), lip=(6, 12), shine=(80, 76, 15), chin=(82, 88.5, 21, 1.1)),
        small=Shape(
            upper=[(14.5, 54), (30, 60), (50, 62.6), (75, 63.4), (100, 62.4), (115, 58.5)],
            lower=[(14.5, 54.5), (28, 66.5), (42, 76), (60, 81.2), (78, 82), (92, 79.4), (101, 74.6), (107, 66), (115, 58.5)],
            teeth=[(20, 120), (60, 120), (105, 120)], teeth_shade=33,
            marks=(GRIN_CORNER, ([(33, 68.6), (42, 70.6), (54, 71.4)], (1.3, 1.1, 0.4)), ([(94, 71.6), (104, 69.6)], (0.4, 1.4))),
            lip=(4, 11), shine=(76, 87.5, 13), chin=(80, 97, 24, 1.2)),
        wide=Shape(
            upper=[(14.5, 54), (30, 60), (50, 62.4), (75, 62.8), (100, 62), (115, 58.5)],
            lower=[(14.5, 54.5), (22.5, 70), (38, 84.5), (58, 94.5), (77, 97), (92, 91.5), (101.5, 78), (108, 65), (115, 58.5)],
            teeth=[(19, 58), (24, 66.6), (31, 71), (36.6, 70.4), (36.6, 70.4), (41, 73.4), (46.6, 71.2), (46.6, 71.2), (60, 73.6), (78, 74.6), (96, 73), (104, 61)], teeth_shade=35,
            tongue=[(32, 80), (48, 75), (66, 76), (83, 82.6), (95, 93)], lower_teeth=[(84, 82), (91, 80.6), (97.4, 84.4), (101, 91)],
            marks=(GRIN_CORNER,), lip=(4, 10), shine=(72, 102.5, 13), chin=(78, 110.5, 25, 1.2)),
        round=Shape(
            ring=[(38, 57), (48, 61.6), (62, 62.6), (76, 62.6), (87.4, 67), (90.6, 76), (84.6, 85.6), (73.4, 90.4), (60, 88.4), (48.6, 79.6), (41.6, 68.4), (38, 57)],
            teeth=[(38, 57), (44, 65), (51, 68.6), (51, 68.6), (55, 71.6), (59.6, 69.6), (59.6, 69.6), (72, 70.8), (85, 70), (89, 62)], teeth_shade=47,
            tongue=[(45, 81), (58, 76.6), (72, 79), (84, 87)],
            marks=(([(35, 60), (38, 55.6), (43.4, 54)], (1.4, 3.4, 0.9)),),
            ring_ink=(3.0, 2.4, 2.3, 2.5, 2.7, 2.2, 1.5, 1.8, 2.4, 3.0),
            lip=(4, 9), shine=(68, 95.4, 11), chin=(73, 104, 20, 1.1))),

    # tsundere: annoyed, corners down
    "cross": Mood(
        (72, 60), (125, 48),
        shut=Shape(
            upper=[(73, 62.6), (80, 58), (90, 51.4), (100, 46.6), (110, 45.2), (120, 43), (125.8, 50)],
            upper_ink=(4.4, 2.6, 2.4, 2.0, 1.0, 2.6, 2.2), lip=(6, 10), shine=(107, 53, 10), chin=(107.5, 65, 18, -1.1, -0.45)),
        small=Shape(
            upper=[(73, 62.8), (82, 56.6), (92, 50), (103, 46), (114, 44.4), (121.5, 43.6), (126, 48)],
            lower=[(73, 62.8), (84, 63), (97, 61.4), (110, 59.6), (120, 57.4), (125, 53), (126, 48)],
            teeth=[(84, 57), (94, 54.6), (108, 51.6), (118, 50), (121.5, 42)],
            tongue=[(84, 62), (95, 57.5), (107, 56.4), (117, 60)],
            upper_ink=(3.0, 2.4, 2.2, 2.0, 2.0, 2.6, 2.6), lower_ink=(3.0, 2.0, 1.7, 1.5, 2.0, 2.6), lip=(6, 9), shine=(104, 66.4, 9), chin=(106, 75, 18, -1.1, -0.35)),
        wide=Shape(
            upper=[(72.6, 66), (75.4, 58.4), (82, 52), (92, 46.8), (103, 43.8), (114, 42.8), (121.5, 42), (126.5, 46)],
            lower=[(72.6, 66), (75.6, 73.4), (84.6, 77.8), (98, 77), (112, 73.6), (122, 68.6), (126, 58), (126.5, 46)],
            teeth=[(79, 54), (81.6, 58.6), (86.4, 64), (86.4, 64), (91.4, 56), (91.4, 56), (105, 52.4), (117.6, 51), (122.5, 40)], teeth_shade=84,
            tongue=[(73, 69), (85, 65), (98, 65), (110, 69), (118, 76)],
            upper_ink=(2.5, 2.4, 2.2, 2.0, 2.2, 2.6, 2.7), lower_ink=(2.5, 2.4, 2.2, 1.6, 2.0, 2.5, 2.7), lip=(6, 8), shine=(103, 82, 10), chin=(106, 89.6, 20, -1, -0.3)),
        round=Shape(
            ring=[(88, 53), (100, 47.4), (111, 46.4), (117.6, 52), (116.6, 62), (108.5, 68.4), (97, 69.6), (87.6, 66), (84.4, 59.6)],
            tongue=[(85, 64.6), (96, 61.4), (107, 62.4), (114, 67)],
            lip=(6, 8), shine=(104, 75, 9), chin=(106, 82.6, 17, -1, -0.35))),

    # tsundere, scolding: a square shout with a fang
    "scold": Mood(
        (21, 58), (120, 18),
        shut=Shape(
            upper=[(36, 47.5), (44, 39), (56, 32), (72, 29.6), (90, 30.6), (106, 30), (114, 31.4), (119.4, 38)],
            upper_ink=(4.6, 3.0, 2.6, 2.4, 1.6, 2.4, 3.2, 2.4),
            fang=[(51, 34.4), (57.4, 42), (61, 30.6)], lip=(4, 11), shine=(89, 39, 13), chin=(87, 54, 24, -1)),
        small=Shape(
            upper=[(33, 42), (38, 31), (48, 22.6), (62, 19), (80, 21), (99, 23.6), (119.5, 19)],
            lower=[(33, 42), (34.6, 52), (45, 59.6), (62, 60), (82, 57), (101, 54.4), (111, 48.4), (115.6, 35), (119.5, 19)],
            teeth=[(38, 26), (43, 33.6), (50.6, 42.6), (50.6, 42.6), (58, 33.4), (58, 33.4), (80, 34), (101, 34.4), (101, 34.4), (104.6, 40), (104.6, 40), (110, 33), (115, 18)], teeth_shade=46,
            tongue=[(31, 53), (46, 47.4), (64, 47.4), (82, 51.6), (95, 60)],
            upper_ink=(3.0, 2.8, 2.6, 2.4, 2.4, 2.8, 3.4), lower_ink=(3.0, 3.0, 2.6, 2.2, 2.4, 3.0, 3.2),
            lip=(0.1, 7), shine=(82, 64, 12), chin=(83, 73, 20, 0.9)),
        wide=Shape(
            upper=[(22, 62), (25, 46), (33, 31.6), (44, 19), (57, 14), (73, 16), (90, 20), (105, 21), (119.6, 18)],
            lower=[(22, 62), (25, 77), (35, 88), (50, 92.6), (66, 90), (84, 86), (100, 84.4), (108.4, 79), (113, 66), (117, 42), (119.6, 18)],
            teeth=[(38, 23), (41, 29), (48.4, 37.6), (48.4, 37.6), (56, 29), (56, 29), (80, 30), (104, 29.6), (104, 29.6), (107, 35.6), (107, 35.6), (112, 30), (116, 18)], teeth_shade=45,
            tongue=[(24, 54), (38, 48.4), (56, 47.4), (74, 52), (90, 63), (99, 74), (102, 90)], lower_teeth=[(84, 64), (93, 62), (104, 69), (110, 80)],
            upper_ink=(3.2, 3.0, 2.6, 2.4, 2.4, 3.2), lower_ink=(3.2, 3.0, 2.6, 2.4, 2.4, 3.0, 3.0), lip=(0.1, 7), shine=(82, 93, 13), chin=(84, 101, 20, 0.9)),
        round=Shape(
            ring=[(53, 27), (68, 20.6), (84, 21), (96, 25), (100, 38), (96, 52), (83, 60), (67, 61.6), (54, 56), (48, 42)],
            teeth=[(49, 26), (54, 33.6), (60.4, 41), (60.4, 41), (66.6, 33), (66.6, 33), (82, 33), (99, 29)], teeth_shade=56,
            tongue=[(48, 53), (62, 48), (78, 49), (92, 56)],
            lip=(0.1, 7), shine=(80, 66.4, 10), chin=(81, 75, 17, 0.9))),

    # shy: a lip that trembles, small openings
    "timid": Mood(
        (36, 58), (129, 51),
        shut=Shape(
            upper=[(37.5, 60), (44, 55.4), (51, 52.6), (57, 54.4), (64, 55.8), (72, 53.4), (80, 50.4), (88, 51.8), (96, 53.4), (104, 51.8), (113, 51.6), (119, 50), (124, 48), (129, 53)],
            upper_ink=(4.4, 2.6, 2.2, 2.0, 1.4, 0.8, 2.2, 2.6), lip=(5, 12), shine=(96, 59.6, 11), chin=(101, 70, 26, -1)),
        small=Shape(
            upper=[(45, 58.6), (53, 53.2), (61, 52), (70, 53.6), (80, 51.2), (91, 50.6), (101, 52), (111, 49.6), (119, 50), (123.5, 53)],
            lower=[(45, 58.6), (52, 62.6), (62, 64), (73, 65.8), (84, 64.6), (96, 65.4), (107, 63), (117, 58.8), (123.5, 53)],
            teeth=[(49, 53), (57, 57), (70, 59.4), (82, 57), (94, 56.6), (106, 57), (115, 54), (119, 47)],
            upper_ink=(3.2, 2.4, 2.0, 2.0, 2.0, 2.4, 2.8), lower_ink=(3.0, 2.0, 1.6, 1.2, 1.6, 2.2, 2.8), lip=(5, 10), shine=(88, 71, 10), chin=(96, 79.4, 24, -0.9)),
        wide=Shape(
            upper=[(47, 57), (54, 51.6), (62, 50.4), (71, 52), (81, 49.8), (92, 49.2), (102, 50.6), (111, 48.4), (118.6, 49), (122, 53)],
            lower=[(47, 57), (48.6, 65), (56, 72), (67, 74), (79, 75.6), (91, 74.8), (103, 72.4), (113, 66), (120, 58.6), (122, 53)],
            teeth=[(49, 53), (56, 56), (70, 58), (82, 56), (94, 55.4), (106, 56), (114, 54), (119, 47)],
            tongue=[(52, 71), (64, 65.4), (78, 65.6), (92, 66), (104, 73)],
            upper_ink=(2.8, 2.4, 2.0, 2.0, 2.0, 2.4, 2.8), lower_ink=(2.8, 2.4, 1.8, 1.4, 1.8, 2.2, 2.8), lip=(5, 10), shine=(86, 81, 10), chin=(89, 89.6, 23, -0.9)),
        round=Shape(
            ring=[(70, 53), (79, 50.4), (88, 51), (97, 50.6), (103, 56), (101.6, 64), (94, 68.6), (85, 68), (75, 69), (67.4, 64), (66, 57.6)],
            tongue=[(67, 65), (78, 61.4), (90, 61.8), (101, 66)],
            lip=(5, 9), shine=(87, 74, 9), chin=(93, 83, 21, -0.9))),

    # shy with a mouth that is half open and small
    "meek": Mood(
        (50, 70), (101, 61),
        shut=Shape(
            upper=[(51, 71.4), (56, 67.4), (62, 65.6), (68, 66.8), (75, 67.6), (82, 65.6), (89, 64.4), (95, 63), (100.6, 66.4)],
            upper_ink=(3.8, 2.4, 2.0, 1.4, 1.4, 2.2, 2.4), lip=(4, 9), shine=(80, 73.4, 10), chin=(80, 83, 17, -0.8)),
        small=Shape(
            upper=[(51, 72), (57, 65.6), (66, 62), (76, 63), (88, 62.6), (100, 60.4)],
            lower=[(51, 72), (56, 74), (66, 73), (78, 71.4), (90, 71), (97, 69.4), (101, 61.4)],
            tongue=[(50, 72), (62, 64), (78, 64), (96, 72)],
            lip=(3, 8), shine=(81, 77, 10), chin=(80, 86, 17, 0.9)),
        wide=Shape(
            upper=[(51.5, 70), (57, 64), (66, 60.6), (76, 61.8), (88, 61.4), (100.5, 59.6)],
            lower=[(51.5, 70), (53, 77), (61, 82.4), (72, 82.6), (84, 81.6), (94, 77), (99.4, 69), (100.5, 59.6)],
            tongue=[(52, 78), (62, 72.6), (74, 73.4), (86, 74), (95, 80)],
            upper_ink=(2.6, 2.4, 2.2, 2.0, 2.4, 3.0), lower_ink=(2.6, 2.4, 2.0, 1.5, 2.0, 2.6, 3.0),
            lip=(3, 8), shine=(79, 87.6, 10), chin=(80, 96, 17, 0.9)),
        round=Shape(
            ring=[(65, 63), (75, 60.8), (85, 61.2), (91, 66), (89.4, 74), (81.6, 79), (71, 78.6), (63.6, 74), (61.6, 68)],
            tongue=[(62, 74.6), (72, 71), (82, 71.8), (89, 76)],
            lip=(3, 8), shine=(78, 84, 8), chin=(79, 92, 14, 0.9))),

    # classic, startled
    "startled": Mood(
        (60, 82), (104, 67),
        shut=Shape(
            upper=[(61.5, 81), (70, 76.8), (81, 73.6), (92, 71.6), (99, 71), (103.6, 73.6)],
            upper_ink=(3.6, 2.4, 2.0, 1.4, 2.2, 2.4), lip=(4, 9), shine=(87, 80, 11), chin=(86, 92, 17, 1)),
        small=Shape(
            upper=[(61, 83), (68, 76), (77, 70.8), (88, 68.4), (104, 67)],
            lower=[(61, 83), (74, 84), (90, 82), (100.4, 79.6), (104, 67)],
            teeth=[(70, 74), (82, 74), (96, 73.4), (100, 66)], tongue=[(62, 82), (74, 76), (88, 75), (98, 82)],
            lip=(4, 8), shine=(84, 89, 12), chin=(86, 98, 18, 1)),
        wide=Shape(
            upper=[(62, 80), (68, 73.4), (77, 68.4), (89, 66.4), (103.6, 66)],
            lower=[(62, 80), (62.6, 88), (69, 95.4), (80, 97.6), (91, 94.4), (99, 86), (102.4, 76), (103.6, 66)],
            teeth=[(66, 75), (74, 76.4), (86, 75.8), (97, 74), (100.6, 65)],
            tongue=[(62, 91), (72, 86), (83, 86.6), (94, 93)],
            upper_ink=(2.6, 2.4, 2.2, 2.2, 3.0), lower_ink=(2.6, 2.4, 2.0, 1.5, 2.0, 2.6, 3.0),
            lip=(4, 8), shine=(83, 102.6, 11), chin=(86, 110, 18, 1)),
        round=Shape(
            ring=[(74, 71.4), (84, 67.6), (94, 68.4), (99.4, 75), (98, 84.6), (91, 91), (80.6, 91.8), (72.4, 87), (69.6, 78.6)],
            tongue=[(70, 87.4), (80, 83.6), (90, 84.4), (98, 89)],
            lip=(4, 8), shine=(86, 97, 9), chin=(88, 105, 15, 1))),
}

# Only what is guessed wrong or cannot be guessed:
#   mood         a name from MOODS, if it is not the usual one of the personality
#   drawn        which of the four shapes the mouth in the picture is; that one is not drawn again
#   left, right  corners of the mouth, in pixels of the cell
#   bend         how many pixels lower (below 0: higher) than usual the middle of the mouth hangs
DRAWINGS = {
    "classic_think": dict(bend=-4),
    "classic_receipt": dict(mood="startled"),
    "tsundere_show": dict(mood="scold"),
    "tsundere_done": dict(mood="timid"),
    "shy_hello": dict(mood="meek"),
    "deredere_hello": dict(bend=-4),
    "deredere_done": dict(bend=-2.5),
}
MOOD_OF = {"classic": "smirk", "tsundere": "cross", "shy": "timid", "deredere": "laugh", "playful": "grin"}


# ---- her face without a mouth

def grow(mask, radius):
    return cv2.dilate(mask.astype(np.uint8), cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * radius + 1, 2 * radius + 1))) > 0


def hull(mask):
    out = np.zeros(mask.shape, np.uint8)
    cv2.fillConvexPoly(out, cv2.convexHull(np.argwhere(mask)[:, ::-1].astype(np.int32)), 1)
    return out > 0


def find(face, alpha):
    """The drawn mouth with the shadow under it, and everything else that is not skin: nose, hands, hair, the edge of her face."""
    red = face[..., 0]
    marks = ((red < 232) | (face[..., 1] > 232) | (alpha < 250)).astype(np.uint8)
    count, label, boxes, _ = cv2.connectedComponentsWithStats(marks, connectivity=8)
    x, y, w, h, area = boxes.T
    free = (x > 1) & (y > 1) & (x + w < WIDTH - 1) & (y + h < HEIGHT - 1)  # hands and hair come in from outside
    lines = [i for i in range(1, count) if free[i] and area[i] > 12 and red[label == i].min() < 110]
    if not lines:
        sys.exit("No mouth found. If something covers it, this drawing cannot speak.")
    m = max(lines, key=lambda i: w[i])
    near = (x < x[m] + w[m] + 16) & (x + w > x[m] - 16) & (y < y[m] + h[m] + 30) & (y + h > y[m] - 8)
    near[0] = False
    mouth = np.isin(label, np.flatnonzero(free & near))
    return mouth, (marks > 0) & ~mouth


def skin(face, hole, keep):
    """Fills the hole with the colours around it, like a skin stretched over it, so that shading and blush go on."""
    todo = hole & ~keep
    known = (~hole & ~keep).astype(np.float32)

    def blur(sigma):
        weight = np.maximum(cv2.GaussianBlur(known, (0, 0), sigma), 1e-4)[..., None]
        return cv2.GaussianBlur(face * known[..., None], (0, 0), sigma) / weight

    out = np.where(known[..., None] > 0, blur(1.5), blur(14))
    valid = np.maximum(known, todo).astype(np.float32)[..., None]
    cross = np.float32([[0, 1, 0], [1, 0, 1], [0, 1, 0]])
    around = lambda image: cv2.filter2D(image, -1, cross, borderType=cv2.BORDER_CONSTANT)
    count = np.maximum(around(valid), 1)[..., None]
    chess = np.indices(todo.shape).sum(axis=0) % 2 == 0
    for _ in range(150):
        for part in (todo & chess, todo & ~chess):
            out[part] += 1.9 * (around(out * valid) / count - out)[part]
    return np.where(todo[..., None], out, face)


# ---- drawing

def curve(points, closed=False):
    """A smooth line through the points (a cubic spline), as many short steps. A point given twice is a sharp corner."""
    p = np.asarray(points, np.float64)
    corners = np.flatnonzero((p[1:] == p[:-1]).all(axis=1))
    if len(corners) and not closed:
        ends = [0, *(corners + 1), len(p)]
        return np.vstack([curve(p[a:b]) for a, b in zip(ends, ends[1:])])
    if len(p) == 2:
        return np.linspace(*p, 100)
    if closed and (p[0] == p[-1]).all():
        closed = False  # one corner, where it starts
    if closed:  # goes round three times, the middle one has no ends
        n = len(p)
        p = np.vstack([p, p, p, p[:1]])
    t = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(p, axis=0).T))])
    h, k = np.diff(t), len(p)
    a, b = np.eye(k), np.zeros((k, 2))
    for i in range(1, k - 1):
        a[i, i - 1:i + 2] = h[i - 1], 2 * (h[i - 1] + h[i]), h[i]
        b[i] = 6 * ((p[i + 1] - p[i]) / h[i] - (p[i] - p[i - 1]) / h[i - 1])
    m = np.linalg.solve(a, b)
    at = np.linspace(t[n], t[2 * n], 500) if closed else np.linspace(0, t[-1], 400)
    i = np.clip(np.searchsorted(t, at, "right") - 1, 0, k - 2)
    u, v, s = (at - t[i])[:, None], (t[i + 1] - at)[:, None], h[i][:, None]
    return (m[i] * v ** 3 + m[i + 1] * u ** 3) / (6 * s) + (p[i] / s - m[i] * s / 6) * v + (p[i + 1] / s - m[i + 1] * s / 6) * u


def fine(points):
    return np.round((np.asarray(points) + 0.5) * FINE * 16).astype(np.int32)


def empty(*channels):
    return np.zeros((HEIGHT * FINE, WIDTH * FINE, *channels), np.uint8)


def area(*lines):
    """What lies between the lines: the first one forwards, the second one back."""
    out = empty()
    cv2.fillPoly(out, [fine(np.vstack([line[::-1] if i else line for i, line in enumerate(lines)]))], 1, shift=4)
    return out > 0


def stroke(points, ink):
    """A pen line that gets thicker and thinner."""
    out = empty()
    way = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(points, axis=0).T))])
    thickness = np.interp(way / way[-1], np.linspace(0, 1, len(ink)), ink)
    for (x, y), width in zip(fine(points), thickness):
        cv2.circle(out, (int(x), int(y)), int(width / 2 * FINE * 16), 1, -1, shift=4)
    return out > 0


def shrink(image):
    return cv2.resize(image.astype(np.float32), (WIDTH, HEIGHT), interpolation=cv2.INTER_AREA)


def tint(face, mask, colour, soft, strength):
    a = cv2.GaussianBlur(shrink(mask), (0, 0), soft)[..., None] * strength
    return face + (np.float32(colour) - face) * a


def beside(line, first, last, thick):
    """The area along a part of a lip, thickest a little right of the middle: she looks to that side."""
    part = line[int(first * len(line)):int(last * len(line))]
    u = np.linspace(0, 1, len(part)) ** 1.25
    return area(part, part + np.stack([0 * u, thick * np.sin(np.pi * u) ** 0.8], 1))


def draw_skin(face, shape, upper, lower):
    """What the mouth does to the skin around it: the colour of the lips, the light on them and the shadow under them."""
    face = tint(face, beside(upper, 0.25, 0.98, -shape.lip[0]), UPPER_LIP, 0.7, 0.85)
    face = tint(face, beside(lower, 0.22, 0.95, shape.lip[1]), LOWER_LIP, 1.6, 0.88)
    x, y, width = shape.shine
    light = curve([(x - width / 2, y + 0.3), (x, y + 0.2), (x + width / 2, y - 0.4)])
    face = tint(face, stroke(light, (1.6, 2.8, 1.6)), SHINE, 0.8, 0.95)
    x, y, width, thick, *slant = shape.chin
    place = [[width, width * sum(slant)], [0, width * abs(thick)]]
    top, bottom = (curve(np.array(line) @ place + (x, y)) for line in (CHIN_UP if thick < 0 else CHIN_DOWN))
    face = tint(face, area(top, bottom), CHIN, 0.6, 1)
    return tint(face, stroke(top[40:-80], (0.4, 1.2, 0.3)), CHIN_LINE, 0.6, 0.7)


def draw_inside(paint, inside, shape, upper, lower):
    """Teeth and tongue, each over the one before."""
    far = 2 * WIDTH
    below = lambda line: inside & area(line, [(line[0][0], far), (line[-1][0], far)])
    above = lambda line: inside & area(line, [(line[0][0], -far), (line[-1][0], -far)])

    def edge(line, width):
        paint[inside & stroke(line, (width, width))] = THIN_INK

    paint[inside] = DARK
    if shape.lower_teeth is not None:
        line = curve(shape.lower_teeth)
        paint[below(line)] = TEETH_SHADE
        paint[below(line + (0, 0.45 * np.ptp(line[:, 1]) + 2))] = TEETH
        edge(line, 1.4)
    if shape.tongue is not None:
        line = curve(shape.tongue)
        paint[below(line)] = TONGUE_SHADE
        middle = line.mean(axis=0)
        light = (line - middle) * (0.92, 0.9) + middle + (2, 0.12 * np.ptp(lower[:, 1]) + 2.5)
        light = np.vstack([light[0] + (-30, 24), light, light[-1] + (30, 24)])
        paint[below(line) & below(light)] = TONGUE
        edge(line, 1.8)
    if shape.teeth is not None:
        line = curve(shape.teeth)
        paint[above(line)] = TEETH
        if shape.teeth_shade:
            x, y = shape.teeth_shade, upper[:, 1].min()
            paint[above(line) & area([(-far, y), (x + 3, y), (x - 4, y + 14), (-far, y + 14)])] = TEETH_SHADE
        edge(line, 1.8)


def draw(face, shape):
    """Her clean face with one mouth on it."""
    if shape.ring is not None:
        ring = curve(shape.ring, closed=True)
        from_left = np.roll(ring, -np.argmin(ring[:, 0] + 0.3 * ring[:, 1]), axis=0)
        turn = np.argmax(from_left[:, 0] - 0.3 * from_left[:, 1])
        upper, lower = from_left[:turn + 1], from_left[turn:][::-1]
        pen = stroke(ring, shape.ring_ink + shape.ring_ink[:1])
    else:
        upper = curve(shape.upper)
        lower = upper if shape.lower is None else curve(shape.lower)
        pen = stroke(upper, shape.upper_ink) | stroke(lower, shape.upper_ink if shape.lower is None else shape.lower_ink)
    for points, ink in shape.marks:
        pen |= stroke(curve(points), ink)
    face = draw_skin(face, shape, upper, lower)

    paint, cover = empty(3), pen
    if lower is not upper:
        inside = area(upper, lower)
        draw_inside(paint, inside, shape, upper, lower)
        cover = cover | inside
    if shape.fang is not None:
        fang = np.array(shape.fang)
        cover = cover | area(fang) | stroke(curve([fang[0], fang[1], fang[1], fang[2]]), (1.4, 1.4))
        paint[cover] = INK
        paint[area(fang) & ~pen] = TEETH
    paint[pen] = INK
    # The drawings are a little softer than vectors.
    a, colour = (cv2.GaussianBlur(shrink(image), (0, 0), 0.45) for image in (cover, paint * cover[..., None]))
    return face * (1 - a[..., None]) + colour


def move(shape, mood, left, right, bend):
    """The shape for another drawing: moved, turned and scaled to the corners of its mouth. Lines keep their thickness."""
    from_left, to_left = np.array(mood.left, float), np.array(left, float)
    span = mood.right[0] - mood.left[0]
    z = complex(*(np.array(right) - left)) / complex(*np.subtract(mood.right, mood.left))
    turn, scale = np.array([[z.real, z.imag], [-z.imag, z.real]]), abs(z)

    def to(points):
        if not points:
            return points
        points = np.array(points, float)
        across = np.clip((points[:, 0] - mood.left[0]) / span, 0, 1)
        points[:, 1] += bend / scale * 4 * across * (1 - across)
        return (points - from_left) @ turn + to_left

    def spot(mark):  # x, y, width, ...
        return (*to([mark[:2]])[0], mark[2] * scale, *mark[3:])

    lines = {name: to(getattr(shape, name)) for name in ("upper", "lower", "ring", "teeth", "lower_teeth", "tongue", "fang")}
    shade = shape.teeth_shade and to([(shape.teeth_shade, mood.left[1])])[0][0]
    marks = tuple((to(points), ink) for points, ink in shape.marks)
    lip = tuple(thick * scale for thick in shape.lip)
    return replace(shape, **lines, teeth_shade=shade, marks=marks, lip=lip, shine=spot(shape.shine), chin=spot(shape.chin))


# ---- one drawing

def guess(xs, ys):
    """Which of the four shapes the mouth with these dark points is, by how far it is open in the middle."""
    middle = ys[np.abs(xs - (xs.min() + xs.max()) / 2) < np.ptp(xs) / 8]
    opening = np.ptp(middle)
    return "shut" if opening < 9 else "small" if opening < 27 else "wide"


def cells(name):
    """The four mouths of a drawing, each a picture with alpha, and the part of the drawing they are laid over."""
    with Image.open(DRAWABLES / f"nora_{name}.webp") as image:
        own = image.convert("RGBA").crop((LEFT, TOP, LEFT + WIDTH, TOP + HEIGHT))
    pixels = np.asarray(own).astype(np.float32)
    face = pixels[..., :3]
    mouth, other = find(face, pixels[..., 3])
    clean = skin(face, grow(hull(mouth), 7), grow(other, 3))

    ys, xs = np.nonzero(mouth & (face[..., 0] < 110))
    settings = {
        "mood": MOOD_OF.get(name.split("_")[0], "smirk"), "drawn": guess(xs, ys), "bend": 0,
        "left": (xs.min(), ys[xs.argmin()]), "right": (xs.max(), ys[xs.argmax()]), **DRAWINGS.get(name, {}),
    }
    mood = MOODS[settings["mood"]]
    allowed = ~grow(other, 3)
    allowed[[0, -1]] = allowed[:, [0, -1]] = False
    allowed = cv2.GaussianBlur(allowed.astype(np.float32), (0, 0), 0.8, borderType=cv2.BORDER_REPLICATE)
    out = []
    for which in SHAPES:
        patch = np.zeros((HEIGHT, WIDTH, 4), np.float32)
        if which != settings["drawn"]:
            patch[..., :3] = draw(clean, move(getattr(mood, which), mood, settings["left"], settings["right"], settings["bend"]))
            changed = grow(np.abs(patch[..., :3] - face).max(axis=2) > 1.5, 3).astype(np.float32)
            patch[..., 3] = cv2.GaussianBlur(changed, (0, 0), 1.2) * allowed * 255
        out.append(Image.fromarray(np.round(np.clip(patch, 0, 255)).astype(np.uint8), "RGBA"))
    return out, own


def main():
    arguments = sys.argv[1:]
    look = arguments.pop(0) if arguments and arguments[0].endswith(".png") else None
    names = arguments or sorted(path.stem[5:-6] for path in DRAWABLES.glob("nora_*_mouth.webp"))
    sheet = Image.new("RGB", (5 * WIDTH, len(names) * HEIGHT))
    for row, name in enumerate(names):
        mouths, own = cells(name)
        strip = Image.new("RGBA", (4 * WIDTH, HEIGHT))
        for i, mouth in enumerate(mouths):
            strip.paste(mouth, (i * WIDTH, 0))
        path = DRAWABLES / f"nora_{name}_mouth.webp"
        strip.save(path, quality=94, method=4, alpha_quality=100)
        print(f"{path.name}  {path.stat().st_size / 1024:.0f} KB")
        saved = Image.open(path).convert("RGBA")
        for i in range(5):
            cell = Image.new("RGBA", (WIDTH, HEIGHT), (24, 28, 28, 255))
            cell.alpha_composite(own)
            if i:
                cell.alpha_composite(saved.crop(((i - 1) * WIDTH, 0, i * WIDTH, HEIGHT)))
            sheet.paste(cell.convert("RGB"), (i * WIDTH, row * HEIGHT))
    if look:
        sheet.resize((sheet.width * 3, sheet.height * 3), Image.LANCZOS).save(look)


if __name__ == "__main__":
    main()
