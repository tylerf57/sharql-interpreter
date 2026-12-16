import SharQL.*;
import SharQL.AST.sharQL;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

/** End-to-end Assignment 7 tests, independent of JUnit. */
public final class Assignment7SelfTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static void execute(Database database, String source) throws Exception {
        sharQL ast = new SharQLParser(new Lexer(source).Lex()).sharQL().orElseGet(sharQL::new);
        new Interpreter(ast, database).run();
    }
    private static Database run(String source) throws Exception {
        Database database = new Database();
        execute(database, source);
        return database;
    }
    private static void rejects(Database database, String source, String reason) throws Exception {
        try { execute(database, source); }
        catch (IllegalArgumentException expected) {
            check(expected.getMessage() != null, reason);
            return;
        }
        throw new AssertionError("Expected rejection: " + reason);
    }
    private static int rows(Database db, String table) { return db.getTable(table).getRows().size(); }
    private static void comparisons(String type, String[] literals) throws Exception {
        String[] operators = {"=", "<>", "<", "<=", ">", ">="};
        int[] firstMatch = {1, 0, 0, 0, 2, 1};
        for (int op = 0; op < operators.length; op++) {
            Database db = run("create table T\n    " + type + " x\ninsert T\n    "
                    + literals[0] + "\n    " + literals[1] + "\n    " + literals[2] + "\n");
            Row[] before = db.getTable("T").getRows().toArray(new Row[0]);
            execute(db, "delete T\n    findOne(x" + operators[op] + literals[1] + ")\n");
            check(rows(db, "T") == 2, type + " " + operators[op] + " deletes one");
            check(!db.getTable("T").getRows().contains(before[firstMatch[op]]), "Correct first match");
        }
    }
    public static void main(String[] args) throws Exception {
        comparisons("wholeNumber", new String[]{"1", "2", "3"});
        comparisons("decimalNumber", new String[]{"1.25", "2.50", "3.75"});
        comparisons("string", new String[]{"\"a\"", "\"b\"", "\"c\""});
        comparisons("enum(a,b,c)", new String[]{"a", "b", "c"});

        Database db = run("create table P\n    wholeNumber id\n    string name\n"
                + "    decimalNumber score\n    enum(active,inactive) state\n"
                + "insert P\n    1, \"Alice\", 9.50, active\n"
                + "    2, \"Bob\", 8.25, inactive\n    2, \"Bob\", 8.25, inactive\n"
                + "create table C\n    P owner\n    list<P> members\n"
                + "insert C\n    findOne(id=1), [findOne(id=1), findOne(id=2)]\n"
                + "    findOne(id=2), []\n");
        check(rows(db, "P") == 3 && rows(db, "C") == 2, "Multiple rows and all data types");
        Row alice = db.getTable("P").getRows().get(0);
        Row bob = db.getTable("P").getRows().get(1);
        Row c = db.getTable("C").getRows().get(0);
        check(((TableReferenceInterpreterDataType)c.get(0)).getRow() == alice, "Reference identity");
        TableReferencesInterpreterDataType members = (TableReferencesInterpreterDataType)c.get(1);
        check(members.size() == 2 && members.get(1).getRow() == bob, "List order and first match");
        execute(db, "delete P\n    findOne(id=2, name=\"Alice\")\n");
        check(rows(db, "P") == 3, "Predicates use AND");
        execute(db, "delete P\n    findOne(id=99)\n");
        check(rows(db, "P") == 3, "Missing delete is a no-op");
        execute(db, "delete C\n    findOne(owner=findOne(id=2))\n");
        check(rows(db, "C") == 1 && db.getTable("C").getRows().get(0) == c, "Nested lookup equality");
        execute(db, "delete P\n    findOne(id=2, state=inactive)\n");
        check(rows(db, "P") == 2 && !db.getTable("P").getRows().contains(bob), "Deletes only first duplicate");
        check(members.get(1).getRow() == bob, "Delete does not retarget existing references");
        execute(db, "delete P\n    findOne(id=2)\n    findOne(id=2)\n");
        check(rows(db, "P") == 1, "Sequential lookups observe earlier deletes");
        execute(db, "insert P\n    3, \"Cara\", 7, active\n");
        check(((DecimalNumberInterpreterDataType)db.getTable("P").getRows().get(1).get(2))
                .getValue().toPlainString().equals("7"), "Whole literal in decimal column");
        execute(db, "delete C\n    findOne(owner<>findOne(id=3))\n");
        check(rows(db, "C") == 0, "Reference inequality");

        String[] invalidRows = {"1", "1, \"X\", 1, active, 2", "1.5, \"X\", 1, active",
                "9223372036854775808, \"X\", 1, active", "1, X, 1, active",
                "1, \"X\", \"one\", active", "1, \"X\", 1, unknown", "1, \"X\", 1, \"active\""};
        for (String input : invalidRows) {
            rejects(db, "insert P\n    " + input + "\n", input);
            check(rows(db, "P") == 2, "Invalid row is never partially committed");
        }
        rejects(db, "insert Missing\n    1\n", "Unknown insert table");
        rejects(db, "delete Missing\n    findOne(id=1)\n", "Unknown delete table");
        rejects(db, "delete P\n    findOne(missing=1)\n", "Unknown column");
        rejects(db, "delete P\n    findOne(id=\"1\")\n", "Wrong comparison type");
        rejects(db, "insert C\n    findOne(id=99), []\n", "Missing reference");
        rejects(db, "insert C\n    findOne(id=1), [findOne(id=99)]\n", "Missing list reference");
        rejects(db, "insert C\n    1, []\n", "Reference requires findOne");
        rejects(db, "insert C\n    findOne(id=1), findOne(id=1)\n", "List requires brackets");
        check(rows(db, "C") == 0, "Bad references cannot insert a row");
        rejects(db, "delete C\n    findOne(owner<findOne(id=1))\n", "No ordering on references");
        rejects(db, "delete C\n    findOne(missing=1)\n", "Validate predicates even in an empty table");

        Database precise = run("create table N\n    wholeNumber n\n    decimalNumber d\n"
                + "insert N\n    9223372036854775807, 1.2300\n"
                + "    9223372036854775806, 1.2301\n"
                + "delete N\n    findOne(n=9223372036854775807, d=1.23)\n");
        check(rows(precise, "N") == 1, "Long precision and decimal scale-independent equality");
        check(((WholeNumberInterpreterDataType)precise.getTable("N").getRows().get(0).get(0))
                .getValue() == 9223372036854775806L, "Large integers do not compare as floats");

        Database self = run("create table Node\n    wholeNumber id\n    list<Node> links\n"
                + "insert Node\n    1, []\n    2, [findOne(id=1)]\n");
        check(((TableReferencesInterpreterDataType)self.getTable("Node").getRows().get(1).get(1))
                .get(0).getRow() == self.getTable("Node").getRows().get(0), "Earlier insert row is visible");
        execute(self, "delete Node\n    2, [findOne(id=1)]\n");
        check(rows(self, "Node") == 1, "Legacy value-row deletion with list equality");
        execute(self, "delete Node\n    1, []\n");
        check(rows(self, "Node") == 0, "Empty list value-row deletion");

        Database nested = run("create table A\n    string name\ninsert A\n    \"a\"\n"
                + "create table B\n    A parent\ninsert B\n    findOne(name=\"a\")\n"
                + "create table C\n    B parent\ninsert C\n    findOne(parent=findOne(name=\"a\"))\n");
        check(rows(nested, "C") == 1, "Nested reference resolution uses each target schema");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new Interpreter(new sharQL(), db).printTables(new PrintStream(output));
        check(output.toString().contains("Alice") && output.toString().contains("Table C")
                && output.toString().contains("Rows: 2"), "Diagnostic prints all tables and data");
        System.out.println("Passed " + checks + " Assignment 7 checks.");
    }
}
