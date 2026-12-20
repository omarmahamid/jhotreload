package hotreload;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class ClassFileWatcher implements Runnable {

	private static final long POLL_INTERVAL_MILLIS = 150;

	private static final String CLASS_FILE_SUFFIX = ".class";

	private final Path directory;

	private Map<Path, Stamp> applied;

	private Map<Path, Stamp> lastSeen;

	private ClassFileWatcher(Path directory, Map<Path, Stamp> baseline) {
		this.directory = directory;
		this.applied = baseline;
		this.lastSeen = baseline;
	}

	private record Stamp(long modifiedMillis, long size) {
	}

	static void start(Path directory) {
		var baseline = scan(directory);
		Registry.classFilesOnDisk(classNames(directory, baseline));
		var thread = new Thread(new ClassFileWatcher(directory, baseline), "hotreload-watcher");
		thread.setDaemon(true);
		thread.start();
	}

	@Override
	public void run() {
		while (!Thread.currentThread().isInterrupted()) {
			try {
				Thread.sleep(POLL_INTERVAL_MILLIS);
				applyChangesOnceTheCompilerHasFinishedWriting();
			}
			catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
			}
			catch (IOException | RuntimeException | LinkageError failure) {
				Log.line("reload attempt failed, nothing was changed: " + failure);
			}
		}
	}

	private void applyChangesOnceTheCompilerHasFinishedWriting() throws IOException {
		var seen = scan(this.directory);
		var stillBeingWritten = !seen.equals(this.lastSeen);
		this.lastSeen = seen;
		if (stillBeingWritten) {
			return;
		}
		var changed = new ArrayList<byte[]>();
		for (var entry : seen.entrySet()) {
			if (!entry.getValue().equals(this.applied.get(entry.getKey()))) {
				changed.add(Files.readAllBytes(entry.getKey()));
			}
		}
		this.applied = seen;
		Registry.classFilesOnDisk(classNames(this.directory, seen));
		if (changed.isEmpty()) {
			return;
		}
		for (var outcome : Registry.reload(changed)) {
			if (outcome.status() != ReloadOutcome.Status.UNCHANGED) {
				Log.line(outcome.toString());
			}
		}
	}

	private static Set<String> classNames(Path directory, Map<Path, Stamp> classFiles) {
		var names = new HashSet<String>();
		for (var path : classFiles.keySet()) {
			var relative = directory.relativize(path).toString().replace(File.separatorChar, '/');
			names.add(relative.substring(0, relative.length() - CLASS_FILE_SUFFIX.length()));
		}
		return Set.copyOf(names);
	}

	private static Map<Path, Stamp> scan(Path directory) {
		var stamps = new HashMap<Path, Stamp>();
		try (var paths = Files.walk(directory)) {
			for (var path : (Iterable<Path>) paths::iterator) {
				if (path.toString().endsWith(CLASS_FILE_SUFFIX)) {
					stamps.put(path, new Stamp(Files.getLastModifiedTime(path).toMillis(), Files.size(path)));
				}
			}
		}
		catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
		return stamps;
	}

}
