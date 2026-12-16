import SharQL.*;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;

/** Verifies the instructor's clarified requirements without external libraries. */
public final class InterpreterDataTypesSelfTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static void reject(Runnable action, String message) {
        try { action.run(); }
        catch (IllegalArgumentException | NullPointerException expected) { checks++; return; }
        throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        String source = "create table Department\n    string title\n"
                + "create table Student\n    string firstName\n    wholeNumber credits\n"
                + "    decimalNumber gpa\n    enum(active,inactive) status\n"
                + "    Department department\n    list<Student> friends\n";
        Interpreter interpreter = new Interpreter(new SharQLParser(new Lexer(source).Lex()).sharQL().orElseThrow());
        interpreter.run();
        Table department = interpreter.getDatabase().getTable("Department");
        Table student = interpreter.getDatabase().getTable("Student");
        check(department.getRows().isEmpty() && student.getRows().isEmpty(), "CREATE makes empty tables");
        Row dept = department.addRow(new StringInterpreterDataType("Computing"));
        TableReferenceInterpreterDataType deptReference = new TableReferenceInterpreterDataType(department, dept);
        check(deptReference.getTable() == department && deptReference.getRow() == dept, "Reference retains table and row");
        InterpreterDataType[] values = {
                new StringInterpreterDataType("Alice"), new WholeNumberInterpreterDataType(30),
                new DecimalNumberInterpreterDataType("3.90"), new StringInterpreterDataType("active"),
                deptReference, new TableReferencesInterpreterDataType()
        };
        Row alice = student.addRow(values);
        check(student.getRows().size() == 1 && student.getRows().get(0) == alice, "Store typed row");
        check(student.getSchema().getColumnIndex("gpa") == 2, "Name maps to third item index");
        check(((DecimalNumberInterpreterDataType) alice.get(student.getSchema().getColumnIndex("gpa")))
                .getValue().equals(new BigDecimal("3.90")), "Name lookup retrieves exact decimal");
        values[0] = new StringInterpreterDataType("Bob");
        check(((StringInterpreterDataType) alice.get(0)).getValue().equals("Alice"), "Row copies input array");
        InterpreterDataType[] returned = alice.getValues();
        returned[0] = new StringInterpreterDataType("changed");
        check(((StringInterpreterDataType) alice.get(0)).getValue().equals("Alice"), "Row protects output array");
        TableReferenceInterpreterDataType aliceRef = new TableReferenceInterpreterDataType(student, alice);
        TableReferenceInterpreterDataType[] references = {aliceRef};
        TableReferencesInterpreterDataType friends = new TableReferencesInterpreterDataType(references);
        references[0] = deptReference;
        check(friends.size() == 1 && friends.get(0) == aliceRef, "Reference array copied");
        friends.getValues()[0] = deptReference;
        check(friends.get(0) == aliceRef, "Reference array accessor protected");
        values[5] = friends;
        Row bob = student.addRow(values);
        check(student.getRows().size() == 2, "Store another row");
        check(((TableReferencesInterpreterDataType) bob.get(5)).get(0).getRow() == alice, "List references actual row");
        check(student.toString().contains("Alice") && student.toString().contains("Rows: 2"), "Print stored values");

        reject(() -> student.addRow(new StringInterpreterDataType("short")), "Reject wrong width");
        InterpreterDataType[] wrong = alice.getValues();
        wrong[1] = new StringInterpreterDataType("thirty");
        reject(() -> student.addRow(wrong), "Reject wrong primitive IDT");
        wrong[1] = new WholeNumberInterpreterDataType(30);
        wrong[3] = new StringInterpreterDataType("unknown");
        reject(() -> student.addRow(wrong), "Reject invalid enum choice");
        wrong[3] = new StringInterpreterDataType("active");
        wrong[4] = aliceRef;
        reject(() -> student.addRow(wrong), "Reject reference to wrong table");
        wrong[4] = deptReference;
        wrong[5] = new TableReferencesInterpreterDataType(deptReference);
        reject(() -> student.addRow(wrong), "Reject list with wrong table");
        check(student.getRows().size() == 2, "Invalid rows never committed");
        reject(() -> new TableReferenceInterpreterDataType(department, alice), "Reject foreign row");
        reject(() -> student.getSchema().getColumnIndex("missing"), "Reject missing column name");
        reject(() -> new Row((InterpreterDataType) null), "Reject null cell");
        reject(() -> new StringInterpreterDataType(null), "Reject null string");
        reject(() -> new TableReferencesInterpreterDataType((TableReferenceInterpreterDataType) null), "Reject null reference");
        reject(() -> new DecimalNumberInterpreterDataType("not a decimal"), "Reject malformed decimal");
        check(new WholeNumberInterpreterDataType(Long.MIN_VALUE).getValue() == Long.MIN_VALUE, "Whole-number range");
        check(new DecimalNumberInterpreterDataType("0.10000000000000000001").toString()
                .equals("0.10000000000000000001"), "Decimal precision");
        check(new DecimalNumberInterpreterDataType(1.25).getValue().equals(new BigDecimal("1.25")), "Double convenience constructor");
        check(new StringInterpreterDataType("").toString().isEmpty(), "Empty string value");
        check(deptReference.toString().equals("reference<Department>"), "Reference printing does not recurse");
        check(student.removeRow(bob) && !student.removeRow(bob), "Row removal supports future DELETE");
        check(student.getRows().size() == 1 && friends.get(0).getRow() == alice, "Remaining row reference unchanged");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        interpreter.printSchemas(new PrintStream(output));
        String schemas = output.toString(java.nio.charset.StandardCharsets.UTF_8);
        check(schemas.contains("Table Department") && schemas.contains("Table Student"), "Print all schemas");
        check(schemas.contains("[2] decimalNumber gpa") && schemas.contains("[5] list<Student> friends"), "Print types and indexes");
        System.out.println("Passed " + checks + " typed-storage checks.");
    }
}
