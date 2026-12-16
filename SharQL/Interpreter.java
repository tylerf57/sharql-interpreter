package SharQL;

import SharQL.AST.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Executes CREATE, INSERT, DELETE and FROM statements in program order. */
public final class Interpreter {
    private final sharQL program;
    private final Database database;

    public Interpreter(sharQL program) { this(program, new Database()); }
    public Interpreter(sharQL program, Database database) {
        this.program = Objects.requireNonNull(program, "Program must not be null");
        this.database = Objects.requireNonNull(database, "Database must not be null");
    }

    public void run() {
        for (statement current : program.statement) {
            Objects.requireNonNull(current, "Statement must not be null");
            if (current.create.isPresent()) createTable(current.create.get());
            else if (current.insert.isPresent()) insertRows(current.insert.get());
            else if (current.delete.isPresent()) deleteRows(current.delete.get());
            else if (current.from.isPresent()) fromRows(current.from.get());
        }
    }

    /** Filter in insertion order, then print selected cells in requested order. */
    private void fromRows(from command) {
        Table table = requireTable(command.name);
        List<Row> rows = new ArrayList<>(table.getRows());
        if (command.where.isPresent()) {
            findOne predicate = new findOne();
            predicate.compare.addAll(command.where.get().compare);
            rows = findAll(table, predicate);
        }
        List<List<String>> paths = new ArrayList<>();
        if (command.return_.isPresent()) {
            for (returnName selection : command.return_.get().returnName) {
                List<String> path = new ArrayList<>();
                path.add(selection.name);
                path.addAll(selection.field);
                validatePath(table, path, 0);
                paths.add(path);
            }
        }
        for (Row row : rows) {
            StringBuilder line = new StringBuilder();
            if (command.return_.isPresent()) {
                for (List<String> path : paths)
                    line.append(resolvePath(table, row, path, 0)).append(" | ");
            } else {
                for (int i = 0; i < row.size(); i++) line.append(row.get(i)).append(" | ");
            }
            System.out.println(line);
        }
    }

    private List<Row> findAll(Table table, findOne predicate) {
        List<Condition> conditions = prepareConditions(table, predicate);
        List<Row> matches = new ArrayList<>();
        for (Row row : table.getRows()) if (checkRow(row, conditions)) matches.add(row);
        return matches;
    }

    // Validate even empty result sets so invalid column paths never pass silently.
    private void validatePath(Table table, List<String> path, int offset) {
        SchemaDataItem column = table.getSchema().get(path.get(offset));
        if (column == null) throw new IllegalArgumentException("Unknown column: " + path.get(offset));
        if (offset + 1 < path.size()) {
            if (column.getKind() != SchemaDataItem.Kind.TABLE
                    && column.getKind() != SchemaDataItem.Kind.LIST)
                throw new IllegalArgumentException("Cannot traverse scalar column: " + column.getName());
            validatePath(requireTable(column.getTableName()), path, offset + 1);
        }
    }

    /** Each recursive step consumes one field, including for self-referencing tables. */
    private Object resolvePath(Table table, Row row, List<String> path, int offset) {
        SchemaDataItem column = table.getSchema().get(path.get(offset));
        InterpreterDataType cell = row.get(column.getPosition());
        if (offset + 1 == path.size()) return cell;
        if (cell instanceof TableReferenceInterpreterDataType) {
            TableReferenceInterpreterDataType reference = (TableReferenceInterpreterDataType) cell;
            return resolvePath(reference.getTable(), reference.getRow(), path, offset + 1);
        }
        if (cell instanceof TableReferencesInterpreterDataType) {
            List<Object> results = new ArrayList<>();
            for (TableReferenceInterpreterDataType reference :
                    ((TableReferencesInterpreterDataType) cell).getValues())
                results.add(resolvePath(reference.getTable(), reference.getRow(), path, offset + 1));
            return results;
        }
        throw new IllegalArgumentException("Cannot traverse scalar column: " + column.getName());
    }

    private void createTable(create command) {
        if (database.getTable(command.name) != null)
            throw new IllegalArgumentException("Table already exists: " + command.name);
        Schema schema = new Schema(command.field);
        database.addTable(new Table(command.name, schema));
    }

    private Table requireTable(String name) {
        Table table = database.getTable(name);
        if (table == null) throw new IllegalArgumentException("Unknown table: " + name);
        return table;
    }

