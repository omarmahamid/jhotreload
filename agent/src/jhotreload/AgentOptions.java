package jhotreload;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

record AgentOptions(List<Path> watchedDirectories, Optional<Path> logFile) {

	private static final String WATCH = "watch";

	private static final String LOG = "log";

	static AgentOptions parse(String arguments) {
		if (arguments == null || arguments.isBlank()) {
			throw new IllegalArgumentException(
					"The agent needs watch=<classes directory>, several separated by " + File.pathSeparator);
		}
		var values = new HashMap<String, String>();
		for (var pair : arguments.split(",")) {
			var separator = pair.indexOf('=');
			if (separator < 1) {
				throw new IllegalArgumentException("Agent option '" + pair + "' is not of the form name=value");
			}
			values.put(pair.substring(0, separator), pair.substring(separator + 1));
		}
		var directories = new ArrayList<Path>();
		for (var directory : required(values, WATCH).split(File.pathSeparator)) {
			if (!directory.isBlank()) {
				directories.add(Path.of(directory).toAbsolutePath().normalize());
			}
		}
		var logFile = Optional.ofNullable(values.get(LOG))
			.filter(value -> !value.isBlank())
			.map(value -> Path.of(value).toAbsolutePath().normalize());
		return new AgentOptions(List.copyOf(directories), logFile);
	}

	private static String required(HashMap<String, String> values, String name) {
		var value = values.get(name);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("The agent option '" + name + "' is required");
		}
		return value;
	}

}
