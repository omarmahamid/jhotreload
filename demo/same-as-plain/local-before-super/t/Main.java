package t;

public class Main {
	public static void main(String[] args) {
		try {
			System.out.println("flexibleLocal => " + new Flex("abc").kind);
		}
		catch (Throwable failure) {
			System.out.println("flexibleLocal => THREW " + failure + (failure.getCause() == null ? "" : " / " + failure.getCause()));
		}
		try {
			System.out.println("flexibleParam => " + new Trimmed("  x  ").label);
		}
		catch (Throwable failure) {
			System.out.println("flexibleParam => THREW " + failure);
		}
	}
}

class Base {
	final int size;

	Base(int size) {
		this.size = size;
	}
}

class Flex extends Base {
	final String kind;

	Flex(String s) {
		int n = s.length();
		super(n);
		if (size > 2) {
			kind = "long";
		}
		else {
			kind = "short";
		}
	}
}

class Trimmed {
	final String label;

	Trimmed(String s) {
		s = s.trim();
		super();
		this.label = "[" + s + "]";
	}
}
