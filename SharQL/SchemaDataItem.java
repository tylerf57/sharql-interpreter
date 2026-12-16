package SharQL;

import SharQL.AST.field;
import SharQL.AST.type;
import java.util.List;
import java.util.Objects;

/** Immutable column description, detached from the mutable parser AST. */
public final class SchemaDataItem {
    public enum Kind { STRING, WHOLE_NUMBER, DECIMAL_NUMBER, ENUM, TABLE, LIST }

    private final String name;
    private final int position;
    private final Kind kind;
    private final List<String> enumValues;
    private final String tableName;

    public SchemaDataItem(field column, int position) {
        Objects.requireNonNull(column, "Column must not be null");
        if (column.name == null || column.name.isEmpty())
            throw new IllegalArgumentException("Column name must not be empty");
        if (position < 0) throw new IllegalArgumentException("Negative column position");
        name = column.name;
        this.position = position;
        type t = Objects.requireNonNull(column.type, "Column type must not be null");
        int alternatives = (t.enum_ ? 1 : 0) + (t.list ? 1 : 0)
                + (t.thestring_ORwholeNumberORdecimalNumber.isPresent() ? 1 : 0)
                + (!t.list && !t.tableName.isEmpty() ? 1 : 0);
        if (alternatives != 1) throw new IllegalArgumentException("Invalid type for column " + name);
        if (!t.enum_ && !t.enumValue.isEmpty())
            throw new IllegalArgumentException("Unexpected enum values for column " + name);
        if (t.enum_) {
            if (t.enumValue.isEmpty() || !t.tableName.isEmpty())
                throw new IllegalArgumentException("Invalid enum for column " + name);
            kind = Kind.ENUM;
            enumValues = List.copyOf(t.enumValue);
            tableName = null;
        } else if (t.thestring_ORwholeNumberORdecimalNumber.isPresent()) {
            if (!t.tableName.isEmpty()) throw new IllegalArgumentException("Invalid primitive type");
            switch (t.thestring_ORwholeNumberORdecimalNumber.get()) {
                case string_: kind = Kind.STRING; break;
                case wholeNumber: kind = Kind.WHOLE_NUMBER; break;
                case decimalNumber: kind = Kind.DECIMAL_NUMBER; break;
                default: throw new IllegalArgumentException("Unknown primitive type");
            }
            enumValues = List.of();
            tableName = null;
        } else {
            if (t.tableName.size() != 1 || t.tableName.getFirst() == null
                    || t.tableName.getFirst().isEmpty())
                throw new IllegalArgumentException("Expected one referenced table for column " + name);
            kind = t.list ? Kind.LIST : Kind.TABLE;
            tableName = t.tableName.getFirst();
            enumValues = List.of();
        }
    }

    public String getName() { return name; }
    public int getPosition() { return position; }
    public Kind getKind() { return kind; }
    public List<String> getEnumValues() { return enumValues; }
    /** Null for primitive and enum columns; references remain symbolic for forward references. */
    public String getTableName() { return tableName; }

    /** Checks runtime type, enum membership, and referenced table names. */
    public boolean accepts(InterpreterDataType value) {
        switch (kind) {
            case STRING: return value instanceof StringInterpreterDataType;
            case WHOLE_NUMBER: return value instanceof WholeNumberInterpreterDataType;
            case DECIMAL_NUMBER: return value instanceof DecimalNumberInterpreterDataType;
            case ENUM:
                return value instanceof StringInterpreterDataType
                        && enumValues.contains(((StringInterpreterDataType) value).getValue());
            case TABLE:
                return value instanceof TableReferenceInterpreterDataType
                        && tableName.equals(((TableReferenceInterpreterDataType) value).getTable().getName());
            case LIST:
                if (!(value instanceof TableReferencesInterpreterDataType)) return false;
                TableReferencesInterpreterDataType references = (TableReferencesInterpreterDataType) value;
                for (int i = 0; i < references.size(); i++)
                    if (!tableName.equals(references.get(i).getTable().getName())) return false;
                return true;
            default: return false;
        }
    }

    @Override public String toString() {
        String description;
        switch (kind) {
            case STRING: description = "string"; break;
            case WHOLE_NUMBER: description = "wholeNumber"; break;
            case DECIMAL_NUMBER: description = "decimalNumber"; break;
            case ENUM: description = "enum(" + String.join(",", enumValues) + ")"; break;
            case LIST: description = "list<" + tableName + ">"; break;
            case TABLE: description = tableName; break;
            default: throw new IllegalStateException("Unknown column kind");
        }
        return description + " " + name;
    }
}
