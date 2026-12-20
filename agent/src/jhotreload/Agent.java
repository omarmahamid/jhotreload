package jhotreload;

import java.lang.instrument.Instrumentation;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Agent {

	private static final AtomicBoolean STARTED = new AtomicBoolean();

	private Agent() {
	}

	public static void premain(String arguments, Instrumentation instrumentation) {
		start(arguments, instrumentation);
	}

	public static void agentmain(String arguments, Instrumentation instrumentation) {
		if (start(arguments, instrumentation)) {
			LoadedClasses.makeReloadable(instrumentation);
		}
	}

	private static boolean start(String arguments, Instrumentation instrumentation) {
		var options = AgentOptions.parse(arguments);
		if (!STARTED.compareAndSet(false, true)) {
			Log.line("already running in this JVM, the second start was ignored");
			return false;
		}
		options.logFile().ifPresent(Log::alsoWriteTo);
		ClassFileWatcher.start(options.watchedDirectories());
		instrumentation.addTransformer(new FirstLoadTransformer());
		Log.line("reloading the classes compiled into " + options.watchedDirectories());
		return true;
	}

}
