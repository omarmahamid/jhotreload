package demo;

public enum Level {

	LOW, HIGH;

	String text() {
		return "v2-" + name();
	}

	int weight() {
		return ordinal() * 10;
	}

}
