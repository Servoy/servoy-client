/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

 This program is free software; you can redistribute it and/or modify it under
 the terms of the GNU Affero General Public License as published by the Free
 Software Foundation; either version 3 of the License, or (at your option) any
 later version.

 This program is distributed in the hope that it will be useful, but WITHOUT
 ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

 You should have received a copy of the GNU Affero General Public License along
 with this program; if not, see http://www.gnu.org/licenses or write to the Free
 Software Foundation,Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301
 */
package com.servoy.j2db.util.serialize;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Date;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringTokenizer;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jabsorb.serializer.UnmarshallException;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Undefined;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.DataSetWithIndex;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.scripting.JSMap;
import com.servoy.j2db.scripting.ServoyNativeArray;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.Settings;
import com.servoy.j2db.util.UUID;

/**
 * Allowlist for the java classes that may be created from a <code>javaClass</code> hint in JSON that is deserialized
 * through the {@link JSONSerializerWrapper}.
 * <p>
 * The hint is chosen by whoever produced the JSON, so it must never be able to select an arbitrary class of the classpath.
 * Only the classes that Servoy itself writes as hints (see {@link #DEFAULT_ALLOWED_CLASSES}) are accepted by default.
 * </p>
 * <p>
 * More classes can be allowed with the property {@link #ALLOWED_CLASSES_PROPERTY}, either as a Servoy property (servoy.properties)
 * or as a system property (-D...). The value is a comma, semicolon or whitespace separated list of fully qualified class names;
 * an entry that ends with <code>.*</code> allows every class of that package (and its sub packages). Arrays of an allowed class are allowed too.
 * </p>
 */
public final class JSONClassAllowList
{
	/**
	 * Name of the Servoy property or system property that lists extra classes that may be created from a javaClass hint.
	 */
	public static final String ALLOWED_CLASSES_PROPERTY = "servoy.json.allowed.classes";

	/**
	 * The classes Servoy writes as javaClass hints itself (or that its serializers can create), all of them are known and safe to create.
	 */
	public static final java.util.Set<String> DEFAULT_ALLOWED_CLASSES = Stream.of(
		// plain values
		Object.class, String.class, Boolean.class, Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class, Character.class,
		Number.class, BigDecimal.class, BigInteger.class,
		// dates
		Date.class, Timestamp.class, Time.class, java.sql.Date.class,
		// collections, the same types that the jabsorb serializers can create
		List.class, AbstractList.class, ArrayList.class, LinkedList.class, Vector.class, Map.class, AbstractMap.class, HashMap.class, LinkedHashMap.class,
		TreeMap.class, Set.class, AbstractSet.class, HashSet.class, LinkedHashSet.class, TreeSet.class, Dictionary.class, Hashtable.class,
		// javascript and Servoy types
		NativeObject.class, NativeArray.class, ServoyNativeArray.class, Undefined.class, JSMap.class, QBSelect.class, UUID.class, JSDataSet.class, BufferedDataSet.class, DataSetWithIndex.class)
		.map(Class::getName).collect(Collectors.toUnmodifiableSet());

	// cache of the last parsed property value
	private static volatile String lastRawValue;
	private static volatile ParsedExtraClasses lastParsed = new ParsedExtraClasses(java.util.Set.of(), java.util.List.of());

	private JSONClassAllowList()
	{
	}

	/**
	 * @param className the class name from a javaClass hint, can be an array class name like <code>[Ljava.lang.Object;</code>
	 * @return true if a class with that name may be created
	 */
	public static boolean isAllowed(String className)
	{
		if (className == null) return false;
		String name = className;
		if (name.startsWith("["))
		{
			// array, check the component type
			int i = 0;
			while (i < name.length() && name.charAt(i) == '[')
			{
				i++;
			}
			String component = name.substring(i);
			if (component.length() == 1)
			{
				// primitive array, like [B
				return "BCDFIJSZ".indexOf(component.charAt(0)) >= 0;
			}
			if (component.length() < 3 || component.charAt(0) != 'L' || component.charAt(component.length() - 1) != ';') return false;
			name = component.substring(1, component.length() - 1);
		}
		if (DEFAULT_ALLOWED_CLASSES.contains(name)) return true;

		ParsedExtraClasses extra = getExtraClasses();
		if (extra.names.contains(name)) return true;
		for (String prefix : extra.packagePrefixes)
		{
			if (name.startsWith(prefix)) return true;
		}
		return false;
	}

