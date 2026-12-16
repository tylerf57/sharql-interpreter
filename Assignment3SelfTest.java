import SharQL.*;
import SharQL.AST.*;
import java.util.ArrayList;
import java.util.List;

/** Additional dependency-free tests: run with java -cp build Assignment3SelfTest. */
public class Assignment3SelfTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static findOne parse(String text) throws SyntaxErrorException {
        return new Parser(new Lexer(text).Lex()).parse();
    }

    private static void reject(String text) throws Exception {
        try {
            parse(text);
            throw new AssertionError("Accepted invalid input: " + text);
        } catch (SyntaxErrorException expected) {
            check(expected.toString().contains("line"), "Error must have a location");
        }
    }

    public static void main(String[] args) throws Exception {
        String[] symbols = {"=", "<", ">", "<>", "<=", ">="};
        compareOp[] operators = {compareOp.equal, compareOp.lessThan, compareOp.greaterThan,
                compareOp.notEqual, compareOp.lessThanEqual, compareOp.greaterThanEqual};
        String[] values = {"12.50", "\"hello\"", "other", "findOne(id=1)"};
        for (int op = 0; op < symbols.length; op++) {
            for (int kind = 0; kind < values.length; kind++) {
                findOne top = parse("findOne(field" + symbols[op] + values[kind] + ")");
                check(top.compare.size() == 1, "Exactly one comparison");
                compare c = top.compare.get(0);
                check(c.left.equals("field") && c.thecompareOp == operators[op], "Operator mapping");
                int active = (c.NUMBER.isPresent() ? 1 : 0) + (c.STRINGLITERAL.isPresent() ? 1 : 0)
                        + (c.IDENTIFIER.isPresent() ? 1 : 0) + (c.findOne.isPresent() ? 1 : 0);
                check(active == 1, "Exactly one RHS alternative");
                switch (kind) {
                    case 0 -> check(c.NUMBER.orElseThrow().equals("12.50"), "Preserve number text");
                    case 1 -> check(c.STRINGLITERAL.orElseThrow().equals("hello"), "Unquoted string value");
                    case 2 -> check(c.IDENTIFIER.orElseThrow().equals("other"), "Identifier value");
                    case 3 -> check(c.findOne.orElseThrow().compare.get(0).NUMBER.orElseThrow().equals("1"), "Nested value");
                    default -> throw new AssertionError();
                }
            }
        }
        findOne nested = parse("findOne(a=findOne(b=findOne(c=2),d=3),e=4)\r\n\r\n");
        check(nested.compare.size() == 2, "Outer comma stays in outer list");
        findOne middle = nested.compare.get(0).findOne.orElseThrow();
        check(middle.compare.size() == 2, "Inner comma stays in inner list");
        check(middle.compare.get(0).findOne.orElseThrow().compare.get(0).NUMBER.orElseThrow().equals("2"), "Deep nesting");
        check(parse("findOne(a=\"\")").compare.get(0).STRINGLITERAL.orElseThrow().isEmpty(), "Empty string literal");
        check(parse("findOne(a=.5,b=00012)").compare.get(1).NUMBER.orElseThrow().equals("00012"), "Leading zeroes retained");
        check(parse("findOne(/* comment */a=1)\n\n").compare.size() == 1, "Comments and trailing newlines");
        List<Token> bare = List.of(new Token(Token.TokenTypes.FINDONE, 1, 0),
                new Token(Token.TokenTypes.OPENPAREN, 1, 7),
                new Token(Token.TokenTypes.IDENTIFIER, 1, 8, "a"),
                new Token(Token.TokenTypes.EQUAL, 1, 9),
                new Token(Token.TokenTypes.NUMBER, 1, 10, "1"),
                new Token(Token.TokenTypes.CLOSEPAREN, 1, 11));
        check(new SharQLParser(bare).parser1Test().compare.size() == 1, "No newline required by findOne grammar");
        for (String bad : new String[]{"", "findOne", "findOne()", "findOne(a)", "findOne(a=)",
                "findOne(a=1", "findOne(a=1,)", "findOne(a=1 b=2)", "findOne(a==1)",
                "findOne(1=2)", "findOne(a=1,,b=2)", "findOne(a=findOne())", "findOne(a=[1])",
                "findOne(a=1))", "findOne(a=1)findOne(b=2)", "findOne(a=1)\nother",
                "findOne(a=\n1)", "findOne(a=1\n)", "findOne(a=findOne(b=2)", "findOne a=1)",
                "findOne(a=\"unterminated)", "findOne(a=1.2.3)", "findOne(a!=1)"}) {
            reject(bad);
        }
        Token a = new Token(Token.TokenTypes.IDENTIFIER, 3, 7, "a");
        Token b = new Token(Token.TokenTypes.EQUAL, 3, 8);
        ArrayList<Token> original = new ArrayList<>(List.of(a, b));
        TokenManager tm = new TokenManager(original);
        original.clear();
        check(tm.Peek(0).orElseThrow() == a, "Manager owns a snapshot");
        check(tm.Peek(1).orElseThrow() == b, "Lookahead one");
        check(tm.Peek(-1).isEmpty() && tm.Peek(2).isEmpty() && tm.Peek(Integer.MAX_VALUE).isEmpty(), "Out-of-range lookahead");
        check(tm.nextTwoTokensMatch(Token.TokenTypes.IDENTIFIER, Token.TokenTypes.EQUAL), "Two-token match");
        check(!tm.nextTwoTokensMatch(Token.TokenTypes.EQUAL, Token.TokenTypes.IDENTIFIER), "Two-token mismatch");
        check(tm.getCurrentLine() == 3 && tm.getCurrentColumnNumber() == 7, "Current location");
        check(tm.MatchAndRemove(Token.TokenTypes.NUMBER).isEmpty(), "Mismatch returns empty");
        check(tm.Peek(0).orElseThrow() == a, "Mismatch preserves position");
        check(tm.MatchAndRemove(Token.TokenTypes.IDENTIFIER).orElseThrow() == a, "Consume matching token");
        check(tm.getCurrentColumnNumber() == 8, "Location advances");
        check(!tm.nextTwoTokensMatch(Token.TokenTypes.EQUAL, Token.TokenTypes.EQUAL), "Short lookahead");
        check(tm.MatchAndRemove(Token.TokenTypes.EQUAL).orElseThrow() == b && tm.Done(), "Exhaust stream");
        check(tm.Peek(0).isEmpty() && tm.MatchAndRemove(Token.TokenTypes.EQUAL).isEmpty(), "Safe EOF operations");
        check(tm.getCurrentLine() == 3 && tm.getCurrentColumnNumber() == 8, "EOF retains last location");
        TokenManager empty = new TokenManager(List.of());
        check(empty.Done() && empty.getCurrentLine() == 1 && empty.getCurrentColumnNumber() == 0, "Empty stream location");
        try {
            parse("findOne(a=)");
            throw new AssertionError("Expected syntax error");
        } catch (SyntaxErrorException expected) {
            check(expected.toString().contains("line 1 at character 10"), "Exact error position");
        }
        System.out.println("Passed " + checks + " checks.");
    }
}
