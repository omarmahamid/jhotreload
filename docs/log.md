# Reading the log

The agent writes one line for each class file that changed. The lines go to the JVM's standard error, and to the file named by the `log` option.

```text
[jhotreload] RELOADED demo.Greeter v1 [+method shout()Ljava/lang/String;, +field shoutsI]
```

## The statuses

| Status | Meaning | What you do |
|---|---|---|
| `RELOADED` | A new version is live. The brackets list what changed in the shape. | Nothing |
| `USED_ON_FIRST_USE` | The class is loaded but nothing has run in it yet. It will start on this version. | Nothing |
| `NOT_LOADED_YET` | The JVM has not loaded this class. It will load the new file when it needs it. | Nothing |
| `REFUSED` | The edit needs a restart. The reason follows. | Restart, or undo that part of the edit |
| `HELD_BACK` | This class was fine, but another class in the same edit was refused. | Fix the refused class |

A class whose file was rewritten with the same content is not logged.

## The list in brackets

| Entry | Meaning |
|---|---|
| `+method name(descriptor)` | A method that did not exist in the previous version |
| `-method name(descriptor)` | A method that is gone |
| `+field nameType` | A field that did not exist in the previous version |
| `-field nameType` | A field that is gone |
| `+constructor (descriptor)` | An added constructor |
| `static initializer changed, the values already assigned are kept` | The static initializer is different. It is not run again. |
| `constructor ... passes something else to super(...) or this(...), which reflection does not see` | New objects built by reloaded code use the new arguments. Objects built by reflection use the loaded ones. |

Descriptors are in the JVM's form: `()Ljava/lang/String;` is a method with no arguments that returns a `String`, and `I` is an `int`.

## Lines at start-up

```text
[jhotreload] reloading the classes compiled into [/app/target/classes]
[jhotreload] 159 classes that were already loaded are now reloadable
[jhotreload] left demo.Odd as compiled, it will not reload: <reason>
```

The second line appears only after a late [attach](attach.md). The third means the agent could not rewrite one class. That class runs exactly as compiled, and only it is left out.

## When nothing happens

| Symptom | Likely cause |
|---|---|
| No line after a compile | The compiler wrote somewhere else. Check the `watch` directory against the compiler's output directory. |
| `NOT_LOADED_YET` for a class you expected to be loaded | The JVM loaded that class under another name, or from another class loader |
| `reload attempt failed, nothing was changed` | The agent could not read a class file. It tries again on the next change. |
