# Version classes and call sites

The code of a reloadable class lives in version classes. This page shows what one looks like, and how a call finds the right one.

## What a version class is

For each version of `Greeter` the agent writes a class `Greeter$$v0`, `Greeter$$v1`, and so on. Every method body becomes a static method that takes the receiver as its first argument.

=== "Your source"

    ```java
    public String greet() {
        this.greetings++;
        return "hello " + this.name + " greetings=" + this.greetings + " style=" + style();
    }
    ```

=== "In the version class, as Java"

    ```java
    public static String greet(Greeter self) {
        FIELD(self.greetings)++;
        return "hello " + FIELD(self.name) + " greetings=" + FIELD(self.greetings) + " style=" + CALL(self.style());
    }
    ```

`FIELD` and `CALL` stand for `invokedynamic` instructions. Inside a version class, every access to a reloadable class goes through one:

| In your code | In the version class | Linked by |
|---|---|---|
| Call a method of a reloadable class | `invokedynamic` | `ReloadRuntime.invoke` |
| Read or write a field of a reloadable class | `invokedynamic` | `ReloadRuntime.field` |
| `new` on a reloadable class | `invokedynamic` | `ReloadRuntime.instantiate` |
| Anything on a JDK or library class | The original instruction | The JVM |

So code that calls a method added an hour ago does not fail to link. The call site asks at run time what exists now.

## Hidden, and inside the class

A version class is defined as a hidden class and as a nestmate of the class it belongs to. Two things follow.

- It may touch the private members of its class, as the original code did.
- It has no name that other code can depend on, so nothing outside the agent can hold on to an old version by name.

## How a call site decides

Each `invokedynamic` instruction owns a call site. The first time it runs, it links:

```mermaid
flowchart TD
    A["call site runs for the first time,<br/>or after a reload"] --> B{"does the answer depend<br/>on the receiver's class?"}
    B -- "no: static, private, field" --> C["bind the target for every receiver"]
    B -- "yes: virtual call" --> D["find the body for this receiver's class,<br/>remember it for that class"]
    C --> E["guard the target with the epoch"]
    D --> E
    E --> F["later calls run the target directly,<br/>the JIT inlines it"]
    F -- "a reload invalidates the epoch" --> A
```

The epoch is one `SwitchPoint` for the whole JVM. A reload publishes every new version, then invalidates it. The JIT treats a valid `SwitchPoint` as a constant, so between reloads it can compile and inline through a call site. After a reload each site relinks once, on its next use.

## A reload is all or nothing

All classes of one compile are prepared first. If any is refused, none is published. If all are fine, they are published together and the epoch is invalidated once. After the switch, every call site links against the same set of versions.

A method that is running during the switch finishes on the code it started with. Its next call uses the new version.
