# Proof

Every claim on this site is checked by a script in the repository. Run it yourself:

```bash
JDK=/path/to/jdk ./prove.sh
```

It builds the agent, runs four stages, and prints one line per check.

## Stage 1: a running app, recompiled three times

A small app starts on version 1, compiled with `--release 17`. While it runs, versions 2, 3 and 4 are compiled over it with the JDK's default target. So the build and the recompile target different class-file versions, as they often do in real projects.

| Check | What it proves |
|---|---|
| v1 code ran first | The app works under the agent before any reload |
| Added method, instance field, static field, lambda and new class are live | The basics |
| Added object field keeps its value between calls | Side fields hold state |
| Subclass overrides of an added and an existing method are live | Dispatch for methods the JVM does not know |
| Added fields run their initializers on an object built before the reload | Lazy initial values |
| A changed constructor body and an added `this(...)` constructor run for new objects | Constructor reload |
| Added constructors chained through `super(...)` of two classes build a new object | The constructor chain is run from version classes |
| An added constructor of an inner class sees its outer object | Fields assigned before `super(...)` |
| Interface default body, added default method and added abstract method are live | Interfaces |
| Enum method body and added enum method are live | Enums, and a second watched directory |
| Record method body and added record method are live | Records |
| Changed `super(...)` arguments of a loaded constructor apply to new objects | Version 3 |
| A change the JVM cannot take is refused with its reason | Version 4 adds an enum constant |
| Nothing of the refused change went live | All or nothing |
| The application kept running after the refusal | A refusal is not a failure |
| Object state survived the reload | Same instance, counter continues |

## Stage 2: the same behaviour as plain Java

Six programs in `demo/same-as-plain` are run twice, without the agent and with it. The outputs must be identical. They cover the shapes that are easy to get wrong when code is moved out of a class:

| Program | Shapes |
|---|---|
| `inherited-default-and-more` | `super` calls that reach an interface default, and about twenty other shapes |
| `diamond-defaults` | Two interfaces that both provide a method |
| `local-before-super` | A local variable assigned before `super(...)`, JDK 25 |
| `branch-in-static-initializer` | `new X(a ? b : c)` in a static initializer and in an enum constant |
| `subclass-built-by-its-supertype` | A static initializer that builds an instance of a subclass |
| `assorted-shapes` | try/catch, lambdas, local and anonymous classes, long and double arguments, nested `new` |

Each of the first five failed at one point during development. An independent review found them. They are in the script so that they cannot come back.

## Stage 3: constructor order

`demo/constructor-order` is reloaded from version 1 to version 2, and its output is compared with version 2 run plainly. It checks that a reloaded constructor passes on a parameter it reassigned, and assigns fields before the superclass constructor runs.

## Stage 4: a JVM that started without the agent

The app is started with no agent. The script attaches, recompiles version 2, and repeats the main checks.

## The counts

| JDK | Passed | Skipped |
|---|---|---|
| 25.0.4 | 35 | 0 |
| 21.0.2 | 33 | 2 |
| 17.0.12 | 33 | 2 |

The two skipped programs use statements before `super(...)`, which older compilers reject.

## On a real service

The agent was also run on one Spring Boot 4 service on JDK 25, built by Maven, with 159 application classes in three modules.

| Measured | Result |
|---|---|
| Start-up with the agent | The service started in about 2.2 s, with no class left as compiled |
| Late attach to the service started from an IDE | 2.06 s, 159 loaded classes made reloadable |
| Edit: a field with an initial value on a live bean, a method added to an interface and its implementation, a method added to a record | Compiled in 0.9 s, live 0.3 s later |
| Edit: a logger added to a class that had none, log lines in three methods | Compiled in 0.65 s, live 0.19 s later |
| Process ID before and after | The same |

These are single runs on one laptop, not benchmarks. They show the order of magnitude: a change is live in well under a second after the compiler finishes.
