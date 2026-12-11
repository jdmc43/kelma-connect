package tech.kelma.connect;

/** A failed action: its message is the reply's {@code error}, as Anki-Connect words it. */
final class ActionError extends RuntimeException {
    private static final long serialVersionUID = 1L;

    ActionError(String message) {
        super(message, null, false, false);
    }
}
