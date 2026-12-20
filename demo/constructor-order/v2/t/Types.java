package t;

class Trimmed {
	final String label;

	Trimmed(String s) {
		s = s.strip().toUpperCase();
		super();
		this.label = "<" + s + ">";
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
		super(x = Math.abs(x) + 1);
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
		this.v = v * 10;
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

		Item(String extra) {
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

	Item item(String extra) {
		return new Item(extra);
	}
}
