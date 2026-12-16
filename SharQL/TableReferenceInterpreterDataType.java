package SharQL;

import java.util.Objects;

/** Reference to one existing row and its table, as selected by a future findOne. */
public final class TableReferenceInterpreterDataType extends InterpreterDataType {
    private final Table table;
    private final Row row;
    public TableReferenceInterpreterDataType(Table table, Row row) {
        this.table = Objects.requireNonNull(table, "Referenced table must not be null");
        this.row = Objects.requireNonNull(row, "Referenced row must not be null");
        if (!table.getRows().contains(row))
            throw new IllegalArgumentException("Referenced row must belong to table " + table.getName());
    }
    public Table getTable() { return table; }
    public Row getRow() { return row; }
    // Do not print the referenced row recursively: cyclic references may exist later.
    @Override public String toString() { return "reference<" + table.getName() + ">"; }
}
