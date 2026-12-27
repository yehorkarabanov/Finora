# The guide

How the in-app guide works and how to add to it. The look follows `ui-design-system.md`.

Nora, the girl from the app's icon, shows people around (#72). She has five places and stays out of the way in all of them:

1. **Welcome** (`GuideWelcome`): full screen, once, on the first launch of an app without accounts. Hello, who Nora should be and how the app should look, four steps, the first account. "Skip" is always there. Someone with accounts (an update, a restored backup) never sees it.
2. **First steps** (`GuideHomeCard` on Home): once there is an account, record an expense; after that, see what else there is. One card with one button, gone as soon as it is done or closed.
3. **Tips** (the same slot on Home): one at a time, at the moment it helps (the first debt, the tenth entry), never on the day another card was closed, never for a topic that was already opened. `GuideCards.pick` is the only place that decides. Someone who used the app before the guide gets one card that says it exists, and no tips; the offers on pages are for everybody.
4. **Offers on pages** (`PageGuide`): the first time a page with a chapter is opened, a card under its title offers to explain it, in the place of Home's card. The cross closes it for this page, "Don't offer again" ends all of Nora's suggestions, Home's cards included, until the switch in the guide turns them back on. A page is wrapped in `GuidedPage(topic, navigate)` where it is an entry and has a `PageGuide()` under its title. Home has its cards instead, and forms get no offer: whoever opens one is in the middle of something.
5. **Guide** (More, `GuideScreen`): every topic, any time. Each is a chapter of 2 to 6 steps.

**A chapter** is a `GuideChapter`: the words are in `strings_guide.xml` (both languages), the picture in one file under `ui/guide/scenes/`. `GuidePlayer` shows it: progress on top, the drawn phone, Nora in front of its corner, her bubble below, back and next. Nothing moves on by itself. The bubble has the height of the longest step, so the phone keeps its size.

**The picture is live.** `PhoneFrame` lays real components out at 360 x 740dp and scales them, so a chapter always has the app's language, theme and current look; there are no screenshots to retake. Build pictures from the components the screen uses and from the kit (`SceneKit`, `Samples`, `SampleHome`, `SampleTabs`), never from copies.

**Two layouts.** Home and Accounts are arranged differently in each look, and a scene never asks for the look: `HomePicture` (`DashboardScreen.kt`), `AccountsPicture` and `AccountsTotal` (`AccountsScreen.kt`) do. Where a gesture does something else, the step has a second text (`GuideStep.textWithActions`: a held tab that raises its actions). On the drawn phone the bars of the real one do not count (`LocalOnDrawnPhone`).

**The picture is a function of step and beat.** A step lists its beats (`tap`, `hold`, `swipeLeft`, `keys`, `wait`); after each one `beat` goes up and the picture answers through `reached(step, beat)`. Nothing else may drive it: that is what makes going back, replaying, reduced motion (the finished picture at once) and the tests work. Elements the marker touches are marked with `Modifier.anchor(name)`; for a part of a component that cannot be marked, `StandIn` takes its place unseen.

**Never read `beat` for a number.** A sheet that a step closes is still drawn while it slides away, and by then the reader is in the next step, where `beat` is 0 again: `text.take(beat - 2)` crashed exactly there. `typedKeys(text, step, after)` says what is on the display, `beatsOver(step)` how far a step is; both, like `reached`, keep the end of a step in every later one. For the same reason what is inside a sheet uses `reached` rather than `during`. A transition goes through `unlessStill(...)`.

**Words.** Nora says "you", briefly, one thing per step: a title of at most 28 characters and a text of at most 145 (`GuideStringsTest`). Names of buttons come in through `GuideStep.labels`, never typed into the text, so renaming a button renames it in the guide. Everything she says goes through `tidied()` and a style with `forWords()` or `forTitle()` (`NoraText.kt`): lines get about the same length, and a short word ("а", "в", "to") or the first one of a sentence is never left at the end of one. Write ordinary spaces; `GuideLineBreaksTest` checks every string in both languages.

**Nora** (`Nora`, `NoraPortrait`, `NoraAvatar`) has a drawing for each pose and a personality the user chooses; `docs/nora.md` says how both work and how to add to them. She breathes and blinks, and her mouth follows the letters of her words: remember one `NoraVoice` and give it to both `Nora` (or `NoraPortrait`) and `SpokenText`. Under reduced motion she holds still. She is decoration: screen readers get her words, not her. Use her only where the guide speaks, never as an ornament on ordinary screens.

**When a feature changes**, its chapter changes with it. `GuideScenesTest` walks through every beat of every chapter and fails when something the marker taps is gone. It also leaves every step at every beat, with the animations on.

## Adding a chapter

1. A topic in `GuideTopic`, in its section and in reading order. Its name is stored on phones, so it never changes afterwards. If it explains a page, wrap the page in a `GuidedPage`.
2. The words in both `strings_guide.xml` files: `guide_<topic>_title`, `_summary`, then `_1_title`, `_1_text` and so on.
3. A `<Topic>Scene.kt` in `ui/guide/scenes/` with the `GuideChapter` and its picture, and one line in `GuideChapters.kt`. Look into the kit first: `SampleHome` and `SampleTabs` (the four tabs), `SampleScreens` (a page behind a tab, a page that scrolls, a dialog), `SampleExpenseForm`, `SampleTransferForm`, `SampleStats`, `SampleSettings`, `SampleBill` (a bill divided between people or accounts), and `Samples` for the accounts, people and entries every chapter shares. A part of a screen that is private becomes `internal`; one the guide needs without its click gets a small `...Picture()` beside it, as in `MoreSheet`; one that keeps its own state is split, as `TagRankingSection` and `TagRankingContent`, and the scene passes the state and the modifiers for its anchors. A scene never repeats the code of a screen: the copy stays behind when the screen changes.
4. Look at every moment: `GuideScenesTest` with the runner arguments `guideShots=true` and `guideTheme=dark` or `light` saves a picture of each beat to the app's external files, folder `guide`, with the marker where it goes next. Check both languages.

Numbers tell one story: an expense of 42 takes 42 off the balance and adds 42 to the month.

## Chapters that wait for their feature

A chapter can be written before its feature is in the app. Give its topic `ready = false` and its strings of the feature the prefix `guide_soon_`: it is tested with the others and left out of the guide. When the feature lands:

1. Remove `ready = false`. The chapter is in the guide now, and that is enough to ship.
2. Replace what the scene draws itself with the feature's own components, and its `guide_soon_*` strings with the app's.
3. Run `GuideScenesTest` and look at its pictures.
