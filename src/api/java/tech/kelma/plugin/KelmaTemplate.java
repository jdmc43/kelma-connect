package tech.kelma.plugin;

import java.util.Objects;

/**
 * A card template: its front and back HTML. A Kotlin data class in Kelma Review; this compile-only copy has its
 * JVM shape.
 */
public final class KelmaTemplate {
    private final String name;
    private final String front;
    private final String back;

    public KelmaTemplate(String name, String front, String back) {
        this.name = name;
        this.front = front;
        this.back = back;
    }

    public String getName() {
        return name;
    }

    public String getFront() {
        return front;
    }

    public String getBack() {
        return back;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaTemplate other && Objects.equals(name, other.name)
                && Objects.equals(front, other.front) && Objects.equals(back, other.back);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, front, back);
    }

    @Override
    public String toString() {
        return "KelmaTemplate(" + "name=" + name + ", " + "front=" + front + ", " + "back=" + back + ")";
    }
}
