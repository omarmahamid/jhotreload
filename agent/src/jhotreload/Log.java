package jhotreload;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class Log {

	private static final String PREFIX = "[jhotreload] ";

	private static volatile Path file;

	private Log() {
	}

	static void alsoWriteTo(Path logFile) {
		file = logFile;
	}

	static synchronized void line(String message) {
		System.err.println(PREFIX + message);
		var logFile = file;
		if (logFile == null) {
			return;
		}
		try {
			Files.writeString(logFile, PREFIX + message + System.lineSeparator(), StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (IOException failure) {
			file = null;
			System.err.println(PREFIX + "stopped writing to " + logFile + ": " + failure);
		}
	}

}
