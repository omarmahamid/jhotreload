package demo;

public class Holder {

	private int base = 10;

	class Item {

		final int size;

		Item(int size) {
			this.size = size;
		}

		Item(String digits) {
			this.size = digits.length() + Holder.this.base;
		}

	}

	String describe() {
		return "holder v2 " + new Item("abcd").size;
	}

}
