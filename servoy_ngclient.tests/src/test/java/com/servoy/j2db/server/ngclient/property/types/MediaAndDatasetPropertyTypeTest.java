package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.MediaURLStreamHandler;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.MediaResourcesServlet;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.ngclient.property.types.MediaPropertyType.MediaWrapper;
import com.servoy.j2db.util.UUID;

/**
 * {@link MediaPropertyType}: resolving media names, media urls and uuids to the url the browser loads, and {@link DatasetPropertyType}:
 * the json of a dataset with its configured column names and column types.
 */
@SuppressWarnings("nls")
class MediaAndDatasetPropertyTypeTest
{
	@Nested
	class MediaType
	{
		private static final MediaPropertyType TYPE = MediaPropertyType.INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("imageMedia").withType(TYPE).build();
		private Media media;
		private FlattenedSolution fs;

		@BeforeEach
		void createMedia() throws Exception
		{
			TestRepository tr = new TestRepository()
			{
			};
			Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
			solution.setChangeHandler(new ChangeHandler(tr));
			IValidateName validator = (name, skip, ctx, sqlRelated) -> {
			};
			media = solution.createNewMedia(validator, "logo.txt");
			media.setPermMediaData("not an image".getBytes());

			fs = mock(FlattenedSolution.class);
			when(fs.getMedia("logo.txt")).thenReturn(media);
			when(fs.searchPersist(media.getUUID().toString())).thenReturn(media);
		}

		private String expectedUrl()
		{
			return "resources/" + MediaResourcesServlet.FLATTENED_SOLUTION_ACCESS + "/TestSolution/logo.txt";
		}

		@Test
		void mediaNameUrlAndUuidResolveToTheResourceUrl()
		{
			assertAll(() -> assertEquals(expectedUrl(), MediaPropertyType.getMediaUrl("logo.txt", fs, null)),
				() -> assertEquals(expectedUrl(), MediaPropertyType.getMediaUrl(MediaURLStreamHandler.MEDIA_URL_DEF + "logo.txt", fs, null)),
				() -> assertEquals(expectedUrl(), MediaPropertyType.getMediaUrl(new StringBuilder("logo.txt"), fs, null)),
				() -> assertEquals(expectedUrl(), MediaPropertyType.getMediaUrl(media.getUUID().toString(), fs, null)));
		}

		@Test
		void anExistingResourceUrlIsKept()
		{
			String url = "resources/" + MediaResourcesServlet.FLATTENED_SOLUTION_ACCESS + "/Other/x.png";
			assertEquals(url, MediaPropertyType.getMediaUrl(url, fs, null));
		}

		@Test
		void unknownOrNoMediaHasNoUrl()
		{
			assertAll(() -> assertNull(MediaPropertyType.getMediaUrl("unknown.png", fs, null)),
				() -> assertNull(MediaPropertyType.getMediaUrl(null, fs, null)));
		}

