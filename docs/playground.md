# Playground

A JVM in miniature. Compile edits into it, create objects, call methods, and watch every part react: the loaded class, the version classes, the call sites and the heap.

<iframe src="../assets/playground.html" title="An interactive model of a JVM running JHotReload" style="width:100%;height:1260px;border:1px solid var(--md-default-fg-color--lightest);border-radius:6px" loading="lazy"></iframe>

[Open the playground on its own page](assets/playground.html){ target=_blank }

## Five things to try

**1. A call, before any edit.** Press `add(1)`. Follow the strip at the top: your code, the stub in the loaded class, the call site, the body in `Cart$$v0`. The first call links the site. Press it again and the site is already linked.

**2. An added field on an old object.** Press *Add field visits = 100*, then `add(1)`. The object `Cart@1` was built before the field existed. Watch the step "visits has no value: run `$$initial$visits`": the initializer runs now, for this object, and the side map appears with `101`.

**3. Old and new objects side by side.** After step 2, press `new Cart("bob")`. This object's constructor ran the new code, so its side map says "set by the constructor". Both objects work the same from here on.

**4. A method the loaded class does not have.** Press *Add method total()*, then `total()`. The loaded class panel does not change. The call goes from the call site in your code straight into the version class.

**5. A change the JVM cannot take.** Press *Change the superclass*. The shape check fails, the log says `REFUSED` with the reason, and nothing else moves: no new version, same epoch, same objects.

## What to watch

| Panel | Notice |
|---|---|
| The loaded class | It is identical at the end to what it was at the start |
| Version classes | One more for each compile. Only the current one is used. |
| Call sites | After a compile every linked site says "relinks on next use". Each relinks when you next go through it, not before. |
| The heap | No object is ever replaced. `built on v0` stays `built on v0`. |
| The epoch | It goes up by one for each compile that succeeds, and not at all for one that is refused |

## What is real and what is drawn

- **Real:** the parts and their names, the order of the steps, the log lines, and the rules. An added field on an old object is initialized on first read. A refused edit publishes nothing.
- **Drawn:** the speed, and the size. A real class has more methods and a real call takes nanoseconds.
- **Simplified:** the model has one class. Dispatch across subclasses and interfaces is on [Who runs which method](how-it-works/dispatch.md).
