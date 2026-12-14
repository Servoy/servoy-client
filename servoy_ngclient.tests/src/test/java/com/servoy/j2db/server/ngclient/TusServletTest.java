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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.sablo.eventthread.IEventDispatcher;

import com.servoy.j2db.ui.IMediaFieldConstants;
import com.servoy.j2db.util.Settings;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Behaviour test of a complete tus upload (create + patch) through {@link TusServlet} with mocked servlet objects: when
 * the upload is complete the file is pushed to the component property of the form, as for a normal upload.
 */
@SuppressWarnings("nls")
class TusServletTest
{
	private static final String UPLOAD_DIR_SETTING = "servoy.ng_web_client.temp.uploadir";
	private static final int CLIENTNR = 7;

	/**
	 * Test subclass that replaces the websocket session lookup (protected AbstractMediaResourceServlet#getSession, a lookup
	 * in the static sablo WebsocketSessionManager) by the mocked session of the test.
	 */
	private static final class TestTusServlet extends TusServlet
	{
		private final INGClientWebsocketSession session;

		TestTusServlet(INGClientWebsocketSession session)
		{
			this.session = session;
		}

		@Override
		protected INGClientWebsocketSession getSession(HttpServletRequest request, int clientnr)
		{
			return clientnr == CLIENTNR ? session : null;
		}
	}

	private static final class BytesInputStream extends ServletInputStream
	{
		private final ByteArrayInputStream in;

		BytesInputStream(byte[] data)
		{
			in = new ByteArrayInputStream(data);
		}

		@Override
		public int read() throws IOException
		{
			return in.read();
		}

		@Override
		public int read(byte[] b, int off, int len) throws IOException
		{
			return in.read(b, off, len);
		}

		@Override
		public boolean isFinished()
		{
			return in.available() == 0;
		}

		@Override
		public boolean isReady()
		{
			return true;
		}

		@Override
		public void setReadListener(ReadListener readListener)
		{
		}
	}

	private INGClientWebsocketSession session;
	private IEventDispatcher dispatcher;
	private IDataAdapterList dal;
	private WebFormComponent component;
	private TusServlet servlet;

	@BeforeEach
	void setUp(@TempDir Path uploadDir) throws Exception
	{
		Settings.getInstance().setProperty(UPLOAD_DIR_SETTING, uploadDir.toString());

		NGClient client = mock(NGClient.class);
		session = mock(INGClientWebsocketSession.class);
		dispatcher = mock(IEventDispatcher.class);
		when(session.getClient()).thenReturn(client);
		when(session.getEventDispatcher()).thenReturn(dispatcher);
		INGFormManager formManager = mock(INGFormManager.class);
		when(client.getFormManager()).thenReturn(formManager);
		IWebFormController controller = mock(IWebFormController.class);
		when(formManager.getForm("myForm")).thenReturn(controller);
		IWebFormUI formUI = mock(IWebFormUI.class);
		when(controller.getFormUI()).thenReturn(formUI);
		component = mock(WebFormComponent.class);
		when(formUI.getWebComponent("myElement")).thenReturn(component);
		when(component.getParent()).thenReturn(mock(WebFormUI.class));
		dal = mock(IDataAdapterList.class);
		when(formUI.getDataAdapterList()).thenReturn(dal);

		ServletConfig config = mock(ServletConfig.class);
		ServletContext context = mock(ServletContext.class);
		when(config.getServletContext()).thenReturn(context);
		when(context.getContextPath()).thenReturn("");
		servlet = new TestTusServlet(session);
		servlet.init(config);
	}

	@AfterEach
	void tearDown()
	{
		// no servlet.destroy(): it ends the FileCleaningTracker that all media servlets share (a static), after which no upload
		// can be tracked anymore in this JVM; the upload files are removed with the temp dir
		Settings.getInstance().remove(UPLOAD_DIR_SETTING);
	}

