package jhotreload;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ClassFileWatcher implements Runnable {

	private static final long POLL_INTERVAL_MILLIS = 150;

	private static final String CLASS_FILE_SUFFIX = ".class";

	private final List<Path> directories;

	private Snapshot applied;

	private Snapshot lastSeen;

	private ClassFileWatcher(List<Path> directories, Snapshot baseline) {
		this.directories = directories;
		this.applied = baseline;
		this.lastSeen = baseline;
	}

	private record Stamp(long modifiedMillis, long size) {
	}

	private record Snapshot(Map<Path, Stamp> stamps, Set<String> classNames, boolean isComplete) {
	}

	static void start(List<Path> directories) {
		var baseline = scan(directories);
		Registry.classFilesSeenOnDisk(baseline.classNames());
		var thread = new Thread(new ClassFileWatcher(directories, baseline), "jhotreload-watcher");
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
		var seen = scan(this.directories);
		var stillBeingWritten = !seen.isComplete() || !seen.equals(this.lastSeen);
		this.lastSeen = seen;
		if (stillBeingWritten) {
			return;
		}
		var changed = new ArrayList<byte[]>();
		for (var entry : seen.stamps().entrySet()) {
			if (!entry.getValue().equals(this.applied.stamps().get(entry.getKey()))) {
				changed.add(Files.readAllBytes(entry.getKey()));
			}
		}
		this.applied = seen;
		Registry.classFilesSeenOnDisk(seen.classNames());
		if (changed.isEmpty()) {
			return;
		}
		for (var outcome : Registry.reload(changed)) {
			if (outcome.status() != ReloadOutcome.Status.UNCHANGED) {
				Log.line(outcome.toString());
			}
		}
	}

	private static Snapshot scan(List<Path> directories) {
		var stamps = new HashMap<Path, Stamp>();
		var classNames = new HashSet<String>();
		for (var directory : directories) {
			if (!Files.isDirectory(directory)) {
				continue;
			}
			try (var paths = Files.walk(directory)) {
				for (var path : (Iterable<Path>) paths::iterator) {
					if (path.toString().endsWith(CLASS_FILE_SUFFIX)) {
						stamps.put(path, new Stamp(Files.getLastModifiedTime(path).toMillis(), Files.size(path)));
						classNames.add(internalName(directory, path));
					}
				}
			}
			catch (IOException | UncheckedIOException changedWhileBeingRead) {
				return new Snapshot(Map.of(), Set.of(), false);
			}
		}
		return new Snapshot(stamps, Set.copyOf(classNames), true);
	}

	private static String internalName(Path directory, Path classFile) {
		var relative = directory.relativize(classFile).toString().replace(File.separatorChar, '/');
		return relative.substring(0, relative.length() - CLASS_FILE_SUFFIX.length());
	}

}
