# What reloads

Each section shows an edit, and what the running JVM does with it. Every case on this page is checked by [the proof](proof.md).

## Method bodies, added methods, added fields

=== "Before"

    ```java
    public class Greeter {

        private final String name;
        private int greetings;

        public Greeter(String name) {
            this.name = name;
        }

        public String greet() {
            this.greetings++;
            return "hello " + this.name + " greetings=" + this.greetings;
        }
    }
    ```

=== "After"

    ```java
    public class Greeter {

        private static int totalShouts;

        private final String name;
        private int greetings;
        private int shouts;

        public Greeter(String name) {
            this.name = name;
        }

        public String greet() {
            this.greetings++;
            return "hi " + this.name + " greetings=" + this.greetings + " style=" + style();
        }

        public String shout() {
            this.shouts++;
            totalShouts++;
            Supplier<String> exclaimed = () -> this.name + "!";
            return exclaimed.get() + " shouts=" + this.shouts + "/" + totalShouts;
        }

        protected String style() {
            return "plain";
        }
    }
    ```

A `Greeter` built before the edit keeps counting from where it was: `greetings=7` becomes `greetings=8`, in the same object. The new method, both new fields and the lambda work on it.

A subclass that overrides `shout()` or `style()` in the same edit is called correctly, even though neither method existed when the classes were loaded.

## Initial values of added fields

```java
public class Counter {

    private static final List<String> CREATED = new ArrayList<>();   // added

    private final String label;
    private int ticks;
    private final List<String> history = new ArrayList<>();          // added
    private int step = 2;                                            // added
```

An object built before the edit never ran these initializers. It gets them anyway: the first time such a field is read, its initializer runs for that object. So `history` is a list and `step` is 2, on a `Counter` that is older than both fields.

The same holds for a static field: `CREATED` is initialized the first time it is read.

!!! note
    The initializer must depend on nothing but the object. `private int limit = computeFrom(someConstructorArgument)` cannot be run later, so that field starts at zero or null on old objects.

## Constructors

=== "Changed body"

    ```java
    public Counter(String label) {
        this.label = label.toUpperCase();   // changed
        CREATED.add(this.label);            // added
    }
    ```

    Objects built after the reload run the new body.

=== "Added constructor"

    ```java
    public Counter(String label, int start) {
        this(label);
        this.ticks = start;
    }
    ```

    `new Counter("late", 10)` works in reloaded code, though the loaded class has no such constructor.

=== "Added in a class and its superclass"

    ```java
    public class Badge {
        public Badge(String text, int stars) {              // added
            this.text = text + "*".repeat(stars);
        }
    }

    public class GoldBadge extends Badge {
        public GoldBadge(String text, int stars, boolean shiny) {   // added
            super(shiny ? text.toUpperCase() : text, stars);
            this.shiny = shiny;
        }
    }
    ```

    `new GoldBadge("ace", 3, true)` builds one object through both new constructors.

=== "Changed super(...) arguments"

    ```java
    public GoldBadge(String text) {
        super(text + " through the new super call");   // changed
    }
    ```

    Objects built by reloaded code get the new argument.

## Interfaces

```java
public interface Shape {

    double area();

    String describe();                    // added, abstract

    default String unit() {
        return "mm";                      // was "cm"
    }

    default String label() {              // added
        return "shape:" + describe();
    }
}
```

A class that implements `describe()` in the same edit is reached through the interface. Default, static and private interface methods reload like class methods.

## Enums and records

```java
public enum Level {
    LOW, HIGH;

    String text() { return "v2-" + name(); }   // changed
    int weight() { return ordinal() * 10; }    // added
}

public record Point(int x, int y) {
    String show() { return this.x + "," + this.y + "!"; }   // changed
    int sum() { return this.x + this.y; }                   // added
}
```

Method bodies and added methods reload. The constants of an enum and the components of a record are part of the shape the JVM froze, so a change to them is refused.

## What is refused

| Edit | The agent says |
|---|---|
| Add or remove an enum constant | `needs restart: enum constants changed from [LOW, HIGH] to [LOW, MEDIUM, HIGH]` |
| Change a record's components | `needs restart: record components changed from ... to ...` |
| Change the superclass | `needs restart: superclass changed from ... to ...` |
| Change the implemented interfaces | `needs restart: implemented interfaces changed from ... to ...` |
| Turn a class into an interface, an enum or a record | `needs restart: it is no longer the same kind of type` |

When one class in an edit is refused, every class compiled with it is held back. The JVM keeps running the previous version of all of them. It never runs half of an edit.