    private void insertRows(insert command) {
        Table table = requireTable(command.name);
        for (values input : command.values) {
            // Complete and validate each row before publishing it. Later rows may
            // refer to earlier rows, including rows in this same INSERT block.
            table.addRow(makeRow(table.getSchema(), input));
        }
    }

    private Row makeRow(Schema schema, values input) {
        if (input.value.size() != schema.size())
            throw new IllegalArgumentException("Expected " + schema.size()
                    + " values, got " + input.value.size());
        InterpreterDataType[] cells = new InterpreterDataType[schema.size()];
        int index = 0;
        for (value item : input.value) {
            cells[index] = evaluateValue(schema.get(index), item);
            index++;
        }
        return new Row(cells);
    }

    /** Convert a parsed value according to its destination column's schema. */
    private InterpreterDataType evaluateValue(SchemaDataItem column, value input) {
        int alternatives = (input.NUMBER.isPresent() ? 1 : 0)
                + (input.STRINGLITERAL.isPresent() ? 1 : 0)
                + (input.name.isPresent() ? 1 : 0)
                + (input.findOne.isPresent() ? 1 : 0)
                + (input.valueList.isPresent() ? 1 : 0);
        if (alternatives != 1) throw invalidValue(column);
        switch (column.getKind()) {
            case STRING:
                if (input.STRINGLITERAL.isPresent())
                    return new StringInterpreterDataType(input.STRINGLITERAL.get());
                break;
            case WHOLE_NUMBER:
                if (input.NUMBER.isPresent()) {
                    try { return new WholeNumberInterpreterDataType(Long.parseLong(input.NUMBER.get())); }
                    catch (NumberFormatException ex) { throw invalidValue(column); }
                }
                break;
            case DECIMAL_NUMBER:
                if (input.NUMBER.isPresent()) {
                    try { return new DecimalNumberInterpreterDataType(input.NUMBER.get()); }
                    catch (NumberFormatException ex) { throw invalidValue(column); }
                }
                break;
            case ENUM:
                if (input.name.isPresent() && column.getEnumValues().contains(input.name.get()))
                    return new StringInterpreterDataType(input.name.get());
                break;
            case TABLE:
                if (input.findOne.isPresent())
                    return resolveReference(requireTable(column.getTableName()), input.findOne.get());
                break;
            case LIST:
                if (input.valueList.isPresent()) {
                    Table target = requireTable(column.getTableName());
                    List<TableReferenceInterpreterDataType> references = new ArrayList<>();
                    for (findOne lookup : input.valueList.get().findOne)
                        references.add(resolveReference(target, lookup));
                    return new TableReferencesInterpreterDataType(
                            references.toArray(new TableReferenceInterpreterDataType[0]));
                }
                break;
            default: break;
        }
        throw invalidValue(column);
    }

    private IllegalArgumentException invalidValue(SchemaDataItem column) {
        return new IllegalArgumentException("Invalid value for column " + column.getName()
                + " (" + column.getKind() + ")");
    }

    private TableReferenceInterpreterDataType resolveReference(Table table, findOne lookup) {
        Row row = findOne(table, lookup);
        if (row == null)
            throw new IllegalArgumentException("findOne found no row in " + table.getName());
        return new TableReferenceInterpreterDataType(table, row);
    }

    /** Prepared predicates avoid reparsing values and resolving references per row. */
    private static final class Condition {
        final int position;
        final compareOp operator;
        final InterpreterDataType expected;
        Condition(int position, compareOp operator, InterpreterDataType expected) {
            this.position = position;
            this.operator = operator;
            this.expected = expected;
        }
    }

    private List<Condition> prepareConditions(Table table, findOne lookup) {
        if (lookup.compare.isEmpty())
            throw new IllegalArgumentException("findOne requires at least one comparison");
        List<Condition> conditions = new ArrayList<>();
        for (compare comparison : lookup.compare) {
            SchemaDataItem column = table.getSchema().get(comparison.left);
            if (column == null)
                throw new IllegalArgumentException("Unknown column: " + comparison.left);
            if (comparison.thecompareOp == null)
                throw new IllegalArgumentException("Missing comparison operator");
            value input = new value();
            input.NUMBER = comparison.NUMBER;
            input.STRINGLITERAL = comparison.STRINGLITERAL;
            input.name = comparison.IDENTIFIER;
            input.findOne = comparison.findOne;
            InterpreterDataType expected = evaluateValue(column, input);
            if (expected instanceof TableReferenceInterpreterDataType
                    && comparison.thecompareOp != compareOp.equal
                    && comparison.thecompareOp != compareOp.notEqual)
                throw new IllegalArgumentException("References support only = and <>");
            conditions.add(new Condition(column.getPosition(), comparison.thecompareOp, expected));
        }
        return conditions;
    }

