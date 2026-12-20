# Compared with other tools

There are four common ways to see a Java change without a full restart. This page says what each one does, as their own documentation describes them, and where JHotReload sits.

## The four

**HotSwap.** Built into every JDK. A debugger or agent calls `redefineClasses`, and the JVM swaps method bodies. It accepts nothing that changes the shape of a class: no new method, no new field.

**Enhanced class redefinition.** A modified JVM, DCEVM and later the JetBrains Runtime with `-XX:+AllowEnhancedClassRedefinition`, lifts that limit inside the JVM itself. It needs that JVM. The JDK you deploy on does not have it.

**Restart the application context.** Spring Boot DevTools watches the classpath and restarts the application in the same JVM with a fresh class loader. It is a restart: objects and their state are rebuilt.

**JRebel.** A commercial agent. It reloads class changes and, in addition, integrates with dozens of frameworks and application servers so that they notice the change.

## Side by side

| | HotSwap | Enhanced redefinition | Context restart | JRebel | JHotReload |
|---|---|---|---|---|---|
| Method bodies | yes | yes | yes | yes | yes |
| New methods and fields | no | yes | yes | yes | yes |
| Objects keep their state | yes | yes | no | yes | yes |
| Runs on a stock JDK | yes | no | yes | yes | yes |
| Frameworks notice new endpoints and beans | no | with HotswapAgent | yes, it restarts them | yes | no |
| Open source | yes | yes | yes | no | yes |

## Where JHotReload is weaker

Be clear about this before you choose it.

- **No framework integration.** A new `@GetMapping`, a new bean, a changed injection point: Spring does not see them. JRebel and a context restart both handle these.
- **Reflection shows the first-load shape.** A library that discovers members by reflection, such as a JSON mapper looking for getters, does not find an added one.
- **Some shape changes need a restart.** A new superclass, a new enum constant, a new record component.

The full list is on the [Limits](../limits.md) page, and the plan for the first two is on [What is next](../roadmap.md).

## Where it is different

- **It changes no loaded class.** The other in-place tools ask the JVM to redefine a class on every change. JHotReload moves the code out once, and a reload after that defines a new class and switches a pointer.
- **It can arrive late.** A JVM that was started without it can still be made reloadable.
- **It is small.** About three thousand lines of Java and one bundled library, ASM.
