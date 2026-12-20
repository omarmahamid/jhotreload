# Getting started

You need a JDK, 17, 21 or 25, and `curl`. The first build downloads ASM 9.9.1 from Maven Central.

## 1. Build the agent

```bash
git clone https://github.com/omarmahamid/jhotreload.git
cd jhotreload
JDK=/path/to/jdk ./build-agent.sh
```

The result is `build/jhotreload-agent.jar`. It has no dependencies. ASM is inside it under a private package name, so it cannot clash with the ASM your application ships.

## 2. Start your application with it

```bash
java -javaagent:/path/to/jhotreload-agent.jar=watch=/app/target/classes \
     -cp /app/target/classes:... your.Main
```

`watch` is the directory your compiler writes `.class` files into. A class is reloadable when its `.class` file is in a watched directory.

The agent says what it watches:

```text
[jhotreload] reloading the classes compiled into [/app/target/classes]
```

## 3. Change the code and compile

Compile into the watched directory with whatever you already use: your IDE's build, `mvn compile`, `gradle classes`, or plain `javac`.

```bash
javac -cp "$CLASSPATH" -d /app/target/classes src/main/java/your/Greeter.java
```

The agent sees the new file, waits until the compiler has stopped writing, and applies it:

```text
[jhotreload] RELOADED your.Greeter v1 [+method shout()Ljava/lang/String;, +field shoutsI]
```

The next call runs the new code. No restart.

## Options

Options follow the jar path, separated by commas.

| Option | Meaning |
|---|---|
| `watch=<dir>` | Required. The directory to watch. Several directories are separated by the path separator, `:` on Linux and macOS, `;` on Windows. |
| `log=<file>` | Also write the agent's lines to this file. Useful when you cannot see the JVM's console. |

=== "One module"

    ```bash
    -javaagent:jhotreload-agent.jar=watch=/app/target/classes
    ```

=== "Several modules"

    ```bash
    -javaagent:jhotreload-agent.jar=watch=/app/core/target/classes:/app/web/target/classes
    ```

=== "With a log file"

    ```bash
    -javaagent:jhotreload-agent.jar=watch=/app/target/classes,log=/tmp/jhotreload.log
    ```

## Line numbers in stack traces

The code of a reloadable class runs in a hidden class, and the JVM leaves hidden frames out of stack traces. Add two flags to see them, with their line numbers:

```bash
-XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames
```

## Next

- The JVM is already running and you cannot restart it: [Attach to a running JVM](attach.md).
- Which edits go live and which are refused: [What reloads](what-reloads.md).
