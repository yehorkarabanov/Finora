## How a screen looks

Check it with `scripts/preview-shots-jvm.ps1`: it draws every `@Preview` to a PNG on this computer, without an emulator,
so agents in different worktrees do not wait for each other.

```powershell
pwsh scripts/preview-shots-jvm.ps1 -Out before                    # before the change
pwsh scripts/preview-shots-jvm.ps1 -Out after                     # after it: names what differs
pwsh scripts/preview-shots-jvm.ps1 -Out look -Only '^Home'        # only some, to look at
pwsh scripts/preview-shots-jvm.ps1 -Out large -FontScale 2        # larger text, to look at
pwsh scripts/preview-shots-jvm.ps1 -Out other -Style NOTHING      # the other style, to look at
```

- The pictures are in `.superpowers/shots-jvm/<Out>`, one `File.function.png` each. Read the ones of the screens you
  changed: a run without errors does not mean that the screen looks right.
- A screen or a state without a `@Preview` is not in the pictures. Add the preview.
- Run one at a time in a worktree; two runs of the same worktree break each other. Each takes a few GB of memory.
- Gestures, navigation and behaviour are not checked here: those are instrumented tests on an emulator.
