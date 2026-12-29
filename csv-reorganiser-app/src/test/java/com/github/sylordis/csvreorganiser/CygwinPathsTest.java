package com.github.sylordis.csvreorganiser;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class CygwinPathsTest {

	@TempDir
	Path directory;

	@Test
	void leavesPathsAloneWithoutCygwin() throws IOException {
		String[] paths = { "/home/test/config.yaml", "/data/in.csv", "out.csv" };
		assertArrayEquals(paths, CygwinPaths.convert(paths, directory.toString()));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void convertsOnlyPosixPathsInArgumentOrder() throws IOException {
		Path bin = installCygpath("""
				[ "$1" = "-aw" ] && [ "$2" = "-C" ] && [ "$3" = "UTF8" ] && [ "$4" = "--" ] || exit 1
				shift 4
				for path do
				    printf 'C:/cygwin64%s\\n' "$path"
				done
				""");
		String[] paths = { "/home/Jane Doe/é.yaml", "first.csv", "D:\\second.csv", "//server/share/input.csv",
		        "/mnt/elsewhere/third.csv", "/tmp/target file.csv" };
		String[] expected = { "C:/cygwin64/home/Jane Doe/é.yaml", "first.csv", "D:\\second.csv",
		        "//server/share/input.csv", "C:/cygwin64/mnt/elsewhere/third.csv", "C:/cygwin64/tmp/target file.csv" };

		assertArrayEquals(expected, CygwinPaths.convert(paths, bin.toString()));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void rejectsIncompleteConversionBeforeWritingTheTarget() throws IOException {
		Path bin = installCygpath("echo 'C:/converted.yaml'");
		String[] paths = { "/home/user/config.yaml", "/data/source.csv", "/tmp/target.csv" };
		assertThrows(IOException.class, () -> CygwinPaths.convert(paths, bin.toString()));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void rejectsFailedConversionEvenWithOutput() throws IOException {
		Path bin = installCygpath("echo 'C:/converted.yaml'; exit 1");
		String[] paths = { "/home/user/config.yaml", "source.csv", "target.csv" };
		assertThrows(IOException.class, () -> CygwinPaths.convert(paths, bin.toString()));
	}

	@Test
	@EnabledOnOs(OS.WINDOWS)
	void convertsCygwinRootOnWindowsWithCygwinInstalled() throws IOException {
		String searchPath = System.getenv("PATH");
		assumeTrue(searchPath != null && Arrays.stream(searchPath.split(File.pathSeparator))
		        .anyMatch(bin -> new File(bin, "cygwin1.dll").isFile() && new File(bin, "cygpath.exe").isFile()));

		String[] result = CygwinPaths.convert(new String[] { "/", "/home/Example User/new file.csv" }, searchPath);
		assertTrue(Path.of(result[0]).isAbsolute());
		assertTrue(Path.of(result[1]).isAbsolute());
		assertTrue(Path.of(result[1]).endsWith(Path.of("Example User", "new file.csv")));
	}

	private Path installCygpath(String script) throws IOException {
		Path bin = Files.createDirectory(directory.resolve("cygwin bin"));
		Files.createFile(bin.resolve("cygwin1.dll"));
		Path program = Files.writeString(bin.resolve("cygpath.exe"), "#!/bin/sh\n" + script);
		assertTrue(program.toFile().setExecutable(true));
		return bin;
	}
}
