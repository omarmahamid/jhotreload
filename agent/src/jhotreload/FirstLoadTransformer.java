package jhotreload;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

final class FirstLoadTransformer implements ClassFileTransformer {

	@Override
	public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
			ProtectionDomain protectionDomain, byte[] classFile) {
		var isFirstLoadOfAnApplicationClass = loader != null && className != null && classBeingRedefined == null
				&& Registry.isReloadableName(className);
		if (!isFirstLoadOfAnApplicationClass) {
			return null;
		}
		try {
			var node = ClassFiles.read(classFile);
			if (!MasterRewriter.supports(node)) {
				return null;
			}
			var shape = ClassShape.of(node);
			var master = MasterRewriter.rewrite(node);
			VersionWriter.write(ClassFiles.read(classFile), 0);
			Registry.awaitFirstUse(shape, classFile);
			return master;
		}
		catch (RuntimeException failure) {
			Log.line("left " + className + " as compiled, it will not reload: " + failure);
			return null;
		}
	}

}
