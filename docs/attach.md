# Attach to a running JVM

The JVM does not have to be started with the agent. You can load it into a process that is already running.

```bash
./attach.sh <pid> /app/target/classes
```

```text
[jhotreload] reloading the classes compiled into [/app/target/classes]
[jhotreload] 159 classes that were already loaded are now reloadable
```

From here on it behaves as if the JVM had been started with the agent. Compile into the watched directory and the change is live.

## The command

```bash
./attach.sh <pid> <classes directory>[:<classes directory>...] [<log file>]
```

| Argument | Meaning |
|---|---|
| `pid` | The process ID of the JVM. `jps -l` lists them. |
| classes directories | The directories to watch, as for the `watch` option |
| log file | Optional. The agent's lines are written here as well as to the JVM's own console. |

You usually cannot see the console of a JVM someone else started, so pass a log file:

```bash
./attach.sh 4711 /app/core/target/classes:/app/web/target/classes /tmp/jhotreload.log
tail -f /tmp/jhotreload.log
```

## The JVM loads its code from jars

A class is reloadable when a `.class` file with its name is in a watched directory. Where the JVM first loaded the class from does not matter.

So for a JVM that runs from jars, give it a directory:

```bash
mkdir -p /tmp/live/classes
cd /tmp/live/classes
unzip -qo /path/to/your-module.jar '*.class'
/path/to/jhotreload/attach.sh <pid> /tmp/live/classes /tmp/live/jhotreload.log
```

Then compile your changes into that directory:

```bash
javac -cp "/tmp/live/classes:$CLASSPATH_OF_THE_JVM" -d /tmp/live/classes src/main/java/your/Greeter.java
```

## What is different after a late attach

| | Started with the agent | Attached later |
|---|---|---|
| Method, field, lambda and class changes | live | live |
| Constructor changes | live | live, except in records |
| Where an added field is kept | In a map the object points to | In a weak identity map beside the object |
| Records | Constructors reload | Constructors stay as loaded, a change to them is refused |
| Classes loaded after the attach | | Treated as if the agent had been there from the start |

The JVM prints a warning when an agent is loaded this way. On JDK 21 and later:

```text
WARNING: A Java agent has been loaded dynamically
```

A JVM started with `-XX:-EnableDynamicAgentLoading` refuses the attach. Start that one with `-javaagent` as in [Getting started](getting-started.md).

How the attach works inside: [Attaching late](how-it-works/attach.md).