	/**
	 * Load the class for a javaClass hint, but only if it is allowed.
	 * The message of the exception is the same when the class is not allowed and when it does not exist, to not give the sender a way to probe the classpath.
	 *
	 * @param className the class name from a javaClass hint
	 * @throws UnmarshallException when the class is not allowed or can't be found
	 */
	public static Class< ? > loadAllowedClass(String className) throws UnmarshallException
	{
		if (!isAllowed(className))
		{
			logRejected(className);
			throw new UnmarshallException(hintErrorMessage(className));
		}
		try
		{
			return Class.forName(className);
		}
		catch (ClassNotFoundException | LinkageError e)
		{
			throw new UnmarshallException(hintErrorMessage(className), e);
		}
	}

	/**
	 * The message is the same for a class that is not allowed and for a class that does not exist, so it does not tell the sender anything about the classpath.
	 * It does contain the class name (cleaned, it came from the sender) so that an administrator can see what has to be allowed.
	 */
	private static String hintErrorMessage(String className)
	{
		return "Class " + sanitizeForLog(className) + " specified in javaClass hint is not available";
	}

	private static void logRejected(String className)
	{
		// the full class name is logged on purpose, so that an administrator can see what was refused and decide to allow it
		Debug.warn("SECURITY WARNING: a JSON value contains a javaClass hint for a class that is not in the list of allowed classes, it was NOT deserialized.\n" +
			"  Class: " + sanitizeForLog(className) + "\n" +
			"  If this class is expected and trusted (for example data that is stored in the database or sent by your own clients), allow it by adding the full class name (or a package with a '.*' suffix) to the property '" +
			ALLOWED_CLASSES_PROPERTY + "' in servoy.properties or as a system property (-D" + ALLOWED_CLASSES_PROPERTY + "=...), multiple values can be separated by a comma.\n" +
			"  If you did not expect this, someone may be trying to make the server create arbitrary classes, do NOT allow it.");
	}

	private static String sanitizeForLog(String className)
	{
		if (className == null) return "null";
		String s = className.length() > 300 ? className.substring(0, 300) + "..." : className;
		// no line breaks or control characters from the sender in the log
		return s.replaceAll("[\\p{Cntrl}]", "?");
	}

	private static ParsedExtraClasses getExtraClasses()
	{
		String raw = System.getProperty(ALLOWED_CLASSES_PROPERTY);
		String fromSettings = null;
		try
		{
			fromSettings = Settings.getInstance().getProperty(ALLOWED_CLASSES_PROPERTY);
		}
		catch (RuntimeException e)
		{
			// settings not available, use the system property only
		}
		if (fromSettings != null) raw = raw == null ? fromSettings : raw + "," + fromSettings;

		if (java.util.Objects.equals(raw, lastRawValue)) return lastParsed;
		return parse(raw);
	}

	private static synchronized ParsedExtraClasses parse(String raw)
	{
		java.util.Set<String> names = new HashSet<>();
		java.util.List<String> prefixes = new ArrayList<>();
		if (raw != null)
		{
			StringTokenizer tokenizer = new StringTokenizer(raw, ",; \t\r\n");
			while (tokenizer.hasMoreTokens())
			{
				String entry = tokenizer.nextToken().trim();
				if (entry.endsWith(".*"))
				{
					prefixes.add(entry.substring(0, entry.length() - 1)); // keep the trailing dot
				}
				else if (!entry.isEmpty())
				{
					names.add(entry);
				}
			}
		}
		ParsedExtraClasses parsed = new ParsedExtraClasses(names, prefixes);
		lastParsed = parsed;
		lastRawValue = raw;
		return parsed;
	}

	private static final class ParsedExtraClasses
	{
		final java.util.Set<String> names;
		final java.util.List<String> packagePrefixes;

		ParsedExtraClasses(java.util.Set<String> names, java.util.List<String> packagePrefixes)
		{
			this.names = names;
			this.packagePrefixes = packagePrefixes;
		}
	}
}
