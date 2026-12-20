package demo;

public class Badge {

	private final String text;

	public Badge(String text) {
		this.text = text;
	}

	public Badge(String text, int stars) {
		this.text = text + "*".repeat(stars);
	}

	public String show() {
		return "badge v2 " + this.text;
	}

}
