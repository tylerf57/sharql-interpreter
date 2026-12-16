package SharQL;

import SharQL.AST.field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Ordered columns with average O(1) name and worst-case O(1) positional lookup. */
public final class Schema {
    private final List<SchemaDataItem> columns;
    private final Map<String, SchemaDataItem> byName;

    public Schema(List<field> fields) {
        Objects.requireNonNull(fields, "Fields must not be null");
        if (fields.isEmpty()) throw new IllegalArgumentException("A table needs at least one column");
        List<SchemaDataItem> ordered = new ArrayList<>(fields.size());
        Map<String, SchemaDataItem> named = new HashMap<>();
        for (field column : fields) {
            SchemaDataItem item = new SchemaDataItem(column, ordered.size());
            if (named.putIfAbsent(item.getName(), item) != null)
                throw new IllegalArgumentException("Duplicate column: " + item.getName());
            ordered.add(item);
        }
        columns = Collections.unmodifiableList(ordered);
        byName = Collections.unmodifiableMap(named);
    }

    public int size() { return columns.size(); }
    /** Zero-based column lookup. Invalid positions throw IndexOutOfBoundsException. */
    public SchemaDataItem get(int position) { return columns.get(position); }
    /** Names are case-sensitive. Returns null when no column has this name. */
    public SchemaDataItem get(String name) { return byName.get(name); }
    /** Average O(1) mapping from a column name to its zero-based row position. */
    public int getColumnIndex(String name) {
        SchemaDataItem column = byName.get(name);
        if (column == null) throw new IllegalArgumentException("Unknown column: " + name);
        return column.getPosition();
    }

    /** Validate all cells before a row is committed to its table. */
    public void validate(Row row) {
        Objects.requireNonNull(row, "Row must not be null");
        if (row.size() != size()) throw new IllegalArgumentException("Wrong number of row values");
        for (int i = 0; i < size(); i++) {
            if (!columns.get(i).accepts(row.get(i)))
                throw new IllegalArgumentException("Invalid value for column " + columns.get(i).getName());
        }
    }

    public List<SchemaDataItem> getColumns() { return columns; }
    @Override public String toString() { return columns.toString(); }
}
