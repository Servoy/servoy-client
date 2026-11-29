/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2012 Servoy BV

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

package com.servoy.j2db.util;

import javax.swing.DefaultListModel;
import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.IValueList;
import com.servoy.j2db.persistence.IDataProvider;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.util.model.ComboModelListModelWrapper;

/**
 * @author jcompagner
 *
 */
public class ComboModelListModelWrapperTest
{
	@Test
	public void testFiresWhenNotHideFirstValue()
	{
		MyDefaultListModel listModel = new MyDefaultListModel();
		listModel.addElement("Item1");
		listModel.addElement("Item2");
		ComboModelListModelWrapper wrapper = new ComboModelListModelWrapper(listModel, false, false);
		assertEquals(2, wrapper.getSize());

		final ListDataEvent[] event = new ListDataEvent[3];
		wrapper.addListDataListener(new ListDataListener()
		{
			public void intervalRemoved(ListDataEvent e)
			{
				event[0] = e;
			}

			public void intervalAdded(ListDataEvent e)
			{
				event[1] = e;
			}

			public void contentsChanged(ListDataEvent e)
			{
				event[2] = e;
			}
		});
		listModel.addElement("Item3");
		assertNull(event[0]);
		assertNotNull(event[1]);
		assertNull(event[2]);

		assertEquals(2, event[1].getIndex0());
		assertEquals(2, event[1].getIndex1());

		event[1] = null;

		listModel.remove(1);

		assertNotNull(event[0]);
		assertNull(event[1]);
		assertNull(event[2]);

		assertEquals(1, event[0].getIndex0());
		assertEquals(1, event[0].getIndex1());

		event[0] = null;

		listModel.set(1, "NewItem");

		assertNull(event[0]);
		assertNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(1, event[2].getIndex0());
		assertEquals(1, event[2].getIndex1());

	}

	@Test
	public void testFiresWhenHideFirstValue()
	{
		MyDefaultListModel listModel = new MyDefaultListModel();
		listModel.addElement("Item1");
		listModel.addElement("Item2");
		ComboModelListModelWrapper wrapper = new ComboModelListModelWrapper(listModel, true, false);
		assertEquals(1, wrapper.getSize());

		final ListDataEvent[] event = new ListDataEvent[3];
		wrapper.addListDataListener(new ListDataListener()
		{
			public void intervalRemoved(ListDataEvent e)
			{
				event[0] = e;
			}

			public void intervalAdded(ListDataEvent e)
			{
				event[1] = e;
			}

			public void contentsChanged(ListDataEvent e)
			{
				event[2] = e;
			}
		});
		listModel.addElement("Item3");
		assertNull(event[0]);
		assertNotNull(event[1]);
		assertNull(event[2]);

		assertEquals(1, event[1].getIndex0());
		assertEquals(1, event[1].getIndex1());

		event[1] = null;

		listModel.remove(1);

		assertNotNull(event[0]);
		assertNull(event[1]);
		assertNull(event[2]);

		assertEquals(0, event[0].getIndex0());
		assertEquals(0, event[0].getIndex1());

		event[0] = null;

		listModel.set(1, "NewItem");

		assertNull(event[0]);
		assertNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(0, event[2].getIndex0());
		assertEquals(0, event[2].getIndex1());

	}

	@Test
	public void registerNewValueListWithNotHideFirstValueWithSeperate()
	{

		MyDefaultListModel listModel = new MyDefaultListModel();
		listModel.addElement("Item1");
		listModel.addElement("Item2");
		ComboModelListModelWrapper wrapper = new ComboModelListModelWrapper(listModel, false, true);
		assertEquals(2, wrapper.getSize());

		final ListDataEvent[] event = new ListDataEvent[3];
		wrapper.addListDataListener(new ListDataListener()
		{
			public void intervalRemoved(ListDataEvent e)
			{
				event[0] = e;
			}

			public void intervalAdded(ListDataEvent e)
			{
				event[1] = e;
			}

			public void contentsChanged(ListDataEvent e)
			{
				event[2] = e;
			}
		});

		MyDefaultListModel listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item1");
		listModel2.addElement("Item2");
		listModel2.addElement("Item3");

		wrapper.register(listModel2);

		assertNull(event[0]);
		assertNotNull(event[1]);
		assertNotNull(event[2]);

	}

