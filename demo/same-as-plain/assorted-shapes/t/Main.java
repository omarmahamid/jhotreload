package t;

import java.util.function.Supplier;

public class Main {
	static void run(String name, Supplier<Object> test) {
		try {
			System.out.println(name + " => " + test.get());
		}
		catch (Throwable failure) {
			System.out.println(name + " => THREW " + failure.toString().lines().findFirst().orElse(""));
		}
	}

	public static void main(String[] args) {
		run("stringSwitchThenBranch", () -> new StrSwitch("b", true).describe());
		run("patternThenBranch", () -> new PatternSuper("abcd", false).describe());
		run("switchWithTryInSuper", () -> new TrySwitch("7").describe());
		run("ifaceObjectMethod", () -> {
			Shape s = new Square();
			return s.toString().startsWith("t.Square") + "," + s.equals(s) + "," + (s.hashCode() == System.identityHashCode(s));
		});
		run("lambdaOfReloadableFn", () -> {
			Fn f = x -> x + 1;
			return f.apply(2) + "," + f.twice(2);
		});
		run("genericBridge", () -> {
			Box<String> b = new StringBox();
			return b.put("x");
		});
		run("enumMapAndSwitch", () -> {
			var map = new java.util.EnumMap<Color, Integer>(Color.class);
			for (Color c : Color.values()) {
				map.put(c, c.code());
			}
			return map + "," + switch (Color.valueOf("RED")) { case RED -> "r"; case BLUE -> "b"; };
		});
		run("recordWithDefault", () -> new Pt(1, 2).label() + "," + new Pt(1, 2).equals(new Pt(1, 2)));
		run("interfaceConstantViaImpl", () -> new Square().side());
	}
}

class Named {
	final String name;

	Named(int v) {
		this.name = "n" + v;
	}

	String describe() {
		return name;
	}
}

class StrSwitch extends Named {
	final String tag;

	StrSwitch(String s, boolean b) {
		super(switch (s) {
			case "a" -> 1;
			case "b" -> 2;
			default -> 3;
		});
		if (b) {
			tag = "yes";
		}
		else {
			tag = "no";
		}
	}

	@Override
	String describe() {
		return name + tag;
	}
}

class PatternSuper extends Named {
	final String tag;

	PatternSuper(Object o, boolean b) {
		super(o instanceof String str ? str.length() : -1);
		tag = b ? "yes" : "no";
	}

	@Override
	String describe() {
		return name + tag;
	}
}

class TrySwitch extends Named {
	final String tag;

	TrySwitch(String s) {
		super(switch (s.length()) {
			case 1 -> {
				try {
					yield Integer.parseInt(s);
				}
				catch (NumberFormatException e) {
					yield -1;
				}
			}
			default -> 0;
		});
		tag = s.isEmpty() ? "e" : "f";
	}

	@Override
	String describe() {
		return name + tag;
	}
}

interface Shape {
	int SIDE = Integer.getInteger("side", 4);

	default int side() {
		return SIDE;
	}
}

class Square implements Shape {
}

@FunctionalInterface
interface Fn {
	int apply(int x);

	default int twice(int x) {
		return apply(apply(x));
	}
}

interface Box<T> {
	String put(T value);
}

class StringBox implements Box<String> {
	@Override
	public String put(String value) {
		return "put " + value;
	}
}

enum Color {
	RED(1), BLUE(2);

	private final int code;

	Color(int code) {
		this.code = code;
	}

	int code() {
		return code;
	}
}

interface Labeled {
	default String label() {
		return "L:" + toString();
	}
}

record Pt(int x, int y) implements Labeled {
}
