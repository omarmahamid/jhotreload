package jhotreload;

final class Log {

	private Log() {
	}

	static void line(String message) {
		System.err.println("[jhotreload] " + message);
	}

}
