/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.dataprocessing;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author acostescu
 */
public class FireCollectableTest
{

	static record ChangeFired(int firstRow, int lastRow, int changeType, Set<String> dataproviders)
	{
	}

	static class TestRecord extends Record
	{

		private final int indexOfRecord;
		private final int iterationIndexInMap;

		TestRecord(int indexOfRecord, int iterationIndexInMap)
		{
			super(null);
			this.indexOfRecord = indexOfRecord;
			this.iterationIndexInMap = iterationIndexInMap;
		}

	}

	List<ChangeFired> changesFired = new ArrayList<>();
	int chIdx = 0;
	private IFireCollectable fc;

	@BeforeEach
	protected void setUp() throws Exception
	{
		fc = new IFireCollectable()
		{

			@Override
			public int getRecordIndex(IRecord record)
			{
				return ((TestRecord)record).indexOfRecord;
			}

			@Override
			public void fireFoundSetEvent(int firstRow, int lastRow, int changeType, Set<String> dataproviders)
			{
				changesFired.add(new ChangeFired(firstRow, lastRow, changeType, new HashSet<>(dataproviders)));
			}
		};
	}

	@AfterEach
	protected void tearDown() throws Exception
	{
		changesFired.clear();
		chIdx = 0;
	}

	@Test
	public void testBasic()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(Set.of("dpA")));
		fc.completeFire(recordsAndChangedDPs);

		expectNextFiredChangeToBe(1, 1, Set.of("dpA"));
	}

	@Test
	public void test2DPsOnSameIndex()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(Set.of("dpA", "dpB")));

		fc.completeFire(recordsAndChangedDPs);

		expectNextFiredChangeToBe(1, 1, Set.of("dpA", "dpB"));
	}

	@Test
	public void test2RecordsApartFromEachotherProcessedASC()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(0, 1), new HashSet<>(Set.of("dpA")));
		recordsAndChangedDPs.put(new TestRecord(3, 5), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

//		expectNextFiredChangeToBe(0, 0, Set.of("dpA"));
//		expectNextFiredChangeToBe(3, 3, Set.of("dpB"));
		expectNextFiredChangeToBe(0, 3, Set.of("dpA", "dpB"));
	}

	@Test
	public void test2RecordsApartFromEachotherProcessedDESC()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(0, 5), new HashSet<>(Set.of("dpA")));
		recordsAndChangedDPs.put(new TestRecord(3, 1), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

//		expectNextFiredChangeToBe(0, 0, Set.of("dpA"));
//		expectNextFiredChangeToBe(3, 3, Set.of("dpB"));
		expectNextFiredChangeToBe(0, 3, Set.of("dpA", "dpB"));
	}

	@Test
	public void test2SeqRecordsSameDPsProcessedASC()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(2, 5), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

		expectNextFiredChangeToBe(1, 2, Set.of("dpB"));
	}

	@Test
	public void test2SeqRecordsSameDPsProcessedDESC()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 5), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(2, 1), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

		expectNextFiredChangeToBe(1, 2, Set.of("dpB"));
	}

	@Test
	public void test4SeqRecordsSameDPsProcessedOutOfOrder()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(4, 2), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(2, 3), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(3, 4), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(5, 5), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(0, 6), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

		expectNextFiredChangeToBe(0, 5, Set.of("dpB"));
	}

	@Test
	public void test4SeqRecords2DPsProcessedOutOfOrder()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(4, 2), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(2, 3), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(3, 4), new HashSet<>(Set.of("dpA")));
		recordsAndChangedDPs.put(new TestRecord(5, 5), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(0, 6), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

//		expectNextFiredChangeToBe(0, 2, Set.of("dpB"));
//		expectNextFiredChangeToBe(3, 3, Set.of("dpA"));
//		expectNextFiredChangeToBe(4, 5, Set.of("dpB"));
		expectNextFiredChangeToBe(0, 5, Set.of("dpA", "dpB"));
	}

	@Test
	public void test4SeqRecordsSameDPsPlusOneSeparateProcessedOutOfOrder()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 1), new HashSet<>(new HashSet<>(Set.of("dpB"))));
		recordsAndChangedDPs.put(new TestRecord(4, 2), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(2, 3), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(3, 4), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(5, 5), new HashSet<>(Set.of("dpB")));
		recordsAndChangedDPs.put(new TestRecord(0, 6), new HashSet<>(Set.of("dpB")));

		recordsAndChangedDPs.put(new TestRecord(15, 7), new HashSet<>(Set.of("dpB")));

		fc.completeFire(recordsAndChangedDPs);

//		expectNextFiredChangeToBe(0, 5, Set.of("dpB"));
//		expectNextFiredChangeToBe(15, 15, Set.of("dpB"));
		expectNextFiredChangeToBe(0, 15, Set.of("dpB"));
	}

	@Test
	public void test4SeqRecordsMultipleDPsPlusOneSeparateProcessedOutOfOrder()
	{
		SortedMap<IRecord, Set<String>> recordsAndChangedDPs = new TreeMap<>(
			(r1, r2) -> ((TestRecord)r1).iterationIndexInMap - ((TestRecord)r2).iterationIndexInMap);
		recordsAndChangedDPs.put(new TestRecord(1, 4), new HashSet<>(Set.of("dpB", "dpY")));
		recordsAndChangedDPs.put(new TestRecord(4, 5), new HashSet<>(Set.of("dpB", "dpY")));
		recordsAndChangedDPs.put(new TestRecord(2, 3), new HashSet<>(Set.of("dpB", "dpY")));
		recordsAndChangedDPs.put(new TestRecord(3, 6), new HashSet<>(Set.of("dpB", "dpX")));
		recordsAndChangedDPs.put(new TestRecord(5, 2), new HashSet<>(Set.of("dpB", "dpY")));
		recordsAndChangedDPs.put(new TestRecord(0, 1), new HashSet<>(Set.of("dpB", "dpY")));

		recordsAndChangedDPs.put(new TestRecord(15, 0), new HashSet<>(Set.of("dpA", "dpY")));

		fc.completeFire(recordsAndChangedDPs);

//		expectNextFiredChangeToBe(0, 2, Set.of("dpB", "dpY"));
//		expectNextFiredChangeToBe(3, 3, Set.of("dpB", "dpX"));
//		expectNextFiredChangeToBe(4, 5, Set.of("dpB", "dpY"));
//		expectNextFiredChangeToBe(15, 15, Set.of("dpA", "dpY"));
		expectNextFiredChangeToBe(0, 15, Set.of("dpA", "dpB", "dpX", "dpY"));
	}

	private void expectNextFiredChangeToBe(int start, int end, Set<String> dps)
	{
		assertEquals(start, changesFired.get(chIdx).firstRow);
		assertEquals(end, changesFired.get(chIdx).lastRow);
		assertEquals(FoundSetEvent.CHANGE_UPDATE, changesFired.get(chIdx).changeType);

		assertEquals(dps, changesFired.get(chIdx).dataproviders);

		chIdx++;
	}

}
