package demo;

public class Greeter {

	private final String name;

	private int greetings;

	public Greeter(String name) {
		this.name = name;
	}

	public String greet() {
		this.greetings++;
		return "v1 hello " + this.name + " greetings=" + this.greetings;
	}

	protected String style() {
		return "plain";
	}

}
