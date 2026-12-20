package t;

class Trimmed {
	final String label;

	Trimmed(String s) {
		s = s.trim();
		super();
		this.label = "[" + s + "]";
	}
}

class Num {
	final int n;

	Num(int n) {
		this.n = n;
	}
}

class Neg extends Num {
	final int v;

	Neg(int x) {
		super(x = Math.abs(x));
		this.v = x;
	}
}

class Shown {
	String seenBySuper;

	Shown() {
		seenBySuper = show();
	}

	String show() {
		return "base";
	}
}

class Early extends Shown {
	final int v;

	Early(int v) {
		this.v = v;
		super();
	}

	@Override
	String show() {
		return "v=" + v;
	}
}

class Outer {
	String prefix = "outer";

	class Item extends Shown {
		Item() {
			super();
		}

		@Override
		String show() {
			return prefix + "-item";
		}
	}

	Item item() {
		return new Item();
	}
}
