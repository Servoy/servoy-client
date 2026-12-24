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

package com.servoy.j2db.server.ngclient.property;

import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Callable;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.Scriptable;
import org.sablo.IChangeListener;
import org.sablo.InMemPackageReader;
import org.sablo.util.ValueReference;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.FoundsetTreeTypeSabloValue.FoundsetTreeBinding;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Tests for {@link FoundsetTreeTypeSabloValue} and {@link FoundsetTreePropertyType} on real in-memory foundsets: a parent datasource
 * with a relation to a child datasource.<br/>
 * Note: the data server of {@link TestNGClient} does not filter or sort the query that reloads a related foundset
 * (FoundsetTreeTypeSabloValue always calls loadAllRecords() on it), so every parent record shows all child rows in table order.
 */
@SuppressWarnings("nls")
class FoundsetTreeTypeSabloValueTest extends AbstractSolutionTest
{
	private static final String PARENT_DS = "mem:treeparent";
	// TestNGClient's data server only answers relation queries for datasources named mem:relatedTable*
	private static final String CHILD_DS = "mem:relatedTable_treechild";
	private static final String RELATION = "parent_to_child";

	private FoundsetTreeTypeSabloValue tree;
	private IChangeListener monitor;
	private INGWebObjectContext context;
	private IFoundSetInternal root;
	private FoundsetTreeBinding parentBinding;
	private FoundsetTreeBinding childBinding;

	@Override
	protected InMemPackageReader getTestComponents()
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet parents = new BufferedDataSet(new String[] { "pk", "name", "childsort", "pchecked" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		parents.addRow(new Object[] { Integer.valueOf(1), "p1", "cname desc", Integer.valueOf(0) });
		parents.addRow(new Object[] { Integer.valueOf(2), "p2", "cname asc", Integer.valueOf(1) });
		parents.addRow(new Object[] { Integer.valueOf(3), "p3", "cname asc", Integer.valueOf(0) });
		client.getFoundSetManager().insertToDataSource("treeparent", parents, null, new WrappedObjectReference<>(new String[] { "pk" }), true, false);

		BufferedDataSet children = new BufferedDataSet(new String[] { "cpk", "ppk", "cname", "checked" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		children.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "c11", Integer.valueOf(1) });
		children.addRow(new Object[] { Integer.valueOf(12), Integer.valueOf(1), "c12", Integer.valueOf(0) });
		client.getFoundSetManager().insertToDataSource("relatedTable_treechild", children, null, new WrappedObjectReference<>(new String[] { "cpk" }), true,
			false);

		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);

		Relation relation = solution.createNewRelation(validator, RELATION, PARENT_DS, CHILD_DS, LEFT_OUTER_JOIN);
		Column primaryColumn = ((Table)client.getFoundSetManager().getTable(PARENT_DS)).getColumn("pk");
		Column foreignColumn = ((Table)client.getFoundSetManager().getTable(CHILD_DS)).getColumn("ppk");
		relation.createNewRelationItem(client.getFoundSetManager(), primaryColumn, IBaseSQLCondition.EQUALS_OPERATOR, foreignColumn);
	}

	@BeforeEach
	void attachTree() throws ServoyException
	{
		// loading the solution triggers setupData()
		client.getFormManager().showFormInCurrentContainer("noSuchForm");

		monitor = mock(IChangeListener.class);
		context = mock(INGWebObjectContext.class);
		WebFormComponent component = mock(WebFormComponent.class);
		IServoyDataConverterContext converterContext = mock(IServoyDataConverterContext.class);
		when(converterContext.getApplication()).thenReturn(client);
		when(component.getDataConverterContext()).thenReturn(converterContext);
		when(context.getUnderlyingWebObject()).thenReturn(component);
		when(context.getProperty("autoRefresh")).thenReturn(Boolean.TRUE);

		tree = new FoundsetTreeTypeSabloValue();
		tree.attachToBaseObject(monitor, context);

		root = client.getFoundSetManager().getSharedFoundSet(PARENT_DS);
		root.loadAllRecords();
		tree.roots.add(root);

		parentBinding = new FoundsetTreeBinding();
		parentBinding.textdataprovider = "name";
		parentBinding.relationInfos.put(RELATION, "");
		tree.bindings.put(PARENT_DS, parentBinding);

		childBinding = new FoundsetTreeBinding();
		childBinding.textdataprovider = "cname";
		tree.bindings.put(CHILD_DS, childBinding);
	}

