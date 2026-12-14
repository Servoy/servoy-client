package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IDesignerCallback;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.server.ngclient.INGFormManager;

class DeveloperServiceHandlerTest {
	private DebugNGClient client;
	private INGFormManager formManager;
	private IDesignerCallback callback;
	private DeveloperServiceHandler handler;

	@BeforeEach
	void setUp() {
		client = mock(DebugNGClient.class);
		formManager = mock(INGFormManager.class);
		callback = mock(IDesignerCallback.class);
		when(client.getFormManager()).thenReturn(formManager);
		when(client.getDesignerCallback()).thenReturn(callback);
		handler = new DeveloperServiceHandler(client);
	}

	@Test
	void openFormInDesignerShowsExistingForm() throws Exception {
		Form form = mock(Form.class);
		when(formManager.getPossibleForm("customers")).thenReturn(form);

		assertNull(handler.executeMethod("openFormInDesigner", new JSONObject().put("formname", "customers")));

		verify(callback).showFormInDesigner(form);
	}

	@Test
	void openFormInDesignerWithUnknownFormShowsNothing() throws Exception {
		assertNull(handler.executeMethod("openFormInDesigner", new JSONObject().put("formname", "missing")));

		verify(callback, never()).showFormInDesigner(any());
	}

	@Test
	void unknownMethodIsIgnored() throws Exception {
		assertNull(handler.executeMethod("somethingElse", new JSONObject()));

		verify(callback, never()).showFormInDesigner(any());
	}
}