	private static HttpServletRequest tusRequest(String method, String uri, Map<String, String> headers, byte[] body) throws IOException
	{
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getMethod()).thenReturn(method);
		when(request.getRequestURI()).thenReturn(uri);
		when(request.getPathInfo()).thenReturn(uri.substring("/tus".length()));
		when(request.getContextPath()).thenReturn("");
		for (String header : new String[] { "Tus-Resumable", "Upload-Length", "Upload-Metadata", "Upload-Offset", "Content-Type", "Content-Length", "Upload-Defer-Length", "Upload-Concat", "X-HTTP-Method-Override", "Upload-Checksum" })
		{
			when(request.getHeader(header)).thenReturn(headers.get(header));
		}
		when(request.getContentType()).thenReturn(headers.get("Content-Type"));
		when(request.getInputStream()).thenReturn(new BytesInputStream(body));
		when(request.getContentLength()).thenReturn(body.length);
		when(request.getContentLengthLong()).thenReturn(Long.valueOf(body.length));
		return request;
	}

	private static String base64(String s)
	{
		return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void completedUploadIsPushedToTheComponentProperty() throws Exception
	{
		byte[] content = "tus file content".getBytes(StandardCharsets.UTF_8);
		String uploadBase = "/tus/upload/7/myForm/myElement/dataProviderID/";

		// 1. create the upload
		Map<String, String> createHeaders = new HashMap<>();
		createHeaders.put("Tus-Resumable", "1.0.0");
		createHeaders.put("Upload-Length", String.valueOf(content.length));
		createHeaders.put("Upload-Metadata", "filename " + base64("photo.txt") + ",filetype " + base64("text/plain"));
		HttpServletResponse createResponse = mock(HttpServletResponse.class);
		when(createResponse.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
		servlet.service(tusRequest("POST", uploadBase, createHeaders, new byte[0]), createResponse);

		ArgumentCaptor<String> location = ArgumentCaptor.forClass(String.class);
		verify(createResponse).setHeader(eq("Location"), location.capture());
		String uploadURI = location.getValue().replaceFirst("^https?://[^/]+", "");
		assertTrue(uploadURI.startsWith("/tus/upload/7/myForm/myElement/dataProviderID/"), uploadURI);
		verify(dispatcher, never()).addEvent(any(Runnable.class), anyInt());

		// 2. send the content
		Map<String, String> patchHeaders = new HashMap<>();
		patchHeaders.put("Tus-Resumable", "1.0.0");
		patchHeaders.put("Upload-Offset", "0");
		patchHeaders.put("Content-Type", "application/offset+octet-stream");
		patchHeaders.put("Content-Length", String.valueOf(content.length));
		HttpServletResponse patchResponse = mock(HttpServletResponse.class);
		when(patchResponse.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
		servlet.service(tusRequest("PATCH", uploadURI, patchHeaders, content), patchResponse);

		ArgumentCaptor<Runnable> event = ArgumentCaptor.forClass(Runnable.class);
		verify(dispatcher).addEvent(event.capture(), eq(IEventDispatcher.EVENT_LEVEL_SYNC_API_CALL));
		event.getValue().run();

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> fileData = ArgumentCaptor.forClass(Map.class);
		verify(dal).pushChanges(eq(component), eq("dataProviderID"), fileData.capture(), isNull());
		assertAll(
			() -> assertEquals("photo.txt", fileData.getValue().get(IMediaFieldConstants.FILENAME)),
			() -> assertEquals("text/plain", fileData.getValue().get(IMediaFieldConstants.MIMETYPE)),
			() -> assertArrayEquals(content, (byte[])fileData.getValue().get("")));
	}

	@Test
	void uploadOfAnUnknownClientIsNotPushed() throws Exception
	{
		byte[] content = "x".getBytes(StandardCharsets.UTF_8);
		Map<String, String> createHeaders = new HashMap<>();
		createHeaders.put("Tus-Resumable", "1.0.0");
		createHeaders.put("Upload-Length", "1");
		HttpServletResponse createResponse = mock(HttpServletResponse.class);
		servlet.service(tusRequest("POST", "/tus/upload/99/myForm/myElement/dataProviderID/", createHeaders, new byte[0]), createResponse);
		ArgumentCaptor<String> location = ArgumentCaptor.forClass(String.class);
		verify(createResponse).setHeader(eq("Location"), location.capture());

		Map<String, String> patchHeaders = new HashMap<>();
		patchHeaders.put("Tus-Resumable", "1.0.0");
		patchHeaders.put("Upload-Offset", "0");
		patchHeaders.put("Content-Type", "application/offset+octet-stream");
		patchHeaders.put("Content-Length", "1");
		servlet.service(tusRequest("PATCH", location.getValue().replaceFirst("^https?://[^/]+", ""), patchHeaders, content),
			mock(HttpServletResponse.class));

		verify(dispatcher, never()).addEvent(any(Runnable.class), anyInt());
	}
}
