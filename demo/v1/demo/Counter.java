package demo;

public class Counter {

	private final String label;

	private int ticks;

	public Counter(String label) {
		this.label = label;
	}

	public String tick() {
		this.ticks++;
		return "counter v1 " + this.label + " ticks=" + this.ticks;
	}

}
