/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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
package com.servoy.j2db.component;


import java.beans.XMLEncoder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.lang.ref.SoftReference;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.swing.SwingUtilities;

import org.json.JSONException;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.dataprocessing.CustomValueList;
import com.servoy.j2db.dataprocessing.IValueList;
import com.servoy.j2db.dataprocessing.LookupValueList;
import com.servoy.j2db.dataprocessing.ValueListFactory;
import com.servoy.j2db.persistence.AbstractBase;
import com.servoy.j2db.persistence.Bean;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IFormElement;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.ISupportName;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Portal;
import com.servoy.j2db.persistence.PositionComparator;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.FormatParser.ParsedFormat;
import com.servoy.j2db.util.JSONWrapperMap;
import com.servoy.j2db.util.OpenProperties;
import com.servoy.j2db.util.ServoyJSONObject;
import com.servoy.j2db.util.Settings;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.Utils;

/**
 * Create UI objects based on repository objects
 *
 * @author jblok, jcompagner
 */
@SuppressWarnings("nls")
public class ComponentFactory
{
	public static final String WEB_ID_PREFIX = "sv_";


	private static Boolean element_name_as_uid_prefix;


	public static String getWebID(Form form, IPersist meta)
	{
		StringBuilder prefix = new StringBuilder();
		prefix.append(WEB_ID_PREFIX); //to stay javascript id ref compatible

		if (element_name_as_uid_prefix == null)
		{
			Settings s = Settings.getInstance();
			element_name_as_uid_prefix = Boolean.valueOf(Utils.getAsBoolean(s.getProperty("servoy.webclient.templates.element_name_as_uid_prefix")));
		}
		if (element_name_as_uid_prefix == Boolean.TRUE && meta instanceof ISupportName)
		{
			String name = ((ISupportName)meta).getName();
			if (name != null && name.trim().length() != 0)
			{
				prefix.append('_');
				prefix.append(name);
			}
		}

		prefix.append('_');
		String uid = meta.getUUID().toString();
		uid = Utils.stringReplace(uid, "-", "_");

		prefix.append(uid);
		return prefix.toString();
	}

	public static String stripIllegalCSSChars(String id)
	{
		return Utils.stringReplace(Utils.stringReplace(id, "-", "_"), "$", "__");
	}




	public static final String[] LOOKUP_NAMES = { "body", "button", "check", "combobox", "even", "field", "footer", "form", "header", "label", "listbox", "odd", "portal", "radio", "selected", "grid_header", "spinner", "tabpanel", "title_header", "title_footer" };

	/**
	 * @param bc
	 * @return
	 */
	public static String getLookupName(AbstractBase bc)
	{
		String lookupName = "root";
		if (bc instanceof Field)
		{
			int fieldType = ((Field)bc).getDisplayType();
			switch (fieldType)
			{
				case Field.CHECKS :
					lookupName = "check";
					break;
				case Field.RADIOS :
					lookupName = "radio";
					break;
				case Field.LIST_BOX :
				case Field.MULTISELECT_LISTBOX :
					lookupName = "listbox";
					break;
				case Field.SPINNER :
					lookupName = "spinner";
					break;
				case Field.COMBOBOX :
					lookupName = "combobox";
					break;
				default :
					lookupName = "field";
			}
		}
		else if (bc instanceof Portal)
		{
			lookupName = "portal";
		}
		else if (bc instanceof TabPanel)
		{
			lookupName = "tabpanel";
		}
		else if (bc instanceof GraphicalComponent)
		{
			lookupName = ComponentFactory.isButton((GraphicalComponent)bc) ? "button" : "label";
		}
		else if (bc instanceof Part)
		{
			lookupName = Part.getCSSSelector(((Part)bc).getPartType());
		}
		return lookupName;
	}

