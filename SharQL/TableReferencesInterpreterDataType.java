package SharQL;

import java.util.Arrays;
import java.util.Objects;

/** Array of row references used by a list<TableName> column; may be empty. */
public final class TableReferencesInterpreterDataType extends InterpreterDataType {
    private final TableReferenceInterpreterDataType[] values;
    public TableReferencesInterpreterDataType(TableReferenceInterpreterDataType... values) {
        this.values = Objects.requireNonNull(values, "References must not be null").clone();
        for (TableReferenceInterpreterDataType value : this.values)
            Objects.requireNonNull(value, "Reference must not be null");
    }
    public int size() { return values.length; }
    public TableReferenceInterpreterDataType get(int index) { return values[index]; }
    public TableReferenceInterpreterDataType[] getValues() { return values.clone(); }
    @Override public String toString() { return Arrays.toString(values); }
}