	private Object toJSON()
	{
		JSONStringer w = new JSONStringer();
		w.object();
		tree.toJSON(w, "v", null);
		w.endObject();
		return new JSONObject(w.toString()).get("v");
	}

	private JSONArray nodes()
	{
		return (JSONArray)toJSON();
	}

	private String nodeId(IFoundSetInternal foundset, int index)
	{
		return foundset.getID() + "_" + foundset.getRecord(index).getPKHashKey();
	}

	private IFoundSetInternal childrenOf(int parentIndex)
	{
		return root.getRecord(parentIndex).getRelatedFoundSet(RELATION);
	}

	@Nested
	class RootNodes
	{
		@Test
		void eachRootRecordIsANodeWithTextAndChildInfo()
		{
			JSONArray nodes = nodes();

			assertEquals(3, nodes.length());
			JSONObject first = nodes.getJSONObject(0);
			assertAll(
				() -> assertEquals(nodeId(root, 0), first.getString("id")),
				() -> assertEquals("p1", first.getString("name")),
				() -> assertEquals(PARENT_DS, first.getString("datasource")),
				() -> assertEquals(1, first.getInt("level")),
				() -> assertFalse(first.getBoolean("hascheckbox")),
				() -> assertFalse(first.has("checked")),
				() -> assertFalse(first.has("children"), "children are only sent for visible levels or expanded nodes"),
				() -> assertTrue(first.getBoolean("hasChildren")));
		}

		@Test
		void extraDataprovidersOfTheBindingAreAddedToEachNode()
		{
			parentBinding.dataproviders.put("sortInfo", "childsort");

			assertEquals("cname desc", nodes().getJSONObject(0).getString("sortInfo"));
		}

		@Test
		void withoutRelationsNoNodeHasChildren()
		{
			parentBinding.relationInfos.clear();

			JSONArray nodes = nodes();
			for (int i = 0; i < nodes.length(); i++)
			{
				assertFalse(nodes.getJSONObject(i).getBoolean("hasChildren"));
			}
		}

		@Test
		void removeAllRootsLeavesAnEmptyTree()
		{
			tree.removeAllRoots();

			assertEquals(0, nodes().length());
			verify(monitor, atLeastOnce()).valueChanged();
		}
	}

	@Nested
	class ChildNodes
	{
		@Test
		void visibleLevelSendsTheChildrenOfEveryNode()
		{
			// the sort itself is not observable here: the test data server does not sort (see class javadoc)
			parentBinding.childsortdataprovider = "childsort";
			tree.setLevelVisibility(Integer.valueOf(1), Boolean.TRUE);

			JSONArray children = nodes().getJSONObject(0).getJSONArray("children");

			assertAll(
				() -> assertEquals(2, children.length()),
				() -> assertEquals("c11", children.getJSONObject(0).getString("name")),
				() -> assertEquals("c12", children.getJSONObject(1).getString("name")),
				() -> assertEquals(2, children.getJSONObject(0).getInt("level")),
				() -> assertEquals(CHILD_DS, children.getJSONObject(0).getString("datasource")),
				() -> assertFalse(children.getJSONObject(0).getBoolean("hasChildren")));
			verify(monitor, atLeastOnce()).valueChanged();
		}

