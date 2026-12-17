package com.skagit.utils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

import javafx.util.Pair;

public class ResourcesLister {

	enum ResourceType {
		DIR("Dir"), RLTV_JAR("RltvJar"), ABS_JAR("AbsJar");

		String _s;

		ResourceType(final String s) {
			_s = s;
		}
	}

	public static class Resource {
		final public Path _cpEntry;
		final ResourceType _rsrcType;
		final public String _jarEntry;
		final public String _stringToUse;
		final public long _size;

		private Resource(final Path cpEntry, final ResourceType rsrcType, final String jarEntry,
				final String stringToUse, final long size) {
			_cpEntry = cpEntry;
			_rsrcType = rsrcType;
			_jarEntry = jarEntry;
			_stringToUse = stringToUse;
			_size = size;
		}

		public String getString() {
			return String.format("%s%s. Using %s, size[%d].", //
					_cpEntry, //
					_rsrcType == ResourceType.DIR ? String.format("(%s)", _rsrcType._s)
							: String.format("(%s):%s", _rsrcType._s, _jarEntry), //
					_stringToUse, //
					_size);
		}

		@Override
		public String toString() {
			return getString();
		}

		public InputStream getResourceAsStream() {
			return null;
		}
	}

	final private static String[] _CpEntries = System.getProperty("java.class.path").split(File.pathSeparator);
	final private static String _SeparatorString = String.valueOf(File.separatorChar); // (eg / or \)

	public static Resource[] getRsrcs(final Package pckg, final String regExForFileName) {
		final ArrayList<Resource> allRsrcs = new ArrayList<>();

		final String pckgName = pckg.getName();
		final int pckgNameLenP1 = pckgName.length() + 1;

		/** Compute the pattern for the directories. */
		final String regEx0;
		if ("\\".equals(_SeparatorString)) {
			/**
			 * Since _SeparatorString is a backslash, we need to send two of them, wherever
			 * we want a backslash, to Pattern.compile.
			 */
			final String doubledSeparator = _SeparatorString + _SeparatorString;
			regEx0 = pckgName.replace(".", doubledSeparator) + doubledSeparator;
		} else {
			regEx0 = pckgName.replace(".", _SeparatorString) + _SeparatorString;
		}
		final Pattern pattern0 = Pattern.compile(regEx0 + regExForFileName);

		/** Compute the pattern for the jarEntries in jarFiles. */
		final String pckgName1 = pckgName.replace('.', '/') + '/';
		final String regEx1 = pckgName1 + regExForFileName.replace("\\\\", "/");
		final Pattern pattern1 = Pattern.compile(regEx1 + "xxx"); // TMK!!

		for (final String cpEntry : _CpEntries) {
			final Path cpEntryPath = Paths.get(cpEntry);
			final File cpEntryFile = cpEntryPath.toFile();
			if (cpEntryFile.isDirectory()) {
				try {
					Files.walk(cpEntryPath) //
							.filter(Files::isRegularFile) //
							.map(path -> {
								final String pathString = path.toString();
								final Matcher matcher = pattern0.matcher(pathString);
								Resource rsrc = null;
								if (matcher.find()) {
									try {
										rsrc = new Resource(cpEntryPath, ResourceType.DIR, /* jarEntry= */null,
												pathString.substring(matcher.start() + pckgNameLenP1),
												Files.size(path));
									} catch (final IOException e) {
									}
								} else {
									rsrc = null;
								}
								return new Pair<String, Resource>(cpEntry, rsrc);
							})//
							.filter(pair -> pair.getValue() != null)//
							.map(Pair::getValue) //
							.forEach(r -> allRsrcs.add(r));
				} catch (final IOException e) {
					e.printStackTrace();
				}
			} else {
				/** JarFile. */
				try (JarFile jarFile = new JarFile(cpEntry)) {
					final Enumeration<JarEntry> jarEntries = jarFile.entries();
					StreamSupport
							.stream(Spliterators.spliteratorUnknownSize(jarEntries.asIterator(), Spliterator.ORDERED),
									/* parallel= */false)//
							.map(jarEntry -> {
								if (jarEntry.isDirectory()) {
									return new Pair<String, Resource>(cpEntry, null);
								}
								final String jarEntryName = jarEntry.getName();
								final Matcher matcher = pattern1.matcher(jarEntryName);
								final String toUse;
								if (matcher.find()) {
									if (jarEntryName.startsWith(pckgName1)) {
										toUse = jarEntryName.substring(matcher.start() + pckgNameLenP1);

									} else {
										/**
										 * The jarEntry does not start with pckgName. We need the entire absolute path
										 * within the jarFile.
										 */
										toUse = "/" + jarEntryName;
									}
									final ResourceType rsrcType = toUse.charAt(0) == '/' ? ResourceType.ABS_JAR
											: ResourceType.RLTV_JAR;
									final Resource rsrc = new Resource(cpEntryPath, rsrcType, jarEntryName, toUse,
											jarEntry.getSize());
									return new Pair<String, Resource>(cpEntry, rsrc);
								}
								return new Pair<String, Resource>(cpEntry, null);
							})//
							.filter(pair -> pair.getValue() != null)//
							.map(Pair::getValue)//
							.forEach(r -> allRsrcs.add(r));
				} catch (final IOException e) {
					e.printStackTrace();
				}
			}
		}

		final int nRsrcs = allRsrcs.size();
		final Resource[] rsrcArray = new Resource[nRsrcs];
		allRsrcs.toArray(rsrcArray);
		return rsrcArray;
	}
}
