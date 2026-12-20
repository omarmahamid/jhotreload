# JHotReload

A Java agent that applies code changes to a running JVM on a stock JDK. Recompile a class and the change is live: new methods, fields, constructors, lambdas and classes, with no restart, and existing objects keep their state.

It is not bound by HotSwap's "method bodies only" limit, and it needs no patched JDK. Start the JVM with it, or attach it to a JVM that is already running.

## What reloads

| Change | Status |
|---|---|
| Method bodies | live |
| Added and removed methods, including overrides in subclasses | live |
| Added and removed fields, instance and static | live |
| Initial values of added fields, on objects that already exist | live, run on first read |
| Constructor bodies | live for objects built after the reload |
| Added constructors, and changed `super(...)` or `this(...)` arguments | live for objects built by reloadable code |
| Lambdas and new classes | live |
| Interfaces: default, static and private method bodies, added methods | live |
| Enums: method bodies, added methods and fields | live |
| Records: method bodies, added methods | live |
| Several class directories in one JVM | live |
| A JVM that was started without the agent | attach to it, then all of the above |
| Added or removed enum constants, changed record components | refused, with the reason |
| Changed superclass or implemented interfaces | refused, with the reason |

When one class in a change is refused, the whole change is held back, so the JVM never runs half of an edit.

## How it works

The JVM freezes the shape of a class once it is loaded, so the agent moves the code out of the class. Started with the JVM, it does that the first time a class loads and never touches a loaded class. Attached later, it retransforms each loaded class once to put the same stubs in, which changes method bodies only and so is allowed by every JDK. After that a reload works the same way in both cases:

1. **Stubs.** On first load, every method body is replaced by an `invokedynamic` jump to the current version of that body. A constructor keeps its `super(...)` call and jumps for the rest.
2. **Version classes.** The bodies live in a hidden class, one per version. A reload defines a new hidden class and invalidates the call sites.
3. **Side fields.** A field added later is stored in a map attached to the object through one spare field added on first load. Its initializer is cut out of the constructor and runs the first time the field is read.
4. **Constructors.** `new` on a reloadable class is an `invokedynamic` site. A constructor that did not exist at load, or whose `super(...)` arguments changed, is run from the version class: the arguments are evaluated there, the object is built through the nearest unchanged constructor, and the remaining bodies run on it.

Calls and field accesses between reloadable classes also go through `invokedynamic`, so they bind to whatever exists now. The JIT inlines them until the next reload.

A class is reloadable when its `.class` file is in a watched directory. The agent polls those directories and applies a change once the compiler has finished writing.

## Run the proof

Requires a JDK (17, 21 or 25) and `curl`. The first build downloads ASM from Maven Central.

```bash
./prove.sh
```

The script starts a small app on v1, recompiles v2, v3 and v4 over it while it runs, and checks each row of the table above, that object state survived, and that a refused change left the app running on the previous version. It then runs the programs in `demo/same-as-plain` with and without the agent and compares their output, and repeats the reload on a JVM it attaches to. That is 35 checks on JDK 25; two need JDK 25 syntax and are skipped on 17 and 21.

Choose a JDK with `JDK=/path/to/jdk ./prove.sh`.

## Use it on your own app

```bash
./build-agent.sh
java -javaagent:build/jhotreload-agent.jar=watch=/absolute/path/to/classes -cp /absolute/path/to/classes:... your.Main
```

Watch several directories by separating them with the path separator, `:` on Linux and macOS:

```bash
java -javaagent:build/jhotreload-agent.jar=watch=/app/core/target/classes:/app/web/target/classes ...
```

Recompile into a watched directory. The agent logs each class it reloads, refuses, or holds back. Add `,log=/path/to/file` to the options to write those lines to a file as well.

## Attach to a running JVM

```bash
./attach.sh <pid> /absolute/path/to/classes
./attach.sh <pid> /app/core/target/classes:/app/web/target/classes /tmp/jhotreload.log
```

Every loaded class that has a `.class` file in a watched directory becomes reloadable. The JVM can load its classes from jars: unpack them into a directory, watch it, and compile your changes into it.

To see line numbers of reloaded code in stack traces, add `-XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames`.

## Limits

- Reflection shows the shape from first load. Frameworks do not see added methods, fields, constructors or annotations. For example, Spring does not serve a newly added `@GetMapping`, and does not inject through an added constructor.
- An object built by reflection uses the `super(...)` arguments its constructor was loaded with. The rest of the constructor is current.
- An added method called on a subclass proxy, such as a Spring CGLIB proxy, runs on the proxy object and not on its target.
- A static initializer runs once, at load. A reload does not assign the static fields that already have a value.
- An added field starts at zero or null on existing objects when its initial value depends on a local variable or follows a branch in the constructor.
- A lambda inside a static initializer or inside `super(...)` arguments is bound by the name the compiler gave it. Adding another lambda earlier in the class can rebind it.
- Instance fields are no longer `final` to the JVM or to reflection.
- A new override of a method inherited from a library class is invisible to library callers.
- Annotation types are left as compiled.
- A record that was loaded before the agent attached keeps its constructors. A change to them is refused.
- A superclass that is not reloadable runs its constructor before the fields a reloaded constructor assigns ahead of `super(...)`.
- A constructor that reads a local variable it assigned before `super(...)` makes its class not reloadable.
- Without the flags above, stack traces through reloaded code lose their line numbers, because the JVM hides hidden-class frames.
- One class loader per class name is assumed.
- Old versions are kept in memory.
