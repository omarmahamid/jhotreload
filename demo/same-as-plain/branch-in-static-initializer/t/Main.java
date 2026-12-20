package t;

public class Main {
	public static void main(String[] args) {
		try {
			System.out.println("enum => " + Speed.FAST.parallel);
		}
		catch (Throwable failure) {
			System.out.println("enum => THREW " + failure + " / " + failure.getCause());
		}
		try {
			System.out.println("enum again => " + Speed.SLOW);
		}
		catch (Throwable failure) {
			System.out.println("enum again => THREW " + failure);
		}
	}
}

enum Speed {
	SLOW(false), FAST(Runtime.getRuntime().availableProcessors() > 1);

	final boolean parallel;

	Speed(boolean parallel) {
		this.parallel = parallel;
	}
}
