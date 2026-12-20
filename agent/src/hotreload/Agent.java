package hotreload;

import java.lang.instrument.Instrumentation;

public final class Agent {

	private Agent() {
	}

	public static void premain(String arguments, Instrumentation instrumentation) {
		var options = AgentOptions.parse(arguments);
		ClassFileWatcher.start(options.watchedDirectory());
		instrumentation.addTransformer(new FirstLoadTransformer());
		Log.line("reloading the classes compiled into " + options.watchedDirectory());
	}

}
