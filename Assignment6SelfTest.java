import SharQL.*;
import SharQL.AST.*;
import java.util.List;

/** Dependency-free integration tests; existing supplied tests are unchanged. */
public final class Assignment6SelfTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static sharQL parse(String text) throws Exception {
        return new SharQLParser(new Lexer(text).Lex()).sharQL().orElseGet(sharQL::new);
    }
    private static Database run(String text) throws Exception {
        Interpreter interpreter = new Interpreter(parse(text));
        interpreter.run();
        return interpreter.getDatabase();
    }
    private static void rejects(Runnable action, String message) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { check(true, message); return; }
        throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        String source = "create table Student\n    string name\n    wholeNumber age\n"
                + "    decimalNumber gpa\n    enum(active,inactive) status\n"
                + "    list<Student> friends\n    Department department\n"
                + "create table Department\n    string name\n";
        sharQL ast = parse(source);
        Interpreter interpreter = new Interpreter(ast);
        interpreter.run();
        Database db = interpreter.getDatabase();
        check(db.getTables().size() == 2, "All CREATE statements execute");
        check(List.copyOf(db.getTables().keySet()).equals(List.of("Student", "Department")), "Creation order");
        Table student = db.getTable("Student");
        check(student.getName().equals("Student"), "Table name");
        check(student.getRows().isEmpty(), "CREATE adds no rows");
        Schema schema = student.getSchema();
        check(schema.size() == 6, "All columns retained");
        String[] names = {"name", "age", "gpa", "status", "friends", "department"};
        SchemaDataItem.Kind[] kinds = {SchemaDataItem.Kind.STRING, SchemaDataItem.Kind.WHOLE_NUMBER,
                SchemaDataItem.Kind.DECIMAL_NUMBER, SchemaDataItem.Kind.ENUM,
                SchemaDataItem.Kind.LIST, SchemaDataItem.Kind.TABLE};
        for (int i = 0; i < names.length; i++) {
            check(schema.get(i).getName().equals(names[i]), "Column order");
            check(schema.get(i) == schema.get(names[i]), "Name and position resolve same column");
            check(schema.get(i).getPosition() == i, "Zero-based position");
            check(schema.get(i).getKind() == kinds[i], "Type mapping");
        }
        check(schema.get("status").getEnumValues().equals(List.of("active", "inactive")), "Enum values");
        check(schema.get("friends").getTableName().equals("Student"), "Self reference");
        check(schema.get("department").getTableName().equals("Department"), "Forward reference");
        check(db.getTable("missing") == null && schema.get("missing") == null, "Absent lookups");
        check(db.getTable("student") == null && schema.get("Name") == null, "Case sensitivity");
        for (int index : new int[]{-1, 6}) {
            try { schema.get(index); throw new AssertionError("Invalid index accepted"); }
            catch (IndexOutOfBoundsException expected) { check(true, "Bounds checked"); }
        }
        check(student.toString().contains("enum(active,inactive) status"), "Readable enum");
        check(student.toString().contains("list<Student> friends"), "Readable list");
        check(db.toString().contains("Table Department") && db.toString().contains("Rows: 0"), "Printable tables");
        check(run("").getTables().isEmpty(), "Empty program");
        check(run("\r\ncreate table T\r\n\tstring x").getTable("T") != null, "CRLF, tabs, no final newline");

        // Runtime schemas are snapshots, not aliases of mutable AST nodes.
        ast.statement.getFirst().create.orElseThrow().field.get(3).type.enumValue.clear();
        ast.statement.getFirst().create.orElseThrow().field.getFirst().name = "changed";
        check(schema.get("status").getEnumValues().size() == 2, "Enum snapshot");
        check(schema.get(0).getName().equals("name"), "Column snapshot");
        try { schema.getColumns().clear(); throw new AssertionError("Mutable schema"); }
        catch (UnsupportedOperationException expected) { check(true, "Read-only schema"); }
        try { db.getTables().clear(); throw new AssertionError("Mutable table map"); }
        catch (UnsupportedOperationException expected) { check(true, "Read-only table map"); }
        try { student.getRows().clear(); throw new AssertionError("Mutable rows"); }
        catch (UnsupportedOperationException expected) { check(true, "Read-only rows"); }

        Interpreter duplicate = new Interpreter(parse("create table T\n    string a\n"
                + "create table T\n    wholeNumber b\n"));
        rejects(duplicate::run, "Duplicate table rejected");
        check(duplicate.getDatabase().getTable("T").getSchema().get("a") != null,
                "Duplicate cannot overwrite earlier table");
        Interpreter duplicateColumn = new Interpreter(parse("create table Bad\n    string x\n    wholeNumber x\n"));
        rejects(duplicateColumn::run, "Duplicate column rejected");
        check(duplicateColumn.getDatabase().getTables().isEmpty(), "No partial table after failure");
        new Interpreter(parse("create table Extra\n    string x\n"), db).run();
        check(db.getTables().size() == 3 && db.getTable("Student") == student, "Shared database");
        Database mixed = run("create table A\n    string x\ninsert A\n    \"hello\"\n"
                + "from A\n    return x\ndelete A\n    findOne(x=\"hello\")\n"
                + "create table B\n    wholeNumber n\n");
        check(mixed.getTables().size() == 2, "Traversal continues past future statement types");
        check(mixed.getTable("A").getRows().isEmpty(), "Only CREATE executes in Assignment 6");
        check(run("create table T\n    string x\ncreate table t\n    string x\n").getTables().size() == 2,
                "Distinct case-sensitive names");
        Row row = new Row(new StringInterpreterDataType("sample"),
                new WholeNumberInterpreterDataType(7), new DecimalNumberInterpreterDataType("3.5"));
        check(row.size() == 3 && ((WholeNumberInterpreterDataType) row.get(1)).getValue() == 7, "Ordered row values");

        // Substantial AST: exercise both indexes without relying on timing thresholds.
        sharQL large = new sharQL();
        for (int i = 0; i < 1000; i++) {
            create command = new create("Table" + i);
            for (int j = 0; j < 100; j++) {
                type columnType = new type();
                columnType.thestring_ORwholeNumberORdecimalNumber =
                        java.util.Optional.of(string_ORwholeNumberORdecimalNumber.string_);
                command.field.add(new field(columnType, "column" + j));
            }
            statement node = new statement();
            node.create = java.util.Optional.of(command);
            large.statement.add(node);
        }
        Interpreter many = new Interpreter(large);
        many.run();
        for (int i = 0; i < 1000; i++) {
            Schema s = many.getDatabase().getTable("Table" + i).getSchema();
            check(s.get(99) == s.get("column99"), "Large database indexed lookup");
        }
        System.out.println("Passed " + checks + " Assignment 6 checks.");
    }
}
