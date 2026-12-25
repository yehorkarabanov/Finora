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

**Nora** (`Nora`, `NoraPortrait`, `NoraAvatar`) has a drawing for each pose and a personality the user chooses; `docs/nora.md` says how both work and how to add to them. She breathes, blinks and moves her mouth while her words appear; under reduced motion she holds still. She is decoration: screen readers get her words, not her. Use her only where the guide speaks, never as an ornament on ordinary screens.

**When a feature changes**, its chapter changes with it. `GuideScenesTest` walks through every beat of every chapter and fails when something the marker taps is gone.

## Adding a chapter

1. A topic in `GuideTopic`, in its section and in reading order. Its name is stored on phones, so it never changes afterwards.
2. The words in both `strings_guide.xml` files: `guide_<topic>_title`, `_summary`, then `_1_title`, `_1_text` and so on.
3. A `<Topic>Scene.kt` in `ui/guide/scenes/` with the `GuideChapter` and its picture, and one line in `GuideChapters.kt`. Look into the kit first: `SampleHome` and `SampleTabs` (the four tabs), `SampleScreens` (a page behind a tab, a page that scrolls, a dialog), `SampleExpenseForm`, `SampleTransferForm`, `SampleStats`, `SampleSettings`, and `Samples` for the accounts, people and entries every chapter shares. A part of a screen that is private becomes `internal`; one the guide needs without its click gets a small `...Picture()` beside it, as in `MoreSheet`.
4. Look at every moment: `GuideScenesTest` with the runner arguments `guideShots=true` and `guideTheme=dark` or `light` saves a picture of each beat to the app's external files, folder `guide`. Check both languages.

Numbers tell one story: an expense of 42 takes 42 off the balance and adds 42 to the month.

## Chapters that wait for their feature

A chapter can be written before its feature is in the app. It is tested with the others and left out of the guide by its constant in `GuideFeatures`.

| Pull request | Constant | Also changes |
|---|---|---|
| #125 payments from several accounts | `SEVERAL_ACCOUNTS` | |
| #120 shared events | `EVENTS` | the tour's More sheet shows Events by itself |
| #123 Google backup | `GOOGLE_BACKUP` | welcome step 4, backup step 1, and the "make a copy" tip goes |
| #124 app lock | `APP_LOCK` | |
| #126 payments by phone | `PAYMENTS` | |

When one of them is merged:

1. Set its constant to `true`. The chapter is in the guide now, and that is enough to ship.
2. Follow the list in the comment above the chapter in its scene file. It names the components that can now replace what the scene draws itself, and what to check in case the feature changed on its way.
3. Replace its `guide_soon_*` strings with the app's own and delete them; the real name stands at the end of each line.
4. Run `GuideScenesTest` and look at its pictures.

#125 moves `ShareRow` from `SplitSheet.kt` to `BillParts.kt`, the one conflict to expect. Take its version of `SplitSheet.kt`, make `ShareRow` and `SplitText` `internal` there, and give the row in `SplitScene.kt` its three new arguments: `text = SplitText`, `isRest = false`, `left = null`. The other four merge without conflicts (tried on 25 December 2026, each with its constant on).
