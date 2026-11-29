package com.servoy.j2db.util.gui;

import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.ListSelectionModel;
import javax.swing.event.ListDataListener;
import javax.swing.event.TableModelListener;

import com.servoy.j2db.dataprocessing.FoundSetTest.DummyRecord;
import com.servoy.j2db.dataprocessing.IDeleteTrigger;
import com.servoy.j2db.dataprocessing.IFoundSetEventListener;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.IModificationListener;
import com.servoy.j2db.dataprocessing.IRecord;
import com.servoy.j2db.dataprocessing.IRecordCallback;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.ISelectionChangeListener;
import com.servoy.j2db.dataprocessing.ISwingFoundSet;
import com.servoy.j2db.dataprocessing.PrototypeState;
import com.servoy.j2db.dataprocessing.SQLSheet;
import com.servoy.j2db.dataprocessing.SortColumn;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.querybuilder.IQueryBuilder;
import com.servoy.j2db.scripting.UsedDataProviderTracker;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.model.AlwaysRowSelectedSelectionModel;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class AlwaysRowSelectedSelectionModelTest
{
	@Test
	public void testSetSelectedRecord()
	{
		MySwingFoundSet myFoundSet = new MySwingFoundSet();
		AlwaysRowSelectedSelectionModel selectionModel = new AlwaysRowSelectedSelectionModel(myFoundSet);
		myFoundSet.setSize(20);
		myFoundSet.setSelectionModel(selectionModel);

		assertEquals(-1, selectionModel.getSelectedRow());

		selectionModel.setSelectedRow(10);
		assertEquals(10, selectionModel.getSelectedRow());
		assertEquals(10, selectionModel.getMinSelectionIndex());
		assertEquals(10, selectionModel.getMaxSelectionIndex());
		assertEquals(10, selectionModel.getAnchorSelectionIndex());
		assertEquals(10, selectionModel.getLeadSelectionIndex());
		assertEquals(true, selectionModel.isSelectedIndex(10));

		// insertIndexInterval - insert before selected
		myFoundSet.insertIndexInterval(8, 4);
		assertEquals(14, selectionModel.getSelectedRow());
		// insertIndexInterval - insert on selected
		myFoundSet.insertIndexInterval(14, 2);
		assertEquals(16, selectionModel.getSelectedRow());
		// insertIndexInterval - insert after selected
		myFoundSet.insertIndexInterval(18, 2);
		assertEquals(16, selectionModel.getSelectedRow());

		// removeIndexInterval - remove before selected
		myFoundSet.removeIndexInterval(0, 2);
		assertEquals(13, selectionModel.getSelectedRow());
		// removeIndexInterval - remove on selected
		myFoundSet.removeIndexInterval(12, 14);
		assertEquals(12, selectionModel.getSelectedRow());
		// removeIndexInterval - remove after selected
		myFoundSet.removeIndexInterval(14, 15);
		assertEquals(12, selectionModel.getSelectedRow());

		// removeIndexInterval - remove selected row at beginning of interval
		myFoundSet.removeIndexInterval(12, 13);
		assertEquals(12, selectionModel.getSelectedRow());

		// removeIndexInterval - remove selected row at end of interval
		myFoundSet.removeIndexInterval(11, 12);
		assertEquals(11, selectionModel.getSelectedRow());

		// selection is outside foundset size
		myFoundSet.setSize(10);

		// selection is removed with removeIndexInterval
		selectionModel.setSelectedRow(3);
		myFoundSet.removeIndexInterval(0, 3);
		assertEquals(0, selectionModel.getSelectedRow());

		// selection is empty with removeIndexInterval
		myFoundSet.removeIndexInterval(0, 5);
		assertEquals(-1, selectionModel.getSelectedRow());

		// selection is outside foundset size
		myFoundSet.setSize(10);

		// selection is removed with removeIndexInterval: remove from selection to the end
		selectionModel.setSelectedRow(5);
		myFoundSet.removeIndexInterval(5, 9);
		assertEquals(4, selectionModel.getSelectedRow());

		// cannot select outside the foundset size
		selectionModel.setSelectedRow(50);
		assertEquals(4, selectionModel.getSelectedRow());

		// selecting a single row, must clear the currently selected rows
		selectionModel.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		selectionModel.setSelectedRows(new int[] { 1, 2 });
		selectionModel.setSelectedRow(1);
		assertEquals(1, selectionModel.getSelectedRows().length);
		assertEquals(1, selectionModel.getSelectedRow());

		// clearing selection for a non-empty foundset is allowed for printing
		selectionModel.hideSelectionForPrinting();
		assertEquals(-1, selectionModel.getSelectedRow());

		// clearing selection should work for size 0
		myFoundSet.setSize(0);
		selectionModel.setSelectedRow(-1);
		assertEquals(-1, selectionModel.getSelectedRow());
	}

	class MySwingFoundSet implements ISwingFoundSet
	{
		public int duplicateRecord(int recordIndex, int indexToAdd) throws ServoyException
		{
			return 0;
		}

		public int newRecord(int indexToAdd, boolean changeSelection) throws ServoyException
		{
			return 0;
		}

		private int size;
		private AlwaysRowSelectedSelectionModel selectionModel;

		void insertIndexInterval(int index, int length)
		{
			size += length;
			selectionModel.insertIndexInterval(index, length, true);
		}

		public void completeFire(Map<IRecord, Set<String>> entries)
		{
		}

		void removeIndexInterval(int index0, int index1)
		{
			size -= (index1 - index0 + 1);
			selectionModel.removeIndexInterval(index0, index1);
		}

		void setSize(int size)
		{
			this.size = size;
		}

		void setSelectionModel(AlwaysRowSelectedSelectionModel selectionModel)
		{
			this.selectionModel = selectionModel;
		}

		public void addTableModelListener(TableModelListener l)
		{
		}

		@Override
		public void addSelectionChangeListener(ISelectionChangeListener l)
		{

		}

		@Override
		public void removeSelectionChangeListener(ISelectionChangeListener l)
		{

		}

		public void fireTableModelEvent(int row, int row2, int column, int update)
		{
		}

		public AlwaysRowSelectedSelectionModel getSelectionModel()
		{
			return null;
		}

		public void removeTableModelListener(TableModelListener l)
		{
		}

		public void addParent(IRecordInternal record)
		{
		}

		public IFoundSetInternal copy(boolean unrelate) throws ServoyException
		{
			return null;
		}

		public IFoundSetInternal copyCurrentRecordFoundSet() throws ServoyException
		{
			return null;
		}


		@Override
		public void deleteAllInternal(IDeleteTrigger deleteTrigger) throws ServoyException
		{
		}

		public void fireAggregateChangeWithEvents(IRecordInternal record)
		{
		}

		public Object getCalculationValue(IRecordInternal record, String dataProviderID, Object[] vargs, UsedDataProviderTracker usedDataProviderTracker)
		{
			return null;
		}

		public IFoundSetManagerInternal getFoundSetManager()
		{
			return null;
		}

		public PrototypeState getPrototypeState()
		{
			return null;
		}

		public IRecordInternal getRecord(int row)
		{
			return row < size ? new DummyRecord(null) : null;
		}

		public IRecordInternal[] getRecords(int startrow, int count)
		{
			return null;
		}

		public IRecordInternal getRecord(Object[] pk)
		{
			return null;
		}

		public IFoundSetInternal getRelatedFoundSet(IRecordInternal record, String relationName, List<SortColumn> defaultSortColumns) throws ServoyException
		{
			return null;
		}

		public boolean isValidRelation(String name)
		{
			return false;
		}

		public SQLSheet getSQLSheet()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSetInternal#containsAggregate(java.lang.String)
		 */
		@Override
		public boolean containsAggregate(String name)
		{
			return false;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSetInternal#containsCalculation(java.lang.String)
		 */
		@Override
		public boolean containsCalculation(String dataProviderID)
		{
			return false;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSetInternal#getColumnIndex(java.lang.String)
		 */
		@Override
		public int getColumnIndex(String dataProviderID)
		{
			return -1;
		}

		public List<SortColumn> getSortColumns()
		{
			return null;
		}

		public ITable getTable()
		{
			return null;
		}

		public void sort(List<SortColumn> sortColumns, boolean defer) throws ServoyException
		{
		}

		public void addFoundSetEventListener(IFoundSetEventListener l)
		{
		}

		public void clear()
		{
		}

		public void deleteAllRecords() throws ServoyException
		{
		}

		public void deleteRecord(int row) throws ServoyException
		{
		}

		/**
		 * @see com.servoy.j2db.dataprocessing.IFoundSetInternal#deleteRecord(com.servoy.j2db.dataprocessing.IRecordInternal)
		 */
		public void deleteRecord(IRecordInternal record) throws ServoyException
		{
		}

		public int duplicateRecord(int row, boolean addOnTop) throws ServoyException
		{
			return 0;
		}

		public String[] getDataProviderNames(int type)
		{
			return null;
		}

		public String getDataSource()
		{
			return null;
		}

		public int getRecordIndex(IRecord record)
		{
			return 0;
		}

		public String getRelationName()
		{
			return null;
		}

		public int getSelectedIndex()
		{
			return 0;
		}

		public int getSize()
		{
			return size;
		}

		public boolean isInFindMode()
		{
			return false;
		}

		public boolean find()
		{
			return false;
		}

		@Override
		public int search() throws Exception
		{
			return 0;
		}

		public boolean isRecordEditable(int row)
		{
			return false;
		}

		public void loadAllRecords() throws ServoyException
		{
		}

		public int newRecord(boolean addOnTop, boolean changeSelection) throws ServoyException
		{
			return 0;
		}

		public void removeFoundSetEventListener(IFoundSetEventListener l)
		{
		}

		public boolean setSelectedIndex(int selectedRow)
		{
			return true;
		}

		public void browseAll() throws ServoyException
		{
		}

		public void deleteAll() throws ServoyException
		{
		}

		public String getRecordToStringDataProviderID()
		{
			return null;
		}

		public void makeEmpty()
		{
		}

		public int newRecord() throws ServoyException
		{
			return 0;
		}

		public int newRecord(boolean addOnTop) throws ServoyException
		{
			return 0;
		}

		public void setRecordToStringDataProviderID(String dataProviderID)
		{
		}

		public void sort(List<SortColumn> sortColumns) throws ServoyException
		{
		}

		public boolean containsDataProvider(String dataProviderID)
		{
			return false;
		}

		public Object getDataProviderValue(String dataProviderID)
		{
			return null;
		}

		public Object setDataProviderValue(String dataProviderID, Object value)
		{
			return null;
		}

		public Class< ? > getColumnClass(int columnIndex)
		{
			return null;
		}

		public int getColumnCount()
		{
			return 0;
		}

		public String getColumnName(int columnIndex)
		{
			return null;
		}

		public int getRowCount()
		{
			return size;
		}

		public Object getValueAt(int rowIndex, int columnIndex)
		{
			return null;
		}

		public boolean isCellEditable(int rowIndex, int columnIndex)
		{
			return false;
		}

		public void setValueAt(Object value, int rowIndex, int columnIndex)
		{
		}

		public boolean isCellEditable(int rowIndex)
		{
			return false;
		}

		public void setElementAt(Object value, int rowIndex)
		{
		}

		public void addListDataListener(ListDataListener l)
		{
		}

		public Object getElementAt(int index)
		{
			return null;
		}

		public void removeListDataListener(ListDataListener l)
		{
		}

		public void addAggregateModificationListener(IModificationListener listener)
		{
		}

		public void removeAggregateModificationListener(IModificationListener listener)
		{
		}

		public boolean hadMoreRows()
		{
			return false;
		}

		public String getSort()
		{
			return null;
		}

		public void setSort(String sortString) throws ServoyException
		{
		}

		public void sort(Comparator<Object[]> recordPKComparator)
		{
		}

		public boolean loadByQuery(IQueryBuilder query) throws ServoyException
		{
			return false;
		}

		public IQueryBuilder getQuery()
		{
			return null;
		}

		@Override
		public ISQLSelect getQuerySelectForReading()
		{
			return null;
		}

		@Override
		public Object forEach(IRecordCallback callback)
		{
			return null;

		}

		@Override
		public Iterator<IRecord> iterator()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSet#setMultiSelect(boolean)
		 */
		@Override
		public void setMultiSelect(boolean multiSelect)
		{
			// TODO Auto-generated method stub

		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSet#isMultiSelect()
		 */
		@Override
		public boolean isMultiSelect()
		{
			// TODO Auto-generated method stub
			return false;
		}

		@Override
		public boolean setSelectedIndexes(int[] indexes)
		{
			return true;
		}

		@Override
		public int[] getSelectedIndexes()
		{
			return new int[] { 0 };
		}

		@Override
		public int getRecordIndex(String pkHash, int hintStart)
		{
			return -1;
		}

		@Override
		public int getID()
		{
			return 0;
		}

		@Override
		public int getIDInternal()
		{
			return 0;
		}

		@Override
		public void fireFoundSetChanged()
		{
		}

		@Override
		public int getRawSize()
		{
			return getSize();
		}

		@Override
		public boolean isInitialized()
		{
			return true;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.ISwingFoundSet#pinMultiSelectIfNeeded(boolean, int, int)
		 */
		@Override
		public void pinMultiSelectIfNeeded(boolean multiSelect, String formName, int pinLevel)
		{
			// TODO Auto-generated method stub

		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.ISwingFoundSet#unpinMultiSelectIfNeeded(int)
		 */
		@Override
		public void unpinMultiSelectIfNeeded(String formName)
		{
			// TODO Auto-generated method stub

		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IFoundSet#getCurrentStateQuery(boolean, boolean)
		 */
		@Override
		public QuerySelect getCurrentStateQuery(boolean reduceSearch, boolean clone) throws ServoyException
		{
			// TODO Auto-generated method stub
			return null;
		}

		@Override
		public void fireFoundSetEvent(int firstRow, int lastRow, int changeType, Set<String> dataproviders)
		{
			// not used because completeFire(...) default was overridden with a blank method
		}

	}

}
