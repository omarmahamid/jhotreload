package t;

import java.util.function.Supplier;

public class Main {
	static String probe(Supplier<Object> test) {
		try {
			return String.valueOf(test.get());
		}
		catch (Throwable failure) {
			return "THREW " + failure;
		}
	}

	static String line() {
		return "v2 trimmed=" + probe(() -> new Trimmed("  x  ").label)
				+ " neg=" + probe(() -> new Neg(-4).v)
				+ " early=" + probe(() -> new Early(3).seenBySuper)
				+ " inner=" + probe(() -> new Outer().item("added").seenBySuper);
	}

	public static void main(String[] args) throws Exception {
		while (true) {
			System.out.println(line());
			Thread.sleep(400);
		}
	}
}
