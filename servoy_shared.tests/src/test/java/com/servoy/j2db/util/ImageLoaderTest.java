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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Loading, measuring, scaling and writing images ({@link ImageLoader}), on
 * small images made in the test.
 */
@SuppressWarnings("nls")
class ImageLoaderTest {
	@TempDir
	Path dir;

	private static byte[] image(String format, int width, int height, int type) throws Exception {
		BufferedImage image = new BufferedImage(width, height, type);
		image.setRGB(0, 0, 0xFF336699);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(image, format, out), "a writer for " + format);
		return out.toByteArray();
	}

	private static byte[] png(int width, int height) throws Exception {
		return image("png", width, height, BufferedImage.TYPE_INT_ARGB);
	}

	private static Dimension sizeOf(byte[] data) throws Exception {
		BufferedImage read = ImageIO.read(new ByteArrayInputStream(data));
		return new Dimension(read.getWidth(), read.getHeight());
	}

	@Test
	void theSizeOfAnImageIsReadFromItsBytesOrFile() throws Exception {
		byte[] data = png(40, 30);
		File file = Files.write(dir.resolve("image.png"), data).toFile();

		assertEquals(new Dimension(40, 30), ImageLoader.getSize(data));
		assertEquals(new Dimension(40, 30), ImageLoader.getSize(file));
	}

	@Test
	void whatIsNoImageHasNoSize() throws Exception {
		assertEquals(new Dimension(0, 0), ImageLoader.getSize((byte[]) null));
		assertEquals(new Dimension(0, 0), ImageLoader.getSize((File) null));
		assertEquals(new Dimension(0, 0), ImageLoader.getSize("not an image".getBytes()));
		assertEquals(new Dimension(0, 0),
				ImageLoader.getSize(Files.writeString(dir.resolve("text.png"), "not an image").toFile()));
	}

	@Test
	void anIconIsMadeInItsOwnSizeWithoutAWidthOrHeight() throws Exception {
		ImageIcon icon = ImageLoader.getIcon(png(40, 30), -1, -1, true);

		assertEquals(40, icon.getIconWidth());
		assertEquals(30, icon.getIconHeight());
	}

	@ParameterizedTest
	@CsvSource({ //
			"true, , 20, 15", // the largest change keeps the aspect
			"false, , 20, 20", //
			"true, true, 20, 15", // the width decides
			"true, false, 26, 20" }) // the height decides
	void anIconIsScaledToTheSizeOrWithinItKeepingTheAspect(boolean keepAspect, Boolean fixedWidth, int width,
			int height) throws Exception {
		ImageIcon icon = ImageLoader.getIcon(png(40, 30), 20, 20, keepAspect, fixedWidth);

		assertEquals(width, icon.getIconWidth());
		assertEquals(height, icon.getIconHeight());
	}

	@Test
	void anIconOfAboutTheRightSizeIsNotScaled() throws Exception {
		ImageIcon icon = new ImageIcon(new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB));

		assertSame(icon, ImageLoader.resizeImageIcon(icon, 100, 100, true));
		assertSame(icon, ImageLoader.resizeImageIcon(icon, 99, -1, false), "a change of 1% is no change");
	}

	@Test
	void whatIsNoImageGivesNoIcon() {
		assertNull(ImageLoader.getIcon(null, -1, -1, true));
		assertNull(ImageLoader.getIcon(new byte[0], -1, -1, true));
		assertNull(ImageLoader.getIcon("not an image".getBytes(), -1, -1, true));
	}

	@Test
	void aLargeImageIsReadThroughImageIo() throws Exception {
		// a noisy image compresses badly, so the file gets bigger than the 150000 bytes
		// from where image io is used
		BufferedImage noise = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
		java.util.Random random = new java.util.Random(1);
		for (int x = 0; x < 400; x++) {
			for (int y = 0; y < 400; y++) {
				noise.setRGB(x, y, random.nextInt());
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(noise, "png", out);
		assertTrue(out.size() > 150000, "large enough: " + out.size());

		ImageIcon icon = ImageLoader.getIcon(out.toByteArray(), 100, 100, true);

		assertEquals(100, icon.getIconWidth());
		assertEquals(100, icon.getIconHeight());
	}

	@Test
	void aBufferedImageIsSubsampledWhileReading() throws Exception {
		byte[] data = png(40, 30);

		BufferedImage same = ImageLoader.getBufferedImage(data, -1, -1, true);
		BufferedImage half = ImageLoader.getBufferedImage(data, 20, 15, true);
		BufferedImage stretched = ImageLoader.getBufferedImage(data, 20, 30, false);

		assertEquals(new Dimension(40, 30), new Dimension(same.getWidth(), same.getHeight()));
		assertEquals(new Dimension(20, 15), new Dimension(half.getWidth(), half.getHeight()));
		assertEquals(new Dimension(20, 30), new Dimension(stretched.getWidth(), stretched.getHeight()),
				"each side on its own");
		assertNull(ImageLoader.getBufferedImage("not an image".getBytes(), -1, -1, true));
	}

	@Test
	void aResizedImageKeepsItsFormatExceptGifWhichBecomesPng() throws Exception {
		byte[] jpeg = ImageLoader.resize(image("jpg", 40, 30, BufferedImage.TYPE_INT_RGB), 20, 20);
		byte[] gif = ImageLoader.resize(image("gif", 40, 30, BufferedImage.TYPE_INT_RGB), 20, 20, false);
		byte[] png = ImageLoader.resize(png(40, 30), 20, 20, true, Boolean.FALSE);

		assertEquals("image/jpeg", MimeTypes.getContentType(jpeg));
		assertEquals(new Dimension(20, 15), sizeOf(jpeg));
		assertEquals("image/png", MimeTypes.getContentType(gif));
		assertEquals(new Dimension(20, 20), sizeOf(gif));
		assertEquals(new Dimension(26, 20), sizeOf(png));
		assertNull(ImageLoader.resize("not an image".getBytes(), 20, 20), "nothing to resize");
	}

	@Test
	void anImageIsWrittenAsPngWhenItsTypeCannotBeWritten() throws Exception {
		BufferedImage image = new BufferedImage(5, 4, BufferedImage.TYPE_INT_RGB);

		assertEquals("image/png", MimeTypes.getContentType(ImageLoader.getByteArray("image/png", image)));
		assertEquals("image/png", MimeTypes.getContentType(ImageLoader.getByteArray("image/x-unknown", image)));
		assertNotNull(ImageLoader.getByteArray("image/bmp", image));
		assertEquals(new Dimension(5, 4), sizeOf(ImageLoader.getByteArray("image/bmp", image)));
	}

	@Test
	void onlyAnImageWithAnAlphaChannelHasAlpha() {
		Image transparent = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
		Image opaque = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
		Image scaled = transparent.getScaledInstance(1, 1, Image.SCALE_FAST);

		assertTrue(ImageLoader.imageHasAlpha(transparent, 0));
		assertFalse(ImageLoader.imageHasAlpha(opaque, 0));
		assertTrue(ImageLoader.imageHasAlpha(scaled, 1000), "an image that is not buffered is grabbed");
	}
}
