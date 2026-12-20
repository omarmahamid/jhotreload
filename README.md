# hotreload-proof

A proof of concept: a Java agent that applies structural code changes to a running JVM on a stock JDK. New methods, fields, lambdas and classes go live without a restart, and existing objects keep their state. It does not use `Instrumentation.redefineClasses`, so it is not bound by HotSwap's "method bodies only" limit.

## How it works

The JVM freezes the shape of a class once it is loaded. The agent never changes a loaded class. It moves the code out of the class the first time it loads:

1. **Stubs.** On first load, every method body is replaced by an `invokedynamic` jump to the current version of that body.
2. **Version classes.** The bodies live in a hidden class, one per version. A reload defines a new hidden class and invalidates the call sites.
3. **Side fields.** A field added later is stored in a map attached to the object through one spare field added on first load.

Calls and field accesses between reloadable classes also go through `invokedynamic`, so they bind to whatever exists now. The JIT inlines them until the next reload.

A class is reloadable when its `.class` file is in the watched directory. The agent polls that directory and applies a change once the compiler has finished writing.

## Run the proof

Requires a JDK (tested on 17, 21 and 25) and `curl`. The first build downloads ASM from Maven Central.

```bash
./prove.sh
```

The script starts a small app on v1, recompiles v2 over it while it runs, and checks that the added method, fields, lambda, new class and subclass overrides are live and that object state survived.

Choose a JDK with `JDK=/path/to/jdk ./prove.sh`.

## Use it on your own app

```bash
./build-agent.sh
java -javaagent:build/hotreload-agent.jar=watch=/absolute/path/to/classes -cp /absolute/path/to/classes:... your.Main
```

Recompile into the watched directory. The agent logs each class it reloads, refuses, or holds back.

## Limits

- Constructor and static-initializer bodies are frozen. A body-only change there is not detected.
- An added field starts at zero or null on existing objects. Its initializer does not run.
- A change to the superclass, the interfaces or the constructor signatures is refused, and the whole change is held back.
- Reflection shows the shape from first load, so frameworks do not see added methods, fields or annotations. For example, Spring does not serve a newly added `@GetMapping`.
- A new override of a method inherited from a library class is invisible to library callers.
- Interfaces, enums and records are left as compiled.
- Stack traces through reloaded code lose their line numbers, because the JVM hides hidden-class frames by default.
- One class loader per class name is assumed.
- Old versions are kept in memory.
