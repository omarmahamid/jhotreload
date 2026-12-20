<div align="center">

# JHotReload

### Change the code. Keep the process.

**Recompile a class and it is live in the running JVM in under half a second. New methods, fields and constructors included. No restart, no lost state, no patched JDK.**

A Java agent for development. Start the JVM with it, or attach it to one that is already running.

[![Java 17 | 21 | 25](https://img.shields.io/badge/Java-17%20%7C%2021%20%7C%2025-blue)](https://openjdk.org/)
[![Stock JDK](https://img.shields.io/badge/JDK-stock%2C%20unpatched-brightgreen)](https://omarmahamid.github.io/jhotreload/how-it-works/compared/)
[![Proof](https://img.shields.io/badge/proof-35%20checks-brightgreen)](https://omarmahamid.github.io/jhotreload/proof/)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![Docs](https://github.com/omarmahamid/jhotreload/actions/workflows/docs.yml/badge.svg)](https://omarmahamid.github.io/jhotreload/)

[Documentation site](https://omarmahamid.github.io/jhotreload/) · [Quick start](#quick-start) · [Attach to a running JVM](#attach-to-a-running-jvm) · [How it works](#how-it-works) · [Live simulation](https://omarmahamid.github.io/jhotreload/simulation/) · [Limits](#limits)

</div>

---

```text
$ ./attach.sh 4711 build/classes
[jhotreload] reloading the classes compiled into [build/classes]
[jhotreload] 13 classes that were already loaded are now reloadable

$ javac -d build/classes demo/Greeter.java
[jhotreload] RELOADED demo.Greeter v1 [+method shout()Ljava/lang/String;, +method lambda$shout$0()Ljava/lang/String;, +field totalShoutsI, +field shoutsI, +field lastShoutLjava/lang/String;]
```

The JVM was started without the agent. The edit added a method, a lambda and three fields. The `Greeter` objects that were already in memory kept their state and can run the new method.

| Measured on one Spring Boot 4 service, JDK 25, 159 classes, one laptop | |
|---|---|
| Attach to the running JVM and make its 159 loaded classes reloadable | **2.06 s** |
| Compile an edit to two classes | 0.65 s |
| The edit is live after the compiler finishes | **0.19 s** |
| Process ID before and after | the same |

![A loaded class holds only stubs. Each stub jumps to the current version class, which holds the code. The object and its state are never replaced.](docs/assets/mechanism.svg)

## Why it works

The JVM freezes the shape of a class once it is loaded. HotSwap can replace method bodies and nothing else. JHotReload does not fight that rule. It leaves the loaded class with no code in it.

| | What JHotReload does | What it avoids |
|---|---|---|
| **Code lives outside the class** | Every method becomes a stub that jumps to the current version | Asking the JVM to redefine a class it has frozen |
| **A reload is a new class** | The new bodies are defined as a hidden class, then one switch moves every jump | The "method bodies only" limit |
| **Objects are never replaced** | A field added later is kept in a map beside the object | Copying or rebuilding state |
| **Old objects get new defaults** | An added field runs its initializer the first time it is read | Nulls in objects built before the edit |
| **Constructors reload too** | `new` is a call site, and the constructor chain can run from the version classes | "Restart to change a constructor" |
| **All or nothing** | One refused class holds back the whole edit, with the reason | A JVM running half of a change |

## Quick start

Requires a JDK, 17, 21 or 25, and `curl`. The first build downloads ASM from Maven Central.

**1. Build the agent**

```bash
git clone https://github.com/omarmahamid/jhotreload.git
cd jhotreload
JDK=/path/to/jdk ./build-agent.sh
```

**2. Start your application with it**

```bash
java -javaagent:build/jhotreload-agent.jar=watch=/app/target/classes -cp /app/target/classes:... your.Main
```

**3. Compile as you always did**

Use your IDE's build, `mvn compile`, or `javac`. Write into the watched directory.

```text
[jhotreload] RELOADED your.Greeter v1 [+method shout()Ljava/lang/String;, +field shoutsI]
```

The next call runs the new code.

<details>
<summary><b>Several modules</b></summary>

Separate the directories with the path separator, `:` on Linux and macOS:

```bash
java -javaagent:build/jhotreload-agent.jar=watch=/app/core/target/classes:/app/web/target/classes ...
```

</details>

<details>
<summary><b>All options</b></summary>

| Option | Meaning |
|---|---|
| `watch=<dir>[:<dir>...]` | Required. The directories your compiler writes class files into. |
| `log=<file>` | Also write the agent's lines to this file |

Options follow the jar path and are separated by commas: `=watch=/app/target/classes,log=/tmp/jhotreload.log`.

</details>

<details>
<summary><b>Line numbers in stack traces</b></summary>

Reloadable code runs in hidden classes, and the JVM leaves hidden frames out of stack traces. Add these flags to see them:

```bash
-XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames
```

</details>

## Attach to a running JVM

The JVM does not have to be started with the agent.

```bash
./attach.sh <pid> /app/target/classes /tmp/jhotreload.log
```

Every loaded class that has a `.class` file in a watched directory becomes reloadable. From then on, compile into that directory.

A JVM that runs from jars works too: unpack the jars into a directory, watch it, and compile your changes into it. [The attach guide](https://omarmahamid.github.io/jhotreload/attach/) has the commands.

## What reloads

| Change | Status |
|---|---|
| Method bodies | live |
| Added and removed methods, including overrides in subclasses | live |
| Added and removed fields, instance and static | live |
| Initial values of added fields, on objects that already exist | live, run on first read |
| Constructor bodies | live |
| Added constructors, and changed `super(...)` or `this(...)` arguments | live for objects built by reloaded code |
| Lambdas and new classes | live |
| Interfaces: default, static and private method bodies, added methods | live |
| Enums and records: method bodies, added methods | live |
| Several class directories in one JVM | live |
| Added or removed enum constants, changed record components | refused, with the reason |
| Changed superclass or implemented interfaces | refused, with the reason |

Each row with code: [What reloads](https://omarmahamid.github.io/jhotreload/what-reloads/).

## How it works

1. **Stubs.** On first load, every method body is replaced by an `invokedynamic` jump to the current version of that body. A constructor keeps its `super(...)` call and jumps for the rest.
2. **Version classes.** The bodies live in a hidden class, one per version. A reload defines a new one and invalidates the call sites.
3. **Side fields.** A field added later is stored in a map attached to the object. Its initializer is cut out of the constructor and runs the first time the field is read.
4. **Constructors.** `new` on a reloadable class is an `invokedynamic` site. A constructor that did not exist at load is run from the version class, and the object is built through the nearest loaded constructor.
5. **Late attach.** A class that was loaded before the agent arrived is retransformed once to put the same stubs in. That changes method bodies only, which every JDK allows.

The docs follow one reload from the compiler to the next call: [The life of one reload](https://omarmahamid.github.io/jhotreload/how-it-works/). Or watch it step by step in the [live simulation](https://omarmahamid.github.io/jhotreload/simulation/), and edit a class yourself in the [playground](https://omarmahamid.github.io/jhotreload/playground/).

The docs also show [the real bytecode](https://omarmahamid.github.io/jhotreload/how-it-works/bytecode/) the agent writes and [where each part lives in the JVM](https://omarmahamid.github.io/jhotreload/how-it-works/jvm-map/).

## Compared with other tools

| | HotSwap | Patched JVM (DCEVM, JBR) | Context restart (DevTools) | JRebel | JHotReload |
|---|---|---|---|---|---|
| New methods and fields | no | yes | yes | yes | yes |
| Objects keep their state | yes | yes | no | yes | yes |
| Runs on a stock JDK | yes | no | yes | yes | yes |
| Frameworks notice new endpoints and beans | no | with HotswapAgent | yes | yes | **no** |
| Open source | yes | yes | yes | no | yes |

JHotReload is weaker where the bold "no" is. See [Limits](#limits).

## Proof

```bash
./prove.sh
```

The script starts a small app, recompiles it three times while it runs, and checks every row of the table above. It then runs six programs with and without the agent and compares their output, and repeats the reload on a JVM it attaches to.

| JDK | Passed | Skipped |
|---|---|---|
| 25 | 35 | 0 |
| 21 | 33 | 2 |
| 17 | 33 | 2 |

The two skipped programs use Java 25 syntax. What each check proves: [Proof](https://omarmahamid.github.io/jhotreload/proof/).

## Limits

- **No framework integration.** Spring does not serve a newly added `@GetMapping`, and does not inject through an added constructor.
- **Reflection shows the shape from first load.** A library that finds members by reflection does not see added ones.
- **Some changes need a restart.** A new superclass, a new enum constant, a new record component. They are refused with the reason.
- **It is a development tool.** Do not run it in production.

The full list: [Limits](https://omarmahamid.github.io/jhotreload/limits/). The plan for the first two: [What is next](https://omarmahamid.github.io/jhotreload/roadmap/).

## License

Apache License 2.0. The agent jar you build bundles [ASM](https://asm.ow2.io/), which is under the BSD 3-Clause licence.
