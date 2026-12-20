# Fields added later

An object's memory layout is fixed when its class is loaded. A field added by a later version has no room in the object. This page shows where it goes, and how it gets its initial value.

## Where an added field lives

Every reloadable class gets one extra private field at first load, `$$sideFields`. It is null until the object needs it. Then it points to a map from field to value.

```mermaid
flowchart LR
    subgraph object["a Counter object, built before the edit"]
        L["label = first"]
        T["ticks = 7"]
        S["$$sideFields"]
    end
    S --> M
    subgraph M["side map of this object"]
        H["history -> [t9]"]
        P["step -> 2"]
    end
```

Code never touches the map directly. A field access in a version class is an `invokedynamic` site, and the site decides:

| The field | The site binds to |
|---|---|
| Exists in the loaded class | The real field, through a method handle |
| Was added by a later version | A read or write of the side map |

So the same source line, `this.step`, reads a real field in one class and the side map in another, and the code does not know.

Static fields added later live in one map per class.

## Initial values

```java
private final List<String> history = new ArrayList<>();
private int step = 2;
```

The compiler puts these assignments into every constructor. An object built before the edit never ran them, because its constructor ran before they existed.

So the agent cuts each initializer out of the constructor. While it writes a version class, it finds the statements at the start of the constructor that assign a field from a value depending on nothing but the object. Each becomes a small static method, `$$initial$history(Counter)`.

The first read of an added field that has no value yet runs that method for that object and stores the result. Later reads find the value.

```mermaid
flowchart TD
    A["read this.history"] --> B{"is there a value<br/>in the side map?"}
    B -- yes --> C["return it"]
    B -- no --> D{"does this version have<br/>an initializer for it?"}
    D -- yes --> E["run it for this object,<br/>store the result once"]
    E --> C
    D -- no --> F["return zero or null"]
```

Static fields work the same way, from the static initializer.

## What cannot be cut out

| Initializer | Result on old objects |
|---|---|
| `new ArrayList<>()`, `2`, `this.other.size()` | Runs on first read |
| Uses a constructor parameter or a local variable | Zero or null |
| Comes after an `if`, a loop or a `try` in the constructor | Zero or null |
| Is missing from one of the constructors that call `super(...)` | Zero or null |

Objects built after the reload are not affected by any of this. Their constructor runs the new code and assigns the field directly.

## After a late attach

A class that was loaded before the agent attached has no `$$sideFields` field, and the JVM will not let one be added. Its added fields are kept in a map from object identity to values, held weakly, so an object that is collected takes its added fields with it.