	@Test
	public void registerNewValueListWithNotHideFirstValue()
	{

		MyDefaultListModel listModel = new MyDefaultListModel();
		listModel.addElement("Item1");
		listModel.addElement("Item2");
		ComboModelListModelWrapper wrapper = new ComboModelListModelWrapper(listModel, false, false);
		assertEquals(2, wrapper.getSize());

		final ListDataEvent[] event = new ListDataEvent[3];
		wrapper.addListDataListener(new ListDataListener()
		{
			public void intervalRemoved(ListDataEvent e)
			{
				event[0] = e;
			}

			public void intervalAdded(ListDataEvent e)
			{
				event[1] = e;
			}

			public void contentsChanged(ListDataEvent e)
			{
				event[2] = e;
			}
		});

		MyDefaultListModel listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item1");
		listModel2.addElement("Item2");
		listModel2.addElement("Item3");

		wrapper.register(listModel2);

		assertNull(event[0]);
		assertNotNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(2, event[1].getIndex0());
		assertEquals(2, event[1].getIndex1());
		assertEquals(0, event[2].getIndex0());
		assertEquals(1, event[2].getIndex1());

		event[1] = null;
		event[2] = null;

		listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item4");
		listModel2.addElement("Item5");
		listModel2.addElement("Item6");

		wrapper.register(listModel2);

		assertNull(event[0]);
		assertNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(0, event[2].getIndex0());
		assertEquals(2, event[2].getIndex1());

		event[2] = null;

		listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item4");
		listModel2.addElement("Item5");

		wrapper.register(listModel2);

		assertNotNull(event[0]);
		assertNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(2, event[0].getIndex0());
		assertEquals(2, event[0].getIndex1());
		assertEquals(0, event[2].getIndex0());
		assertEquals(1, event[2].getIndex1());

	}


	@Test
	public void registerNewValueListWithHideFirstValue()
	{

		MyDefaultListModel listModel = new MyDefaultListModel();
		listModel.addElement("Item1");
		listModel.addElement("Item2");
		ComboModelListModelWrapper wrapper = new ComboModelListModelWrapper(listModel, true, false);
		assertEquals(1, wrapper.getSize());

		final ListDataEvent[] event = new ListDataEvent[3];
		wrapper.addListDataListener(new ListDataListener()
		{
			public void intervalRemoved(ListDataEvent e)
			{
				event[0] = e;
			}

			public void intervalAdded(ListDataEvent e)
			{
				event[1] = e;
			}

			public void contentsChanged(ListDataEvent e)
			{
				event[2] = e;
			}
		});

		MyDefaultListModel listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item1");
		listModel2.addElement("Item2");
		listModel2.addElement("Item3");

		wrapper.register(listModel2);

		assertNull(event[0]);
		assertNotNull(event[1]);
		assertNull(event[2]); // contentsChanged(0,0) is skipped when hideFirstValue=true

		assertEquals(0, event[1].getIndex0());
		assertEquals(0, event[1].getIndex1());

		event[1] = null;
		event[2] = null;

		listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item4");
		listModel2.addElement("Item5");
		listModel2.addElement("Item6");

		wrapper.register(listModel2);

		assertNull(event[0]);
		assertNull(event[1]);
		assertNotNull(event[2]);

		assertEquals(0, event[2].getIndex0());
		assertEquals(0, event[2].getIndex1()); // adjusted by ListModelListener: (0,prevSize-1)=(0,1) → (0,0)

		event[2] = null;

		listModel2 = new MyDefaultListModel();
		listModel2.addElement("Item4");
		listModel2.addElement("Item5");

		wrapper.register(listModel2);

		assertNotNull(event[0]);
		assertNull(event[1]);
		assertNull(event[2]); // contentsChanged(0,0) skipped when hideFirstValue=true

		assertEquals(0, event[0].getIndex0()); // adjusted by ListModelListener: (1,1) → (0,0)
		assertEquals(0, event[0].getIndex1());

	}

	public static class MyDefaultListModel extends DefaultListModel implements IValueList
	{

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getRealElementAt(int)
		 */
		public Object getRealElementAt(int row)
		{
			return getElementAt(row);
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getRelationName()
		 */
		public String getRelationName()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#fill(com.servoy.j2db.dataprocessing.IRecordInternal)
		 */
		public void fill(IRecordInternal parentState)
		{
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#realValueIndexOf(java.lang.Object)
		 */
		public int realValueIndexOf(Object obj)
		{
			return indexOf(obj);
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#deregister()
		 */
		public void deregister()
		{
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getAllowEmptySelection()
		 */
		public boolean getAllowEmptySelection()
		{
			return true;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getName()
		 */
		public String getName()
		{
			// TODO Auto-generated method stub
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#hasRealValues()
		 */
		public boolean hasRealValues()
		{
			return false;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#setFallbackValueList(com.servoy.j2db.dataprocessing.IValueList)
		 */
		public void setFallbackValueList(IValueList list)
		{
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getFallbackValueList()
		 */
		public IValueList getFallbackValueList()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#getValueList()
		 */
		public ValueList getValueList()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 *
		 * @see com.servoy.j2db.dataprocessing.IValueList#isRecordLinked()
		 */
		@Override
		public IDataProvider[] getDependedDataProviders()
		{
			return null;
		}

		/*
		 * (non-Javadoc)
		 * 
		 * @see com.servoy.j2db.dataprocessing.IValueList#removeListDataListenerIfNeeded(javax.swing.event.ListDataListener)
		 */
		@Override
		public boolean removeListDataListenerIfNeeded(ListDataListener l)
		{
			return false;
		}

	}
}
