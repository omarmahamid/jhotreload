package demo;

import java.util.List;

public class App {

	public static void main(String[] arguments) throws InterruptedException {
		var greeters = List.of(new Greeter("ada"), new LoudGreeter("grace"));
		while (true) {
			for (var greeter : greeters) {
				report(greeter);
			}
			Probes.run();
			Thread.sleep(400);
		}
	}

	static void report(Greeter greeter) {
		System.out.println(greeter.greet() + " | " + greeter.shout() + suffix());
	}

	private static String suffix() {
		return " #reloaded";
	}

}
