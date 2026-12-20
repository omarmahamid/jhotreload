package hotreload;

import java.nio.file.Path;
import java.util.HashMap;

record AgentOptions(Path watchedDirectory) {

	private static final String WATCH = "watch";

	static AgentOptions parse(String arguments) {
		if (arguments == null || arguments.isBlank()) {
			throw new IllegalArgumentException("The agent needs watch=<classes directory>");
		}
		var values = new HashMap<String, String>();
		for (var pair : arguments.split(",")) {
			var separator = pair.indexOf('=');
			if (separator < 1) {
				throw new IllegalArgumentException("Agent option '" + pair + "' is not of the form name=value");
			}
			values.put(pair.substring(0, separator), pair.substring(separator + 1));
		}
		return new AgentOptions(Path.of(required(values, WATCH)).toAbsolutePath().normalize());
	}

	private static String required(HashMap<String, String> values, String name) {
		var value = values.get(name);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("The agent option '" + name + "' is required");
		}
		return value;
	}

}