		@Test
		void templateValueIsTheUrl()
		{
			INGApplication application = mock(INGApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			FormElementContext context = new FormElementContext(mock(FormElement.class), dataConverterContext, null);

			assertAll(() -> assertEquals("{\"m\":\"" + expectedUrl() + "\"}", write(w -> TYPE.toTemplateJSONValue(w, "m", "logo.txt", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "m", "unknown.png", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "m", null, pd, context))),
				() -> assertFalse(TYPE.valueInTemplate("logo.txt", pd, context)));
		}

		@Test
		void wrapperKeepsTheMediaIdAndSendsTheUrl()
		{
			MediaWrapper wrapper = new MediaWrapper("logo.txt", expectedUrl());
			assertAll(() -> assertEquals("logo.txt", TYPE.unwrap(wrapper)), () -> assertNull(TYPE.unwrap(null)),
				() -> assertSame(wrapper, TYPE.wrap(expectedUrl(), wrapper, pd, null), "the same url keeps the previous wrapper"),
				() -> assertEquals("{\"m\":\"" + expectedUrl() + "\"}", write(w -> TYPE.toJSON(w, "m", wrapper, pd, null))),
				() -> assertEquals("{}", write(w -> TYPE.toJSON(w, "m", null, pd, null))));
		}

		@Test
		void rhinoDesignConversions()
		{
			IApplication application = mock(IApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			assertAll(() -> assertEquals(media.getUUID().toString(), TYPE.fromRhinoToDesignValue("logo.txt", pd, application, null)),
				() -> assertEquals("unknown.png", TYPE.fromRhinoToDesignValue("unknown.png", pd, application, null)),
				() -> assertNull(TYPE.fromDesignToRhinoValue("unknown.png", pd, application, null)),
				() -> assertNull(TYPE.fromDesignToRhinoValue(null, pd, application, null)),
				() -> assertTrue(TYPE.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void parseConfigKeepsTheConfig()
		{
			JSONObject config = new JSONObject();
			assertSame(config, TYPE.parseConfig(config));
		}
	}

	@Nested
	class DatasetType
	{
		private static final DatasetPropertyType TYPE = DatasetPropertyType.INSTANCE;

		@BeforeEach
		void registerTypes()
		{
			Types.getTypesInstance().registerTypes();
		}

		private PropertyDescription pd(JSONObject config)
		{
			return new PropertyDescriptionBuilder().withName("data").withType(TYPE).withConfig(TYPE.parseConfig(config)).build();
		}

		private BufferedDataSet dataset()
		{
			List<Object[]> rows = new ArrayList<>();
			rows.add(new Object[] { "a", Integer.valueOf(1) });
			rows.add(new Object[] { "b", Integer.valueOf(2) });
			return new BufferedDataSet(new String[] { "name", "nr" }, rows);
		}

		@Test
		void rowsAreWrittenWithoutColumnNamesByDefault()
		{
			PropertyDescription pd = pd(null);
			JSONObject json = new JSONObject(write(w -> TYPE.toJSON(w, "d", dataset(), pd, null))).getJSONObject("d");
			JSONArray values = json.getJSONArray("v");
			assertAll(() -> assertFalse(json.has("i")), () -> assertEquals(2, values.length()), () -> assertEquals("a", values.getJSONArray(0).getString(0)),
				() -> assertEquals(2, values.getJSONArray(1).getInt(1)), () -> assertFalse(json.has("t")));
		}

		@Test
		void columnNamesAreTheFirstRowWhenIncluded()
		{
			PropertyDescription pd = pd(new JSONObject().put("includeColumnNames", true));
			JSONObject json = new JSONObject(write(w -> TYPE.toJSON(w, "d", dataset(), pd, null))).getJSONObject("d");
			JSONArray values = json.getJSONArray("v");
			assertAll(() -> assertTrue(json.getBoolean("i")), () -> assertEquals(3, values.length()),
				() -> assertEquals("name", values.getJSONArray(0).getString(0)), () -> assertEquals("nr", values.getJSONArray(0).getString(1)));
		}

		@Test
		void columnWithClientSideTypeGetsItsTypeWritten()
		{
			PropertyDescription pd = pd(new JSONObject().put("columnTypes", new JSONObject().put("nr", "date").put("name", "string")));
			JSONObject json = new JSONObject(write(w -> TYPE.toJSON(w, "d", dataset(), pd, null))).getJSONObject("d");
			assertAll(() -> assertTrue(json.getJSONObject("t").has("1"), json.toString()), () -> assertFalse(json.getJSONObject("t").has("0")));
		}

		@Test
		void datasetWithoutColumnsHasNoRows()
		{
			PropertyDescription pd = pd(null);
			JSONObject json = new JSONObject(write(w -> TYPE.toJSON(w, "d", new BufferedDataSet(), pd, null))).getJSONObject("d");
			assertEquals(0, json.getJSONArray("v").length());
		}

		@Test
		void nullIsWrittenAsNullAndNothingIsReadBack()
		{
			PropertyDescription pd = pd(null);
			assertAll(() -> assertEquals("{\"d\":null}", write(w -> TYPE.toJSON(w, "d", null, pd, null))),
				() -> assertNull(TYPE.fromJSON(new JSONObject(), null, pd, null, null)),
				() -> assertEquals("{\"t\":\"dataset\"}", write(w -> TYPE.writeClientSideTypeName(w, "t", pd))));
		}
	}

	private static String write(java.util.function.Consumer<JSONWriter> writeValue)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		writeValue.accept(writer);
		writer.endObject();
		return sw.toString();
	}
}