	public static void updateBeanWithItsXML(final Bean bean, final Object beanDesignInstance)
	{
		//-----save to XML------------------------
		if (beanDesignInstance != null)
		{
			Runnable run = new Runnable()
			{
				/**
				 * @see java.lang.Runnable#run()
				 */
				public void run()
				{
					try
					{
						ByteArrayOutputStream osw = new ByteArrayOutputStream();

						//TODO:remove if sun bug 4676532 is fixed (jdk 1.5)
						ClassLoader saveCL = Thread.currentThread().getContextClassLoader();
						ClassLoader cl = beanDesignInstance.getClass().getClassLoader();
						try
						{
							if (cl != null)
							{
								Thread.currentThread().setContextClassLoader(cl);
							}

							XMLEncoder encoder = new XMLEncoder(osw);
							encoder.writeObject(beanDesignInstance);
							encoder.close();
							Debug.trace("Bean XML: " + osw.toString("UTF-8")); //$NON-NLS-1$ //$NON-NLS-2$
							bean.setBeanXML(osw.toString("UTF-8")); //$NON-NLS-1$
						}
						finally
						{
							Thread.currentThread().setContextClassLoader(saveCL);
						}
					}
					catch (Throwable e)
					{
						//never ever throw something on the event thread, it does not releases locks!
						Debug.error(e);//what todo unable to save the bean...
					}
				}
			};

			try
			{
				if (SwingUtilities.isEventDispatchThread())
				{
					run.run();
				}
				else
				{
					SwingUtilities.invokeAndWait(run);
				}
			}
			catch (Exception e)
			{
				Debug.error(e);
			}
		}
	}

	@SuppressWarnings("unchecked")
	public static IValueList getRealValueList(IServiceProvider application, ValueList valuelist, boolean useSoftCacheForCustom, int type, ParsedFormat format,
		String dataprovider)
	{
		return getRealValueList(application, valuelist, useSoftCacheForCustom, type, format, dataprovider, false);
	}

