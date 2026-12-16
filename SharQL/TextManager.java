package SharQL;

import java.util.Objects;

/** Owns the source text and the position of the next unread character. */
public class TextManager {
    private final String text;
    private int position;

    public TextManager(String text) {
        this.text = Objects.requireNonNull(text, "text must not be null");
        this.position = 0;
    }

    public boolean isAtEnd() {
        return position >= text.length();
    }

    /** Whether a nonnegative lookahead is inside the source text. */
    public boolean hasCharacter(int offset) {
        return offset >= 0 && offset < text.length() - position;
    }

    /** Returns the current character without consuming it. */
    public char peekCharacter() {
        return peekCharacter(0);
    }

    /** Looks ahead by a nonnegative offset without moving the position. */
    public char peekCharacter(int offset) {
        if (offset < 0 || offset >= text.length() - position) {
            throw new IndexOutOfBoundsException("No character at lookahead " + offset);
        }
        return text.charAt(position + offset);
    }

    /** Consumes one character; an unsuccessful read leaves the position intact. */
    public char getCharacter() {
        char character = peekCharacter();
        position++;
        return character;
    }
}
