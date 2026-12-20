package t;

public class Main {
	public static void main(String[] args) {
		try {
			System.out.println("subclassFirst => " + new Circle().name());
		}
		catch (Throwable failure) {
			System.out.println("subclassFirst => THREW " + failure + " / " + failure.getCause());
		}
		try {
			System.out.println("ifaceConstant => " + new Ok().describe());
		}
		catch (Throwable failure) {
			System.out.println("ifaceConstant => THREW " + failure + " / " + failure.getCause());
		}
	}
}

abstract class Shape {
	static final Shape DEFAULT = new Circle();

	abstract String name();
}

class Circle extends Shape {
	final String label;

	Circle() {
		this.label = "circle";
	}

	@Override
	String name() {
		return label + (DEFAULT == null ? "" : "+default");
	}
}

interface Result {
	Result OK = new Ok();

	default String describe() {
		return "result " + (OK != null);
	}
}

class Ok implements Result {
	final int code;

	Ok() {
		this.code = 200;
	}
}