	@SuppressWarnings("unchecked")
	public static IValueList getRealValueList(IServiceProvider application, ValueList valuelist, boolean useSoftCacheForCustom, int type, ParsedFormat format,
		String dataprovider, boolean readOnlyCache)
	{
		if (application == null)
		{
			application = J2DBGlobals.getServiceProvider();
		}
		IValueList list = null;
		if (valuelist != null && (valuelist.getValueListType() == IValueListConstants.CUSTOM_VALUES ||
			(valuelist.getValueListType() == IValueListConstants.DATABASE_VALUES && valuelist.getDatabaseValuesType() == IValueListConstants.TABLE_VALUES)))//reuse,those are static,OTHERS not!
		{
			WeakHashMap<UUID, Object> hmValueLists = null;
			if (application != null)
			{
				hmValueLists = (WeakHashMap<UUID, Object>)application.getRuntimeProperties().get(IServiceProvider.RT_VALUELIST_CACHE);
				if (hmValueLists == null)
				{
					hmValueLists = new WeakHashMap<UUID, Object>();
					application.getRuntimeProperties().put(IServiceProvider.RT_VALUELIST_CACHE, hmValueLists);
				}

				Object object = hmValueLists.get(valuelist.getUUID());
				if (object instanceof SoftReference< ? >)
				{
					SoftReference<IValueList> sr = (SoftReference<IValueList>)object;
					list = sr.get();
					// if it was inserted by a soft reference but now it can't be softly referenced, put it back in hard.
					if (list != null && !useSoftCacheForCustom && !readOnlyCache)
					{
						hmValueLists.put(valuelist.getUUID(), list);
					}

				}
				else if (object instanceof IValueList)
				{
					list = (IValueList)object;
				}
			}

			// list is founds based on UUID, check if it is also the same persist,
			// as it may have been changed via solution model (that creates a new persist copy ), and then we need to replace the cached value
			if (list != null && list.getValueList() != valuelist)
			{
				list = null;
			}

			if (list == null)
			{
				list = ValueListFactory.createRealValueList(application, valuelist, type, format);
				if (valuelist.getFallbackValueListID() != null && !valuelist.getFallbackValueListID().equals(valuelist.getUUID().toString()))
				{
					list.setFallbackValueList(getFallbackValueList(application, dataprovider, type, format, valuelist));
				}
				if (!useSoftCacheForCustom && valuelist.getValueListType() == IValueListConstants.CUSTOM_VALUES)
				{
					if (hmValueLists != null && !readOnlyCache) hmValueLists.put(valuelist.getUUID(), list);
					if (dataprovider != null)
					{
						((CustomValueList)list).addDataProvider(dataprovider);
					}
				}
				else
				{
					if (hmValueLists != null && !readOnlyCache) hmValueLists.put(valuelist.getUUID(), new SoftReference<IValueList>(list));

					if (dataprovider != null && valuelist.getValueListType() == IValueListConstants.CUSTOM_VALUES)
					{
						((CustomValueList)list).addDataProvider(dataprovider);
					}
				}
			}
			else if (valuelist.getValueListType() == IValueListConstants.CUSTOM_VALUES)
			{
				if (application instanceof IApplication && ((IApplication)application).isInDeveloper())
				{
					int currentType = ((CustomValueList)list).getValueType();
					if (currentType == Types.OTHER)
					{
						((CustomValueList)list).setValueType(type);
						if (dataprovider != null)
						{
							((CustomValueList)list).addDataProvider(dataprovider);
						}
					}
					else if (type != Types.OTHER && type != Types.ARRAY && type != currentType &&
						!(((Column.mapToDefaultType(type) == IColumnTypes.INTEGER || Column.mapToDefaultType(type) == IColumnTypes.TEXT) &&
							Column.mapToDefaultType(currentType) == IColumnTypes.NUMBER) ||
							((Column.mapToDefaultType(type) == IColumnTypes.NUMBER || Column.mapToDefaultType(type) == IColumnTypes.TEXT) &&
								Column.mapToDefaultType(currentType) == IColumnTypes.INTEGER)))
					{
						List<String> lst = ((CustomValueList)list).getDataProviders();

						StringBuffer message = new StringBuffer(
							"The valuelist was already created for type: " + Column.getDisplayTypeString(((CustomValueList)list).getValueType()));
						message.append("\n for the dataproviders: ");
						for (String previousProviders : lst)
						{
							message.append(previousProviders);
							message.append(",");
						}
						message.setLength(message.length() - 1);
						message.append("\nSo it can't be used also for type: " + Column.getDisplayTypeString(type) + " for the dataprovider: " + dataprovider);
						message.append(
							"\nPlease edit these dataprovider(s) (using table editor for database column or Edit variable context menu action for variables) of this valuelist: " +
								valuelist.getName() + " so that they have the same type.");
						application.reportError("Valuelist: " + list.getName() + " used with different types", message);
					}
				}
			}
		}
		else
		{
			list = ValueListFactory.createRealValueList(application, valuelist, type, format);
			if (valuelist != null && valuelist.getFallbackValueListID() != null && !valuelist.getFallbackValueListID().equals(valuelist.getUUID().toString()))
			{
				list.setFallbackValueList(getFallbackValueList(application, dataprovider, type, format, valuelist));
			}
		}
		return list;
	}

	public static <T> Map<String, T> parseJSonProperties(String properties) throws IOException
	{
		if (properties == null || properties.length() <= 0)
		{
			return null;
		}

		if (properties.startsWith("{"))
		{
			// new format: json
			try
			{
				return new JSONWrapperMap<T>(new ServoyJSONObject(properties, false, false, false));
			}
			catch (JSONException e)
			{
				Debug.error(e);
				throw new IOException();
			}
		}

		// old format: OpenProperties
		OpenProperties props = new OpenProperties();
		props.load(new StringReader(properties));
		return (Map<String, T>)props;
	}

