# Constructors

A constructor is the one piece of code the JVM does not let you move out of a class entirely. The call to `super(...)` or `this(...)` must be made by the constructor itself, on an object that does not fully exist yet. This page shows how a constructor still reloads.

## Cut at the delegation

```java
public GoldBadge(String text, int stars, boolean shiny) {
    super(shiny ? text.toUpperCase() : text, stars);   // the delegation
    this.shiny = shiny;                                // the body
}
```

The agent cuts every constructor at its `super(...)` or `this(...)` call. Field initializers are compiled into the body, so they are on the body's side of the cut.

| Part | Where it goes | Name |
|---|---|---|
| Everything after the call | A static method in the version class | `$$init` |
| Everything up to the call | A copy, as a static method in the version class | `$$delegation` |
| The loaded constructor | Keeps its original code up to the call, then jumps to the current `$$init` | |

A change to the body is therefore live for every way an object can be built, including reflection: the loaded constructor always jumps to the current body.

## `new` is a call site

In a version class, `new GoldBadge("ace", 3, true)` is one `invokedynamic` instruction. Its site decides how the object is built:

```mermaid
flowchart TD
    A["new GoldBadge(...) in reloaded code"] --> B{"was this constructor loaded,<br/>and is its delegation unchanged<br/>all the way up?"}
    B -- yes --> C["call the loaded constructor"]
    B -- no --> D["build it from the version classes"]
```

The fast path is the common one. The other path handles a constructor that was added, or whose `super(...)` arguments changed.

## Building from the version classes

The loaded class has no constructor with the new signature, and none can be added. So the agent runs the constructor chain itself:

1. Run `$$delegation` for the requested constructor. It evaluates the arguments and reports which constructor it delegates to, in this class or the superclass.
2. Repeat for that constructor, up the chain, until a class that is not reloadable is reached.
3. Create the object through that class's real constructor. `sun.reflect.ReflectionFactory` can create an instance of a subclass by running an ancestor's constructor, which is what Java serialization does.
4. Assign the fields the constructors set before their `super(...)` call.
5. Run the `$$init` bodies, innermost class first.

```mermaid
sequenceDiagram
    participant S as new GoldBadge("ace", 3, true)
    participant G as GoldBadge version
    participant B as Badge version
    participant O as Object

    S->>G: $$delegation("ace", 3, true)
    G-->>S: delegates to Badge("ACE", 3)
    S->>B: $$delegation("ACE", 3)
    B-->>S: delegates to Object()
    S->>O: create a GoldBadge through Object()
    S->>B: $$init(object, "ACE", 3)
    S->>G: $$init(object, "ace", 3, true)
```

The result is the same object, in the same order, as the plain constructor chain would produce. The proof compares the two outputs.

## Why it is not refused instead

The same source compiles to different bytecode before the `super(...)` call under different compiler settings. An inner class is the common case: its hidden reference to the outer object is assigned in that part, and the code for it changed between Java releases. A build made with `--release 17` and a recompile with the JDK default differ there, though nobody edited the constructor.

Refusing every such difference would refuse harmless recompiles. So a difference there selects the slower path, and the object is built correctly either way.

## Where the edges are

| Case | What happens |
|---|---|
| An object built by reflection, after the `super(...)` arguments changed | It uses the loaded arguments. The body is current. |
| A superclass that is not reloadable | Its constructor runs before the fields a subclass assigns ahead of `super(...)` |
| A constructor that reads a local variable assigned before `super(...)` | The class is left as compiled and logged |
| A record loaded before a late attach | Its constructors stay as loaded |
