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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.sablo.eventthread.IEventDispatcher;
import org.sablo.specification.WebObjectApiFunctionDefinition;
import org.sablo.specification.WebObjectSpecification;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.plugins.IMediaUploadCallback;
import com.servoy.j2db.plugins.IUploadData;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.JSUpload;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.ngclient.MediaResourcesServlet.MediaInfo;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.ngclient.scripting.WebServiceScriptable;
import com.servoy.j2db.ui.IMediaFieldConstants;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Behaviour tests of {@link MediaResourcesServlet} (and the shared upload handling of {@link AbstractMediaResourceServlet})
 * with mocked servlet request/response and a mocked websocket session.
 */
@SuppressWarnings("nls")
class MediaResourcesServletTest
{
	private static final int CLIENTNR = 7;
	private static final String BOUNDARY = "----svyTestBoundary";

	/**
	 * Test subclass that replaces the websocket session lookup (protected AbstractMediaResourceServlet#getSession, a lookup
	 * in the static sablo WebsocketSessionManager) by the mocked session of the test.
	 */
	private static final class TestServlet extends MediaResourcesServlet
	{
		private final INGClientWebsocketSession session;

		TestServlet(INGClientWebsocketSession session)
		{
			this.session = session;
		}

		@Override
		protected INGClientWebsocketSession getSession(HttpServletRequest request, int clientnr)
		{
			return clientnr == CLIENTNR ? session : null;
		}
	}

	private static final class CapturingOutputStream extends ServletOutputStream
	{
		private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		@Override
		public void write(int b)
		{
			bytes.write(b);
		}

		@Override
		public boolean isReady()
		{
			return true;
		}

		@Override
		public void setWriteListener(WriteListener writeListener)
		{
		}
	}

	private static final class BytesInputStream extends ServletInputStream
	{
		private final InputStream in;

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
		public boolean isFinished()
		{
			return false;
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

	private HttpServletRequest request;
	private HttpServletResponse response;
	private CapturingOutputStream output;
	private StringWriter written;
	private INGClientWebsocketSession session;
	private NGClient client;
	private TestServlet servlet;

	@BeforeEach
	void setUp() throws Exception
	{
		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		output = new CapturingOutputStream();
		written = new StringWriter();
		when(response.getOutputStream()).thenReturn(output);
		when(response.getWriter()).thenReturn(new PrintWriter(written));
		when(request.getRequestURI()).thenReturn("/resources/x");
		when(request.getDateHeader(anyString())).thenReturn(-1L);

		client = mock(NGClient.class);
		session = mock(INGClientWebsocketSession.class);
		when(session.getClient()).thenReturn(client);
		servlet = new TestServlet(session);
	}

	private static Solution newSolution() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		return solution;
	}

	private static Media newMedia(String name, String mimeType, byte[] data) throws Exception
	{
		IValidateName validator = (n, skip, ctx, sqlRelated) -> {
		};
		Media media = newSolution().createNewMedia(validator, name);
		media.setMimeType(mimeType);
		media.setPermMediaData(data);
		return media;
	}

	private static byte[] png(int width, int height) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	@Nested
	class DoGet
	{
		@ParameterizedTest
		@ValueSource(strings = { "/unknown/a/b", "/fs/onlySolution", "/dynamic/id", "/servoy_blobloader" })
		void unresolvableRequestsGive404(String path) throws Exception
		{
			when(request.getPathInfo()).thenReturn(path);

			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void noPathGives404() throws Exception
		{
			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void clientMediaIsSentWithItsTypeAndCacheHeader() throws Exception
		{
			byte[] data = "hello".getBytes(StandardCharsets.UTF_8);
			Media media = newMedia("folder/hello.txt", "text/plain", data);
			FlattenedSolution fs = mock(FlattenedSolution.class);
			when(fs.getMedia("folder/hello.txt")).thenReturn(media);
			when(client.getFlattenedSolution()).thenReturn(fs);
			when(request.getPathInfo()).thenReturn("/fs/mySolution/folder/hello.txt");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));
			when(request.getParameter("t")).thenReturn("1a2b");

			servlet.doGet(request, response);

			ArgumentCaptor<String> disposition = ArgumentCaptor.forClass(String.class);
			verify(response).setHeader(eq("Content-disposition"), disposition.capture());
			assertAll(
				() -> verify(response).setContentType("text/plain"),
				() -> verify(response).setContentLength(data.length),
				() -> verify(response).addHeader("Cache-Control", "public, max-age=" + MediaResourcesServlet.ONE_YEAR_MAX_AGE),
				() -> assertTrue(disposition.getValue().startsWith("attachment; filename=\"folder/hello.txt\""), disposition.getValue()),
				() -> assertArrayEquals(data, output.bytes.toByteArray()),
				() -> verify(response, never()).sendError(anyInt()));
		}

