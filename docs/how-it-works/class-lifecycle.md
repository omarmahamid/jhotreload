# The life of a class

From a file on disk to its tenth version. This page shows the states a class goes through, and which log line belongs to each.

## The states

```mermaid
stateDiagram-v2
    direction LR
    [*] --> OnDisk: compiled
    OnDisk --> Stubbed: loaded, rewritten
    OnDisk --> AsCompiled: cannot rewrite
    Stubbed --> Registered: first use
    Registered --> Registered: reload
```

| State | What exists in the JVM | A changed class file is logged as |
|---|---|---|
| On disk | Nothing. The JVM has not needed the class. | `NOT_LOADED_YET` |
| Stubbed | The loaded class with stubs. No version class yet. | `USED_ON_FIRST_USE` |
| Registered | The loaded class and at least version 0 | `RELOADED`, `REFUSED` or `HELD_BACK` |
| As compiled | The class exactly as `javac` wrote it | Nothing. It does not reload. |

The gap between "stubbed" and "registered" is short: a class is registered by its own static initializer, or earlier, by the first call site that needs it. If you recompile in that gap, version 0 is made from the newer file.

## One changed file, decided

When the watcher hands over a changed class file, the registry decides what to do with it:

```mermaid
flowchart TD
    A["a class file changed"] --> B{"has the JVM<br/>loaded this class?"}
    B -- no --> N["NOT_LOADED_YET"]
    B -- "yes, but nothing ran in it" --> F["USED_ON_FIRST_USE"]
    B -- yes --> C{"same bytes as<br/>the current version?"}
    C -- yes --> U["unchanged, not logged"]
    C -- no --> D{"can the JVM take<br/>this shape?"}
    D -- no --> X["REFUSED, with the reason"]
    D -- yes --> E["write and define<br/>the version class"]
    E -- "it does not verify" --> X
    E -- ok --> P{"was any class of<br/>this compile refused?"}
    P -- yes --> H["HELD_BACK"]
    P -- no --> R["RELOADED"]
```

The last question is asked once for the whole compile. That is the all-or-nothing rule: a version is published only if every class compiled with it can be.

## What "can the JVM take this shape" checks

The new class file is compared with the shape the JVM loaded, not with the previous version.

| Compared | A difference means |
|---|---|
| Kind: class, interface, enum, record | Refused |
| Superclass | Refused |
| Implemented interfaces | Refused |
| Enum constants | Refused |
| Record components | Refused |
| Methods | Fine. Added ones are reached through call sites. |
| Fields | Fine. Added ones live in side maps. |
| Constructors | Fine. Added ones are run from the version classes. |
| The static initializer | Fine, and noted in the log. It does not run again. |

## The same class after a late attach

```mermaid
stateDiagram-v2
    direction LR
    [*] --> LoadedPlain: no agent yet
    LoadedPlain --> Registered: attach
    LoadedPlain --> AsLoaded: rewrite rejected
    Registered --> Registered: reload
```

On attach the class is retransformed once and its version 0 is defined in the same step. If the JVM or the verifier rejects the rewrite, the class stays as loaded. A class that reaches "registered" this way behaves like any other, with the differences listed in [Attaching late](attach.md).
