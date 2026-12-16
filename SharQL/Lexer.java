package SharQL;

import SharQL.TextManager;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;

/** Converts SharQL source into tokens, including indentation and source positions. */
public class Lexer {
    private final TextManager textManager;
    private final Map<String, Token.TokenTypes> keywords = new HashMap<>();
    private final Map<String, Token.TokenTypes> punctuation = new HashMap<>();
    // Lines begin at 1; columns begin at 0. A tab advances by four columns.
    private int lineNumber = 1;
    private int columnNumber = 0;
    private int indentationLevel = 0;
    private boolean atLineStart = true;
    private boolean finished = false;

    public Lexer(String text) {
        textManager = new TextManager(text);
        keywords.put("create", Token.TokenTypes.CREATE);
        keywords.put("table", Token.TokenTypes.TABLE);
        keywords.put("enum", Token.TokenTypes.ENUM);
        keywords.put("string", Token.TokenTypes.STRING);
        keywords.put("wholeNumber", Token.TokenTypes.WHOLENUMBER);
        keywords.put("decimalNumber", Token.TokenTypes.DECIMALNUMBER);
        keywords.put("list", Token.TokenTypes.LIST);
        keywords.put("insert", Token.TokenTypes.INSERT);
        keywords.put("findOne", Token.TokenTypes.FINDONE);
        keywords.put("delete", Token.TokenTypes.DELETE);
        keywords.put("from", Token.TokenTypes.FROM);
        keywords.put("where", Token.TokenTypes.WHERE);
        keywords.put("return", Token.TokenTypes.RETURN);

        punctuation.put("(", Token.TokenTypes.OPENPAREN);
        punctuation.put(")", Token.TokenTypes.CLOSEPAREN);
        punctuation.put(",", Token.TokenTypes.COMMA);
        punctuation.put("[", Token.TokenTypes.LEFTBRACE);
        punctuation.put("]", Token.TokenTypes.RIGHTBRACE);
        punctuation.put("=", Token.TokenTypes.EQUAL);
        punctuation.put("<", Token.TokenTypes.LESSTHAN);
        punctuation.put(">", Token.TokenTypes.GREATERTHAN);
        punctuation.put("<>", Token.TokenTypes.NOTEQUAL);
        punctuation.put("<=", Token.TokenTypes.LESSTHANEQUAL);
        punctuation.put(">=", Token.TokenTypes.GREATERTHANEQUAL);
        punctuation.put(".", Token.TokenTypes.DOT);
    }

    /** Consumes the input and closes any remaining indented blocks at EOF. */
    public LinkedList<Token> Lex() throws SyntaxErrorException {
        LinkedList<Token> tokens = new LinkedList<>();
        if (finished) {
            return tokens;
        }
        while (!textManager.isAtEnd()) {
            if (atLineStart) {
                readIndentation(tokens);
                if (textManager.isAtEnd()) {
                    break;
                }
            }
            char character = textManager.peekCharacter();
            if (isNewline(character)) {
                tokens.add(new Token(Token.TokenTypes.NEWLINE, lineNumber, columnNumber));
                readCharacter();
                atLineStart = true;
            } else if (character == ' ' || character == '\t') {
                readCharacter();
            } else if (startsWith("/*")) {
                readComment();
            } else if (Character.isLetter(character)) {
                tokens.add(readWord());
            } else if (Character.isDigit(character)
                    || (character == '.' && textManager.hasCharacter(1)
                        && Character.isDigit(textManager.peekCharacter(1)))) {
                tokens.add(readNumber());
            } else if (character == '"') {
                tokens.add(readQuotedString());
            } else {
                tokens.add(readPunctuation());
            }
        }
        // The parser expects the last statement to end before its block closes.
        if (!tokens.isEmpty() && tokens.getLast().Type != Token.TokenTypes.NEWLINE) {
            tokens.add(new Token(Token.TokenTypes.NEWLINE, lineNumber, columnNumber));
        }
        while (indentationLevel > 0) {
            tokens.add(new Token(Token.TokenTypes.DEDENT, lineNumber, columnNumber));
            indentationLevel--;
        }
        // Supplied lexer tests require a final newline after the closing dedents,
        // including an extra newline when the input already ends with one.
        if (!tokens.isEmpty()) {
            tokens.add(new Token(Token.TokenTypes.NEWLINE, lineNumber, columnNumber));
        }
        finished = true;
        return tokens;
    }

    /** Lowercase spelling used in the Writing a Lexer guide. */
    public LinkedList<Token> lex() throws SyntaxErrorException {
        return Lex();
    }

