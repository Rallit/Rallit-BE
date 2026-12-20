package com.rallit.domain.match.service;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import com.rallit.domain.image.service.ImageNormalizer;
import com.rallit.domain.match.client.ReservationExtractor;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.ReservationScanProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
class ReservationScanImages {

	private static final int PATCH = 28;
	private static final int OVERLAP_DIVISOR = 10;
	private static final double SHRINK = 0.9;

	private final int maxLongEdge;
	private final int maxImageTokens;
	private final int maxImages;
	private final Semaphore slicingSlots = new Semaphore(1);

	ReservationScanImages(ReservationScanProperties properties) {
		this.maxLongEdge = properties.maxLongEdge();
		this.maxImageTokens = properties.maxImageTokens();
		this.maxImages = properties.maxImages();
	}

	List<ReservationExtractor.Image> slice(ImageNormalizer.NormalizedImage image) {
		String mediaType = ".png".equals(image.extension()) ? MediaType.IMAGE_PNG_VALUE : MediaType.IMAGE_JPEG_VALUE;
		try {
			var size = dimensions(image.contents());
			var layout = layout(size[0], size[1]);
			if (layout.scale() == 1.0 && layout.count() == 1) {
				return List.of(new ReservationExtractor.Image(image.contents(), mediaType));
			}
			if (!slicingSlots.tryAcquire()) {
				throw new GeneralException(ErrorStatus._SERVICE_UNAVAILABLE);
			}
			try {
				return slices(ImageIO.read(new ByteArrayInputStream(image.contents())), layout);
			} finally {
				slicingSlots.release();
			}
		} catch (IOException failure) {
			throw new GeneralException(ErrorStatus._SERVICE_UNAVAILABLE, failure);
		}
	}

	Layout layout(int width, int height) {
		double scale = Math.min(1.0, (double) maxLongEdge / width);
		while (true) {
			int scaledWidth = Math.max(1, (int) (width * scale));
			int scaledHeight = Math.max(1, (int) (height * scale));
			int sliceHeight = Math.max(PATCH,
					Math.min(maxLongEdge, maxImageTokens / Math.ceilDiv(scaledWidth, PATCH) * PATCH));
			int step = sliceHeight - sliceHeight / OVERLAP_DIVISOR;
			int count = scaledHeight <= sliceHeight ? 1 : 1 + Math.ceilDiv(scaledHeight - sliceHeight, step);
			if (count <= maxImages) {
				return new Layout(scale, scaledWidth, scaledHeight, Math.min(sliceHeight, scaledHeight), step, count);
			}
			scale *= SHRINK;
		}
	}

	private List<ReservationExtractor.Image> slices(BufferedImage source, Layout layout) throws IOException {
		var slices = new ArrayList<ReservationExtractor.Image>();
		for (int index = 0; index < layout.count(); index++) {
			int top = Math.min(index * layout.step(), layout.height() - layout.sliceHeight());
			var slice = new BufferedImage(layout.width(), layout.sliceHeight(), BufferedImage.TYPE_INT_RGB);
			var graphics = slice.createGraphics();
			try {
				graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				graphics.drawImage(source, 0, 0, layout.width(), layout.sliceHeight(), 0, (int) (top / layout.scale()),
						source.getWidth(), (int) Math.min(source.getHeight(), (top + layout.sliceHeight()) / layout.scale()),
						Color.WHITE, null);
			} finally {
				graphics.dispose();
			}
			var output = new ByteArrayOutputStream();
			if (!ImageIO.write(slice, "png", output)) {
				throw new IOException("No PNG image writer");
			}
			slices.add(new ReservationExtractor.Image(output.toByteArray(), MediaType.IMAGE_PNG_VALUE));
		}
		return slices;
	}

	private static int[] dimensions(byte[] contents) throws IOException {
		try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(contents))) {
			var readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw new IOException("No image reader for a normalized image");
			}
			var reader = readers.next();
			try {
				reader.setInput(input, true, true);
				return new int[] {reader.getWidth(0), reader.getHeight(0)};
			} finally {
				reader.dispose();
			}
		}
	}

	record Layout(double scale, int width, int height, int sliceHeight, int step, int count) {
	}
}
