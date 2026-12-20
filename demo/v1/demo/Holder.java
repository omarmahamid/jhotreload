package demo;

public class Holder {

	private int base = 10;

	class Item {

		final int size;

		Item(int size) {
			this.size = size;
		}

	}

	String describe() {
		return "holder v1 " + (this.base + new Item(1).size);
	}

}
