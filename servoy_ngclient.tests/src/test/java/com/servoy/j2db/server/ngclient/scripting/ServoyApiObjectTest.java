package com.servoy.j2db.server.ngclient.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.ScriptableObject;
import org.sablo.eventthread.IEventDispatcher;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGFormManager;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.IWebFormUI;
import com.servoy.j2db.server.ngclient.WebFormComponent;

@SuppressWarnings("nls")
class ServoyApiObjectTest
{
	private INGApplication app;
	private WebFormComponent component;
	private FlattenedSolution fs;
	private INGFormManager formManager;
	private ServoyApiObject api;

	@BeforeEach
	void setUp()
	{
		app = mock(INGApplication.class);
		component = mock(WebFormComponent.class);
		fs = mock(FlattenedSolution.class);
		formManager = mock(INGFormManager.class);
		when(app.getFlattenedSolution()).thenReturn(fs);
		when(app.getFormManager()).thenReturn(formManager);
		api = new ServoyApiObject(app, component);
	}

	@Test
	void showFormWithNullOrEmptyNameDoesNothingAndReturnsTrue()
	{
		assertTrue(api.showForm(null));
		assertTrue(api.showForm(""));
		verify(formManager, never()).getForm(any(String.class), any());
	}

	@Test
	void showFormOfUnknownFormReturnsFalse()
	{
		IWebFormUI parentUI = mock(IWebFormUI.class);
		when(component.findParent(IWebFormUI.class)).thenReturn(parentUI);
		assertFalse(api.showForm("nope"));
		verify(formManager).getForm("nope", component);
	}

	@Test
	void hideFormOfUnknownFormReturnsFalse()
	{
		assertFalse(api.hideForm("nope"));
	}

	@Test
	void hideFormWhenControllerRefusesDoesNotUpdateComponent()
	{
		IWebFormController fc = mock(IWebFormController.class);
		when(formManager.getForm("f")).thenReturn(fc);
		when(fc.notifyVisible(anyBoolean(), anyList(), anyBoolean())).thenReturn(false);
		assertFalse(api.hideForm("f"));
		verify(component, never()).updateVisibleForm(any(), anyBoolean(), anyInt());
	}

	@Test
	void hideFormWhenControllerAcceptsUpdatesComponent()
	{
		IWebFormController fc = mock(IWebFormController.class);
		IWebFormUI formUI = mock(IWebFormUI.class);
		when(fc.getFormUI()).thenReturn(formUI);
		when(formManager.getForm("f")).thenReturn(fc);
		when(fc.notifyVisible(anyBoolean(), anyList(), anyBoolean())).thenReturn(true);
		assertTrue(api.hideForm("f"));
		verify(component).updateVisibleForm(formUI, false, 0);
	}

	@Test
	void getDatasourcePKsReturnsPrimaryKeyNames() throws Exception
	{
		IFoundSetManagerInternal fsm = mock(IFoundSetManagerInternal.class);
		ITable table = mock(ITable.class);
		when(app.getFoundSetManager()).thenReturn(fsm);
		when(fsm.getTable("db:/s/t")).thenReturn(table);
		when(table.getRowIdentColumnNames()).thenReturn(List.of("id", "id2").iterator());
		assertArrayEquals(new String[] { "id", "id2" }, api.getDatasourcePKs("db:/s/t"));
		verify(app).checkAuthorized();
	}

	@Test
	void getDatasourcePKsOfUnknownTableIsEmpty() throws Exception
	{
		IFoundSetManagerInternal fsm = mock(IFoundSetManagerInternal.class);
		when(app.getFoundSetManager()).thenReturn(fsm);
		assertEquals(0, api.getDatasourcePKs("db:/s/none").length);
	}

	@Test
	void copyObjectOfNativeObjectIsDeepCopy()
	{
		NativeObject inner = new NativeObject();
		inner.put("x", inner, "1");
		NativeObject orig = new NativeObject();
		orig.put("a", orig, "A");
		orig.put("inner", orig, inner);

		ScriptableObject copy = api.copyObject(orig);
		NativeObject copiedInner = (NativeObject)copy.get("inner", copy);

		assertNotSame(orig, copy);
		assertEquals("A", copy.get("a", copy));
		assertNotSame(inner, copiedInner);
		assertEquals("1", copiedInner.get("x", copiedInner));
		inner.put("x", inner, "changed");
		assertEquals("1", copiedInner.get("x", copiedInner));
	}

	@Test
	void copyObjectOfNativeArrayIsDeepCopy()
	{
		NativeObject inner = new NativeObject();
		inner.put("x", inner, "1");
		NativeArray orig = new NativeArray(new Object[] { "a", inner });

		NativeArray copy = (NativeArray)api.copyObject(orig);

		assertNotSame(orig, copy);
		assertEquals(2, copy.size());
		assertEquals("a", copy.get(0));
		assertNotSame(inner, copy.get(1));
		assertEquals("1", ((NativeObject)copy.get(1)).get("x", (NativeObject)copy.get(1)));
	}

	@Test
	void copyObjectOfUnsupportedValueGivesEmptyObject()
	{
		ScriptableObject copy = api.copyObject("a string");
		assertEquals(0, copy.getIds().length);
	}

	@Test
	void suspendAndResumeDelegateToEventDispatcher() throws Exception
	{
		INGClientWebsocketSession session = mock(INGClientWebsocketSession.class);
		IEventDispatcher dispatcher = mock(IEventDispatcher.class);
		when(app.getWebsocketSession()).thenReturn(session);
		when(session.getEventDispatcher()).thenReturn(dispatcher);

		api.suspend();
		verify(dispatcher).suspend(api, IEventDispatcher.EVENT_LEVEL_DEFAULT, IEventDispatcher.NO_TIMEOUT);
		api.resume();
		verify(dispatcher).resume(api);
	}
}
