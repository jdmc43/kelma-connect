package tech.kelma.connect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import tech.kelma.plugin.KelmaDeck;

/**
 * API v1's media and packages. Kelma keeps media in its collection, synced by KelmaSync: a name already used by a
 * different file gets a new name, and a file can be deleted (or replaced) only before it has synced. Paths are on
 * this computer; a relative one is relative to the home folder.
 */
final class V1Media {
    static final int MAX_MEDIA = MediaSources.MAX_BYTES;
    private static final Pattern FILENAME = Pattern.compile("^[^/\\\\\u0000]+$");

    private final V1Context context;

    V1Media(V1Context context) {
        this.context = context;
    }

    void registerInto(V1Api api) {
        api.operation("media.store", this::store).takes("filename!", "source!", "collision", "skipIfHash");
        api.read("media.get", params -> {
            String name = filename(params.text("filename"));
            byte[] bytes = context.collection.readMedia(name);
            if (bytes == null) {
                throw V1Error.notFound("No media file named " + name + ".");
            }
            return V1Records.object("filename", name, "data", Base64.getEncoder().encodeToString(bytes));
        }).takes("filename!");
        api.read("media.list", params -> {
            Pattern glob = glob(params.has("pattern") ? filename(params.text("pattern")) : "*");
            return context.collection.mediaNames().stream().filter(name -> glob.matcher(name).matches()).sorted()
                    .toList();
        }).takes("pattern");
        api.write("media.delete", params -> {
            String name = filename(params.text("filename"));
            if (!context.collection.mediaNames().contains(name)) {
                throw V1Error.notFound("No media file named " + name + ".");
            }
            context.collection.deleteMedia(name);
            return V1Context.ack(true);
        }).takes("filename!");
        api.operation("packages.import", this::importPackage).takes("path!");
        api.operation("packages.export", this::exportPackage).takes("deck!", "path!", "includeScheduling");
    }

    /** A basename: no folders, and not "." or "..". */
    static String filename(String name) {
        if (!FILENAME.matcher(name).matches() || name.equals(".") || name.equals("..")) {
            throw V1Params.missing("filename", "a file name without folders");
        }
        return name;
    }

    /** A glob ({@code *}, {@code ?}, {@code [abc]}) as a pattern. */
    static Pattern glob(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            int close = c == '[' ? glob.indexOf(']', i + 2) : -1;
            if (c == '*') {
                regex.append(".*");
            } else if (c == '?') {
                regex.append('.');
            } else if (close > 0) {
                String set = glob.substring(i + 1, close).replace("\\", "\\\\");
                regex.append('[').append(set.startsWith("!") ? "^" + set.substring(1) : set).append(']');
                i = close;
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    private Supplier<Object> store(V1Params params) {
        String name = filename(params.text("filename"));
        V1Params source = V1Params.nested(params.raw("source"), "source", "data", "path", "url");
        if (source.asMap().size() != 1) {
            throw V1Params.missing("source", "one of data, path or url");
        }
        String collision = params.has("collision") ? params.text("collision") : "rename";
        if (!List.of("rename", "replace", "error").contains(collision)) {
            throw V1Params.missing("collision", "\"rename\", \"replace\" or \"error\"");
        }
        String[] skip = params.has("skipIfHash") ? skip(params.raw("skipIfHash")) : null;
        byte[] data = source.has("data") ? base64(source.optionalText("data")) : null;
        String url = source.has("url") ? source.text("url") : null;
        if (url != null && !url.matches("^https?://.*")) {
            throw V1Params.missing("source/url", "an http or https address");
        }
        String path = source.has("path") ? source.text("path") : null;
        return () -> {
            byte[] bytes = data != null ? data : url != null ? download(url) : read(MediaSources.localPath(path));
            if (bytes.length > MAX_MEDIA) {
                throw V1Error.io("The file is larger than 64 MiB.");
            }
            String sha256 = MediaSources.digest("SHA-256", bytes);
            Map<String, Object> result = new LinkedHashMap<>();
            if (skip != null && MediaSources.digest(skip[0], bytes).equalsIgnoreCase(skip[1])) {
                result.put("filename", null);
                result.put("status", "skipped");
                result.put("sha256", sha256);
                return result;
            }
            result.put("filename", save(name, bytes, collision));
            result.put("status", "stored");
            result.put("sha256", sha256);
            return result;
        };
    }

    /** Saves the file; when [name] holds a different file, as [collision] says. */
    private String save(String name, byte[] bytes, String collision) {
        byte[] existing = context.collection.mediaNames().contains(name) ? context.collection.readMedia(name) : null;
        if (existing != null && !java.util.Arrays.equals(existing, bytes)) {
            if (collision.equals("error")) {
                throw V1Error.conflict("There is a different media file named " + name + ".");
            }
            if (collision.equals("replace")) {
                try {
                    context.collection.deleteMedia(name);
                } catch (tech.kelma.plugin.KelmaPluginException synced) {
                    throw V1Error.conflict("Kelma keeps a media file once it has synced, so " + name
                            + " can't be replaced; store it under another name.");
                }
            }
        }
        return context.collection.storeMedia(name, bytes);
    }

    private static String[] skip(Object value) {
        V1Params skip = V1Params.nested(value, "skipIfHash", "algorithm", "digest");
        String algorithm = skip.text("algorithm");
        if (!algorithm.equals("md5") && !algorithm.equals("sha256")) {
            throw V1Params.missing("skipIfHash/algorithm", "\"md5\" or \"sha256\"");
        }
        return new String[] {algorithm.equals("md5") ? "MD5" : "SHA-256", skip.text("digest")};
    }

    /** Strict base64: the standard alphabet with padding, nothing else. */
    private static byte[] base64(String data) {
        try {
            if (data == null) {
                throw new IllegalArgumentException();
            }
            return Base64.getDecoder().decode(data);
        } catch (IllegalArgumentException e) {
            throw V1Params.missing("source/data", "base64");
        }
    }

    private static byte[] download(String url) {
        try {
            return MediaSources.download(url);
        } catch (ActionError failed) {
            throw V1Error.io(failed.getMessage());
        }
    }

    static byte[] read(Path path) {
        try {
            if (Files.size(path) > MAX_MEDIA * 64L) {
                throw V1Error.io("The file is too large: " + path + ".");
            }
            return Files.readAllBytes(path);
        } catch (NoSuchFileException missing) {
            throw V1Error.notFound("There's no file at " + path + ".");
        } catch (IOException failed) {
            throw V1Error.io("Can't read " + path + ": " + failed.getMessage());
        }
    }

    private Supplier<Object> importPackage(V1Params params) {
        Path path = MediaSources.localPath(params.text("path"));
        return () -> {
            if (!Files.isRegularFile(path)) {
                throw V1Error.notFound("There's no file at " + path + ".");
            }
            context.collection.importFile(path.getFileName().toString(), read(path));
            return Map.of("completed", true);
        };
    }

    private Supplier<Object> exportPackage(V1Params params) {
        KelmaDeck deck = context.deck(params.reference("deck"));
        Path path = MediaSources.localPath(params.text("path"));
        boolean scheduling = params.bool("includeScheduling", false);
        return () -> {
            byte[] apkg = context.collection.exportPackage(deck.getName(), scheduling, true);
            try {
                if (path.getParent() != null) {
                    Files.createDirectories(path.getParent());
                }
                Files.write(path, apkg);
            } catch (IOException failed) {
                throw V1Error.io("Can't write " + path + ": " + failed.getMessage());
            }
            return Map.of("path", path.toString());
        };
    }
}
