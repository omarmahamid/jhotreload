package demo;

final class Probes {

	private static final Counter FIRST = new Counter("first");

	private static final Shape SQUARE = new Square(2);

	private static final Point POINT = new Point(1, 2);

	private static final Badge TIN = new GoldBadge("tin");

	private static final Holder HOLDER = new Holder();

	private static Counter late;

	private static Badge gold;

	private Probes() {
	}

	static void run() {
		if (late == null) {
			late = new Counter("late", 10);
			gold = new GoldBadge("ace", 3, true);
		}
		System.out.println(FIRST.tick());
		System.out.println(late.tick());
		System.out.println("shape v2 area=" + SQUARE.area() + " unit=" + SQUARE.unit() + " label=" + SQUARE.label());
		System.out.println("level v2 " + Level.HIGH.text() + " weight=" + Level.HIGH.weight());
		System.out.println("point v2 " + POINT.show() + " sum=" + POINT.sum() + " " + POINT);
		System.out.println(TIN.show() + " | " + gold.show());
		System.out.println("fresh " + new GoldBadge("made now").show());
		System.out.println(HOLDER.describe());
	}

}