    /** Blank and comment-only lines do not open or close blocks. */
    private void readIndentation(LinkedList<Token> tokens) throws SyntaxErrorException {
        int spaces = 0;
        while (!textManager.isAtEnd()) {
            char character = textManager.peekCharacter();
            if (character == ' ' || character == '\t') {
                spaces += character == '\t' ? 4 : 1;
                readCharacter();
            } else if (startsWith("/*")) {
                readComment();
            } else {
                break;
            }
        }
        if (textManager.isAtEnd() || isNewline(textManager.peekCharacter())) {
            return;
        }
        if (spaces % 4 != 0) {
            throw new SyntaxErrorException(
                    "Indentation must be a multiple of four spaces", lineNumber, columnNumber);
        }
        int newLevel = spaces / 4;
        while (indentationLevel < newLevel) {
            tokens.add(new Token(Token.TokenTypes.INDENT, lineNumber, columnNumber));
            indentationLevel++;
        }
        while (indentationLevel > newLevel) {
            tokens.add(new Token(Token.TokenTypes.DEDENT, lineNumber, columnNumber));
            indentationLevel--;
        }
        atLineStart = false;
    }

    private Token readWord() {
        int startLine = lineNumber;
        int startColumn = columnNumber;
        StringBuilder word = new StringBuilder();
        while (!textManager.isAtEnd()
                && Character.isLetterOrDigit(textManager.peekCharacter())) {
            word.append(readCharacter());
        }
        String value = word.toString();
        Token.TokenTypes type = keywords.get(value);
        return type == null
                ? new Token(Token.TokenTypes.IDENTIFIER, startLine, startColumn, value)
                : new Token(type, startLine, startColumn);
    }

    /** Keeps the original spelling and avoids numeric overflow or rounding. */
    private Token readNumber() throws SyntaxErrorException {
        int startLine = lineNumber;
        int startColumn = columnNumber;
        boolean hasDecimalPoint = false;
        StringBuilder number = new StringBuilder();
        while (!textManager.isAtEnd()) {
            char character = textManager.peekCharacter();
            if (Character.isDigit(character)) {
                number.append(readCharacter());
            } else if (character == '.') {
                if (hasDecimalPoint) {
                    throw new SyntaxErrorException(
                            "A number cannot contain multiple decimal points",
                            lineNumber, columnNumber);
                }
                hasDecimalPoint = true;
                number.append(readCharacter());
            } else {
                break;
            }
        }
        return new Token(Token.TokenTypes.NUMBER, startLine, startColumn, number.toString());
    }

    /** Quotes delimit the value; backslashes are ordinary SharQL characters. */
    private Token readQuotedString() throws SyntaxErrorException {
        int startLine = lineNumber;
        int startColumn = columnNumber;
        StringBuilder value = new StringBuilder();
        readCharacter();
        while (!textManager.isAtEnd() && textManager.peekCharacter() != '"') {
            value.append(readCharacter());
        }
        if (textManager.isAtEnd()) {
            throw new SyntaxErrorException("Unterminated quoted string", startLine, startColumn);
        }
        readCharacter();
        return new Token(Token.TokenTypes.STRINGLITERAL, startLine, startColumn, value.toString());
    }

    /** Comments are not nested and end at the first closing delimiter. */
    private void readComment() throws SyntaxErrorException {
        int startLine = lineNumber;
        int startColumn = columnNumber;
        readCharacter();
        readCharacter();
        while (!textManager.isAtEnd()) {
            if (startsWith("*/")) {
                readCharacter();
                readCharacter();
                return;
            }
            readCharacter();
        }
        throw new SyntaxErrorException("Unterminated comment", startLine, startColumn);
    }

    /** Checks two-character operators before their one-character prefixes. */
    private Token readPunctuation() throws SyntaxErrorException {
        int startLine = lineNumber;
        int startColumn = columnNumber;
        String symbol = String.valueOf(textManager.peekCharacter());
        if (textManager.hasCharacter(1)) {
            String pair = symbol + textManager.peekCharacter(1);
            Token.TokenTypes pairType = punctuation.get(pair);
            if (pairType != null) {
                readCharacter();
                readCharacter();
                return new Token(pairType, startLine, startColumn);
            }
        }
        Token.TokenTypes type = punctuation.get(symbol);
        if (type == null) {
            throw new SyntaxErrorException(
                    "Unexpected character '" + symbol + "'", startLine, startColumn);
        }
        readCharacter();
        return new Token(type, startLine, startColumn);
    }

    private boolean startsWith(String pair) {
        return textManager.hasCharacter(1)
                && textManager.peekCharacter() == pair.charAt(0)
                && textManager.peekCharacter(1) == pair.charAt(1);
    }

    private boolean isNewline(char character) {
        return character == '\n' || character == '\r';
    }

    /** Centralizes position updates; CRLF is consumed as one logical newline. */
    private char readCharacter() {
        char character = textManager.getCharacter();
        if (character == '\r') {
            if (!textManager.isAtEnd() && textManager.peekCharacter() == '\n') {
                textManager.getCharacter();
            }
            character = '\n';
        }
        if (character == '\n') {
            lineNumber++;
            columnNumber = 0;
        } else {
            columnNumber += character == '\t' ? 4 : 1;
        }
        return character;
    }
}
