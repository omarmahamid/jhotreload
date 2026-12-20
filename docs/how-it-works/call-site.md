# The life of a call site

Every `invokedynamic` instruction the agent writes owns one call site. A call site is a small object that holds a method handle, its target. This page follows one through its states.

## The states

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Unlinked: first run
    Unlinked --> EveryReceiver: static, private, field
    Unlinked --> OneReceiverClass: virtual call
    OneReceiverClass --> OneReceiverClass: new class
    EveryReceiver --> Unlinked: reload
    OneReceiverClass --> Unlinked: reload
```

A site that is "unlinked" still works: its target is the linking code. A reload moves every linked site back to that state by invalidating the epoch.

| State | What the target is | Cost of a call |
|---|---|---|
| Unlinked | The linking code | A lookup in the registry, then the call |
| For every receiver | The body, or the field, or the constructor, behind an epoch check | No lookup. The JIT can inline through it. |
| For one receiver class | A class check, then the body, behind an epoch check | No lookup for that class. Other classes take a map lookup. |

## What the target looks like

A linked site is three method handles deep:

```mermaid
flowchart TD
    A["invokedynamic"] --> B{"is the epoch<br/>still valid?"}
    B -- no --> R["relink:<br/>ask the registry, set a new target"]
    B -- yes --> C{"is the receiver exactly<br/>the class linked for?"}
    C -- yes --> T["the body in the current version class"]
    C -- no --> U["look the receiver's class up<br/>in this site's table,<br/>link it if it is new"]
    R --> T
```

The first check is a `SwitchPoint` guard. The JIT treats a valid switch point as a constant true, so it can drop the check from compiled code. When the switch point is invalidated, the JVM discards the compiled code that relied on it. This is what makes a reload reach code the JIT has already inlined.

The second check exists only for virtual calls. It is one comparison of the receiver's class.

## An example in time

```java
for (Shape shape : shapes) {      // a Square, a Square, a Circle, a Square
    total += shape.area();        // one invokedynamic, one call site
}
```

| Step | Receiver | The site | Result |
|---|---|---|---|
| 1 | `Square` | Unlinked. Links `Square`'s body and guards it by class. | Runs `Square$$v0.area` |
| 2 | `Square` | Class check passes | Runs it directly |
| 3 | `Circle` | Class check fails. Looks `Circle` up, remembers it in the site's table. | Runs `Circle$$v0.area` |
| 4 | `Square` | Class check passes | Runs it directly |
| | | *You recompile `Square`. The epoch is invalidated.* | |
| 5 | `Square` | Unlinked again. Links `Square$$v1`'s body. The table starts empty. | Runs `Square$$v1.area` |

## What a site asks when it links

| The site is for | It asks |
|---|---|
| A stub of a virtual method | Starting at the receiver's class: which reloadable class has a body for this method now? |
| A stub of a static or private method | The declaring class's current version |
| A call to a method from reloaded code | Was this method loaded? Then the JVM's own lookup. Was it added? Then the search above. |
| A field | Was this field loaded? Then the field. Was it added? Then the side map, with its initializer. |
| `new` | Was this constructor loaded and is its chain unchanged? Then the constructor. Otherwise a build from the version classes. |

The rules behind those answers: [Who runs which method](dispatch.md), [Fields added later](fields.md), [Constructors](constructors.md).

## Why one epoch for everything

One switch point per class would invalidate fewer sites. But a site for class A can depend on class B: a call on a subclass receiver, a field inherited from a superclass, a constructor chain. Tracking those edges exactly is where a hot-reload tool gets subtle bugs. One epoch has no such edges. Every site relinks once after a reload, on its next use, and a relink is a few map lookups.
