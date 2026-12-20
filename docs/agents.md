# Use it with an AI agent

JHotReload was built for one loop: a coding agent writes a change, runs it, reads what happened, and writes again, while the JVM stays up.

## The loop

```mermaid
flowchart LR
    W["the agent edits<br/>a .java file"] --> C["javac<br/>one file"]
    C --> R{"the agent reads<br/>the log"}
    R -- RELOADED --> T["calls the service,<br/>reads the result"]
    R -- REFUSED --> X["restarts, this once,<br/>for the stated reason"]
    T -- "wrong: fix it" --> W
    T -- right --> D["done"]
    X --> T
```

An agent repeats this loop many times for one task. Each restart it avoids saves a build and a boot, and keeps the state it was testing against.

| One round | With a restart | With JHotReload |
|---|---|---|
| What runs | The build, then the whole application boots | `javac` on the files that changed |
| Wait before the agent can test | The build plus the start-up time | 0.2 to 0.3 s after the compiler finishes, [measured](proof.md#on-a-real-service) |
| State in the process | Gone | Kept |
| How the agent knows it worked | It polls until the port answers | One log line |

## Set it up

**1. Make the JVM reloadable.** Either start it with the agent:

```bash
java -javaagent:/path/to/jhotreload-agent.jar=watch=/app/target/classes,log=/tmp/jhotreload.log ...
```

or attach to the process that is already running:

```bash
/path/to/jhotreload/attach.sh <pid> /app/target/classes /tmp/jhotreload.log
```

**2. Give the agent a log file.** The `log` option, or the third argument of `attach.sh`. The agent cannot see the JVM's console, and the file is how it learns the outcome of each compile.

**3. Tell the agent the rules.** Paste this into `CLAUDE.md`, `AGENTS.md`, or whatever your agent reads, with your own paths:

```text
The service is running with JHotReload. Do not restart it to test a change.

After you edit a .java file:
1. Compile only that file into the watched directory:
     javac -cp "<classpath of the service>" -d <watched classes directory> <the file>
2. Read the last lines of <jhotreload log file>.
     RELOADED   the change is live. Test it now.
     REFUSED    the reason says what needs a restart. Restart only then.
     HELD_BACK  another class in the same compile was refused. Fix that one.
3. Call the service and check the result. If it is wrong, edit and repeat from step 1.

If the service is not running with JHotReload yet:
     <path to jhotreload>/attach.sh <pid> <watched classes directory> <jhotreload log file>
```

## What the agent reads

Every outcome is one line, and each line tells the agent what to do next.

| The line | What the agent should do |
|---|---|
| `RELOADED shop.Cart v3 [+method total()Ljava/lang/String;]` | Test now. The brackets confirm what changed. |
| `REFUSED shop.Cart needs restart: superclass changed from ... to ...` | Restart once, or undo that part of the edit |
| `HELD_BACK shop.Order another class in the same change was refused` | Nothing is wrong with this class. Fix the refused one. |
| `NOT_LOADED_YET shop.Invoice` | Nothing. The JVM will load the new file when it first needs the class. |
| No new line | The compile wrote somewhere else, or failed. Check the compiler's output and the watched directory. |

The full list: [Reading the log](log.md).

## Why it suits an agent

- **It joins a JVM that is already up.** The agent does not need the service started in a special way.
- **It never leaves the agent guessing.** A refused edit is refused as a whole and says why. The JVM never runs half of a change, so a test result always describes one known version of the code.
- **It takes the edits agents make.** An agent rarely changes one method body. It adds a helper method, a field, a constructor argument, a default method on an interface. See [What reloads](what-reloads.md).

## What the agent must know about

Tell your agent these, or it will chase errors that are not in its code.

| Limit | What the agent sees |
|---|---|
| Spring does not serve a newly added `@GetMapping` | The new endpoint does not answer. The code is loaded, the route is not. A restart is needed for new routes. |
| Reflection shows the first-load shape | A JSON response lacks a field the agent just added to a class |
| Enum constants and record components cannot change | `REFUSED`, with the reason |

All of them: [Limits](limits.md).
