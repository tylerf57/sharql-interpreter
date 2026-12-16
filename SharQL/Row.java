package SharQL;

import java.util.Arrays;
import java.util.Objects;

/** A row is an array of IDTs in schema order. Its cells cannot be replaced. */
public final class Row {
    private final InterpreterDataType[] values;
    public Row(InterpreterDataType... values) {
        this.values = Objects.requireNonNull(values, "Values must not be null").clone();
        for (InterpreterDataType value : this.values)
            Objects.requireNonNull(value, "Row value must not be null");
    }
    public InterpreterDataType get(int position) { return values[position]; }
    public int size() { return values.length; }
    public InterpreterDataType[] getValues() { return values.clone(); }
    @Override public String toString() { return Arrays.toString(values); }
}
