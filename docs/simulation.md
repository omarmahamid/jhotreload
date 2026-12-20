# Live simulation

One class, one object, one reload. Call the method, recompile, and call again. Watch where the call goes, and what happens to the object.

<iframe src="../assets/simulation.html" title="A method call before and after a reload, step by step" style="width:100%;height:860px;border:1px solid var(--md-default-fg-color--lightest);border-radius:6px" loading="lazy"></iframe>

[Open the simulation on its own page](assets/simulation.html){ target=_blank }

## What you are looking at

- **The loaded class** is what the JVM holds. Its methods are stubs. It does not change when you recompile.
- **The version classes** hold the code. A recompile adds one and the stubs jump to it.
- **The object** is created once. Its `greetings` field keeps counting through the reload.
- **The side map** appears when the new version adds a field. The object points to it.

## What is real and what is drawn

- **Real:** the parts, their names, the log lines and the order of events. They are the ones described in [The life of one reload](how-it-works/index.md).
- **Drawn:** the speed. A call takes about a second here so that you can follow it. A real call through a linked site is an ordinary method call.
