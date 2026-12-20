package t;

public class Main {
	public static void main(String[] args) {
		try {
			System.out.println(StaticHolder.F.value);
		}
		catch (Throwable failure) {
			failure.getCause().printStackTrace(System.out);
		}
		try {
			System.out.println(StaticHolder.F.value);
		}
		catch (Throwable failure) {
			System.out.println("second access: " + failure);
		}
	}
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