    /** First matching row in insertion order; every comma-separated condition must match. */
    private Row findOne(Table table, findOne lookup) {
        List<Condition> conditions = prepareConditions(table, lookup);
        for (Row row : table.getRows())
            if (checkRow(row, conditions)) return row;
        return null;
    }

    private boolean checkRow(Row row, List<Condition> conditions) {
        for (Condition condition : conditions)
            if (!compareTwoDataItems(row.get(condition.position), condition.expected,
                    condition.operator)) return false;
        return true;
    }

    private boolean compareTwoDataItems(InterpreterDataType left, InterpreterDataType right,
                                       compareOp operator) {
        int order;
        if (left instanceof WholeNumberInterpreterDataType && right instanceof WholeNumberInterpreterDataType)
            order = Long.compare(((WholeNumberInterpreterDataType) left).getValue(),
                    ((WholeNumberInterpreterDataType) right).getValue());
        else if (left instanceof DecimalNumberInterpreterDataType && right instanceof DecimalNumberInterpreterDataType)
            order = ((DecimalNumberInterpreterDataType) left).getValue().compareTo(
                    ((DecimalNumberInterpreterDataType) right).getValue());
        else if (left instanceof StringInterpreterDataType && right instanceof StringInterpreterDataType)
            order = ((StringInterpreterDataType) left).getValue().compareTo(
                    ((StringInterpreterDataType) right).getValue());
        else if (left instanceof TableReferenceInterpreterDataType && right instanceof TableReferenceInterpreterDataType) {
            TableReferenceInterpreterDataType a = (TableReferenceInterpreterDataType) left;
            TableReferenceInterpreterDataType b = (TableReferenceInterpreterDataType) right;
            boolean equal = a.getTable() == b.getTable() && a.getRow() == b.getRow();
            if (operator == compareOp.equal) return equal;
            if (operator == compareOp.notEqual) return !equal;
            throw new IllegalArgumentException("References support only = and <>");
        } else throw new IllegalArgumentException("Incompatible comparison types");
        switch (operator) {
            case equal: return order == 0;
            case notEqual: return order != 0;
            case lessThan: return order < 0;
            case lessThanEqual: return order <= 0;
            case greaterThan: return order > 0;
            case greaterThanEqual: return order >= 0;
            default: throw new IllegalArgumentException("Unknown comparison operator");
        }
    }

    private void deleteRows(delete command) {
        Table table = requireTable(command.name);
        for (findOne lookup : command.findOne) {
            Row match = findOne(table, lookup);
            if (match != null) table.removeRow(match);
        }
        // The earlier parser also accepts full value rows in DELETE. Match all
        // cells and remove only the first exact row, just as findOne does.
        for (values input : command.values) {
            Row expected = makeRow(table.getSchema(), input);
            Row match = null;
            for (Row row : table.getRows()) {
                if (sameRow(row, expected)) { match = row; break; }
            }
            if (match != null) table.removeRow(match);
        }
    }

    private boolean sameRow(Row left, Row right) {
        for (int i = 0; i < left.size(); i++) {
            InterpreterDataType a = left.get(i), b = right.get(i);
            if (a instanceof TableReferencesInterpreterDataType && b instanceof TableReferencesInterpreterDataType) {
                TableReferencesInterpreterDataType x = (TableReferencesInterpreterDataType) a;
                TableReferencesInterpreterDataType y = (TableReferencesInterpreterDataType) b;
                if (x.size() != y.size()) return false;
                for (int j = 0; j < x.size(); j++)
                    if (!compareTwoDataItems(x.get(j), y.get(j), compareOp.equal)) return false;
            } else if (!compareTwoDataItems(a, b, compareOp.equal)) return false;
        }
        return true;
    }

    public void printSchemas(java.io.PrintStream output) {
        Objects.requireNonNull(output, "Output must not be null");
        for (Table table : database.getTables().values()) output.print(table.schemaToString());
    }

    /** Diagnostic output includes every table's schema and stored rows. */
    public void printTables(java.io.PrintStream output) {
        Objects.requireNonNull(output, "Output must not be null");
        for (Table table : database.getTables().values()) output.println(table);
    }

    public Database getDatabase() { return database; }
}
