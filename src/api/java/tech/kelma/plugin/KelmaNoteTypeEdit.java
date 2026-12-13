package tech.kelma.plugin;

import java.util.Objects;

/**
 * One change to a note type, as its editor makes it. A Kotlin sealed class in Kelma Review; this compile-only copy
 * has its JVM shape.
 */
public abstract class KelmaNoteTypeEdit {
    KelmaNoteTypeEdit() {
    }

    public static final class Rename extends KelmaNoteTypeEdit {
        private final String name;

        public Rename(
                String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Rename other
                    && Objects.equals(name, other.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name);
        }

        @Override
        public String toString() {
            return "Rename("
                    + "name=" + name
                    + ")";
        }
    }

    public static final class SetCss extends KelmaNoteTypeEdit {
        private final String css;

        public SetCss(
                String css) {
            this.css = css;
        }

        public String getCss() {
            return css;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof SetCss other
                    && Objects.equals(css, other.css);
        }

        @Override
        public int hashCode() {
            return Objects.hash(css);
        }

        @Override
        public String toString() {
            return "SetCss("
                    + "css=" + css
                    + ")";
        }
    }

    public static final class SetTemplate extends KelmaNoteTypeEdit {
        private final int index;
        private final String name;
        private final String front;
        private final String back;

        public SetTemplate(
                int index,
                String name,
                String front,
                String back) {
            this.index = index;
            this.name = name;
            this.front = front;
            this.back = back;
        }

        public int getIndex() {
            return index;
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
            return o instanceof SetTemplate other
                    && index == other.index
                    && Objects.equals(name, other.name)
                    && Objects.equals(front, other.front)
                    && Objects.equals(back, other.back);
        }

        @Override
        public int hashCode() {
            return Objects.hash(index, name, front, back);
        }

        @Override
        public String toString() {
            return "SetTemplate("
                    + "index=" + index
                    + ", name=" + name
                    + ", front=" + front
                    + ", back=" + back
                    + ")";
        }
    }

    public static final class AddField extends KelmaNoteTypeEdit {
        private final String name;
        private final Integer position;

        public AddField(String name) {
            this(name, null);
        }

        public AddField(
                String name,
                Integer position) {
            this.name = name;
            this.position = position;
        }

        public String getName() {
            return name;
        }

        public Integer getPosition() {
            return position;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof AddField other
                    && Objects.equals(name, other.name)
                    && Objects.equals(position, other.position);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, position);
        }

        @Override
        public String toString() {
            return "AddField("
                    + "name=" + name
                    + ", position=" + position
                    + ")";
        }
    }

    public static final class RenameField extends KelmaNoteTypeEdit {
        private final String from;
        private final String to;

        public RenameField(
                String from,
                String to) {
            this.from = from;
            this.to = to;
        }

        public String getFrom() {
            return from;
        }

        public String getTo() {
            return to;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof RenameField other
                    && Objects.equals(from, other.from)
                    && Objects.equals(to, other.to);
        }

        @Override
        public int hashCode() {
            return Objects.hash(from, to);
        }

        @Override
        public String toString() {
            return "RenameField("
                    + "from=" + from
                    + ", to=" + to
                    + ")";
        }
    }

    public static final class MoveField extends KelmaNoteTypeEdit {
        private final String name;
        private final int position;

        public MoveField(
                String name,
                int position) {
            this.name = name;
            this.position = position;
        }

        public String getName() {
            return name;
        }

        public int getPosition() {
            return position;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof MoveField other
                    && Objects.equals(name, other.name)
                    && position == other.position;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, position);
        }

        @Override
        public String toString() {
            return "MoveField("
                    + "name=" + name
                    + ", position=" + position
                    + ")";
        }
    }

    public static final class DeleteField extends KelmaNoteTypeEdit {
        private final String name;

        public DeleteField(
                String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof DeleteField other
                    && Objects.equals(name, other.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name);
        }

        @Override
        public String toString() {
            return "DeleteField("
                    + "name=" + name
                    + ")";
        }
    }

    /** A new card template, last; its cards are made with it. Kelma Review 1.0.34 and later. */
    public static final class AddTemplate extends KelmaNoteTypeEdit {
        private final String name;
        private final String front;
        private final String back;

        public AddTemplate(String name, String front, String back) {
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
            return o instanceof AddTemplate other && Objects.equals(name, other.name)
                    && Objects.equals(front, other.front) && Objects.equals(back, other.back);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, front, back);
        }

        @Override
        public String toString() {
            return "AddTemplate(name=" + name + ", front=" + front + ", back=" + back + ")";
        }
    }

    /** Template [index] (from 0) removed, and its cards deleted. Kelma Review 1.0.34 and later. */
    public static final class DeleteTemplate extends KelmaNoteTypeEdit {
        private final int index;

        public DeleteTemplate(int index) {
            this.index = index;
        }

        public int getIndex() {
            return index;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof DeleteTemplate other && index == other.index;
        }

        @Override
        public int hashCode() {
            return Integer.hashCode(index);
        }

        @Override
        public String toString() {
            return "DeleteTemplate(index=" + index + ")";
        }
    }
}
