package com.servoy.j2db.dataprocessing;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.ObjectKey;

/**
 *
 * @author rgansevles
 *
 */
public class FoundSetTest
{
	@Test
	public void testChangeEvents()
	{
		PksAndRecordsHolder pksAndRecordsHolder = new PksAndRecordsHolder(null, 123, true);

		final BufferedDataSet sorted = new BufferedDataSet();
		sorted.addRow(new Object[] { Integer.valueOf(1) });
		sorted.addRow(new Object[] { Integer.valueOf(2) });
		sorted.addRow(new Object[] { Integer.valueOf(3) });

		IFoundSetChanges changes = pksAndRecordsHolder.setPks(sorted, -1);

		assertNull(changes);

		BufferedDataSet pks = new BufferedDataSet();
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		pks.addRow(new Object[] { Integer.valueOf(4) });
		changes = pksAndRecordsHolder.setPks(pks, -1);

		assertNotNull(changes);

		assertEquals(1, changes.getChanges().size());

		IFoundSetChange change = changes.getChanges().get(0);
		assertEquals(FoundSetEvent.CHANGE_INSERT, change.getType());
		assertEquals(3, change.getFirstRow());
		assertEquals(3, change.getLastRow());

		pks = new BufferedDataSet();
		pks.addRow(new Object[] { Integer.valueOf(0) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		pks.addRow(new Object[] { Integer.valueOf(4) });
		changes = pksAndRecordsHolder.setPks(pks, -1);

		assertNotNull(changes);

		assertEquals(2, changes.getChanges().size());

		change = changes.getChanges().get(0);
		assertEquals(FoundSetEvent.CHANGE_UPDATE, change.getType());
		assertEquals(0, change.getFirstRow());
		assertEquals(3, change.getLastRow());

		change = changes.getChanges().get(1);
		assertEquals(FoundSetEvent.CHANGE_INSERT, change.getType());
		assertEquals(4, change.getFirstRow());
		assertEquals(4, change.getLastRow());


		pks = new BufferedDataSet();
		pks.addRow(new Object[] { Integer.valueOf(0) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		changes = pksAndRecordsHolder.setPks(pks, -1);

		assertNotNull(changes);

		assertEquals(1, changes.getChanges().size());
		change = changes.getChanges().get(0);
		assertEquals(FoundSetEvent.CHANGE_DELETE, change.getType());
		assertEquals(3, change.getFirstRow());
		assertEquals(4, change.getLastRow());

		pks = new BufferedDataSet();
		pks.addRow(new Object[] { Integer.valueOf(0) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		changes = pksAndRecordsHolder.setPks(pks, -1);

		assertNotNull(changes);

		assertEquals(2, changes.getChanges().size());
		change = changes.getChanges().get(0);
		assertEquals(FoundSetEvent.CHANGE_UPDATE, change.getType());
		assertEquals(2, change.getFirstRow());
		assertEquals(2, change.getLastRow());

		change = changes.getChanges().get(1);
		assertEquals(FoundSetEvent.CHANGE_INSERT, change.getType());
		assertEquals(3, change.getFirstRow());
		assertEquals(3, change.getLastRow());

		pks = new BufferedDataSet();
		pks.addRow(new Object[] { Integer.valueOf(0) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		changes = pksAndRecordsHolder.setPks(pks, -1);

		assertNotNull(changes);

		assertEquals(2, changes.getChanges().size());
		change = changes.getChanges().get(0);
		assertEquals(FoundSetEvent.CHANGE_DELETE, change.getType());
		assertEquals(3, change.getFirstRow());
		assertEquals(3, change.getLastRow());

		change = changes.getChanges().get(1);
		assertEquals(FoundSetEvent.CHANGE_UPDATE, change.getType());
		assertEquals(2, change.getFirstRow());
		assertEquals(2, change.getLastRow());
	}

	@Test
	public void testReorderDataSet()
	{
		PksAndRecordsHolder pksAndRecordsHolder = new PksAndRecordsHolder(null, 123, true);

		// sorted DS
		final BufferedDataSet sorted = new BufferedDataSet();
		sorted.addRow(new Object[] { Integer.valueOf(1), "A" });
		sorted.addRow(new Object[] { Integer.valueOf(2), "B" });
		sorted.addRow(new Object[] { Integer.valueOf(3), "C" });

		// same set different order
		BufferedDataSet ds = new BufferedDataSet();
		ds.addRow(new Object[] { Integer.valueOf(3), "C" });
		ds.addRow(new Object[] { Integer.valueOf(1), "A" });
		ds.addRow(new Object[] { Integer.valueOf(2), "B" });

		pksAndRecordsHolder.setPks(ds, -1);
		pksAndRecordsHolder.reorder(sorted);

		assertEquals(3, pksAndRecordsHolder.getPks().getRowCount());
		assertEquals("A", pksAndRecordsHolder.getPks().getRow(0)[1]);
		assertEquals("B", pksAndRecordsHolder.getPks().getRow(1)[1]);
		assertEquals("C", pksAndRecordsHolder.getPks().getRow(2)[1]);

		// smaller set
		ds = new BufferedDataSet();
		ds.addRow(new Object[] { Integer.valueOf(3), "C" });
		ds.addRow(new Object[] { Integer.valueOf(1), "A" });

		pksAndRecordsHolder.setPks(ds, -1);
		pksAndRecordsHolder.reorder(sorted);

		assertEquals(2, pksAndRecordsHolder.getPks().getRowCount());
		assertEquals("A", pksAndRecordsHolder.getPks().getRow(0)[1]);
		assertEquals("C", pksAndRecordsHolder.getPks().getRow(1)[1]);

		// larger set
		ds = new BufferedDataSet();
		ds.addRow(new Object[] { Integer.valueOf(3), "C" });
		ds.addRow(new Object[] { Integer.valueOf(1), "A" });
		ds.addRow(new Object[] { Integer.valueOf(4), "D" });
		ds.addRow(new Object[] { Integer.valueOf(2), "B" });

		pksAndRecordsHolder.setPks(ds, -1);
		pksAndRecordsHolder.reorder(sorted);

		assertEquals(4, pksAndRecordsHolder.getPks().getRowCount());
		assertEquals("A", pksAndRecordsHolder.getPks().getRow(0)[1]);
		assertEquals("B", pksAndRecordsHolder.getPks().getRow(1)[1]);
		assertEquals("C", pksAndRecordsHolder.getPks().getRow(2)[1]);
		assertEquals("D", pksAndRecordsHolder.getPks().getRow(3)[1]);

		// different types, equal values
		ds = new BufferedDataSet();
		ds.addRow(new Object[] { Integer.valueOf(3), "C" });
		ds.addRow(new Object[] { Double.valueOf(1), "A" });
		ds.addRow(new Object[] { Integer.valueOf(2), "B" });

		pksAndRecordsHolder.setPks(ds, -1);
		pksAndRecordsHolder.reorder(sorted);

		assertEquals(3, pksAndRecordsHolder.getPks().getRowCount());
		assertEquals("A", pksAndRecordsHolder.getPks().getRow(0)[1]);
		assertEquals(Double.valueOf(1), pksAndRecordsHolder.getPks().getRow(0)[0]);
		assertNotSame(Integer.valueOf(1), pksAndRecordsHolder.getPks().getRow(0)[0]);
		assertEquals("B", pksAndRecordsHolder.getPks().getRow(1)[1]);
		assertEquals("C", pksAndRecordsHolder.getPks().getRow(2)[1]);

		// with cached records
		ds = new BufferedDataSet();
		ds.addRow(new Object[] { Integer.valueOf(3), "C" });
		ds.addRow(new Object[] { Integer.valueOf(1), "A" });
		ds.addRow(new Object[] { Integer.valueOf(2), "B" });

		pksAndRecordsHolder.setPks(ds, -1);

		pksAndRecordsHolder.getCachedRecords().set(1, new DummyRecord("a"));
		pksAndRecordsHolder.getCachedRecords().set(2, new DummyRecord("b"));

		pksAndRecordsHolder.reorder(sorted);

		assertEquals("a", pksAndRecordsHolder.getCachedRecords().get(0).getAsTabSeparated());
		assertEquals("b", pksAndRecordsHolder.getCachedRecords().get(1).getAsTabSeparated());
		assertNull(pksAndRecordsHolder.getCachedRecords().get(2));

		// safety
		pksAndRecordsHolder.reorder(null);
		pksAndRecordsHolder.setPks(null, -1);
		pksAndRecordsHolder.reorder(sorted);
		pksAndRecordsHolder.reorder(null);
	}

	public static class DummyRecord implements IRecordInternal
	{
		private final String key;

		public DummyRecord(String key)
		{
			this.key = key;
		}

		public String getAsTabSeparated() // used to identify this dummy record
		{
			return key;
		}

		public String getPKHashKey()
		{
			return null;
		}

		public IFoundSetInternal getParentFoundSet()
		{
			return null;
		}

		public Row getRawData()
		{
			return null;
		}

		public IFoundSetInternal getRelatedFoundSet(String relationName)
		{
			return null;
		}

		public IFoundSetInternal getRelatedFoundSet(String relationName, List<SortColumn> defaultSortColumns)
		{
			return null;
		}

		public boolean isRelatedFoundSetLoaded(String relationName, String restName)
		{
			return false;
		}

		public Object setValue(String dataProviderID, Object value, boolean checkIsEditing)
		{
			return null;
		}

		public void addModificationListener(IModificationListener l)
		{
		}

		public boolean existInDataSource()
		{
			return false;
		}

		@Override
		public boolean isFlaggedForDeletion()
		{
			return false;
		}

		public Object[] getPK()
		{
			return null;
		}

		public Object getValue(String dataProviderID)
		{
			return null;
		}

		public Object getValue(String dataProviderID, boolean converted)
		{
			return null;
		}

		public boolean has(String dataprovider)
		{
			return false;
		}

		public boolean isLocked()
		{
			return false;
		}

		public void removeModificationListener(IModificationListener l)
		{
		}

		public Object setValue(String dataProviderID, Object value)
		{
			return null;
		}

		public boolean startEditing()
		{
			return false;
		}

		public void addModificationListner(IModificationListener l)
		{
		}

		public boolean existInDB()
		{
			return false;
		}

		public void removeModificationListner(IModificationListener l)
		{
		}

		public boolean isEditing()
		{
			return false;
		}

		public void notifyChange(ModificationEvent e, FireCollector collector)
		{
		}

		public boolean startEditing(boolean mustFireEditRecordChange)
		{
			return false;
		}

		public int stopEditing()
		{
			return 0;
		}

		public Exception getException()
		{
			return null;
		}

		public void rowRemoved()
		{
		}

		@Override
		public JSRecordMarkers getRecordMarkers()
		{
			return null;
		}

		@Override
		public void setRecordMarkers(JSRecordMarkers object)
		{
		}

		@Override
		public ObjectKey getKey()
		{
			return new ObjectKey(this);
		}
	}

}
