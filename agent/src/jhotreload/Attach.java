package jhotreload;

import java.nio.file.Path;

import com.sun.tools.attach.VirtualMachine;

public final class Attach {

	private Attach() {
	}

	public static void main(String[] arguments) throws Exception {
		if (arguments.length < 2 || arguments.length > 3) {
			System.err.println("usage: Attach <pid> <classes directory>[:<classes directory>...] [<log file>]");
			System.exit(2);
		}
		var options = "watch=" + arguments[1] + (arguments.length == 3 ? ",log=" + arguments[2] : "");
		var agentJar = Path.of(Attach.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		var machine = VirtualMachine.attach(arguments[0]);
		try {
			machine.loadAgent(agentJar.toString(), options);
		}
		finally {
			machine.detach();
		}
	}

}
