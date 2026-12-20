package t;

import java.util.function.Supplier;

public class Main {
	static void run(String name, Supplier<Object> test) {
		try {
			System.out.println(name + " => " + test.get());
		}
		catch (Throwable failure) {
			System.out.println(name + " => THREW " + failure);
			Throwable cause = failure.getCause();
			while (cause != null) {
				System.out.println("    caused by " + cause);
				cause = cause.getCause();
			}
		}
	}

	public static void main(String[] args) {
		run("superToInheritedDefault", () -> new Loud().greet());
		run("diamondRedundantImplements", () -> new Diamond().m());
		run("diamondViaSuperclass", () -> new Diamond2().m());
		run("staticNewWithTernary", () -> StaticHolder.F.value);
		run("staticNewWithAnd", () -> StaticHolder2.F.value);
		run("ctorTryCatch", () -> new CtorShapes("12").n);
		run("ctorTryCatchBad", () -> new CtorShapes("x").n);
		run("ctorLambda", () -> new CtorLambda(5).supplier.get());
		run("ctorLocalClass", () -> new CtorLocalClass(3).value);
		run("superArgsTernaryNew", () -> new SubTernary(true).describe() + "/" + new SubTernary(false).describe());
		run("longDouble", () -> new LongDouble(1L << 40, 2.5, 'c').sum());
		run("nestedSameType", () -> new Node(3).depth());
		run("discardedNew", () -> Discard.make());
		run("enumBodies", () -> Op.PLUS.apply(2, 3) + "," + Op.TIMES.apply(2, 3) + "," + Op.valueOf("PLUS"));
		run("recordCompact", () -> new Range(5, 1).toString());
		run("interfacePrivateStatic", () -> Calc.twice(4) + "," + new CalcImpl().quad(3));
		run("stringSwitchInSuper", () -> new StrSwitch("b").describe());
		run("patternInSuper", () -> new PatternSuper("abcd").describe());
		run("instanceInitTernaryNew", () -> new InstInit(true).h.value);
		run("superMethodInCtorBody", () -> new SuperCaller().v);
		run("innerClassCtor", () -> new Outer().make().get());
		run("anonymousInCtor", () -> new AnonInCtor().r.get());
		run("defaultCallsPrivate", () -> new CalcImpl().viaPrivate(2));
		run("superDefaultViaInterfaceChain", () -> new ChainLoud().greet());
	}
}

interface Greeter {
	default String greet() {
		return "hi";
	}
}

class Base implements Greeter {
}

class Loud extends Base {
	@Override
	public String greet() {
		return super.greet().toUpperCase() + "!";
	}
}

interface Greeter2 extends Greeter {
}

class ChainLoud implements Greeter2 {
	@Override
	public String greet() {
		return Greeter2.super.greet() + "?";
	}
}

interface A {
	default String m() {
		return "A";
	}
}

interface B extends A {
	@Override
	default String m() {
		return "B";
	}
}

class Diamond implements A, B {
}

class P implements B {
}

class Diamond2 extends P implements A {
}

class Holder {
	final int value;

	Holder(int value) {
		this.value = value;
	}
}

class StaticHolder {
	static boolean flag = Boolean.getBoolean("nope");

	static final Holder F = new Holder(flag ? 1 : 2);
}

class StaticHolder2 {
	static int a = Integer.getInteger("x", 3);

	static final Holder F = new Holder(a > 0 && a < 10 ? 7 : 8);
}

class CtorShapes {
	final int n;

	CtorShapes(String s) {
		super();
		int parsed;
		try {
			parsed = Integer.parseInt(s);
		}
		catch (NumberFormatException e) {
			parsed = -1;
		}
		this.n = parsed;
	}
}

class CtorLambda {
	final Supplier<Integer> supplier;

	CtorLambda(int x) {
		this.supplier = () -> x * 2;
	}
}

class CtorLocalClass {
	final int value;

	CtorLocalClass(int x) {
		class Local {
			int twice() {
				return x * 2;
			}
		}
		this.value = new Local().twice();
	}
}

class Named {
	final String name;

	Named(Holder h) {
		this.name = "h" + h.value;
	}

	String describe() {
		return name;
	}
}

class SubTernary extends Named {
	SubTernary(boolean b) {
		super(b ? new Holder(1) : new Holder(2));
	}
}

class LongDouble {
	final long l;

	final double d;

	final char c;

	LongDouble(long l, double d, char c) {
		this.l = l;
		this.d = d;
		this.c = c;
	}

	String sum() {
		return l + d + "" + c;
	}
}

class Node {
	final Node next;

	Node(Node next) {
		this.next = next;
	}

	Node(int depth) {
		this(depth == 0 ? null : new Node(new Node(depth - 1).next));
	}

	int depth() {
		return next == null ? 0 : 1 + next.depth();
	}
}

class Discard {
	static int made;

	Discard() {
		made++;
	}

	static int make() {
		new Discard();
		new Discard();
		return made;
	}
}

enum Op {
	PLUS {
		@Override
		int apply(int a, int b) {
			return a + b;
		}
	},
	TIMES {
		@Override
		int apply(int a, int b) {
			return a * b;
		}
	};

	abstract int apply(int a, int b);
}

record Range(int lo, int hi) {
	Range {
		if (lo > hi) {
			int t = lo;
			lo = hi;
			hi = t;
		}
	}
}

interface Calc {
	static int twice(int x) {
		return helper(x) * 2;
	}

	private static int helper(int x) {
		return x;
	}

	private int inst(int x) {
		return x * 4;
	}

	default int quad(int x) {
		return inst(x);
	}

	default int viaPrivate(int x) {
		return inst(x) + 1;
	}
}

class CalcImpl implements Calc {
}

class StrSwitch extends Named {
	StrSwitch(String s) {
		super(new Holder(switch (s) {
			case "a" -> 1;
			case "b" -> 2;
			default -> 3;
		}));
	}
}

class PatternSuper extends Named {
	PatternSuper(Object o) {
		super(new Holder(o instanceof String str ? str.length() : -1));
	}
}

class InstInit {
	final Holder h;

	InstInit(boolean b) {
		this.h = new Holder(b ? 10 : 20);
	}
}

class Parent {
	int base() {
		return 40;
	}
}

class SuperCaller extends Parent {
	final int v;

	SuperCaller() {
		this.v = super.base() + 2;
	}

	@Override
	int base() {
		return 0;
	}
}

class Outer {
	int k = 7;

	class Inner {
		int get() {
			return k;
		}
	}

	Inner make() {
		return new Inner();
	}
}

class AnonInCtor {
	final Supplier<String> r;

	AnonInCtor() {
		this.r = new Supplier<>() {
			@Override
			public String get() {
				return "anon";
			}
		};
	}
}