		@Test
		void invalidChildSortDataproviderIsIgnored()
		{
			parentBinding.childsortdataprovider = "noSuchColumn";
			tree.setLevelVisibility(Integer.valueOf(1), Boolean.TRUE);

			JSONArray children = nodes().getJSONObject(0).getJSONArray("children");

			assertEquals(2, children.length());
		}

		@Test
		void expandedNodeFromClientSendsItsChildren()
		{
			tree.fromJSON(new JSONObject().put("updateExpandedNodes", new JSONArray().put("/" + nodeId(root, 1))));

			JSONArray nodes = nodes();

			assertAll(
				() -> assertTrue(nodes.getJSONObject(1).getBoolean("expanded")),
				() -> assertEquals(2, nodes.getJSONObject(1).getJSONArray("children").length()),
				() -> assertFalse(nodes.getJSONObject(0).has("expanded")),
				() -> assertFalse(nodes.getJSONObject(0).has("children")));
		}

		@Test
		void childrenRequestFromClientIsAnsweredWithTheHandledId()
		{
			tree.fromJSON(new JSONObject().put("getChildren", nodeId(root, 0)).put("id", 7).put("level", 1));
			verify(monitor, atLeastOnce()).valueChanged();

			JSONObject answer = (JSONObject)toJSON();

			JSONObject handled = answer.getJSONObject("handledID");
			JSONArray children = answer.getJSONArray("getChildren");
			assertAll(
				() -> assertEquals(7, handled.getInt("id")),
				() -> assertTrue(handled.getBoolean("value")),
				() -> assertEquals(2, children.length()),
				() -> assertEquals(2, children.getJSONObject(0).getInt("level")));
			assertInstanceOf(JSONArray.class, toJSON(), "after answering, the full tree is sent again");
		}

		@Test
		void childrenRequestForAnUnknownFoundsetAnswersAnEmptyList()
		{
			tree.fromJSON(new JSONObject().put("getChildren", "999999_1.1;").put("id", 8).put("level", 1));

			JSONObject answer = (JSONObject)toJSON();

			assertEquals(0, answer.getJSONArray("getChildren").length());
		}
	}

	@Nested
	class Selection
	{
		@Test
		void selectionFromClientMarksTheNodeActive()
		{
			tree.fromJSON(new JSONObject().put("updateSelection", new JSONArray().put(nodeId(root, 1))));

			assertArrayEquals(new Object[] { "2" }, tree.getSelectionPath());
			JSONArray nodes = nodes();
			assertTrue(nodes.getJSONObject(1).getBoolean("active"));
			assertFalse(nodes.getJSONObject(0).has("active"));
		}

		@Test
		void selectionPathOfTwoLevelsMarksTheChildActive()
		{
			tree.setSelectionPath(new Object[] { Integer.valueOf(1), Integer.valueOf(12) });
			tree.setLevelVisibility(Integer.valueOf(1), Boolean.TRUE);

			JSONArray children = nodes().getJSONObject(0).getJSONArray("children");

			assertFalse(children.getJSONObject(0).has("active"));
			assertTrue(children.getJSONObject(1).getBoolean("active"));
		}

		@Test
		void nodeIdArrayFollowsThePkPathThroughTheRelation()
		{
			NativeArray ids = tree.getNodeIDArray(new Object[] { Integer.valueOf(1), Integer.valueOf(12) });

			assertEquals(2, ids.size());
			assertEquals(nodeId(root, 0), ids.get(0));
			IFoundSetInternal children = childrenOf(0);
			assertEquals(children.getID() + "_" + children.getRecord(new Object[] { Integer.valueOf(12) }).getPKHashKey(), ids.get(1));
		}

		@Test
		void nodeIdArrayIsEmptyForAnUnknownPk()
		{
			assertEquals(0, tree.getNodeIDArray(new Object[] { Integer.valueOf(99) }).size());
			assertEquals(0, tree.getNodeIDArray(new Object[] { "abc" }).size());
		}
	}

