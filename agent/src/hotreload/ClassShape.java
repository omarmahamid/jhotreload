package hotreload;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import org.objectweb.asm.tree.ClassNode;

record ClassShape(String internalName, String superName, List<String> interfaces, Map<MemberKey, Integer> methods,
		Map<MemberKey, Integer> fields, Set<String> constructors) {

	private static final String CONSTRUCTOR = "<init>";

	private static final String STATIC_INITIALIZER = "<clinit>";

	static ClassShape of(ClassNode node) {
		var methods = new LinkedHashMap<MemberKey, Integer>();
		var constructors = new TreeSet<String>();
		for (var method : node.methods) {
			if (CONSTRUCTOR.equals(method.name)) {
				constructors.add(method.desc);
			}
			else if (!STATIC_INITIALIZER.equals(method.name)) {
				methods.put(new MemberKey(method.name, method.desc), method.access);
			}
		}
		var fields = new LinkedHashMap<MemberKey, Integer>();
		for (var field : node.fields) {
			fields.put(new MemberKey(field.name, field.desc), field.access);
		}
		return new ClassShape(node.name, node.superName, List.copyOf(node.interfaces), methods, fields, constructors);
	}

	String className() {
		return this.internalName.replace('/', '.');
	}

	Optional<String> reasonItCannotReplace(ClassShape master) {
		if (!String.valueOf(this.superName).equals(String.valueOf(master.superName))) {
			return Optional.of("superclass changed from " + master.superName + " to " + this.superName);
		}
		if (!this.interfaces.equals(master.interfaces)) {
			return Optional.of("implemented interfaces changed from " + master.interfaces + " to " + this.interfaces);
		}
		if (!this.constructors.equals(master.constructors)) {
			return Optional
				.of("constructor signatures changed from " + master.constructors + " to " + this.constructors);
		}
		return Optional.empty();
	}

	List<String> differencesFrom(ClassShape previous) {
		var differences = new ArrayList<String>();
		describeDifferences("method", previous.methods, this.methods, differences);
		describeDifferences("field", previous.fields, this.fields, differences);
		return differences;
	}

	private static void describeDifferences(String kind, Map<MemberKey, Integer> before, Map<MemberKey, Integer> after,
			List<String> differences) {
		for (var key : after.keySet()) {
			if (!before.containsKey(key)) {
				differences.add("+" + kind + " " + key);
			}
		}
		for (var key : before.keySet()) {
			if (!after.containsKey(key)) {
				differences.add("-" + kind + " " + key);
			}
		}
	}

}
