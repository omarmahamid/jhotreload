package demo;

public enum Level {

	LOW, HIGH;

	String text() {
		return "v1-" + name();
	}

}