	@Nested
	class Checkboxes
	{
		@Test
		void checkboxValuesShowACheckboxOnEveryNodeAndCheckTheListedPks()
		{
			parentBinding.checkboxValues = new Object[] { Integer.valueOf(2) };

			JSONArray nodes = nodes();

			assertAll(
				() -> assertTrue(nodes.getJSONObject(0).getBoolean("hascheckbox")),
				() -> assertFalse(nodes.getJSONObject(0).getBoolean("checked")),
				() -> assertTrue(nodes.getJSONObject(1).getBoolean("checked")),
				() -> assertTrue(nodes.getJSONObject(1).getBoolean("checkboxautoselectschildren")));
			assertEquals(List.of(Integer.valueOf(2)), tree.getCheckedPks(PARENT_DS));
		}

		@Test
		void hasCheckboxValueLimitsTheNodesWithACheckbox()
		{
			parentBinding.hasCheckboxValue = new Object[] { Integer.valueOf(3) };

			JSONArray nodes = nodes();

			assertFalse(nodes.getJSONObject(0).getBoolean("hascheckbox"));
			assertTrue(nodes.getJSONObject(2).getBoolean("hascheckbox"));
			assertFalse(nodes.getJSONObject(2).getBoolean("checked"));
		}

		@Test
		void checkboxDataproviderOfChildBindingIsReadFromTheChildRecords()
		{
			childBinding.checkboxvaluedataprovider = "checked";
			childBinding.hascheckboxdataprovider = "checked";
			tree.setLevelVisibility(Integer.valueOf(1), Boolean.TRUE);

			JSONArray children = nodes().getJSONObject(0).getJSONArray("children");

			assertTrue(children.getJSONObject(0).getBoolean("hascheckbox"));
			assertTrue(children.getJSONObject(0).getBoolean("checked"));
			assertFalse(children.getJSONObject(1).getBoolean("hascheckbox"));
		}

		@Test
		void checkboxClickFromClientAddsAndRemovesThePk()
		{
			parentBinding.checkboxValues = new Object[0];

			tree.fromJSON(new JSONObject().put("updateCheckboxValue", nodeId(root, 2)).put("value", true));
			assertEquals(List.of(Integer.valueOf(3)), tree.getCheckedPks(PARENT_DS));

			tree.fromJSON(new JSONObject().put("updateCheckboxValue", nodeId(root, 2)).put("value", false));
			assertEquals(List.of(), tree.getCheckedPks(PARENT_DS));
		}

		@Test
		void checkboxClickFromClientSetsTheCheckboxDataprovider()
		{
			parentBinding.checkboxvaluedataprovider = "pchecked";

			tree.fromJSON(new JSONObject().put("updateCheckboxValue", nodeId(root, 0)).put("value", true));

			assertTrue(Utils.getAsBoolean(root.getRecord(0).getValue("pchecked")));
		}

		@Test
		void checkboxClickForAFoundsetWithoutBindingIsIgnored()
		{
			IFoundSetInternal children = childrenOf(0);
			String childNodeId = nodeId(children, 1);
			tree.bindings.remove(CHILD_DS);
			// the foundset of the node is known to the foundset manager, but the tree has no binding for its datasource
			assertSame(children, client.getFoundSetManager().findFoundset(children.getID()));

			assertDoesNotThrow(() -> tree.fromJSON(new JSONObject().put("updateCheckboxValue", childNodeId).put("value", true)));

			assertFalse(Utils.getAsBoolean(children.getRecord(1).getValue("checked")));
		}

		@Test
		void checkedPksOfACheckboxDataproviderComeFromTheSentFoundsets()
		{
			parentBinding.checkboxvaluedataprovider = "pchecked";
			parentBinding.hascheckboxdataprovider = "pchecked";
			JSONArray nodes = nodes();

			assertTrue(nodes.getJSONObject(1).getBoolean("checked"));
			assertFalse(nodes.getJSONObject(0).getBoolean("hascheckbox"));
			assertEquals(List.of(Integer.valueOf(2)), tree.getCheckedPks(PARENT_DS));
			assertEquals(List.of(), tree.getCheckedPks("mem:unknown"));
		}

