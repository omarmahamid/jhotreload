# Limits

What JHotReload does not do. Read this before you rely on it.

## Frameworks and reflection

| Limit | Example |
|---|---|
| Reflection shows a class as it was first loaded | `getDeclaredMethods()` does not list an added method |
| Frameworks do not see added members or annotations | Spring does not serve a newly added `@GetMapping`, and does not inject through an added constructor |
| A library that finds members by reflection misses added ones | A JSON mapper does not write a field added to a class |
| An added method called on a subclass proxy runs on the proxy object | With a Spring CGLIB proxy, the method sees the proxy's empty fields, not the target's |
| A new override of a method inherited from a library class is invisible to library callers | You add `toString()` to a class that had none: a direct call sees it, string concatenation and `String.valueOf` do not |

These are the largest gap. The plan for them is on [What is next](roadmap.md).

## Changes that need a restart

The agent refuses these and says why. The JVM keeps running the previous version.

- A different superclass, or a different list of implemented interfaces.
- An added or removed enum constant.
- A changed record component.
- A class that becomes an interface, an enum or a record, or the reverse.

## Things that work differently

| Limit | Detail |
|---|---|
| A static initializer runs once, at load | A reload does not assign static fields that already have a value. A static field added later is initialized on first read. |
| An added field can start at zero or null on old objects | When its initial value needs a constructor parameter or a local variable, or follows a branch. See [Fields added later](how-it-works/fields.md). |
| An object built by reflection uses the loaded `super(...)` arguments | The rest of its constructor is current |
| A superclass that is not reloadable runs its constructor early | Before the fields a reloaded constructor assigns ahead of `super(...)` |
| Instance fields are no longer `final` | To the JVM and to reflection. The compiler still enforces `final` in your source. |
| A lambda inside a static initializer or inside `super(...)` arguments is bound by its compiler-given name | Adding another lambda earlier in the class can rebind it |
| Stack traces lose the lines of reloaded code | Unless you add `-XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames` |

## Classes that are left alone

- Annotation types.
- A constructor that reads a local variable it assigned before `super(...)` makes its class not reloadable. The class runs as compiled.
- After a late attach, a record keeps the constructors it was loaded with.

## Scale and environment

- One class loader per class name is assumed. Two applications in one JVM that each load their own copy of a class are not supported.
- Old versions are kept in memory. Each reload of a class adds one small hidden class.
- The watcher polls every 150 ms. A change is applied once two scans agree, so it is live 150 to 300 ms after the last file is written.
- It is a development tool. It has not been run in production, and it should not be.
