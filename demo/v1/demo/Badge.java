package demo;

public class Badge {

	private final String text;

	public Badge(String text) {
		this.text = text;
	}

	public String show() {
		return "badge v1 " + this.text;
	}

}