		@Test
		void nonHexTimestampGivesNoCacheHeader() throws Exception
		{
			Media media = newMedia("a.txt", "text/plain", new byte[] { 1 });
			FlattenedSolution fs = mock(FlattenedSolution.class);
			when(fs.getMedia("a.txt")).thenReturn(media);
			when(client.getFlattenedSolution()).thenReturn(fs);
			when(request.getPathInfo()).thenReturn("/fs/mySolution/a.txt");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));
			when(request.getParameter("t")).thenReturn("not-hex");

			servlet.doGet(request, response);

			verify(response, never()).addHeader(eq("Cache-Control"), anyString());
			assertArrayEquals(new byte[] { 1 }, output.bytes.toByteArray());
		}

		@Test
		void unmodifiedMediaGives304WithoutContent() throws Exception
		{
			Media media = newMedia("a.txt", "text/plain", new byte[] { 1, 2 });
			FlattenedSolution fs = mock(FlattenedSolution.class);
			when(fs.getMedia("a.txt")).thenReturn(media);
			when(client.getFlattenedSolution()).thenReturn(fs);
			when(request.getPathInfo()).thenReturn("/fs/mySolution/a.txt");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));
			when(request.getDateHeader("If-Modified-Since")).thenReturn(media.getLastModifiedTime() / 1000 * 1000);

			servlet.doGet(request, response);

			assertAll(
				() -> verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED),
				() -> verify(response, never()).sendError(anyInt()),
				() -> assertEquals(0, output.bytes.size()));
		}

		@Test
		void unknownClientMediaGives404() throws Exception
		{
			when(client.getFlattenedSolution()).thenReturn(mock(FlattenedSolution.class));
			when(request.getPathInfo()).thenReturn("/fs/mySolution/missing.png");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));

			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void dynamicMediaIsSentInline() throws Exception
		{
			byte[] data = "dynamic content".getBytes(StandardCharsets.UTF_8);
			MediaInfo info = new MediaInfo("dynId", "report.txt", "text/plain", "inline", data);
			when(client.getMedia("dynId")).thenReturn(info);
			when(request.getPathInfo()).thenReturn("/dynamic/dynId");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));

			servlet.doGet(request, response);

			ArgumentCaptor<String> disposition = ArgumentCaptor.forClass(String.class);
			verify(response).setHeader(eq("Content-disposition"), disposition.capture());
			assertAll(
				() -> verify(response).setContentType("text/plain"),
				() -> verify(response).setContentLength(data.length),
				() -> assertTrue(disposition.getValue().startsWith("inline; filename=\"report.txt\"; filename*=UTF-8''report.txt"),
					disposition.getValue()),
				() -> assertArrayEquals(data, output.bytes.toByteArray()));
		}

		@Test
		void unknownDynamicMediaGives404() throws Exception
		{
			when(request.getPathInfo()).thenReturn("/dynamic/unknown");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));

			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void dynamicMediaOfAnUnknownClientGives404() throws Exception
		{
			when(request.getPathInfo()).thenReturn("/dynamic/dynId");
			when(request.getParameter("clientnr")).thenReturn("99");

			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
			verify(client, never()).getMedia(anyString());
		}

		@Test
		void blobloaderWithUndecryptableBlobGives404() throws Exception
		{
			FlattenedSolution fs = mock(FlattenedSolution.class);
			when(fs.getEncryptionHandler()).thenReturn(new com.servoy.j2db.EncryptionHandler());
			when(client.getFlattenedSolution()).thenReturn(fs);
			when(request.getPathInfo()).thenReturn("/servoy_blobloader");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));
			when(request.getParameter("blob")).thenReturn("garbage");

			servlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void withoutHttpSessionNoClientIsFound() throws Exception
		{
			// the real session lookup: without http session there is no client, the request is logged with its JSESSIONID cookie
			MediaResourcesServlet realServlet = new MediaResourcesServlet();
			when(request.getPathInfo()).thenReturn("/dynamic/dynId");
			when(request.getParameter("clientnr")).thenReturn(String.valueOf(CLIENTNR));
			when(request.getCookies()).thenReturn(new Cookie[] { new Cookie("other", "1"), new Cookie("JSESSIONID", "abc") });

			assertNull(realServlet.getSession(request, CLIENTNR));
			realServlet.doGet(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}
	}

	@Nested
	class DoPost
	{
		private byte[] multipart(String fileName, byte[] content, String... fieldNameValues)
		{
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < fieldNameValues.length; i += 2)
			{
				sb.append("--").append(BOUNDARY).append("\r\n");
				sb.append("Content-Disposition: form-data; name=\"").append(fieldNameValues[i]).append("\"\r\n\r\n");
				sb.append(fieldNameValues[i + 1]).append("\r\n");
			}
			sb.append("--").append(BOUNDARY).append("\r\n");
			sb.append("Content-Disposition: form-data; name=\"file\"; filename=\"").append(fileName).append("\"\r\n");
			sb.append("Content-Type: text/plain\r\n\r\n");
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			out.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
			out.writeBytes(content);
			out.writeBytes(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
			return out.toByteArray();
		}

		private void prepareUpload(String path, byte[] body) throws IOException
		{
			String contentType = "multipart/form-data; boundary=" + BOUNDARY;
			when(request.getPathInfo()).thenReturn(path);
			when(request.getHeader("Content-Type")).thenReturn(contentType);
			when(request.getContentType()).thenReturn(contentType);
			when(request.getHeader("Content-Length")).thenReturn(String.valueOf(body.length));
			when(request.getContentLength()).thenReturn(body.length);
			when(request.getInputStream()).thenReturn(new BytesInputStream(body));
			when(request.getMethod()).thenReturn("POST");
		}

		@ParameterizedTest
		@ValueSource(strings = { "/upload", "/download/7", "/upload/7/form/element" })
		void nonUploadUrlGives404(String path) throws Exception
		{
			when(request.getPathInfo()).thenReturn(path);

			servlet.doPost(request, response);

			verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
		}

		@Test
		void nonMultipartRequestGives400() throws Exception
		{
			when(request.getPathInfo()).thenReturn("/upload/7");
			when(request.getHeader("Content-Type")).thenReturn("application/json");

			servlet.doPost(request, response);

			verify(response).sendError(eq(HttpServletResponse.SC_BAD_REQUEST), anyString());
		}

		@Test
		void invalidClientNumberGives400() throws Exception
		{
			when(request.getPathInfo()).thenReturn("/upload/abc");
			when(request.getHeader("Content-Type")).thenReturn("multipart/form-data");

			servlet.doPost(request, response);

			verify(response).sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid client number");
		}

		@Test
		void unknownClientGives401() throws Exception
		{
			when(request.getPathInfo()).thenReturn("/upload/99");
			when(request.getHeader("Content-Type")).thenReturn("multipart/form-data");

			servlet.doPost(request, response);

			verify(response).sendError(eq(HttpServletResponse.SC_UNAUTHORIZED), anyString());
		}

		@Test
		void fileSelectorUploadIsHandedToTheUploadCallback() throws Exception
		{
			byte[] content = "file content".getBytes(StandardCharsets.UTF_8);
			prepareUpload("/upload/7", multipart("C:\\temp\\dir/report.txt", content));
			when(client.getRuntimeProperties()).thenReturn(new HashMap<>());
			IMediaUploadCallback callback = mock(IMediaUploadCallback.class);
			when(client.getMediaUploadCallback()).thenReturn(callback);

			servlet.doPost(request, response);

			ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
			verify(client).invokeLater(later.capture());
			later.getValue().run();
			ArgumentCaptor<IUploadData[]> uploads = ArgumentCaptor.forClass(IUploadData[].class);
			verify(callback).uploadComplete(uploads.capture());
			verify(callback).onSubmit();
			IUploadData upload = uploads.getValue()[0];
			assertAll(
				() -> assertEquals(1, uploads.getValue().length),
				() -> assertEquals("report.txt", upload.getName(), "the client side path is stripped"),
				() -> assertEquals("text/plain", upload.getContentType()),
				() -> assertArrayEquals(content, upload.getBytes()),
				() -> assertArrayEquals(content, upload.getInputStream().readAllBytes()),
				() -> verify(response, never()).sendError(anyInt()));
		}

		@Test
		void tooLargeUploadGives413() throws Exception
		{
			prepareUpload("/upload/7", multipart("big.txt", new byte[3000]));
			Map<Object, Object> runtimeProperties = new HashMap<>();
			runtimeProperties.put("servoy.runtime.maxuploadfilesize", Long.valueOf(1)); // 1 KB
			when(client.getRuntimeProperties()).thenReturn(runtimeProperties);
			when(client.getI18NMessage(eq("servoy.filechooser.sizeExceeded"), any(Object[].class))).thenReturn("too big");

			servlet.doPost(request, response);

			verify(response).setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
			assertEquals("too big", written.toString());
			verify(client, never()).invokeLater(any(Runnable.class));
		}

		@Test
		void elementUploadPushesTheFileDataToTheProperty() throws Exception
		{
			byte[] content = "image".getBytes(StandardCharsets.UTF_8);
			prepareUpload("/upload/7/myForm/myElement/dataProviderID", multipart("photo.png", content, "field1", "value1"));
			when(client.getRuntimeProperties()).thenReturn(new HashMap<>());
			IEventDispatcher dispatcher = mock(IEventDispatcher.class);
			when(session.getEventDispatcher()).thenReturn(dispatcher);
			INGFormManager formManager = mock(INGFormManager.class);
			when(client.getFormManager()).thenReturn(formManager);
			IWebFormController controller = mock(IWebFormController.class);
			when(formManager.getForm("myForm")).thenReturn(controller);
			IWebFormUI formUI = mock(IWebFormUI.class);
			when(controller.getFormUI()).thenReturn(formUI);
			WebFormComponent component = mock(WebFormComponent.class);
			when(formUI.getWebComponent("myElement")).thenReturn(component);
			when(component.getParent()).thenReturn(mock(WebFormUI.class));
			IDataAdapterList dal = mock(IDataAdapterList.class);
			when(formUI.getDataAdapterList()).thenReturn(dal);

			servlet.doPost(request, response);

			ArgumentCaptor<Runnable> event = ArgumentCaptor.forClass(Runnable.class);
			verify(dispatcher).addEvent(event.capture(), eq(IEventDispatcher.EVENT_LEVEL_SYNC_API_CALL));
			event.getValue().run();

			@SuppressWarnings("unchecked")
			ArgumentCaptor<Map<String, Object>> fileData = ArgumentCaptor.forClass(Map.class);
			verify(dal).pushChanges(eq(component), eq("dataProviderID"), fileData.capture(), isNull());
			assertAll(
				() -> assertEquals("photo.png", fileData.getValue().get(IMediaFieldConstants.FILENAME)),
				() -> assertEquals("text/plain", fileData.getValue().get(IMediaFieldConstants.MIMETYPE)),
				() -> assertArrayEquals(content, (byte[])fileData.getValue().get("")),
				() -> verify(client, never()).invokeLater(any(Runnable.class)));
		}

		@Test
		void elementUploadForAFormWithoutUIDoesNotPush() throws Exception
		{
			prepareUpload("/upload/7/myForm/myElement/dataProviderID", multipart("photo.png", new byte[] { 1 }));
			when(client.getRuntimeProperties()).thenReturn(new HashMap<>());
			IEventDispatcher dispatcher = mock(IEventDispatcher.class);
			when(session.getEventDispatcher()).thenReturn(dispatcher);
			INGFormManager formManager = mock(INGFormManager.class);
			when(client.getFormManager()).thenReturn(formManager);
			IWebFormController controller = mock(IWebFormController.class);
			when(formManager.getForm("myForm")).thenReturn(controller);

			servlet.doPost(request, response);

			ArgumentCaptor<Runnable> event = ArgumentCaptor.forClass(Runnable.class);
			verify(dispatcher).addEvent(event.capture(), anyInt());
			event.getValue().run();
			verify(controller).getFormUI();
		}

		/**
		 * SVY-21995: an upload to resources/upload/<clientnr>/svy_services/<service>/<function> may only call an internalApi function
		 * of an NG service, the same rule as the browser-to-server API channel (NGClient.callServerSideApi).
		 */
		@Nested
		class ServiceUpload
		{
			private Scriptable plugins;

			@BeforeEach
			void setUpPlugins() throws Exception
			{
				when(client.getRuntimeProperties()).thenReturn(new HashMap<>());
				IEventDispatcher dispatcher = mock(IEventDispatcher.class);
				when(session.getEventDispatcher()).thenReturn(dispatcher);
				IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
				when(client.getScriptEngine()).thenReturn(scriptEngine);
				SolutionScope solutionScope = mock(SolutionScope.class);
				when(scriptEngine.getSolutionScope()).thenReturn(solutionScope);
				plugins = mock(Scriptable.class);
				when(solutionScope.get(IExecutingEnviroment.TOPLEVEL_PLUGINS, null)).thenReturn(plugins);
			}

			/** posts the upload and runs the event that the servlet queued on the event dispatcher */
			private void upload(String service, String function) throws Exception
			{
				prepareUpload("/upload/7/svy_services/" + service + "/" + function, multipart("data.csv", "a;b".getBytes(StandardCharsets.UTF_8),
					"field1", "value1"));

				servlet.doPost(request, response);

				ArgumentCaptor<Runnable> event = ArgumentCaptor.forClass(Runnable.class);
				verify(session.getEventDispatcher()).addEvent(event.capture(), eq(IEventDispatcher.EVENT_LEVEL_SYNC_API_CALL));
				event.getValue().run();
				verify(client, never()).invokeLater(any(Runnable.class));
			}

			private WebServiceScriptable service(String name, String internalApiFunction, String apiFunction, Function function)
			{
				WebObjectSpecification spec = mock(WebObjectSpecification.class);
				if (internalApiFunction != null)
				{
					when(spec.getInternalApiFunction(internalApiFunction)).thenReturn(new WebObjectApiFunctionDefinition(internalApiFunction));
				}
				if (apiFunction != null)
				{
					when(spec.getApiFunction(apiFunction)).thenReturn(new WebObjectApiFunctionDefinition(apiFunction));
				}
				WebServiceScriptable service = mock(WebServiceScriptable.class);
				when(service.getServiceSpecification()).thenReturn(spec);
				when(service.get(any(String.class), any(Scriptable.class))).thenReturn(function);
				when(plugins.get(name, plugins)).thenReturn(service);
				return service;
			}

			@Test
			void internalApiFunctionOfAnNGServiceIsCalledWithTheUpload() throws Exception
			{
				Function handler = mock(Function.class);
				WebServiceScriptable service = service("myService", "uploadHandler", null, handler);

				upload("myService", "uploadHandler");

				ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
				verify(handler).call(any(), eq(service), eq(service), args.capture());
				JSUpload jsUpload = assertInstanceOf(JSUpload.class, args.getValue()[0], "the handler gets the upload unconverted");
				assertAll(
					() -> assertEquals(1, args.getValue().length),
					() -> assertEquals("data.csv", jsUpload.getName()),
					() -> assertArrayEquals("a;b".getBytes(StandardCharsets.UTF_8), jsUpload.getBytes()),
					() -> assertEquals("value1", jsUpload.getFieldValue("field1")));
			}

			@Test
			void publicApiFunctionIsNotCalled() throws Exception
			{
				Function handler = mock(Function.class);
				service("myService", null, "doSomething", handler);

				upload("myService", "doSomething");

				verify(handler, never()).call(any(), any(), any(), any());
			}

			@Test
			void unknownFunctionNameIsNotCalled() throws Exception
			{
				Function handler = mock(Function.class);
				service("myService", "uploadHandler", null, handler);

				upload("myService", "notAFunction");

				verify(handler, never()).call(any(), any(), any(), any());
			}

			@Test
			void serviceWithoutSpecificationIsNotCalled() throws Exception
			{
				Function handler = mock(Function.class);
				WebServiceScriptable service = service("myService", "uploadHandler", null, handler);
				when(service.getServiceSpecification()).thenReturn(null);

				upload("myService", "uploadHandler");

				verify(handler, never()).call(any(), any(), any(), any());
			}

			@Test
			void javaPluginMethodIsNotCalled() throws Exception
			{
				// a Java client plugin scope: before SVY-21995 any of its methods could be called with a JSUpload
				Function pluginMethod = mock(Function.class);
				Scriptable javaPlugin = mock(Scriptable.class);
				when(javaPlugin.get(eq("deleteAll"), any(Scriptable.class))).thenReturn(pluginMethod);
				when(plugins.get("file", plugins)).thenReturn(javaPlugin);

				upload("file", "deleteAll");

				verify(pluginMethod, never()).call(any(), any(), any(), any());
				verify(javaPlugin, never()).get(eq("deleteAll"), any(Scriptable.class));
			}

			@Test
			void unknownServiceIsNotCalled() throws Exception
			{
				// a real Rhino scope answers NOT_FOUND, not null, for a name it does not have
				when(plugins.get("noSuchService", plugins)).thenReturn(Scriptable.NOT_FOUND);

				assertDoesNotThrow(() -> upload("noSuchService", "uploadHandler"));
			}
		}
	}

	@Nested
	class MediaInfoTest
	{
		@Test
		void imageMediaKnowsItsSizeForTheUrl() throws Exception
		{
			MediaInfo info = new MediaInfo("img1", "a.png", "image/png", null, png(3, 2));

			assertAll(
				() -> assertEquals(new Dimension(3, 2), info.getMediaSize()),
				() -> assertEquals("resources/dynamic/img1?clientnr=5", info.getURL(5)),
				() -> assertEquals("resources/dynamic/img1?clientnr=5&imageWidth=3&imageHeight=2", info.getURL(5, true)));
		}

		@Test
		void destroyedInMemoryMediaHasNoContentAnymore() throws Exception
		{
			MediaInfo info = new MediaInfo("m1", "a.txt", "text/plain", null, new byte[] { 1, 2, 3 });
			assertEquals(3, info.getContentLength());

			info.destroy();

			assertAll(
				() -> assertEquals(-1, info.getContentLength()),
				() -> assertEquals(0, info.getInputStream().readAllBytes().length));
		}

		@Test
		void fileMediaIsReadFromTheFile(@TempDir Path dir) throws Exception
		{
			File file = dir.resolve("data.bin").toFile();
			Files.write(file.toPath(), new byte[] { 4, 5 });

			MediaInfo info = new MediaInfo("f1", file, "application/octet-stream", "attachment");

			try (InputStream in = info.getInputStream())
			{
				assertAll(
					() -> assertEquals("data.bin", info.getFileName()),
					() -> assertEquals(-1, info.getContentLength()),
					() -> assertNull(info.getMediaSize()),
					() -> assertArrayEquals(new byte[] { 4, 5 }, in.readAllBytes()));
			}
		}

		@Test
		void touchUpdatesTheAccessTime() throws Exception
		{
			MediaInfo info = new MediaInfo("m1", "a.txt", "text/plain", null, new byte[] { 1 });
			long before = info.getLastAccessedTimeStamp();

			// wait for the next tick of the millisecond clock (about 15 ms on Windows), so touch() must store a later time
			while (System.currentTimeMillis() <= before)
			{
				Thread.onSpinWait();
			}
			info.touch();

			assertTrue(info.getLastAccessedTimeStamp() > before);
			assertTrue(info.getLastModifiedTimeStamp() <= before);
		}
	}

	@Test
	void initCreatesTheDynamicTempFolder(@TempDir Path dir) throws Exception
	{
		File stale = dir.resolve(MediaResourcesServlet.DYNAMIC_DATA_ACCESS).resolve("old").toFile();
		stale.getParentFile().mkdirs();
		Files.write(stale.toPath(), new byte[] { 1 });
		ServletConfig config = mock(ServletConfig.class);
		ServletContext context = mock(ServletContext.class);
		when(config.getServletContext()).thenReturn(context);
		when(context.getAttribute("jakarta.servlet.context.tempdir")).thenReturn(dir.toFile());

		new MediaResourcesServlet().init(config);

		File dynamic = dir.resolve(MediaResourcesServlet.DYNAMIC_DATA_ACCESS).toFile();
		assertAll(
			() -> assertTrue(dynamic.isDirectory()),
			() -> assertEquals(0, dynamic.list().length, "old dynamic content is removed at init"));
	}
}
