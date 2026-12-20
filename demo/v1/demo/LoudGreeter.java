package demo;

public class LoudGreeter extends Greeter {

	public LoudGreeter(String name) {
		super(name);
	}

	@Override
	public String greet() {
		return super.greet().toUpperCase();
	}

}
