package demo;

import java.util.ArrayList;
import java.util.List;

public class Counter {

	private static final List<String> CREATED = new ArrayList<>();

	private final String label;

	private int ticks;

	private final List<String> history = new ArrayList<>();

	private int step = 2;

	public Counter(String label) {
		this.label = label.toUpperCase();
		CREATED.add(this.label);
	}

	public Counter(String label, int start) {
		this(label);
		this.ticks = start;
	}

	public String tick() {
		this.ticks += this.step;
		this.history.add("t" + this.ticks);
		return "counter v2 " + this.label + " ticks=" + this.ticks + " history=" + this.history.size() + " created="
				+ CREATED;
	}

}