		@Test
		void checkboxValuesChangedFromScriptingAfterTheFirstSendAreSentAsDelta()
		{
			parentBinding.checkboxValues = new Object[0];
			toJSON();
			clearInvocations(monitor);

			tree.updateCheckBoxValues(PARENT_DS, new Object[] { Integer.valueOf(1) }, Boolean.TRUE);

			verify(monitor).valueChanged();
			JSONObject delta = ((JSONObject)toJSON()).getJSONObject("newCheckedValues");
			assertTrue(delta.getBoolean(nodeId(root, 0)));
			assertEquals(List.of(Integer.valueOf(1)), tree.getCheckedPks(PARENT_DS));

			tree.updateCheckBoxValues(PARENT_DS, new Object[] { Integer.valueOf(1) }, Boolean.FALSE);
			assertEquals(List.of(), tree.getCheckedPks(PARENT_DS));
		}

		@Test
		void checkboxValuesChangedBeforeTheFirstSendDoNotNotify()
		{
			tree.updateCheckBoxValues(PARENT_DS, new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, Boolean.TRUE);

			verify(monitor, never()).valueChanged();
			assertEquals(List.of(Integer.valueOf(1), Integer.valueOf(2)), tree.getCheckedPks(PARENT_DS));
			assertInstanceOf(JSONArray.class, toJSON());
		}
	}

	@Nested
	class AutoRefresh
	{
		@Test
		void changeOfARootRecordAfterTheFirstSendNotifies() throws Exception
		{
			toJSON();
			clearInvocations(monitor);

			IRecordInternal record = root.getRecord(0);
			record.startEditing();
			record.setValue("name", "renamed");

			verify(monitor, atLeastOnce()).valueChanged();
			assertEquals("renamed", nodes().getJSONObject(0).getString("name"));
		}

		@Test
		void changeOfALoadedChildFoundsetSendsTheChildrenOfItsParent() throws Exception
		{
			tree.fromJSON(new JSONObject().put("getChildren", nodeId(root, 0)).put("id", 1).put("level", 1));
			toJSON();
			clearInvocations(monitor);

			IRecordInternal child = childrenOf(0).getRecord(0);
			child.startEditing();
			child.setValue("cname", "changed");

			verify(monitor, atLeastOnce()).valueChanged();
			JSONObject answer = (JSONObject)toJSON();
			JSONArray children = answer.getJSONObject("getChildren").getJSONArray(nodeId(root, 0));
			assertFalse(answer.has("handledID"));
			assertEquals(2, children.length());
		}

		@Test
		void changesBeforeTheFirstSendDoNotNotify() throws Exception
		{
			// roots are only listened to once they were sent
			tree.toJSON(new JSONStringer().object().key("x"), null, null);
			tree.detach();
			FoundsetTreeTypeSabloValue fresh = new FoundsetTreeTypeSabloValue();
			IChangeListener freshMonitor = mock(IChangeListener.class);
			fresh.attachToBaseObject(freshMonitor, context);
			fresh.roots.add(root);
			fresh.bindings.put(PARENT_DS, parentBinding);

			IRecordInternal record = root.getRecord(1);
			record.startEditing();
			record.setValue("name", "silent");

			verify(freshMonitor, never()).valueChanged();
		}

		@Test
		void detachClearsRootsAndBindingsAndIsIdempotent()
		{
			tree.detach();
			tree.detach();

			assertTrue(tree.roots.isEmpty());
			assertTrue(tree.bindings.isEmpty());
		}
	}

	@Nested
	class PropertyType
	{
		private Scriptable rhino()
		{
			return (Scriptable)FoundsetTreePropertyType.INSTANCE.toRhinoValue(tree, null, context, null);
		}

		private Object call(String function, Object... args)
		{
			return ((Callable)rhino().get(function, null)).call(null, null, null, args);
		}

