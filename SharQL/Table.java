package SharQL;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** A named schema and its rows. Newly created tables are empty. */
public final class Table {
    private final String name;
    private final Schema schema;
    private final List<Row> rows = new ArrayList<>();

    public Table(String name, Schema schema) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("Empty table name");
        this.name = name;
        this.schema = Objects.requireNonNull(schema, "Schema must not be null");
    }
    public String getName() { return name; }
    public Schema getSchema() { return schema; }
    public List<Row> getRows() { return Collections.unmodifiableList(rows); }

    /** Stores a typed row only after validating its complete schema. */
    public void addRow(Row row) {
        schema.validate(row);
        rows.add(row);
    }
    public Row addRow(InterpreterDataType... values) {
        Row row = new Row(values);
        addRow(row);
        return row;
    }
    /** Removes the exact row object; existing references remain the same objects. */
    public boolean removeRow(Row row) { return rows.remove(row); }

    public String schemaToString() {
        StringBuilder result = new StringBuilder("Table ").append(name).append("\n");
        for (SchemaDataItem column : schema.getColumns())
            result.append("    [").append(column.getPosition()).append("] ").append(column).append("\n");
        return result.toString();
    }

    @Override public String toString() {
        StringBuilder result = new StringBuilder("Table ").append(name).append("\n");
        for (SchemaDataItem column : schema.getColumns())
            result.append("    ").append(column).append("\n");
        result.append("Rows: ").append(rows.size());
        for (Row row : rows) result.append("\n    ").append(row);
        return result.toString();
    }
}
