# Nora: her drawings and personalities

The guide's host has five personalities (`NoraPersonality`). The user chooses one in the welcome, right after hello, or
later in the guide; nobody has to, and then she is the classic one. A personality changes her drawings and what she says
before each explanation. The explanations are the same for all, so a joke never costs anybody the point. The classic Nora
has no remarks.

| Personality | Drawings | Behaves like |
|---|---|---|
| Classic | all nine poses | calm, a little dry |
| Tsundere | `hello`, `show`, `done` | helps, and insists that she doesn't care |
| Shy | none yet: looks classic | afraid to be in the way |
| Deredere | none yet: looks classic | adores the user, "senpai" |
| Playful | none yet: looks classic | double meanings that turn out to be about money |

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

`NoraPose` has nine. `hello`, `show` and `done` are the ones every personality gets first; the other six fall back to the
closest of these (`standIn`), and a personality without any drawing falls back to the classic one. `poseFor`
(`ui/guide/NoraPoses.kt`) chooses the pose for each step.

## Adding a drawing

1. Generate it with the prompts below and [reference.png](nora/reference.png). A new chat for each personality keeps her
   face stable.
2. `uv run scripts/nora/cut.py <picture> <personality> <pose>` cuts her out, puts her face where it is in every other
   drawing and saves the file. For `hello` it also makes the avatar.
3. Put the line it prints into `Drawings` in `designsystem/component/guide/NoraDrawings.kt`, and a new avatar into
   `noraAvatar` below it.
4. `NoraDrawingsTest` checks the rest. Look at her in the welcome and in a chapter, dark and light.

She blinks and moves her mouth with two small patches, where they fit the face; the script measures that and prints the
shifts. An expression of its own (tsundere) holds still until it gets closed eyes and an open mouth as pictures too.

### Before every personality

```
Use the attached image as the character reference for Nora, an adult woman in her late 20s.
KEEP: face shape, green eye colour, dark teal hair in a messy bun with loose strands, mint star earring, black suit, white shirt, black tie, fully buttoned, clean anime line art with bold outlines and flat cel shading.
CHANGE COMPLETELY: her expression and body language. Do NOT keep the calm half-closed eyes and the smirk from the reference. Eyes, brows and mouth must be redrawn for each emotion. Exaggerate like an expressive anime character: the emotion must be obvious even in a tiny thumbnail.
Framing: waist up, vertical 3:4, high resolution, head, bun, both hands and both elbows fully inside the frame with margin on the left and right.
Background: solid flat magenta #FF00FF, no shadow, glow, text or floating symbols. Correct hands, five fingers.
One image per message. Reply with the image only.
```

### Shy

`hello`

```
Very shy. Shoulders pulled up to her ears, chin tucked down, both index fingertips touching in front of her chest. Eyes: big, round, wet, looking up from below. Brows: tilted up in the middle. Mouth: tiny, slightly open. Cheeks: soft pink blush.
```

`show`

```
Very shy, daring to help. Elbow pressed to her body, one small hesitant finger pointing to the viewer's right, other hand in a loose fist at her lips. Eyes: glancing nervously at the viewer. Brows: worried. Mouth: closed, trembling. Cheeks: pink.
```

`done`

```
Very shy but happy. Holding a smartphone with both hands in front of her mouth and nose, only her eyes visible above it. Eyes: curved with joy, shining. Brows: softly raised. Shoulders up, cheeks pink.
```

### Deredere

`hello`

```
Overflowing with affection. Leaning toward the viewer, both hands clasped under her chin. Eyes: huge, wide open, sparkling with star-shaped highlights. Brows: raised high. Mouth: big open laughing smile. Cheeks: rosy. Hair bouncing.
```

`show`

```
Overexcited, showing something wonderful. Both arms stretched to the viewer's right, both hands open, body leaning the same way, face turned to the viewer. Eyes: huge and shining. Mouth: wide open in delight. Brows: high.
```

`done`

```
Bursting with pride for the viewer. Both fists raised to her cheeks, shoulders up. Eyes: closed in happy upward arcs, tiny tears of joy. Mouth: enormous open smile. Cheeks: rosy.
```

### Playful

`hello`

```
Teasing and self-assured. Lowering thin round glasses with one finger, head tilted, looking at the viewer over them. Eyes: one brow raised very high, the other low. Mouth: wide lopsided grin on one side only. Free hand on her hip.
```

`show`

```
Sharing a cheeky secret. One hand cupped beside her mouth as if whispering, the other pointing to the viewer's right. Eyes: narrowed with mischief, looking straight at the viewer. Brows: one raised. Mouth: open sly grin showing teeth.
```

`done`

```
Just made a cheeky joke and is about to burst out laughing. One eye winking hard, the other wide open. Index finger pressed to her lips, cheeks puffed, mouth squeezed into a grin she cannot hold. Light blush, shoulders shaking.
```

### When the emotion is too weak

```
Too calm. Same pose, but make the expression three times stronger: change the eyes, brows and mouth, not the hair or the suit.
```
