# JHotReload

**Your AI agent keeps writing. The JVM stays up.**

JHotReload is a Java agent that applies code changes to a running JVM. You recompile a class and the change is live: new methods, fields, constructors, lambdas and classes. The process is the same one, and the objects in it keep their state.

It was built for the loop a coding agent lives in: write, run, read the error, fix, run again. Each round is live in under half a second, with no restart in between. See [Use it with an AI agent](agents.md).

It runs on a stock JDK, 17, 21 or 25. It needs no patched JVM and no IDE plugin.

## The idea in one picture

![A loaded class holds only stubs. Each stub jumps to the current version class, which holds the code.](assets/mechanism.svg)

1. The JVM freezes the shape of a class once it is loaded. So the agent takes the code out of the class.
2. Every method of the loaded class becomes a stub: one `invokedynamic` jump to the current version of its body.
3. The bodies live in a version class. A recompile makes a new version class and the jumps move to it.
4. A field added later lives in a map beside the object. The object itself is never replaced, so its state stays.

## What was measured

One Spring Boot 4 service on JDK 25, 159 application classes, one laptop. The JVM was started from an IDE without the agent.

| Step | Time |
|---|---|
| Attach the agent to the running JVM and make its 159 loaded classes reloadable | 2.06 s |
| Compile an edit to two classes with `javac` | 0.65 s |
| The edit is live after the compiler finishes | 0.19 s |

The edit added a logger field to a class that had none, a counter field with an initial value to a live Spring bean, and log lines to three methods. The next request printed the new lines, from the same process ID.

The proof that ships with the code checks every kind of change on a small app: [35 checks](proof.md).

## What reloads

| Change | Status |
|---|---|
| Method bodies | live |
| Added and removed methods, including overrides | live |
| Added and removed fields, with their initial values | live |
| Constructor bodies, added constructors, changed `super(...)` arguments | live |
| Lambdas and new classes | live |
| Interfaces, enums and records: bodies and added methods | live |
| Changed superclass, enum constants or record components | refused, with the reason |

Every row, with code: [What reloads](what-reloads.md).

!!! warning "What it does not do yet"
    Frameworks read classes by reflection at start-up, and reflection still shows a class as it was first loaded. Spring does not serve a newly added `@GetMapping`. See [Limits](limits.md) and [What is next](roadmap.md).

## Where to go next

| You want to | Read |
|---|---|
| Try it in five minutes | [Getting started](getting-started.md) |
| Let a coding agent iterate without restarts | [Use it with an AI agent](agents.md) |
| Use it on a JVM that is already running | [Attach to a running JVM](attach.md) |
| Know exactly which edits go live | [What reloads](what-reloads.md) |
| Understand the design | [The life of one reload](how-it-works/index.md) |
| Watch a reload step by step | [Live simulation](simulation.md) |
| Edit a class yourself and follow every call | [Playground](playground.md) |
| See the real bytecode the agent writes | [The bytecode, before and after](how-it-works/bytecode.md) |
| See where each part lives in the JVM | [Inside the JVM](how-it-works/jvm-map.md) |
| Check the claims | [Proof](proof.md) |
| Know where it stops | [Limits](limits.md) |
