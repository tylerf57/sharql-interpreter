import SharQL.*;
import SharQL.AST.sharQL;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** End-to-end query tests; existing instructor tests remain unchanged. */
public final class Assignment8SelfTest {
    private static int checks;
    private static final String DATA = "create table Person\n    string name\n    wholeNumber age\n"
        + "insert Person\n    \"Ada\", 36\n    \"Grace\", 85\n    \"Ada\", 20\n"
        + "create table Course\n    string title\n    Person instructor\n    list<Person> assistants\n"
        + "insert Course\n    \"CS\", findOne(age=36), [findOne(age=85), findOne(age=20)]\n"
        + "create table Offering\n    Course course\n"
        + "insert Offering\n    findOne(title=\"CS\")\n";
    private static String run(String source) throws Exception {
        PrintStream previous = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            sharQL ast = new SharQLParser(new Lexer(source).Lex()).sharQL().orElseThrow();
            new Interpreter(ast).run();
        } finally { System.setOut(previous); }
        return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
    private static void expect(String query, String expected) throws Exception {
        String actual = run(DATA + query);
        if (!actual.equals(expected)) throw new AssertionError("Expected [" + expected + "] got [" + actual + "]");
        checks++;
    }
    private static void reject(String query) throws Exception {
        try { run(DATA + query); }
        catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Expected invalid query rejection");
    }
    public static void main(String[] args) throws Exception {
        expect("", "");
        expect("from Person\n    return name\n", "Ada | \nGrace | \nAda | \n");
        expect("from Person\n    where age>=36\n", "Ada | 36 | \nGrace | 85 | \n");
        expect("from Person\n    where name=\"Ada\", age<30\n    return age, name, age\n", "20 | Ada | 20 | \n");
        expect("from Person\n    where age>100\n    return name\n", "");
        expect("from Offering\n    return course.instructor.age, course.title\n", "36 | CS | \n");
        expect("from Course\n    return assistants.name\n", "[Grace, Ada] | \n");
        expect("from Course\n    where instructor=findOne(age=36)\n    return title\n", "CS | \n");
        expect("delete Person\n    findOne(age=20)\nfrom Person\n    return age\n", "36 | \n85 | \n");
        expect("from Person\n    return name\nfrom Course\n    return title\n", "Ada | \nGrace | \nAda | \nCS | \n");
        expect("create table Empty\n    string name\nfrom Empty\n    return name\n", "");
        reject("from Person\n    return missing\n");
        reject("from Person\n    return name.bad\n");
        reject("from Offering\n    return course.instructor.missing\n");
        reject("from Person\n    where age>100\n    return missing\n");
        reject("from Missing\n    return name\n");
        String[] ops = {"=", "<>", "<", "<=", ">", ">="};
        String[] results = {"36 | \n", "85 | \n20 | \n", "20 | \n", "36 | \n20 | \n", "85 | \n", "36 | \n85 | \n"};
        for (int i=0; i<ops.length; i++) expect("from Person\n    where age"+ops[i]+"36\n    return age\n", results[i]);
        System.out.println("Assignment8SelfTest: " + checks + " checks passed.");
    }
}
