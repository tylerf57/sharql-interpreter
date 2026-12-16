package SharQL;

import java.util.Objects;

/** String value; enum columns use strings checked against their schema's choices. */
public final class StringInterpreterDataType extends InterpreterDataType {
    private final String value;
    public StringInterpreterDataType(String value) {
        this.value = Objects.requireNonNull(value, "String value must not be null");
    }
    public String getValue() { return value; }
    @Override public String toString() { return value; }
}
