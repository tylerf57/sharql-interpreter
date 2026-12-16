package SharQL;

import java.util.Objects;

/** Token contract reconstructed from the supplied lexer. */
public class Token {
    public enum TokenTypes {
        CREATE, TABLE, ENUM, STRING, WHOLENUMBER, DECIMALNUMBER, LIST,
        INSERT, FINDONE, DELETE, FROM, WHERE, RETURN,
        OPENPAREN, CLOSEPAREN, COMMA, LEFTBRACE, RIGHTBRACE,
        EQUAL, LESSTHAN, GREATERTHAN, NOTEQUAL, LESSTHANEQUAL,
        GREATERTHANEQUAL, DOT, NEWLINE, INDENT, DEDENT,
        IDENTIFIER, NUMBER, STRINGLITERAL
    }

    public final TokenTypes Type;
    public final int LineNumber;
    public final int ColumnNumber;
    public final String Value;

    public Token(TokenTypes type, int lineNumber, int columnNumber) {
        this(type, lineNumber, columnNumber, "");
    }

    public Token(TokenTypes type, int lineNumber, int columnNumber, String value) {
        Type = Objects.requireNonNull(type, "type");
        LineNumber = lineNumber;
        ColumnNumber = columnNumber;
        Value = Objects.requireNonNull(value, "value");
    }

    @Override
    public String toString() {
        return Type + (Value.isEmpty() ? "" : "(" + Value + ")");
    }
}
