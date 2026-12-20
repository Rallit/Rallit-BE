package com.rallit.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import javax.imageio.ImageIO;

import com.rallit.domain.image.service.ImageNormalizer;
import com.rallit.domain.match.client.ReservationExtractor;
import com.rallit.global.config.ReservationScanProperties;
import org.junit.jupiter.api.Test;

class ReservationScanImagesTest {

	private static final int MAX_LONG_EDGE = 2576;
	private static final int MAX_IMAGE_TOKENS = 4784;

	@Test
	void sendsAPhoneScreenshotThatFitsTheLimitsUnchanged() throws IOException {
		var images = images(4);
		byte[] screenshot = png(1170, 2532);

		var slices = images.slice(new ImageNormalizer.NormalizedImage(".png", screenshot));

		assertThat(slices).singleElement().satisfies(slice -> {
			assertThat(slice.contents()).isSameAs(screenshot);
			assertThat(slice.mediaType()).isEqualTo("image/png");
		});
		assertThat(images.slice(new ImageNormalizer.NormalizedImage(".jpg", screenshot)).getFirst().mediaType())
				.isEqualTo("image/jpeg");
	}

	@Test
	void splitsATallCaptureIntoOverlappingSlicesWithinTheVisualTokenLimit() throws IOException {
		var slices = images(4).slice(new ImageNormalizer.NormalizedImage(".png", png(1170, 4000)));

		assertThat(slices).hasSize(2);
		for (var slice : slices) {
			var decoded = decode(slice);
			assertThat(decoded.getWidth()).isEqualTo(1170);
			assertThat(Math.max(decoded.getWidth(), decoded.getHeight())).isLessThanOrEqualTo(MAX_LONG_EDGE);
			assertThat(visualTokens(decoded)).isLessThanOrEqualTo(MAX_IMAGE_TOKENS);
			assertThat(slice.mediaType()).isEqualTo("image/png");
		}
		var top = decode(slices.getFirst());
		var bottom = decode(slices.getLast());
		assertThat(new Color(top.getRGB(0, 0))).isEqualTo(Color.RED);
		assertThat(new Color(bottom.getRGB(0, bottom.getHeight() - 1))).isEqualTo(Color.BLUE);
		assertThat(top.getHeight() + bottom.getHeight()).isGreaterThan(4000);
	}

	@Test
	void shrinksTheCaptureWhenItNeedsMoreSlicesThanAllowed() throws IOException {
		var images = images(1);
		var layout = images.layout(1170, 4000);

		assertThat(layout.count()).isEqualTo(1);
		assertThat(layout.scale()).isLessThan(1.0);
		assertThat(Math.ceilDiv(layout.width(), 28) * Math.ceilDiv(layout.height(), 28))
				.isLessThanOrEqualTo(MAX_IMAGE_TOKENS);

		var slice = decode(images.slice(new ImageNormalizer.NormalizedImage(".png", png(1170, 4000))).getFirst());
		assertThat(slice.getWidth()).isEqualTo(layout.width());
		assertThat(slice.getHeight()).isEqualTo(layout.height());
	}

	@Test
	void fitsTheTallestAcceptedCaptureIntoTheSliceLimit() {
		var layout = images(4).layout(1080, 11574);

		assertThat(layout.count()).isLessThanOrEqualTo(4);
		assertThat(layout.width()).isGreaterThanOrEqualTo(800);
		assertThat(Math.ceilDiv(layout.width(), 28) * Math.ceilDiv(layout.sliceHeight(), 28))
				.isLessThanOrEqualTo(MAX_IMAGE_TOKENS);
	}

	@Test
	void narrowsAWideCaptureToTheLongEdgeLimit() {
		var layout = images(4).layout(3000, 1000);

		assertThat(layout.width()).isLessThanOrEqualTo(MAX_LONG_EDGE);
		assertThat(Math.ceilDiv(layout.width(), 28) * Math.ceilDiv(layout.sliceHeight(), 28))
				.isLessThanOrEqualTo(MAX_IMAGE_TOKENS);
	}

	private static ReservationScanImages images(int maxImages) {
		return new ReservationScanImages(new ReservationScanProperties(true, "test", URI.create("https://example.test"),
				"claude-haiku-5-5", "low", 4096, Duration.ofSeconds(15), 0, 5, MAX_LONG_EDGE, MAX_IMAGE_TOKENS, maxImages,
				new BigDecimal("0.10"), new BigDecimal("0.50")));
	}

	private static int visualTokens(BufferedImage image) {
		return Math.ceilDiv(image.getWidth(), 28) * Math.ceilDiv(image.getHeight(), 28);
	}

	private static BufferedImage decode(ReservationExtractor.Image slice) throws IOException {
		return ImageIO.read(new ByteArrayInputStream(slice.contents()));
	}

	private static byte[] png(int width, int height) throws IOException {
		var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		var graphics = image.createGraphics();
		graphics.setColor(Color.WHITE);
		graphics.fillRect(0, 0, width, height);
		graphics.setColor(Color.RED);
		graphics.fillRect(0, 0, width, 100);
		graphics.setColor(Color.BLUE);
		graphics.fillRect(0, height - 100, width, 100);
		graphics.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}
}
