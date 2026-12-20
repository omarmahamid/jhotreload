package demo;

final class Probes {

	private static final Counter FIRST = new Counter("first");

	private static final Shape SQUARE = new Square(2);

	private static final Point POINT = new Point(1, 2);

	private static final Badge TIN = new GoldBadge("tin");

	private static final Holder HOLDER = new Holder();

	private Probes() {
	}

	static void run() {
		System.out.println(FIRST.tick());
		System.out.println("shape v1 area=" + SQUARE.area() + " unit=" + SQUARE.unit());
		System.out.println("level v1 " + Level.HIGH.text());
		System.out.println("point v1 " + POINT.show());
		System.out.println(TIN.show());
		System.out.println(HOLDER.describe());
	}

}
