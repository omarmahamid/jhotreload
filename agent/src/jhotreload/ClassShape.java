package jhotreload;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

record ClassShape(String internalName, int kind, String superName, List<String> interfaces,
		Map<MemberKey, Integer> methods, Map<MemberKey, Integer> fields,
		Map<String, ConstructorDelegation> constructorDelegations, Map<String, String> constructorCode,
		String staticInitializer, List<String> enumConstants, List<String> recordComponents) {

	private static final String STATIC_INITIALIZER = "<clinit>";

	private static final int KINDS = Opcodes.ACC_INTERFACE | Opcodes.ACC_ANNOTATION | Opcodes.ACC_ENUM
			| Opcodes.ACC_RECORD;

	record ConstructorDelegation(String fingerprint, String target, String targetDescriptor) {
	}

	static ClassShape of(ClassNode node) {
		var methods = new LinkedHashMap<MemberKey, Integer>();
		var constructorDelegations = new TreeMap<String, ConstructorDelegation>();
		var constructorCode = new TreeMap<String, String>();
		MethodNode staticInitializer = null;
		for (var method : node.methods) {
			if (ConstructorSplit.CONSTRUCTOR.equals(method.name)) {
				var call = ConstructorSplit.delegationCall(node, method);
				constructorDelegations.put(method.desc,
						new ConstructorDelegation(Fingerprint.upTo(method, call), call.owner, call.desc));
				constructorCode.put(method.desc, Fingerprint.ofWholeBody(method));
			}
			else if (STATIC_INITIALIZER.equals(method.name)) {
				staticInitializer = method;
			}
			else {
				methods.put(new MemberKey(method.name, method.desc), method.access);
			}
		}
		var fields = new LinkedHashMap<MemberKey, Integer>();
		var enumConstants = new ArrayList<String>();
		for (var field : node.fields) {
			fields.put(new MemberKey(field.name, field.desc), field.access);
			if ((field.access & Opcodes.ACC_ENUM) != 0) {
				enumConstants.add(field.name);
			}
		}
		var recordComponents = new ArrayList<String>();
		if (node.recordComponents != null) {
			for (var component : node.recordComponents) {
				recordComponents.add(component.name + ":" + component.descriptor);
			}
		}
		return new ClassShape(node.name, node.access & KINDS, node.superName, List.copyOf(node.interfaces), methods,
				fields, constructorDelegations, constructorCode, Fingerprint.ofWholeBody(staticInitializer),
				List.copyOf(enumConstants), List.copyOf(recordComponents));
	}

	String className() {
		return this.internalName.replace('/', '.');
	}

	Optional<String> reasonItCannotReplace(ClassShape master) {
		if (this.kind != master.kind) {
			return Optional.of("it is no longer the same kind of type (class, interface, enum or record)");
		}
		if (!String.valueOf(this.superName).equals(String.valueOf(master.superName))) {
			return Optional.of("superclass changed from " + master.superName + " to " + this.superName);
		}
		if (!this.interfaces.equals(master.interfaces)) {
			return Optional.of("implemented interfaces changed from " + master.interfaces + " to " + this.interfaces);
		}
		if (!this.enumConstants.equals(master.enumConstants)) {
			return Optional.of("enum constants changed from " + master.enumConstants + " to " + this.enumConstants);
		}
		if (!this.recordComponents.equals(master.recordComponents)) {
			return Optional
				.of("record components changed from " + master.recordComponents + " to " + this.recordComponents);
		}
		return Optional.empty();
	}

	List<String> differencesFrom(ClassShape previous) {
		var differences = new ArrayList<String>();
		describeDifferences("method", previous.methods, this.methods, differences);
		describeDifferences("field", previous.fields, this.fields, differences);
		describeDifferences("constructor", previous.constructorDelegations, this.constructorDelegations, differences);
		for (var constructor : this.constructorDelegations.entrySet()) {
			var before = previous.constructorDelegations.get(constructor.getKey());
			if (before != null && !before.equals(constructor.getValue())) {
				differences.add("constructor " + constructor.getKey()
						+ " passes something else to super(...) or this(...), which reflection does not see");
			}
		}
		if (!this.staticInitializer.equals(previous.staticInitializer)) {
			differences.add("static initializer changed, the values already assigned are kept");
		}
		return differences;
	}

	private static void describeDifferences(String kind, Map<?, ?> before, Map<?, ?> after, List<String> differences) {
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
