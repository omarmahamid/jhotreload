# The life of one reload

This page follows one edit, a new method `shout()` added to a class `Greeter`, from the compiler to the next call. The later pages go into each part.

## The problem

The JVM freezes the shape of a class once it is loaded. The built-in `redefineClasses` may replace method bodies, and nothing else: no new method, no new field. That is the "HotSwap" limit every Java developer has met.

JHotReload does not fight that rule. It makes the loaded class so small that the rule no longer matters: the class keeps its name, its fields and its method signatures, and none of its code.

!!! tip "Prefer to click"
    The [playground](../playground.md) lets you compile edits into a small model of the JVM and follow each call.

## The parts

| Part | Class | Job |
|---|---|---|
| First-load rewrite | `FirstLoadTransformer`, `MasterRewriter` | Turn each method of a class into a stub as the class loads |
| Version writer | `VersionWriter`, `BodyRewriter` | Turn a class file into a version class that holds the bodies |
| Registry | `Registry`, `ReloadableClass`, `ClassVersion` | Know every reloadable class, its loaded shape and its current version |
| Watcher | `ClassFileWatcher` | Notice changed class files, wait for the compiler, hand them over |
| Call sites | `RelinkingSite`, `Linkers` | Decide what each `invokedynamic` jump runs, and decide again after a reload |
| Side fields | `SideFields`, `FieldInitializers` | Hold fields that did not exist at load |
| Constructors | `ConstructorSplit`, `CurrentConstructors` | Run constructor code that the loaded class does not have |

## The sequence

```mermaid
sequenceDiagram
    autonumber
    participant C as Compiler
    participant W as Watcher thread
    participant R as Registry
    participant S as Call sites
    participant T as Application thread

    C->>W: writes Greeter.class
    W->>W: two scans agree, the compiler has finished
    W->>R: reload(the changed files)
    R->>R: compare each shape with the loaded one, refuse what the JVM cannot take
    R->>R: write version class Greeter$$v1, define it as a hidden class
    R->>R: publish v1 as the current version
    R->>S: invalidate the epoch
    Note over S: every call site now relinks on its next use
    T->>S: calls greeter.shout()
    S->>R: who implements shout() for this receiver, now?
    R-->>S: Greeter$$v1.shout
    S->>T: runs the new body on the same object
```

## What each step costs

1. **The scan.** The watcher lists the class files in the watched directories every 150 ms and compares their size and time. It reads a file only when it changed.
2. **The wait.** A change is applied when two scans in a row see the same files. This is how the agent knows the compiler has finished writing a batch.
3. **The check.** Each changed class is compared with the shape the JVM loaded. A change the JVM cannot take, such as a new superclass, refuses the class and holds back the whole batch.
4. **The version class.** The class file is rewritten into a class of static methods, one for each body, and defined as a hidden class. See [Version classes and call sites](versions.md).
5. **The switch.** All new versions are published together. Then one `SwitchPoint` is invalidated, which makes every call site in the JVM fall back to its linking code on its next use.
6. **The next call.** The call site asks the registry what to run and caches the answer. The JIT compiles and inlines through it again, until the next reload.

The measured time from the end of the compile to the new code being live was 0.19 s for a two-class edit in a service with 159 reloadable classes. By design most of that is the wait for two scans, 150 ms apart, to agree.

## Why existing objects keep their state

Nothing is copied, converted or replaced. An object of `Greeter` is the same object before and after: same class, same fields, same identity. Only the code its methods jump to has changed.

A field that the new version adds cannot be put into that object, so it lives beside it. See [Fields added later](fields.md).
