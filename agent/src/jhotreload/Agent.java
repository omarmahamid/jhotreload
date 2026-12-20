package jhotreload;

import java.lang.instrument.Instrumentation;

public final class Agent {

	private Agent() {
	}

	public static void premain(String arguments, Instrumentation instrumentation) {
		var options = AgentOptions.parse(arguments);
		ClassFileWatcher.start(options.watchedDirectories());
		instrumentation.addTransformer(new FirstLoadTransformer());
		Log.line("reloading the classes compiled into " + options.watchedDirectories());
	}

}