	/**
	 * @param application
	 * @param field
	 * @param type
	 * @param format
	 * @param valuelist
	 * @return
	 */
	public static IValueList getFallbackValueList(IServiceProvider application, String dataProviderID, int type, ParsedFormat format, ValueList valuelist)
	{
		IValueList valueList = null;
		if (valuelist.getFallbackValueListID() != null && !valuelist.getFallbackValueListID().equals(valuelist.getUUID().toString()))
		{
			ValueList fallbackValueList = application.getFlattenedSolution().getValueList(valuelist.getFallbackValueListID());
			if (fallbackValueList.getValueListType() == IValueListConstants.DATABASE_VALUES)
			{
				try
				{
					valueList = new LookupValueList(fallbackValueList, application,
						getFallbackValueList(application, dataProviderID, type, format, fallbackValueList), format != null ? format.getDisplayFormat() : null);
				}
				catch (Exception e)
				{
					Debug.error("Error creating fallback lookup list", e); //$NON-NLS-1$
				}
			}
			else
			{
				valueList = getRealValueList(application, fallbackValueList, true, type, format, dataProviderID);
			}
		}
		return valueList;
	}

	public static byte[] loadIcon(FlattenedSolution solution, String key)
	{
		Media m = solution.getMedia(key);
		if (m != null)
		{
			return m.getMediaData();
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	public static void flushValueList(IServiceProvider sp, ValueList vl)
	{
		WeakHashMap<UUID, Object> hmValueLists = (WeakHashMap<UUID, Object>)sp.getRuntimeProperties().get(IServiceProvider.RT_VALUELIST_CACHE);
		if (hmValueLists != null)
		{
			hmValueLists.remove(vl.getUUID());
		}
	}

	public static void flushAllValueLists(IServiceProvider sp, boolean includeRuntimeChanged)
	{
		Map< ? , ? > cachedValueList = (Map< ? , ? >)sp.getRuntimeProperties().get(IServiceProvider.RT_VALUELIST_CACHE);
		if (cachedValueList != null)
		{
			if (includeRuntimeChanged)
			{
				cachedValueList.clear();
			}
			else
			{
				for (Iterator< ? > it = cachedValueList.entrySet().iterator(); it.hasNext();)
				{
					Map.Entry< ? , ? > entry = (Map.Entry< ? , ? >)it.next();
					Object entryValue = entry.getValue();

					if (entryValue instanceof SoftReference< ? >)
					{
						SoftReference< ? > sr = (SoftReference< ? >)entryValue;
						Object list = sr.get();
						if (list instanceof CustomValueList && ((CustomValueList)list).isRuntimeChanged())
						{
							continue;
						}
					}
					else if (entryValue instanceof CustomValueList && ((CustomValueList)entryValue).isRuntimeChanged())
					{
						continue;
					}
					it.remove();
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	public static void flushCachedItems(IServiceProvider provider)
	{
		if (provider != null)
		{
			provider.getRuntimeProperties().put(IServiceProvider.RT_VALUELIST_CACHE, null);
		}
	}

	/**
	 * Return a new list with the elements of the input list sorted on position. Grouped elements are placed together.
	 * @param elements
	 */
	public static List<IPersist> sortElementsOnPositionAndGroup(List<IPersist> elements)
	{
		if (elements == null) return null;

		// first sort on position, then move all grouped elements together
		List<IPersist> lst = new ArrayList<IPersist>(elements);
		Collections.sort(lst, PositionComparator.XY_PERSIST_COMPARATOR);
		for (int i = 0; i < lst.size(); i++)
		{
			IPersist element = lst.get(i);
			if (element instanceof IFormElement && ((IFormElement)element).getGroupID() != null)
			{
				// find other group elements, move them to the left
				for (int j = i + 2; j < lst.size(); j++)
				{
					IPersist element2 = lst.get(j);
					if (element2 instanceof IFormElement && ((IFormElement)element).getGroupID().equals(((IFormElement)element2).getGroupID()))
					{
						// same group, move to the left
						lst.add(i + 1, lst.remove(j));
						i++;
					}
				}
			}
		}
		return lst;
	}

	public static boolean isButton(GraphicalComponent label)
	{
		return label.getOnActionMethodID() != null && label.getShowClick();
	}

}
