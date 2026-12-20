package demo;

public enum Level {

	LOW, MEDIUM, HIGH;

	String text() {
		return "v4-" + name();
	}

	int weight() {
		return ordinal() * 10;
	}

}
