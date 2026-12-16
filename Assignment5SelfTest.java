import SharQL.*;
import SharQL.AST.*;
import java.util.ArrayList;
import java.util.List;

/** Dependency-free edge and regression checks: java -cp build Assignment5SelfTest. */
public class Assignment5SelfTest {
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
            throw new AssertionError("Accepted invalid source: " + source);
        } catch (SyntaxErrorException expected) {
            check(expected.toString().contains("line"), "Error includes location");
        }
    }
    public static void main(String[] args) throws Exception {
        var top = parse("create table T\n    string title\n    wholeNumber count\n"
                + "    decimalNumber cost\n    enum(one,two) category\n    list<T> links\n    T parent\n"
                + "insert T\n    \"Hi\",1,2.50,one,[],findOne(count=1)\n"
                + "from T\n    where count>=1, parent=findOne(count=2)\n"
                + "    return T.parent.title, count\n"
                + "delete T\n    findOne(count=1)\n");
        check(top.statement.size() == 4, "All four statement alternatives");
        for (statement s : top.statement) {
            check((s.create.isPresent()?1:0)+(s.insert.isPresent()?1:0)
                    +(s.delete.isPresent()?1:0)+(s.from.isPresent()?1:0)==1, "One statement variant");
        }
        var fields = top.statement.get(0).create.orElseThrow().field;
        check(fields.size() == 6, "Every type alternative");
        var primitives = new string_ORwholeNumberORdecimalNumber[] {
                string_ORwholeNumberORdecimalNumber.string_,
                string_ORwholeNumberORdecimalNumber.wholeNumber,
                string_ORwholeNumberORdecimalNumber.decimalNumber};
        for (int i=0;i<3;i++) {
            type t=fields.get(i).type;
            check(t.thestring_ORwholeNumberORdecimalNumber.orElseThrow()==primitives[i], "Primitive mapping");
            check(!t.enum_ && !t.list && t.enumValue.isEmpty() && t.tableName.isEmpty(), "Primitive isolation");
        }
        check(fields.get(3).type.enum_ && fields.get(3).type.enumValue.equals(List.of("one","two")), "Enum values");
        check(fields.get(4).type.list && fields.get(4).type.tableName.equals(List.of("T")), "List reference");
        check(!fields.get(5).type.list && fields.get(5).type.tableName.equals(List.of("T")), "Table reference");
        for (int i=3;i<6;i++) check(fields.get(i).type.thestring_ORwholeNumberORdecimalNumber.isEmpty(), "Nonprimitive isolation");
        from query=top.statement.get(2).from.orElseThrow();
        check(query.where.orElseThrow().compare.size()==2, "Multiple comparisons");
        check(query.where.orElseThrow().compare.get(1).findOne.isPresent(), "Nested where lookup");
        var names=query.return_.orElseThrow().returnName;
        check(names.size()==2 && names.get(0).name.equals("T"), "Multiple return names");
        check(names.get(0).field.equals(List.of("parent","title")), "Dotted field chain");
        check(names.get(1).name.equals("count") && names.get(1).field.isEmpty(), "Bare return name");
        check(parse("from T\n    return title").statement.get(0).from.orElseThrow().where.isEmpty(), "Return only, EOF without newline");
        check(parse("from T\n    where count=1\n").statement.get(0).from.orElseThrow().return_.isEmpty(), "Where only");
        check(parse("create table T\r\n\tstring title\r\n\r\nfrom T\r\n\treturn title\r\n").statement.size()==2, "CRLF and tabs");
        check(parse("from T\n    where count=1 return title\n").statement.get(0).from.orElseThrow().return_.isPresent(), "Optional clause newline in EBNF");
        for(String op : new String[]{"=","<",">","<>","<=",">="}) {
            check(parse("from T\n    where count"+op+"2\n").statement.get(0).from.orElseThrow().where.isPresent(), "Where operator "+op);
        }
        String[] badFields={"enum() x","enum(a,) x","enum(a b) x","enum(a x","enum a x",
                "enum(1) x","list T x","list<> x","list<T x","list<string> x","list<T,T> x",
                "string","T","string x extra","wholeNumber 1","decimalNumber x, y","return x"};
        for(String f:badFields) reject("create table T\n    "+f+"\n");
        String[] badPrograms={"create T\n    string x\n","create table\n    string x\n",
                "create table T\n","create table T\nstring x\n","create table T\n        string x\n",
                "create table T\n    string x\n        string y\n","from\n    return x\n",
                "from T\nreturn x\n","from T\n","from T return x\n","return x\n",
                "create table T\n    string x\ngarbage\n"};
        for(String source:badPrograms) reject(source);
        String[] badQueries={"where","where x=","where x=1,","where x=1 y=2","return",
                "return x,","return x.","return .x","return x..y","return 1","return x y",
                "return x\n    where x=1","where x=1\n    where y=2","return x\n    return y",
                "insert T","where x=1\n        return x"};
        for(String q:badQueries) reject("from T\n    "+q+"\n");
        for(String source:new String[]{"create table T\n    string x\n","from T\n    return x\n"}) {
            for(Token.TokenTypes missing:new Token.TokenTypes[]{Token.TokenTypes.INDENT,Token.TokenTypes.DEDENT}) {
                var tokens=new ArrayList<Token>();
                for(Token token:new Lexer(source).Lex()) if(token.Type!=missing) tokens.add(token);
                try {
                    new SharQLParser(tokens).sharQL();
                    throw new AssertionError("Accepted missing "+missing);
                } catch(SyntaxErrorException expected) { check(true,"Missing block delimiter"); }
            }
        }
        // Both clauses are optional in the supplied from grammar, but INDENT/DEDENT are required.
        var emptyFrom=List.of(new Token(Token.TokenTypes.FROM,1,0),
                new Token(Token.TokenTypes.IDENTIFIER,1,5,"T"),new Token(Token.TokenTypes.NEWLINE,1,6),
                new Token(Token.TokenTypes.INDENT,2,4),new Token(Token.TokenTypes.DEDENT,3,0));
        from empty=new SharQLParser(emptyFrom).sharQL().orElseThrow().statement.get(0).from.orElseThrow();
        check(empty.where.isEmpty() && empty.return_.isEmpty(),"Optional from clauses");
        var emptyCreate=List.of(new Token(Token.TokenTypes.CREATE,1,0),new Token(Token.TokenTypes.TABLE,1,7),
                new Token(Token.TokenTypes.IDENTIFIER,1,13,"T"),new Token(Token.TokenTypes.NEWLINE,1,14),
                new Token(Token.TokenTypes.INDENT,2,4),new Token(Token.TokenTypes.DEDENT,3,0));
        try {
            new SharQLParser(emptyCreate).sharQL();
            throw new AssertionError("Accepted empty create block");
        } catch(SyntaxErrorException expected) { check(true,"Create needs a field"); }
        System.out.println("Passed "+checks+" Assignment 5 checks.");
    }
}
