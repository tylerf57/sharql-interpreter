import SharQL.*;
import SharQL.AST.*;
import java.util.ArrayList;
import java.util.List;

/** Additional tests without dependencies: java -cp build Assignment4SelfTest. */
public class Assignment4SelfTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static sharQL parse(String source) throws Exception {
        return new SharQLParser(new Lexer(source).Lex()).sharQL().orElseThrow();
    }

    private static void reject(String source) throws Exception {
        try {
            parse(source);
            throw new AssertionError("Accepted invalid input: " + source);
        } catch (SyntaxErrorException expected) {
            check(expected.toString().contains("line"), "Syntax error includes source location");
        }
    }

    public static void main(String[] args) throws Exception {
        var top = parse("\ninsert Things\n    001.20, \"\", active, [], findOne(id=other)\n"
                + "    [findOne(id=1),findOne(id=findOne(key=2))]\n\n"
                + "delete Things\n    findOne(id=1)\n    2, active\n"
                + "    findOne(id=3), \"row\"\n    []\n");
        check(top.statement.size() == 2, "Two statements");
        var ins = top.statement.get(0).insert.orElseThrow();
        check(ins.name.equals("Things") && ins.values.size() == 2, "Insert name and rows");
        var row = ins.values.get(0).value;
        check(row.size() == 5, "Five value alternatives");
        check(row.get(0).NUMBER.orElseThrow().equals("001.20"), "Number spelling preserved");
        check(row.get(1).STRINGLITERAL.orElseThrow().isEmpty(), "Empty string preserved");
        check(row.get(2).name.orElseThrow().equals("active"), "Identifier preserved");
        check(row.get(3).valueList.orElseThrow().findOne.isEmpty(), "Empty list");
        check(row.get(4).findOne.orElseThrow().compare.get(0).IDENTIFIER.orElseThrow().equals("other"), "Lookup value");
        for (value item : row) {
            int count = (item.NUMBER.isPresent() ? 1 : 0) + (item.STRINGLITERAL.isPresent() ? 1 : 0)
                    + (item.name.isPresent() ? 1 : 0) + (item.findOne.isPresent() ? 1 : 0)
                    + (item.valueList.isPresent() ? 1 : 0);
            check(count == 1, "Exactly one value alternative");
        }
        var list = ins.values.get(1).value.get(0).valueList.orElseThrow();
        check(list.findOne.size() == 2, "Multiple list entries");
        check(list.findOne.get(1).compare.get(0).findOne.orElseThrow().compare.get(0)
                .NUMBER.orElseThrow().equals("2"), "Nested lookup");
        var del = top.statement.get(1).delete.orElseThrow();
        check(del.name.equals("Things"), "Delete name");
        check(del.findOne.size() == 1 && del.values.size() == 3, "Delete alternative collections");
        check(del.values.get(1).value.size() == 2 && del.values.get(1).value.get(0).findOne.isPresent(),
                "Lookup followed by comma remains a values row");
        check(parse("insert T\r\n\t1\r\n\r\ndelete T\r\n\t2").statement.size() == 2,
                "CRLF, tabs, blank lines and no final newline");
        check(new SharQLParser(List.of()).sharQL().isEmpty(), "No rule on empty input");
        check(new SharQLParser(new Lexer("\n\n").Lex()).sharQL().isEmpty(), "Blank-only input");
        // The literal EBNF makes the first findOne optional independently of repetition.
        check(parse("insert T\n    [,findOne(id=1)]\n").statement.get(0).insert.orElseThrow()
                .values.get(0).value.get(0).valueList.orElseThrow().findOne.size() == 1,
                "Follow the supplied optional-first-item EBNF literally");
        String[] badRows = {"1,", ",1", "1 2", "[1]", "[findOne(id=1),]", "[", "]",
                "findOne()", "findOne(id=)", "findOne(id=1", "findOne(id=1,)",
                "[findOne(id=1) findOne(id=2)]", "[[]]", "findOne(id=1),,2"};
        for (String operation : new String[] {"insert", "delete"}) {
            for (String rowText : badRows) reject(operation + " T\n    " + rowText + "\n");
            reject(operation + "\n    1\n");
            reject(operation + " T\n1\n");
            reject(operation + " T 1\n");
            reject(operation + " T\n");
            reject(operation + " T\n        1\n");
            reject(operation + " T\n    1\n        2\n");
            reject(operation + " T\n    1\ninvalid\n");
        }
        // Direct token tests ensure missing structural tokens aren't hidden by the lexer.
        var valid = new Lexer("insert T\n    1\n").Lex();
        for (Token.TokenTypes missing : new Token.TokenTypes[] {
                Token.TokenTypes.INDENT, Token.TokenTypes.DEDENT, Token.TokenTypes.NEWLINE}) {
            var tokens = new ArrayList<Token>();
            for (Token token : valid) if (token.Type != missing) tokens.add(token);
            try {
                new SharQLParser(tokens).sharQL();
                throw new AssertionError("Accepted missing " + missing);
            } catch (SyntaxErrorException expected) {
                check(true, "Reject missing structural token");
            }
        }
        var emptyBlock = List.of(new Token(Token.TokenTypes.INSERT, 1, 0),
                new Token(Token.TokenTypes.IDENTIFIER, 1, 7, "T"),
                new Token(Token.TokenTypes.NEWLINE, 1, 8),
                new Token(Token.TokenTypes.INDENT, 2, 4), new Token(Token.TokenTypes.DEDENT, 2, 4));
        try {
            new SharQLParser(emptyBlock).sharQL();
            throw new AssertionError("Accepted empty block");
        } catch (SyntaxErrorException expected) {
            check(true, "Require at least one row");
        }
        System.out.println("Passed " + checks + " Assignment 4 checks.");
    }
}
