package SharQL;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Hash lookup by table name, retaining creation order for reproducible output. */
public final class Database {
    private final Map<String, Table> tables = new LinkedHashMap<>();

    public void addTable(Table table) {
        Objects.requireNonNull(table, "Table must not be null");
        if (tables.putIfAbsent(table.getName(), table) != null)
            throw new IllegalArgumentException("Table already exists: " + table.getName());
    }
    /** Average O(1). Names are case-sensitive; absent tables return null. */
    public Table getTable(String name) { return tables.get(name); }
    public Map<String, Table> getTables() { return Collections.unmodifiableMap(tables); }

    @Override public String toString() {
        StringBuilder result = new StringBuilder();
        for (Table table : tables.values()) {
            if (result.length() > 0) result.append("\n\n");
            result.append(table);
        }
        return result.toString();
    }
}
