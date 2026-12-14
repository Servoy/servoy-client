package com.servoy.j2db.server.ngclient.less;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.server.ngclient.less.resources.ThemeResourceLoader;

@SuppressWarnings("nls")
class FlattenedSolutionLessFileManagerTest
{
	private static Media media(FlattenedSolution fs, String name, byte[] data)
	{
		Media media = mock(Media.class);
		when(media.getMediaData()).thenReturn(data);
		when(fs.getMedia(name)).thenReturn(media);
		return media;
	}

	@Test
	void constructorRegistersImportListOnParentMedia()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		Media parent = media(fs, "css/main.less", new byte[0]);
		new FlattenedSolutionLessFileManager(fs, "css/main.less");
		verify(parent).setRuntimeProperty(eq(Media.REFERENCES), any());
	}

	@Test
	void constructorToleratesMissingParentMedia()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		assertDoesNotThrow(() -> new FlattenedSolutionLessFileManager(fs, "main.less"));
	}

	@Test
	void readLessResolvesRelativeToStartFolderAndDecodesWithEncoding()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		media(fs, "css/main.less", new byte[0]);
		media(fs, "css/sub/other.less", "@x: \u00e9;".getBytes(StandardCharsets.UTF_8));
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "css/main.less");
		assertEquals("@x: \u00e9;", manager.readLess("sub/other.less", "UTF-8"));
	}

	@Test
	void readLessNormalizesDotDotSegmentsAndIgnoresQueryString()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		media(fs, "css/sub/main.less", new byte[0]);
		media(fs, "css/shared.less", "abc".getBytes(StandardCharsets.UTF_8));
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "css/sub/main.less");
		assertEquals("abc", manager.readLess("../shared.less?lastmodified=123", "UTF-8"));
	}

	@Test
	void readLessWithoutEncodingReturnsRawBytes()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		byte[] data = { 1, 2, 3 };
		media(fs, "main.less", new byte[0]);
		media(fs, "other.less", data);
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		assertSame(data, manager.readLess("other.less", null));
	}

	@Test
	void readLessWithUnknownEncodingFallsBackToDefaultCharset()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		media(fs, "main.less", new byte[0]);
		media(fs, "other.less", "plain".getBytes(StandardCharsets.UTF_8));
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		assertEquals("plain", manager.readLess("other.less", "no-such-encoding"));
	}

	@Test
	void readLessRecordsImportedMediaInReferencesOfParent()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		Media parent = mock(Media.class);
		when(fs.getMedia("main.less")).thenReturn(parent);
		Media imported = media(fs, "other.less", new byte[] { 1 });
		new FlattenedSolutionLessFileManager(fs, "main.less").readLess("other.less", null);
		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<List<Media>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
		verify(parent).setRuntimeProperty(eq(Media.REFERENCES), captor.capture());
		assertEquals(List.of(imported), captor.getValue());
	}

	@Test
	void readLessFallsBackToThemeResourcesForThemeImports()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		Object theme = manager.readLess(ThemeResourceLoader.THEME_LESS, "UTF-8");
		assertEquals(ThemeResourceLoader.getLatestTheme(), theme);
	}

	@Test
	void readLessOfUnresolvableImportReturnsEmptyString()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		assertEquals("", manager.readLess("missing.less", "UTF-8"));
	}

	@Test
	void loadBytesReturnsMediaDataOrNull()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		byte[] data = { 9 };
		media(fs, "img/a.png", data);
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		assertSame(data, manager.loadBytes("img/a.png"));
		assertNull(manager.loadBytes("img/none.png"));
	}

	@Test
	void invalidUriPathFallsBackToPlainLookup()
	{
		FlattenedSolution fs = mock(FlattenedSolution.class);
		byte[] data = { 7 };
		media(fs, "my file.less", data);
		FlattenedSolutionLessFileManager manager = new FlattenedSolutionLessFileManager(fs, "main.less");
		assertSame(data, manager.loadBytes("my file.less"));
	}
}
