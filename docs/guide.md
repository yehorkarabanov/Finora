# The guide

How the in-app guide works and how to add to it. The look follows `ui-design-system.md`.

Nora, the girl from the app's icon, shows people around (#72). She has four places and stays out of the way in all of them:

1. **Welcome** (`GuideWelcome`): full screen, once, on the first launch of an app without accounts. Hello, four steps, the first account. "Skip" is always there. Someone with accounts (an update, a restored backup) never sees it.
2. **First steps** (`GuideHomeCard` on Home): once there is an account, record an expense; after that, see what else there is. One card with one button, gone as soon as it is done or closed.
3. **Tips** (the same slot on Home): one at a time, at the moment it helps (the first debt, the tenth entry, the thirtieth), never on the day another card was closed, never for a topic that was already opened. `GuideCards.pick` is the only place that decides. Someone who used the app before the guide gets one card that says it exists, and no tips.
4. **Guide** (More, `GuideScreen`): every topic, any time. Each is a chapter of 2 to 6 steps.

**A chapter** is a `GuideChapter`: the words are in `strings_guide.xml` (both languages), the picture in one file under `ui/guide/scenes/`. `GuidePlayer` shows it: progress on top, the drawn phone, Nora in front of its corner, her bubble below, back and next. Nothing moves on by itself. The bubble has the height of the longest step, so the phone keeps its size.

**The picture is live.** `PhoneFrame` lays real components out at 360 x 740dp and scales them, so a chapter always has the app's language, theme and current look; there are no screenshots to retake. Build pictures from the components the screen uses and from the kit (`SceneKit`, `Samples`, `SampleHome`, `SampleTabs`), never from copies.

**The picture is a function of step and beat.** A step lists its beats (`tap`, `hold`, `swipeLeft`, `keys`, `wait`); after each one `beat` goes up and the picture answers through `reached(step, beat)`. Nothing else may drive it: that is what makes going back, replaying, reduced motion (the finished picture at once) and the tests work. Elements the marker touches are marked with `Modifier.anchor(name)`.

**Words.** Nora says "you", briefly, one thing per step: a title of at most 28 characters and a text of at most 145 (`GuideStringsTest`). Names of buttons come in through `GuideStep.labels`, never typed into the text, so renaming a button renames it in the guide.

**Nora** (`Nora`, `NoraPortrait`, `NoraAvatar`) is one drawing with small patches for eyes and mouth. She blinks, breathes and moves her mouth while her words appear; under reduced motion she holds still. She is decoration: screen readers get her words, not her. Use her only where the guide speaks, never as an ornament on ordinary screens.

**When a feature changes or appears**, its chapter changes with it. `GuideScenesTest` walks through every beat of every chapter and fails when something the marker taps is gone. A chapter written before its feature is switched off in `GuideFeatures`.
