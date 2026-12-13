package tech.kelma.connect;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * A media file's bytes, from where an Anki-Connect request says: base64 {@code data}, a {@code path}, or a
 * {@code url}.
 */
final class MediaSources {
    /** The largest file accepted: 64 MiB, as the legacy API allows. */
    static final int MAX_BYTES = 64 << 20;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private MediaSources() {
    }

    /** The bytes the first non-empty source gives, in the order data, path, url. */
    static byte[] read(Map<?, ?> media) {
        if (media.get("data") instanceof String data && !data.isBlank()) {
            try {
                return Base64.getMimeDecoder().decode(data.replaceAll("\\s", ""));
            } catch (IllegalArgumentException e) {
                throw new ActionError("data is not valid base64");
            }
        }
        if (media.get("path") instanceof String path && !path.isBlank()) {
            try {
                Path file = Path.of(path);
                if (Files.size(file) > MAX_BYTES) {
                    throw new ActionError("the file is larger than 64 MiB: " + path);
                }
                return Files.readAllBytes(file);
            } catch (IOException e) {
                throw new ActionError("could not read " + path + ": " + e.getMessage());
            }
        }
        if (media.get("url") instanceof String url && !url.isBlank()) {
            return download(url);
        }
        throw new ActionError("You must provide a \"data\", \"path\", or \"url\" field.");
    }

    static byte[] download(String url) {
        try {
            HttpResponse<byte[]> response = HTTP.send(
                    HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 2) {
                throw new ActionError("could not download " + url + ": HTTP " + response.statusCode());
            }
            if (response.body().length > MAX_BYTES) {
                throw new ActionError("the file at " + url + " is larger than 64 MiB");
            }
            return response.body();
        } catch (IOException | IllegalArgumentException e) {
            throw new ActionError("could not download " + url + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ActionError("the download of " + url + " was interrupted");
        }
    }

    /** A path on this computer; a relative one is relative to the home folder. */
    static Path localPath(String text) {
        Path path = Path.of(text);
        return path.isAbsolute() ? path : Path.of(System.getProperty("user.home")).resolve(path);
    }

    /** The MD5 digest Anki-Connect's {@code skipHash} compares, in lower-case hex. */
    static String md5(byte[] bytes) {
        return digest("MD5", bytes);
    }

    /** A digest ("MD5", "SHA-256") in lower-case hex. */
    static String digest(String algorithm, byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java has no " + algorithm, e);
        }
    }
}
