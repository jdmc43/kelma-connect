package tech.kelma.plugin;

/** A call into Kelma that failed: its kind, and why in words for the learner. */
public class KelmaPluginException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** How a call failed. */
    public enum Kind {
        NotFound,
        Invalid,
        NotAllowed,
        Unavailable,
    }

    private final Kind kind;

    public KelmaPluginException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public final Kind getKind() {
        return kind;
    }
}
