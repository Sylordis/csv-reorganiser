package com.github.sylordis.csvreorganiser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Convert shell-expanded paths using Cygwin's own mount table on Windows. */
final class CygwinPaths {

	private CygwinPaths() {
	}

	static String[] convert(String[] paths, String searchPath) throws IOException {
		List<Integer> positions = new ArrayList<>();
		for (int i = 0; i < paths.length; i++) {
			if (paths[i].startsWith("/") && !paths[i].startsWith("//"))
				positions.add(i);
		}
		if (positions.isEmpty() || searchPath == null)
			return paths;

		// Use an absolute path to Cygwin's executable, never a program from the working directory.
		for (String directory : searchPath.split(File.pathSeparator)) {
			File bin = new File(directory);
			File cygpath = new File(bin, "cygpath.exe");
			if (bin.isAbsolute() && new File(bin, "cygwin1.dll").isFile() && cygpath.isFile())
				return convert(paths, positions, cygpath);
		}
		return paths;
	}

	private static String[] convert(String[] paths, List<Integer> positions, File cygpath) throws IOException {
		ProcessBuilder builder = new ProcessBuilder(cygpath.getPath(), "-aw", "-C", "UTF8", "--");
		for (int index : positions)
			builder.command().add(paths[index]);

		Process process = builder.redirectError(ProcessBuilder.Redirect.INHERIT).start();
		try (var reader = process.inputReader(StandardCharsets.UTF_8)) {
			String[] converted = paths.clone();
			for (int index : positions) {
				String path = reader.readLine();
				if (path == null || path.isEmpty())
					throw new IOException("cygpath did not convert " + paths[index]);
				converted[index] = path;
			}
			if (reader.readLine() != null || process.waitFor() != 0)
				throw new IOException("Unexpected result from cygpath");
			return converted;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while converting Cygwin paths", e);
		} finally {
			process.destroy();
		}
	}
}
