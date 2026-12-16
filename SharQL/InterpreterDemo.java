package SharQL;

import SharQL.AST.sharQL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Run without arguments for a demonstration, or pass a SharQL source file path. */
public final class InterpreterDemo {
    private InterpreterDemo() { }

    public static void main(String[] args) throws Exception {
        if (args.length > 1) throw new IllegalArgumentException("Usage: InterpreterDemo [source-file]");
        String source = args.length == 1
                ? Files.readString(Path.of(args[0]), StandardCharsets.UTF_8)
                : "create table Department\n    string name\n"
                + "create table Student\n    string name\n    wholeNumber credits\n"
                + "    decimalNumber gpa\n    enum(active,inactive) status\n"
                + "    Department department\n    list<Student> friends\n"
                + "insert Department\n    \"Computer Science\"\n"
                + "insert Student\n"
                + "    \"Alice\", 30, 3.75, active, findOne(name=\"Computer Science\"), []\n"
                + "    \"Bob\", 15, 3.25, inactive, findOne(name=\"Computer Science\"), [findOne(name=\"Alice\")]\n"
                + "delete Student\n    findOne(name=\"Bob\", credits<30)\n"
                + "from Student\n    return name, department.name, credits\n";
        sharQL program = new SharQLParser(new Lexer(source).Lex()).sharQL().orElseGet(sharQL::new);
        Interpreter interpreter = new Interpreter(program);
        interpreter.run();
    }
}
