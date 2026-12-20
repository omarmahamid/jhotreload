# The bytecode, before and after

This page shows what the agent really produces. The listings are the output of `javap -c` on the classes the agent wrote for one small class, with constant-pool numbers left as printed.

## The class

```java
package shop;

public class Cart {

    private final String owner;
    private int items;

    public Cart(String owner) {
        this.owner = owner;
    }

    public String add(int count) {
        this.items += count;
        return this.owner + " has " + this.items;
    }
}
```

## Three classes from one

```mermaid
flowchart LR
    A["Cart.class<br/>as javac wrote it"] --> B["the loaded class<br/>shop.Cart"]
    A --> C["the version class<br/>shop.Cart$$v0"]
    B -. "jumps into" .-> C
```

=== "1. As compiled"

    ```text
    public class shop.Cart {
      private final java.lang.String owner;
      private int items;

      public shop.Cart(java.lang.String);
        Code:
           0: aload_0
           1: invokespecial #1    // Method java/lang/Object."<init>":()V
           4: aload_0
           5: aload_1
           6: putfield      #7    // Field owner:Ljava/lang/String;
           9: return

      public java.lang.String add(int);
        Code:
           0: aload_0
           1: dup
           2: getfield      #13   // Field items:I
           5: iload_1
           6: iadd
           7: putfield      #13   // Field items:I
          10: aload_0
          11: getfield      #7    // Field owner:Ljava/lang/String;
          14: aload_0
          15: getfield      #13   // Field items:I
          18: invokedynamic #17,  0   // InvokeDynamic #0:makeConcatWithConstants:(Ljava/lang/String;I)Ljava/lang/String;
          23: areturn
    }
    ```

=== "2. The loaded class"

    ```text
    public class shop.Cart {
      private java.lang.String owner;
      private int items;
      private volatile transient java.util.concurrent.ConcurrentHashMap $$sideFields;

      public shop.Cart(java.lang.String);
        Code:
           0: aload_0
           1: invokespecial #20   // Method java/lang/Object."<init>":()V
           4: aload_0
           5: aload_1
           6: invokedynamic #32,  0   // InvokeDynamic #0:$$init:(Lshop/Cart;Ljava/lang/String;)V
          11: return

      public java.lang.String add(int);
        Code:
           0: aload_0
           1: iload_1
           2: invokedynamic #38,  0   // InvokeDynamic #1:add:(Lshop/Cart;I)Ljava/lang/String;
           7: areturn

      static {};
        Code:
           0: invokestatic  #43   // Method java/lang/invoke/MethodHandles.lookup:()Ljava/lang/invoke/MethodHandles$Lookup;
           3: invokestatic  #47   // Method jhotreload/ReloadRuntime.register:(Ljava/lang/invoke/MethodHandles$Lookup;)V
           6: return
    }
    ```

=== "3. The version class"

    ```text
    public final class shop.Cart$$v0 {
      public static void $$init(shop.Cart, java.lang.String);
        Code:
           0: aload_0
           1: aload_1
           2: invokedynamic #19,  0   // InvokeDynamic #0:owner:(Lshop/Cart;Ljava/lang/String;)V
           7: return

      public static void $$delegation(jhotreload.Delegation, java.lang.String);
        Code:
           0: aload_0
           1: invokedynamic #32,  0   // InvokeDynamic #1:delegate:(Ljhotreload/Delegation;)V
           6: aload_0
           7: aload_1
           8: invokedynamic #40,  0   // InvokeDynamic #2:arguments:(Ljhotreload/Delegation;Ljava/lang/String;)V
          13: return

      public static java.lang.String add(shop.Cart, int);
        Code:
           0: aload_0
           1: dup
           2: invokedynamic #47,  0   // InvokeDynamic #3:items:(Lshop/Cart;)I
           7: iload_1
           8: iadd
           9: invokedynamic #50,  0   // InvokeDynamic #0:items:(Lshop/Cart;I)V
          14: aload_0
          15: invokedynamic #53,  0   // InvokeDynamic #3:owner:(Lshop/Cart;)Ljava/lang/String;
          20: aload_0
          21: invokedynamic #47,  0   // InvokeDynamic #3:items:(Lshop/Cart;)I
          26: invokedynamic #65,  0   // InvokeDynamic #4:makeConcatWithConstants:(Ljava/lang/String;I)Ljava/lang/String;
          31: areturn
    }
    ```

## Reading the loaded class

| Line | What changed, and why |
|---|---|
| `private java.lang.String owner` | `final` is gone, so that a constructor body outside the class can assign the field |
| `$$sideFields` | The pointer to this object's side map. Null until the object gets a field that was added later. |
| Constructor, offsets 0 to 1 | Unchanged. The JVM requires `super()` to be here. |
| Constructor, offset 6 | Everything after `super()` is now one jump to `$$init`, with the object and the argument |
| `add`, offset 2 | The whole body is one jump, with the receiver and the argument passed on |
| `static {}` | Registers the class with the agent, handing over its own lookup |

## Reading the version class

| Line | What it is |
|---|---|
| `add(shop.Cart, int)` | The body of `add`, static, with the receiver as argument 0 |
| `invokedynamic items:(Lshop/Cart;)I` | Was `getfield items`. A field read that asks which field exists now. |
| `invokedynamic items:(Lshop/Cart;I)V` | Was `putfield items` |
| `invokedynamic makeConcatWithConstants` | Untouched. It is the JDK's own string concatenation. |
| `$$init(shop.Cart, String)` | The constructor's body: `this.owner = owner` |
| `$$delegation(Delegation, String)` | The constructor's part before the body. It reports that this constructor calls `Object()` and with which arguments. Used only when a constructor has to be run from the version classes. |

Slot 0 is the same in the original and in the version class: `this` became the first argument. So the instructions between the jumps are copied without renumbering a single local variable.

## Who links each jump

Every `invokedynamic` names a bootstrap method. The JVM calls it once, the first time the instruction runs, and it returns the call site.

| The jump | Bootstrap in `jhotreload.ReloadRuntime` | Decides |
|---|---|---|
| A stub in the loaded class | `master` | Which version's body runs for this receiver |
| A method call in reloaded code | `invoke` | Whether the method was loaded or added, then which body |
| A field read or write in reloaded code | `field` | The real field or the side map |
| `new` in reloaded code | `instantiate` | The loaded constructor or a build from the version classes |
| The two in `$$delegation` | `delegation`, `argumentsForTheBody` | Nothing. They record what the constructor passes on. |

What a call site does after it is linked: [The life of a call site](call-site.md).

## Try it

Run any program of yours under the agent with hidden frames shown, and make it throw:

```bash
java -javaagent:build/jhotreload-agent.jar=watch=/app/target/classes \
     -XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames -cp /app/target/classes your.Main
```

The stack trace then shows both halves of a call: the stub, `shop.Cart.add`, and the body, `shop.Cart$$v0.add`, with its line number.