		@Test
		void rhinoRootsAreTheLiveRootList()
		{
			assertSame(tree.roots, rhino().get("roots", null));
			verify(monitor, atLeastOnce()).valueChanged();
		}

		@Test
		void rhinoGetBindingCreatesTheBindingOnce()
		{
			FoundsetTreeBinding created = (FoundsetTreeBinding)call("getBinding", "mem:other");

			assertSame(created, tree.bindings.get("mem:other"));
			assertSame(created, call("getBinding", "mem:other"));
			assertSame(parentBinding, call("getBinding", PARENT_DS));
		}

		@Test
		void rhinoSelectionCanBeReadAndWritten()
		{
			rhino().put("selection", null, List.of(Integer.valueOf(3)));

			assertArrayEquals(new Object[] { Integer.valueOf(3) }, (Object[])rhino().get("selection", null));
		}

		@Test
		void rhinoFunctionsDelegateToTheValue()
		{
			parentBinding.checkboxValues = new Object[0];
			NativeArray pks = new NativeArray(new Object[] { Integer.valueOf(2) });

			call("updateCheckBoxValues", PARENT_DS, pks, Boolean.TRUE);
			call("updateCheckBoxValues", PARENT_DS, "wrong arguments are ignored");
			assertEquals(List.of(Integer.valueOf(2)), call("getCheckedPks", PARENT_DS));

			NativeArray ids = (NativeArray)call("getNodeIDArray", List.of(Integer.valueOf(1)));
			assertEquals(nodeId(root, 0), ids.get(0));

			call("setLevelVisibility", Integer.valueOf(1), Boolean.TRUE);
			call("setLevelVisibility", "ignored");
			assertTrue(nodes().getJSONObject(0).has("children"));

			call("removeAllRoots");
			assertTrue(tree.roots.isEmpty());
		}

		@Test
		void rhinoValueIsNullForANullSabloValue()
		{
			assertNull(FoundsetTreePropertyType.INSTANCE.toRhinoValue(null, null, context, null));
			assertFalse(FoundsetTreePropertyType.INSTANCE.isValueAvailableInRhino(null, null, context));
			assertTrue(FoundsetTreePropertyType.INSTANCE.isValueAvailableInRhino(tree, null, context));
		}

		@Test
		void conversionsCreateANewEmptyTree()
		{
			assertTrue(FoundsetTreePropertyType.INSTANCE.toSabloComponentValue(null, tree, null, context).roots.isEmpty());
			assertTrue(FoundsetTreePropertyType.INSTANCE.toSabloComponentValue(null, null, null, null, null).roots.isEmpty());
		}

		@Test
		void fromJSONForwardsObjectsAndIgnoresOtherValues()
		{
			ValueReference<Boolean> adjusted = new ValueReference<>(Boolean.FALSE);

			assertSame(tree, FoundsetTreePropertyType.INSTANCE.fromJSON(
				new JSONObject().put("updateSelection", new JSONArray().put(nodeId(root, 2))), tree, null, null, adjusted));
			assertArrayEquals(new Object[] { "3" }, tree.getSelectionPath());

			assertSame(tree, FoundsetTreePropertyType.INSTANCE.fromJSON("not an object", tree, null, null, adjusted));
			assertNull(FoundsetTreePropertyType.INSTANCE.fromJSON(new JSONObject(), null, null, null, adjusted));
		}

		@Test
		void toJSONAndClientSideTypeName()
		{
			JSONStringer w = new JSONStringer();
			w.object();
			FoundsetTreePropertyType.INSTANCE.toJSON(w, "tree", tree, null, null);
			assertTrue(FoundsetTreePropertyType.INSTANCE.writeClientSideTypeName(w, "type", null));
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			assertEquals(3, json.getJSONArray("tree").length());
			assertEquals(FoundsetTreePropertyType.TYPE_NAME, json.getString("type"));
		}
	}
}
