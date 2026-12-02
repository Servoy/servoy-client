package com.servoy.j2db.server.headlessclient.plainjunit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.server.headlessclient.dataui.MediaResource;
import com.servoy.j2db.server.headlessclient.dataui.WebBaseLabel;

/**
 * Tests the jpeg thumbnail creation of {@link WebBaseLabel}, that now uses ImageIO instead of the removed JpegEncoder.
 */
class WebBaseLabelThumbnailTest
{
	private static byte[] png(int width, int height, int argb) throws IOException
	{
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < width; x++)
		{
			for (int y = 0; y < height; y++)
			{
				image.setRGB(x, y, argb);
			}
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		ImageIO.write(image, "png", baos);
		return baos.toByteArray();
	}

	private static byte[] thumbnail(byte[] pngData, int width, int height)
	{
		return WebBaseLabel.getThumbnailJPGImage(width, height, new MediaResource(pngData, 0), null, null, false, null);
	}

	@Test
	@DisplayName("thumbnail of a png is a valid jpeg with the requested size")
	void thumbnailIsJpegWithRequestedSize() throws IOException
	{
		byte[] jpeg = thumbnail(png(40, 40, 0xFFFF0000), 20, 10);

		assertNotNull(jpeg);
		assertTrue(jpeg.length > 2);
		assertEquals((byte)0xFF, jpeg[0]);
		assertEquals((byte)0xD8, jpeg[1]);

		BufferedImage result = ImageIO.read(new ByteArrayInputStream(jpeg));
		assertNotNull(result);
		assertEquals(20, result.getWidth());
		assertEquals(10, result.getHeight());
	}

	@Test
	@DisplayName("transparent pixels are written on a white background")
	void transparentPixelsBecomeWhite() throws IOException
	{
		// fully transparent black
		byte[] jpeg = thumbnail(png(30, 30, 0x00000000), 30, 30);

		assertNotNull(jpeg);
		BufferedImage result = ImageIO.read(new ByteArrayInputStream(jpeg));
		Color c = new Color(result.getRGB(15, 15));
		assertTrue(c.getRed() > 240 && c.getGreen() > 240 && c.getBlue() > 240, "expected white but was " + c);
	}

	@Test
	@DisplayName("opaque colors are kept")
	void opaqueColorKept() throws IOException
	{
		byte[] jpeg = thumbnail(png(30, 30, 0xFFFF0000), 30, 30);

		BufferedImage result = ImageIO.read(new ByteArrayInputStream(jpeg));
		Color c = new Color(result.getRGB(15, 15));
		assertTrue(c.getRed() > 200 && c.getGreen() < 60 && c.getBlue() < 60, "expected red but was " + c);
	}

	@Test
	@DisplayName("no image source gives null")
	void noSourceGivesNull()
	{
		assertNull(WebBaseLabel.getThumbnailJPGImage(10, 10, null, null, null, false, null));
	}
}
