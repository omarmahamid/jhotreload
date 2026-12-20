# Attaching late

The design rests on rewriting a class as it loads. A JVM that is already running has loaded its classes without the agent. This page shows how the agent catches up.

## One retransformation

The JDK lets an agent change the method bodies of a loaded class. It does not let it add a field or a method. Stubs are method bodies. So for each loaded class that has a class file in a watched directory, the agent asks the JVM to retransform it, once:

```mermaid
sequenceDiagram
    participant A as attach.sh
    participant J as Running JVM
    participant G as Agent, now inside it
    participant R as Registry

    A->>J: load the agent jar
    J->>G: agentmain
    G->>G: start the watcher
    loop each loaded class with a file in a watched directory
        G->>J: retransform this class
        J->>G: here are its original bytes
        G->>R: write and define version 0, register the class
        G-->>J: the same class, with stubs for bodies
    end
    G->>G: log how many classes are now reloadable
```

The order inside the loop matters. Version 0 is defined and the class is registered before the stubs are handed back. A thread that runs a stub the instant it appears finds the code it needs.

A thread that is inside a method while its class is retransformed finishes on the original code. The JVM guarantees that for any redefinition.

## What cannot be done to a loaded class

| At first load the agent | After a late attach |
|---|---|
| Adds the `$$sideFields` field | Keeps added fields in a weak map from object identity to values |
| Removes `final` from instance fields | Writes final fields through a reflective setter with access forced |
| Registers the class from its static initializer | Registers it directly, through a private lookup |

A record's final fields cannot be written from outside its constructor by any supported means. So a record that was loaded before the attach keeps its constructors, and a change to them is refused.

## Failure stays small

Each class is retransformed on its own. If the JVM rejects one, or its version class does not verify, that class stays exactly as loaded and is logged. The others proceed.

A class that loads after the attach never sees any of this. It is rewritten at first load like any other.

## The attach itself

`attach.sh` runs a small program from the agent jar. It uses the JDK's attach API to ask the target JVM to load the same jar. Nothing is installed in the target, and nothing stays behind when it exits except the classes the agent made.
