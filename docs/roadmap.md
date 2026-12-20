# What is next

Two gaps matter more than all others. They are one problem in two layers.

## The problem

A framework learns about your classes by reflection, at start-up, and remembers what it found.

| Layer | What is wrong today |
|---|---|
| Truth | Reflection describes a class as it was first loaded. An added method, field, constructor or annotation is not there. |
| Notice | Even with the truth available, the framework does not look again. |

So a reloaded controller with a new `@GetMapping` has working code that nothing routes to.

## Step 1: a reload event and a Spring adapter

After each reload the agent already knows exactly what changed, because it parsed the new class file. Step 1 hands that to an adapter that drives Spring's public API.

| Edit | What the adapter does |
|---|---|
| A new or changed `@RequestMapping` method | Registers the mapping with Spring MVC |
| A new `@Autowired` or `@Value` field on a live bean | Resolves the dependency and assigns the field |
| An added method called on a proxied bean | Runs it on the proxy's target, not on the proxy |

This needs no change to how reflection behaves. It covers the edits made most often in a Spring service.

## Step 2: reflection that tells the truth

An adapter cannot help a library that calls reflection directly and then calls what it found. A JSON mapper looks for getters. If reflection does not list the new getter, no adapter can make the mapper write the field.

Step 2 makes `getDeclaredMethods()` and its relatives answer from the agent's registry, with objects that can be invoked. It reaches into JDK internals and differs between JDK versions, so it will target JDK 25 first.

## Not planned

- **An adapter for every framework.** Adapters are added when a framework in real use needs one.
- **Changing the superclass or the interface list in place.** The JVM's own type checks depend on them.
- **Production use.**

## Also open

| Topic | Idea |
|---|---|
| One command from edit to live | A watcher that compiles a saved source file itself, with the classpath of the running JVM |
| Line numbers without flags | Version classes with real names in place of hidden ones |
| Enum constants and record components | Possible in part. Not designed yet. |
| Memory | Drop versions that nothing can reach |
