# Nora: her drawings and personalities

The guide's host has five personalities (`NoraPersonality`). The user chooses one in the welcome, right after hello, or
later in the guide; nobody has to, and then she is the classic one. A personality changes her drawings and what she says
before each explanation. The explanations are the same for all, so a joke never costs anybody the point. The classic Nora
has no remarks.

| Personality | Drawings | Behaves like |
|---|---|---|
| Classic | all nine poses | calm, a little dry |
| Tsundere | `hello`, `show`, `done` | helps, and insists that she doesn't care |
| Shy | `hello`, `show`, `done` | afraid to be in the way |
| Deredere | `hello`, `show`, `done` | adores the user, "senpai" |
| Playful | `hello`, `show`, `done` | double meanings that turn out to be about money |

## What she says

Every personality except the classic one has a remark for each step of each chapter and of the welcome. They are in
`strings_nora.xml` (both languages), one `string-array` per personality and chapter with one item per step. The other
moments (choosing her, the greeting, the end of the welcome, Home's cards) are single strings, listed in `NoraLine`.
`ui/guide/NoraLines.kt` finds the right one. `NoraLinesTest` keeps them complete, different from each other and at most
95 characters long.

- A new step or chapter needs a remark from all four. The test names the arrays that are short.
- A remark comes first, the explanation right after it. Don't say in the remark what the explanation is about to say.
- Read a personality's lines in a row before adding one. The same joke or sentence shape twice in a chapter is one too
  many: a tsundere who denies something in every line, or a double meaning that always ends in "the account, I mean".
- The reader's gender is unknown: no forms that assume one. In Russian every Nora says "ты", in the remarks and in the
  explanations alike; the app itself stays with "вы".
- Milder on Home, which others may see. No jokes where data is deleted or something has failed.
- Playful flirts in words. On every drawing Nora is an adult, dressed and buttoned up.

## Poses

`NoraPose` has nine. Every personality has `hello`, `show` and `done`; where one of the other six is missing, the closest
of these three stands in for it (`standIn`). `poseFor` (`ui/guide/NoraPoses.kt`) chooses the pose for each step.

## What a drawing consists of

Three files in `app/src/main/res/drawable-nodpi`. All drawings share one frame, with her head at the same place, so the
patches have the same place in every one of them. `Nora.kt` has these numbers as constants.

| File | Size in pixels | Top left corner | Content |
|---|---|---|---|
| `nora_<personality>_<pose>.webp` | 1141 x 910 | | the drawing, with her mouth and eyes at rest |
| `..._mouth.webp` | 736 x 136: four cells of 184 x 136 | (484, 396) | her mouth `SHUT`, `SMALL`, `WIDE`, `ROUND`, in this order |
| `..._eyes.webp` | 264 x 116 | (410, 290) | her closed eyelids |

A patch is transparent wherever it changes nothing and has a soft edge where it does. `shy_done`, `playful_done` and
`classic_secret` have no mouth: a phone or a finger is in front of it. `classic_done`, `deredere_done` and
`tsundere_show` have no eyes: they are closed already. These are `null` in `Drawings`.

## How she speaks

The words move her mouth. `SpokenText` and `Nora` get the same `NoraVoice`: the one shows the letters and sets the shape
of the mouth, the other draws it. `spokenFrames` in `NoraVoice.kt` turns a text into frames, and `NoraVoiceTest` checks it
on everything she says.

- A frame is 6 letters, about 84 ms. Its last vowel gives the shape: а я э a are `WIDE`, о ё у ю o u `ROUND`, е и ы e i y
  `SMALL`. Without a vowel, as in a number, her mouth is `SHUT`.
- The same shape twice in a row would look frozen: the second one becomes `SMALL`, or `SHUT` if it was `SMALL`.
- After the end of a sentence she pauses for 140 ms, after a comma, a semicolon, a colon or a dash for 60 ms, with her
  mouth shut. Only when a space follows: 3,50 and 1.5 are said in one go.
- The last frame is `SHUT`. Then the drawing's own mouth is back.

She blinks at irregular times, whatever her mouth is doing, and about one blink in six is a double one. When the pose
changes, the old drawing and the new one each have their own patches while they fade into each other. When the reader
skips the text or has turned animations off, all of it is there at once and her mouth stays at rest.

## Adding a drawing

1. Generate it with the prompts below and [reference.png](nora/reference.png). A new chat for each personality keeps her
   face stable.
2. `uv run scripts/nora/cut.py <picture> <personality> <pose>` cuts her out, puts her face where it is in every other
   drawing and saves the file. For `hello` it also makes the avatar.
3. `uv run scripts/nora/mouth.py <personality>_<pose>` draws the four shapes of her mouth. Leave it out when something
   covers her mouth.
4. `uv run scripts/nora/eyes.py <personality>_<pose>` draws her closed eyelids. Leave it out when her eyes are closed.
5. Add one line for it to `Drawings` in `designsystem/component/guide/NoraDrawings.kt`, with `null` for a patch it does
   not have, and a new avatar to `noraAvatar` below it.
6. `NoraDrawingsTest` checks the names, the sizes and that no picture lies unused; a drawing without one of the patches
   goes into its list. Look at her in the welcome and in a chapter, dark and light.

### The prompt

One prompt per picture, with the emotion and pose from below in its place. It works in any chat, but one chat for each
personality keeps her face stable. These lines have a reason: the head stays upright because `cut.py` lays all faces on each
other and would tilt her body instead; pink blush would be cut out with the background; a covered mouth cannot speak.

```
Draw Nora, the character from the attached image: an adult woman in her late 20s.
KEEP from the image: face shape, green eyes, dark teal hair in a messy bun with loose strands, mint four-pointed star earring, black suit, white shirt, black tie, everything buttoned up. Clean anime line art, bold dark outlines, flat cel shading. Head upright, at the same three-quarter angle, turned slightly to the viewer's right.
CHANGE COMPLETELY: her expression and body language. Do NOT keep the calm half-closed eyes and the smirk. Redraw eyes, brows and mouth for the emotion below and exaggerate it like an expressive anime character: it must be obvious even in a tiny thumbnail.
EMOTION AND POSE: <emotion and pose>
FRAME: vertical 3:4, high resolution, waist up. Bun, both hands and both elbows fully inside the frame, with empty margin on the left and right. Nothing covers her mouth or eyes.
BACKGROUND: solid flat magenta #FF00FF. No shadow, glow, text or floating symbols. Blush is warm coral, never magenta. Correct hands, five fingers.
Reply with one image only.
```

### When the emotion is too weak

```
Too calm. Same pose, but make the expression three times stronger: change the eyes, brows and mouth, not the hair or the suit.
```

### Which are missing

Of the guide's 73 steps 23 ask for `explain`, 18 for `proud` and 12 for `think`. Only the classic Nora has these poses; the
others show `hello` or `done` instead, sometimes twice in a row. #128 has the list and a complete prompt for each.
