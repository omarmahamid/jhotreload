package demo;

import java.util.function.Supplier;

public class Greeter {

	private static int totalShouts;

	private final String name;

	private int greetings;

	private int shouts;

	private String lastShout;

	public Greeter(String name) {
		this.name = name;
	}

	public String greet() {
		this.greetings++;
		return "v2 hello " + this.name + " greetings=" + this.greetings + " style=" + style() + " before="
				+ this.lastShout;
	}

	public String shout() {
		this.shouts++;
		totalShouts++;
		Supplier<String> exclaimed = () -> this.name + "!";
		this.lastShout = Formatter.framed(exclaimed.get() + " shouts=" + this.shouts + "/" + totalShouts);
		return this.lastShout;
	}

	protected String style() {
		return "plain";
	}

}
