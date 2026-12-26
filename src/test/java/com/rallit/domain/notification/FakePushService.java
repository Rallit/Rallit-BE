package com.rallit.domain.notification;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.interaso.webpush.VapidKeys;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.domain.user.entity.User;
import com.sun.net.httpserver.HttpServer;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class FakePushService implements AutoCloseable {

	private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();

	private final HttpServer server;
	private final ExecutorService executor = Executors.newCachedThreadPool();
	private final KeyPair browserKeys = keyPair();
	private final byte[] auth = new byte[16];
	private final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
	private final Map<String, Reply> replies = new ConcurrentHashMap<>();

	public FakePushService() {
		new SecureRandom().nextBytes(auth);
		try {
			server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		server.setExecutor(executor);
		server.createContext("/", exchange -> {
			String path = exchange.getRequestURI().getPath();
			byte[] body = exchange.getRequestBody().readAllBytes();
			var reply = replies.getOrDefault(path, new Reply(List.of(201), 0));
			int status = reply.next();
			requests.add(new Request(path, Map.copyOf(exchange.getRequestHeaders()), body, decrypt(body)));
			reply.pause();
			if (status == 302) {
				exchange.getResponseHeaders().add("Location", origin() + "/redirected");
			}
			exchange.sendResponseHeaders(status, -1);
			exchange.close();
		});
		server.start();
	}

	public static VapidKeyPair vapidKeys() {
		var keys = VapidKeys.generate();
		return new VapidKeyPair(BASE64.encodeToString(keys.getApplicationServerKey()),
				BASE64.encodeToString(unsigned(keys.getPrivateKey().getS())));
	}

	public PushSubscription subscription(User user, String path) {
		return new PushSubscription(user, origin() + path, p256dh(), auth());
	}

	public String p256dh() {
		return BASE64.encodeToString(uncompressed((ECPublicKey) browserKeys.getPublic()));
	}

	public String auth() {
		return BASE64.encodeToString(auth);
	}

	public void reply(String path, Integer... statuses) {
		replies.put(path, new Reply(List.of(statuses), 0));
	}

	public void replySlowly(String path, long millis) {
		replies.put(path, new Reply(List.of(201), millis));
	}

	public Request take() throws InterruptedException {
		return requests.poll(10, TimeUnit.SECONDS);
	}

	public Request takeWithin(long millis) throws InterruptedException {
		return requests.poll(millis, TimeUnit.MILLISECONDS);
	}

	public String origin() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@Override
	public void close() {
		server.stop(0);
		executor.shutdownNow();
	}

	private String decrypt(byte[] message) {
		try {
			var buffer = ByteBuffer.wrap(message);
			byte[] salt = read(buffer, 16);
			buffer.getInt();
			byte[] senderKey = read(buffer, Byte.toUnsignedInt(buffer.get()));
			byte[] encrypted = read(buffer, buffer.remaining());
			var agreement = KeyAgreement.getInstance("ECDH");
			agreement.init(browserKeys.getPrivate());
			agreement.doPhase(publicKey(senderKey), true);
			byte[] info = join("WebPush: info\0".getBytes(StandardCharsets.UTF_8),
					uncompressed((ECPublicKey) browserKeys.getPublic()), senderKey);
			byte[] secret = hkdf(agreement.generateSecret(), auth, info, 32);
			byte[] key = hkdf(secret, salt, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.UTF_8), 16);
			byte[] nonce = hkdf(secret, salt, "Content-Encoding: nonce\0".getBytes(StandardCharsets.UTF_8), 12);
			var cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
			byte[] padded = cipher.doFinal(encrypted);
			return new String(padded, 0, padded.length - 1, StandardCharsets.UTF_8);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] hkdf(byte[] input, byte[] salt, byte[] info, int length) throws GeneralSecurityException {
		return Arrays.copyOf(hmac(hmac(salt, input), join(info, new byte[] {1})), length);
	}

	private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
		var mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(key, "HmacSHA256"));
		return mac.doFinal(data);
	}

	public static ECPublicKey publicKey(byte[] uncompressed) throws GeneralSecurityException {
		var parameters = AlgorithmParameters.getInstance("EC");
		parameters.init(new ECGenParameterSpec("secp256r1"));
		var point = new ECPoint(new BigInteger(1, Arrays.copyOfRange(uncompressed, 1, 33)),
				new BigInteger(1, Arrays.copyOfRange(uncompressed, 33, 65)));
		return (ECPublicKey) KeyFactory.getInstance("EC")
				.generatePublic(new ECPublicKeySpec(point, parameters.getParameterSpec(ECParameterSpec.class)));
	}

	private static KeyPair keyPair() {
		try {
			var generator = KeyPairGenerator.getInstance("EC");
			generator.initialize(new ECGenParameterSpec("secp256r1"));
			return generator.generateKeyPair();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] uncompressed(ECPublicKey key) {
		return join(new byte[] {4}, unsigned(key.getW().getAffineX()), unsigned(key.getW().getAffineY()));
	}

	private static byte[] unsigned(BigInteger value) {
		byte[] bytes = value.toByteArray();
		byte[] result = new byte[32];
		int length = Math.min(bytes.length, 32);
		System.arraycopy(bytes, bytes.length - length, result, 32 - length, length);
		return result;
	}

	private static byte[] read(ByteBuffer buffer, int length) {
		byte[] bytes = new byte[length];
		buffer.get(bytes);
		return bytes;
	}

	private static byte[] join(byte[]... parts) {
		var buffer = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(part -> part.length).sum());
		Arrays.stream(parts).forEach(buffer::put);
		return buffer.array();
	}

	public record VapidKeyPair(String publicKey, String privateKey) {
	}

	public record Request(String path, Map<String, List<String>> headers, byte[] body, String payload) {
		public String header(String name) {
			return headers.get(name).getFirst();
		}
	}

	private static final class Reply {
		private final List<Integer> statuses;
		private final long delayMillis;
		private int count;

		private Reply(List<Integer> statuses, long delayMillis) {
			this.statuses = statuses;
			this.delayMillis = delayMillis;
		}

		private synchronized int next() {
			return statuses.get(Math.min(count++, statuses.size() - 1));
		}

		private void pause() {
			try {
				Thread.sleep(delayMillis);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}
}
