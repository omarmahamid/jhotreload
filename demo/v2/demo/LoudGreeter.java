package demo;

public class LoudGreeter extends Greeter {

	public LoudGreeter(String name) {
		super(name);
	}

	@Override
	public String greet() {
		return super.greet().toUpperCase();
	}

	@Override
	public String shout() {
		return super.shout().toUpperCase();
	}

	@Override
	protected String style() {
		return "loud";
	}

}
