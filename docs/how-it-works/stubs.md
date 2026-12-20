# Stubs, the first-load rewrite

The first time the JVM loads a class from a watched directory, the agent rewrites it. The result is called the master. It is the only form of the class the JVM ever links against.

## What a method becomes

=== "As compiled"

    ```java
    public String greet() {
        this.greetings++;
        return "hello " + this.name + " greetings=" + this.greetings;
    }
    ```

=== "In the master"

    ```text
    public String greet() {
        aload_0
        invokedynamic greet(LGreeter;)Ljava/lang/String;   // bootstrap: ReloadRuntime.master
        areturn
    }
    ```

The method keeps its name, descriptor, modifiers, annotations and parameter names. Its body is one `invokedynamic` instruction that passes the receiver and the arguments on.

So everything outside sees the class as it was: a subclass can override the method, a framework finds its annotations, a library can call it. Only the code is elsewhere.

## What else changes

| Change | Why |
|---|---|
| A private field `$$sideFields` is added | It points to the map that holds fields added later |
| Instance fields lose `final` | A constructor body that runs outside the class must be able to assign them |
| The static initializer first registers the class | The registry needs the class's own lookup to define version classes inside it |
| A constructor keeps its code up to `super(...)` or `this(...)`, then jumps | The JVM requires that call to be inside the constructor. Everything after it can move out. |

Interfaces get stubs for their default, static and private methods. They get no side-field pointer, because an interface has no instance fields.

## What is left alone

- Abstract and native methods. They have no body to move.
- Annotation types.
- A class the agent fails to rewrite. It is logged and runs as compiled.

## The safety check

Before the master is handed to the JVM, the agent writes the first version class from the same class file. If that fails, the class is left as compiled and logged. A class is never loaded as stubs without code behind them.

## Registration without waiting

A stub can run before its class's static initializer has finished. This happens when a superclass's static initializer builds an instance of the subclass. So a class is also registered the first time anything needs it, through a private lookup the agent takes on the class. Whichever comes first wins, and the other finds the work done.
