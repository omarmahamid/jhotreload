package jhotreload;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.Opcodes;

final class LoadedClasses implements ClassFileTransformer {

	private final Set<Class<?>> beingMadeReloadable = ConcurrentHashMap.newKeySet();

	private LoadedClasses() {
	}

	static void makeReloadable(Instrumentation instrumentation) {
		if (!instrumentation.isRetransformClassesSupported()) {
			Log.line("this JVM cannot retransform, only classes loaded from now on will reload");
			return;
		}
		var transformer = new LoadedClasses();
		instrumentation.addTransformer(transformer, true);
		var reloadable = 0;
		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (isAnApplicationClassOnDisk(type) && instrumentation.isModifiableClass(type)
					&& transformer.makeReloadable(instrumentation, type)) {
				reloadable++;
			}
		}
		Log.line(reloadable + " classes that were already loaded are now reloadable");
	}

	private static boolean isAnApplicationClassOnDisk(Class<?> type) {
		return type.getClassLoader() != null && !type.isHidden() && !type.isArray()
				&& Registry.isReloadableName(type.getName().replace('.', '/')) && !Registry.isRegistered(type);
	}

	private boolean makeReloadable(Instrumentation instrumentation, Class<?> type) {
		this.beingMadeReloadable.add(type);
		try {
			instrumentation.retransformClasses(type);
			return Registry.isRegistered(type);
		}
		catch (Exception | LinkageError failure) {
			Registry.forget(type);
			Log.line("left " + type.getName() + " as loaded, it will not reload: " + failure);
			return false;
		}
	}

	@Override
	public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
			ProtectionDomain protectionDomain, byte[] classFile) {
		if (classBeingRedefined == null || !this.beingMadeReloadable.contains(classBeingRedefined)) {
			return null;
		}
		try {
			var node = ClassFiles.read(classFile);
			if (!MasterRewriter.supports(node)) {
				return null;
			}
			var constructorsStayAsLoaded = (node.access & Opcodes.ACC_RECORD) != 0;
			var shape = ClassShape.of(node);
			var master = MasterRewriter.rewriteAlreadyLoaded(node, constructorsStayAsLoaded);
			if (!Registry.isRegistered(classBeingRedefined)) {
				Registry.registerLoaded(classBeingRedefined, shape, classFile, constructorsStayAsLoaded);
			}
			return master;
		}
		catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
			Log.line("left " + className + " as loaded, it will not reload: " + failure);
			return null;
		}
	}

}
