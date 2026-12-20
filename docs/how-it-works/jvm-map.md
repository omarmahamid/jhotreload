# Inside the JVM

Where each piece of JHotReload lives while your application runs, which thread touches it, and which JDK feature it is built on.

## The map

![A map of the JVM. Application threads run stubs in the loaded class. Call sites jump to the current version class. The watcher thread defines new versions and invalidates the epoch.](../assets/jvm-map.svg)

Read it in two passes. Solid lines are the **life of a call**: an application thread runs a stub in the loaded class, the stub's call site jumps into the current version class, and that code works on the object. Dashed lines are the **life of a reload**: the watcher thread defines a new version class, tells the registry, and invalidates the epoch, which makes every call site ask the registry again.

## What lives where

| Thing | Where | How many | Lifetime |
|---|---|---|---|
| The loaded class, `Cart` | Class space, defined by your class loader | One | As long as the class loader |
| A version class, `Cart$$v3` | Class space, hidden, a nestmate of `Cart` | One per compile of that class | Kept |
| A call site | Heap, owned by the class that contains the `invokedynamic` | One per instruction | As long as that class |
| The epoch | Heap | One for the whole JVM | Replaced at every reload |
| The registry | Heap, in the agent | One | The JVM's |
| A side map | Heap, reachable from its object | One per object that has an added field | Collected with the object |
| The agent's classes | Class space, on the system class path | About fifty, plus the bundled ASM | The JVM's |

## Which thread does what

| Thread | Does | Never does |
|---|---|---|
| Your application threads | Run stubs. Link a call site the first time they pass through it, and again after a reload. Run field initializers on first read. | Wait for a reload |
| `jhotreload-watcher`, a daemon thread | Scans the directories, reads changed files, writes and defines version classes, publishes them, invalidates the epoch | Run your code |
| `Attach Listener`, only during a late attach | Loads the agent and retransforms the loaded classes, one at a time | Stay busy afterwards |

The watcher does the work of a reload on its own thread. Application threads are not asked to wait for it. A thread that is inside a method finishes that method on the code it started with. Its next call goes through a call site, sees the invalid epoch, and links to the new version.

## The JDK features underneath

Nothing here is a patched JVM or a private flag. Each row is a public JDK API, with one exception that is named.

| JDK feature | Since | JHotReload uses it for |
|---|---|---|
| `java.lang.instrument` class file transformers | 5 | Rewriting a class into stubs as it loads |
| `invokedynamic`, `CallSite`, `MethodHandle` | 7 | Every jump from a stub or from reloaded code |
| `MutableCallSite` | 7 | A call site whose target can be set again |
| `SwitchPoint` | 7 | The epoch: one switch that turns every linked site back into an unlinked one |
| Nestmates | 11 | Letting a version class use the private members of its class |
| `MethodHandles.privateLookupIn` | 9 | Registering a class without waiting for its static initializer |
| `VarHandle` | 9 | Installing an object's side map with one compare-and-set |
| Hidden classes with class data | 16 | Version classes |
| `Instrumentation.retransformClasses` | 6 | Putting stubs into classes that were loaded before a late attach |
| The attach API, `com.sun.tools.attach` | 6 | `attach.sh` |
| `sun.reflect.ReflectionFactory` | unsupported API | Creating an object through an ancestor's constructor, as serialization does |

The one feature JHotReload does not use for reloading is `redefineClasses`, the call behind HotSwap. A late attach retransforms each class once to install the stubs. No reload after that redefines anything.
