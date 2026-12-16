package SharQL;

import SharQL.AST.*;
import java.util.List;
import java.util.Optional;

/** Recursive-descent parser for Assignments 3 through 5; builds an AST without execution. */
public class Parser {
    private final TokenManager tokenManager;

    public Parser(List<Token> tokens) {
        tokenManager = new TokenManager(tokens);
    }

    /** Temporary entry point: parse one findOne instead of the full sharQL rule. */
    public findOne parse() throws SyntaxErrorException {
        findOne result = findone().orElseThrow(() -> error("Expected 'findOne'"));
        // The findOne rule itself requires no newline. Accept lexer terminators.
        if (tokenManager.Peek(0).map(t -> t.Type == Token.TokenTypes.NEWLINE).orElse(false)) {
            RequireNewLine();
        }
        if (!tokenManager.Done()) {
            throw error("Unexpected token after findOne expression");
        }
        return result;
    }

    /** Entry point required by the supplied Parser1 tests. */
    public findOne parser1Test() throws SyntaxErrorException {
        return parse();
    }

    /** Parses the complete sharQL program, consuming every token. */
    public Optional<sharQL> sharQL() throws SyntaxErrorException {
        skipNewlines();
        if (tokenManager.Done()) return Optional.empty();
        sharQL node = new sharQL();
        do {
            node.statement.add(statement().orElseThrow(
                    () -> error("Expected create, insert, delete, or from")));
            skipNewlines();
        } while (!tokenManager.Done());
        return Optional.of(node);
    }

    // statement = create | insert | delete | from
    private Optional<statement> statement() throws SyntaxErrorException {
        statement node = new statement();
        node.create = create();
        if (node.create.isPresent()) return Optional.of(node);
        node.insert = insert();
        if (node.insert.isPresent()) return Optional.of(node);
        node.delete = delete();
        if (node.delete.isPresent()) return Optional.of(node);
        node.from = from();
        return node.from.isPresent() ? Optional.of(node) : Optional.empty();
    }

    // from = "from" IDENTIFIER NEWLINE INDENT where? NEWLINE? return? NEWLINE* DEDENT
    private Optional<from> from() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.FROM).isEmpty()) return Optional.empty();
        from node = new from();
        node.name = require(Token.TokenTypes.IDENTIFIER, "Expected table name after from").Value;
        RequireNewLine();
        require(Token.TokenTypes.INDENT, "Expected an indented from block");
        node.where = where();
        tokenManager.MatchAndRemove(Token.TokenTypes.NEWLINE);
        node.return_ = returnClause();
        skipNewlines();
        require(Token.TokenTypes.DEDENT, "Expected end of from block after where/return clauses");
        return Optional.of(node);
    }

    // where = "where" compare ("," compare)*
    private Optional<where> where() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.WHERE).isEmpty()) return Optional.empty();
        where node = new where();
        node.compare.add(comparison().orElseThrow(() -> error("Expected comparison after where")));
        while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            node.compare.add(comparison().orElseThrow(() -> error("Expected comparison after ','")));
        }
        return Optional.of(node);
    }

    // return = "return" returnName ("," returnName)*
    private Optional<return_> returnClause() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.RETURN).isEmpty()) return Optional.empty();
        return_ node = new return_();
        node.returnName.add(returnName().orElseThrow(() -> error("Expected name after return")));
        while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            node.returnName.add(returnName().orElseThrow(() -> error("Expected return name after ','")));
        }
        return Optional.of(node);
    }

    // returnName = IDENTIFIER ("." IDENTIFIER)*
    private Optional<returnName> returnName() throws SyntaxErrorException {
        Optional<Token> name = tokenManager.MatchAndRemove(Token.TokenTypes.IDENTIFIER);
        if (name.isEmpty()) return Optional.empty();
        returnName node = new returnName();
        node.name = name.get().Value;
        while (tokenManager.MatchAndRemove(Token.TokenTypes.DOT).isPresent()) {
            node.field.add(require(Token.TokenTypes.IDENTIFIER, "Expected field name after '.'").Value);
        }
        return Optional.of(node);
    }

    // create = "create" "table" IDENTIFIER NEWLINE INDENT (field NEWLINE)+ NEWLINE* DEDENT
    private Optional<create> create() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.CREATE).isEmpty()) return Optional.empty();
        require(Token.TokenTypes.TABLE, "Expected table after create");
        create node = new create();
        node.name = require(Token.TokenTypes.IDENTIFIER, "Expected table name after create table").Value;
        RequireNewLine();
        require(Token.TokenTypes.INDENT, "Expected an indented field block");
        do {
            node.field.add(field().orElseThrow(() -> error("Expected a field declaration")));
            RequireNewLine();
        } while (!at(Token.TokenTypes.DEDENT));
        require(Token.TokenTypes.DEDENT, "Expected end of create block");
        return Optional.of(node);
    }

    // field = type IDENTIFIER
    private Optional<field> field() throws SyntaxErrorException {
        Optional<type> fieldType = type();
        if (fieldType.isEmpty()) return Optional.empty();
        field node = new field();
        node.type = fieldType.get();
        node.name = require(Token.TokenTypes.IDENTIFIER, "Expected field name after type").Value;
        return Optional.of(node);
    }

    // type = "enum" "(" IDENTIFIER ("," IDENTIFIER)* ")" | "string" |
    //        "wholeNumber" | "decimalNumber" | "list" "<" IDENTIFIER ">" | IDENTIFIER
    private Optional<type> type() throws SyntaxErrorException {
        Optional<Token> next = tokenManager.Peek(0);
        if (next.isEmpty()) return Optional.empty();
        type node = new type();
        switch (next.get().Type) {
            case ENUM -> {
                tokenManager.MatchAndRemove(Token.TokenTypes.ENUM);
                node.enum_ = true;
                require(Token.TokenTypes.OPENPAREN, "Expected '(' after enum");
                node.enumValue.add(require(Token.TokenTypes.IDENTIFIER, "Expected an enum value").Value);
                while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
                    node.enumValue.add(require(Token.TokenTypes.IDENTIFIER, "Expected enum value after ','").Value);
                }
                require(Token.TokenTypes.CLOSEPAREN, "Expected ')' after enum values");
            }
            case STRING, WHOLENUMBER, DECIMALNUMBER -> {
                tokenManager.MatchAndRemove(next.get().Type);
                node.thestring_ORwholeNumberORdecimalNumber = Optional.of(switch (next.get().Type) {
                    case STRING -> string_ORwholeNumberORdecimalNumber.string_;
                    case WHOLENUMBER -> string_ORwholeNumberORdecimalNumber.wholeNumber;
                    default -> string_ORwholeNumberORdecimalNumber.decimalNumber;
                });
            }
            case LIST -> {
                tokenManager.MatchAndRemove(Token.TokenTypes.LIST);
                node.list = true;
                require(Token.TokenTypes.LESSTHAN, "Expected '<' after list");
                node.tableName.add(require(Token.TokenTypes.IDENTIFIER, "Expected table name in list type").Value);
                require(Token.TokenTypes.GREATERTHAN, "Expected '>' after list table name");
            }
            case IDENTIFIER -> node.tableName.add(
                    tokenManager.MatchAndRemove(Token.TokenTypes.IDENTIFIER).orElseThrow().Value);
            default -> { return Optional.empty(); }
        }
        return Optional.of(node);
    }

    // insert = "insert" IDENTIFIER NEWLINE INDENT (values NEWLINE)+ NEWLINE* DEDENT
    private Optional<insert> insert() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.INSERT).isEmpty()) {
            return Optional.empty();
        }
        insert node = new insert();
        node.name = require(Token.TokenTypes.IDENTIFIER, "Expected table name after insert").Value;
        RequireNewLine();
        require(Token.TokenTypes.INDENT, "Expected an indented insert block");
        do {
            node.values.add(values().orElseThrow(() -> error("Expected an insert row")));
            RequireNewLine();
        } while (!at(Token.TokenTypes.DEDENT));
        require(Token.TokenTypes.DEDENT, "Expected end of insert block");
        return Optional.of(node);
    }

    // delete = "delete" IDENTIFIER NEWLINE INDENT ((values | findOne) NEWLINE)+ NEWLINE* DEDENT
    private Optional<delete> delete() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.DELETE).isEmpty()) {
            return Optional.empty();
        }
        delete node = new delete();
        node.name = require(Token.TokenTypes.IDENTIFIER, "Expected table name after delete").Value;
        RequireNewLine();
        require(Token.TokenTypes.INDENT, "Expected an indented delete block");
        do {
            if (at(Token.TokenTypes.FINDONE)) {
                findOne first = findone().orElseThrow();
                if (at(Token.TokenTypes.COMMA)) {
                    // A lookup followed by a comma starts a values row.
                    value item = new value();
                    item.findOne = Optional.of(first);
                    values row = new values();
                    row.value.add(item);
                    remainingValues(row);
                    node.values.add(row);
                } else {
                    node.findOne.add(first);
                }
            } else {
                node.values.add(values().orElseThrow(() -> error("Expected a delete row or findOne")));
            }
            RequireNewLine();
        } while (!at(Token.TokenTypes.DEDENT));
        require(Token.TokenTypes.DEDENT, "Expected end of delete block");
        return Optional.of(node);
    }

    // values = value ("," value)*
    private Optional<values> values() throws SyntaxErrorException {
        Optional<value> first = value();
        if (first.isEmpty()) return Optional.empty();
        values node = new values();
        node.value.add(first.get());
        remainingValues(node);
        return Optional.of(node);
    }

    private void remainingValues(values node) throws SyntaxErrorException {
        while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            node.value.add(value().orElseThrow(() -> error("Expected a value after ','")));
        }
    }

    // value = NUMBER | STRINGLITERAL | IDENTIFIER | findOne | valueList
    private Optional<value> value() throws SyntaxErrorException {
        Optional<Token> next = tokenManager.Peek(0);
        if (next.isEmpty()) return Optional.empty();
        value node = new value();
        switch (next.get().Type) {
            case NUMBER -> node.NUMBER = Optional.of(tokenManager.MatchAndRemove(Token.TokenTypes.NUMBER).orElseThrow().Value);
            case STRINGLITERAL -> node.STRINGLITERAL = Optional.of(tokenManager.MatchAndRemove(Token.TokenTypes.STRINGLITERAL).orElseThrow().Value);
            case IDENTIFIER -> node.name = Optional.of(tokenManager.MatchAndRemove(Token.TokenTypes.IDENTIFIER).orElseThrow().Value);
            case FINDONE -> node.findOne = findone();
            case LEFTBRACE -> node.valueList = valueList();
            default -> { return Optional.empty(); }
        }
        return Optional.of(node);
    }

    // valueList = "[" findOne? ("," findOne)* "]"
    private Optional<valueList> valueList() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.LEFTBRACE).isEmpty()) {
            return Optional.empty();
        }
        valueList node = new valueList();
        findone().ifPresent(node.findOne::add);
        while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            node.findOne.add(findone().orElseThrow(() -> error("Expected findOne after ',' in list")));
        }
        require(Token.TokenTypes.RIGHTBRACE, "Expected ']' after value list");
        return Optional.of(node);
    }

    private boolean at(Token.TokenTypes type) {
        return tokenManager.Peek(0).map(t -> t.Type == type).orElse(false);
    }

    private void skipNewlines() {
        while (tokenManager.MatchAndRemove(Token.TokenTypes.NEWLINE).isPresent()) {
            // Blank lines and lexer terminators carry no AST data.
        }
    }

    // findOne = "findOne" "(" compare ("," compare)* ")"
    private Optional<findOne> findone() throws SyntaxErrorException {
        if (tokenManager.MatchAndRemove(Token.TokenTypes.FINDONE).isEmpty()) {
            return Optional.empty();
        }
        require(Token.TokenTypes.OPENPAREN, "Expected '(' after 'findOne'");
        findOne node = new findOne();
        node.compare.add(comparison().orElseThrow(
                () -> error("Expected a comparison in findOne")));
        while (tokenManager.MatchAndRemove(Token.TokenTypes.COMMA).isPresent()) {
            node.compare.add(comparison().orElseThrow(
                    () -> error("Expected a comparison after ','")));
        }
        require(Token.TokenTypes.CLOSEPAREN, "Expected ')' after comparisons");
        return Optional.of(node);
    }

    // compare = IDENTIFIER ("=" | "<" | ">" | "<>" | "<=" | ">=")
    //           (NUMBER | STRINGLITERAL | IDENTIFIER | findOne)
    private Optional<compare> comparison() throws SyntaxErrorException {
        Optional<Token> left = tokenManager.MatchAndRemove(Token.TokenTypes.IDENTIFIER);
        if (left.isEmpty()) {
            return Optional.empty();
        }
        compare node = new compare();
        node.left = left.get().Value;
        node.thecompareOp = comparisonOperator();
        Optional<Token> right = tokenManager.Peek(0);
        if (right.isEmpty()) {
            throw error("Expected a number, string, identifier, or findOne after operator");
        }
        Token token = right.get();
        switch (token.Type) {
            case NUMBER -> {
                tokenManager.MatchAndRemove(Token.TokenTypes.NUMBER);
                node.NUMBER = Optional.of(token.Value);
            }
            case STRINGLITERAL -> {
                tokenManager.MatchAndRemove(Token.TokenTypes.STRINGLITERAL);
                node.STRINGLITERAL = Optional.of(token.Value);
            }
            case IDENTIFIER -> {
                tokenManager.MatchAndRemove(Token.TokenTypes.IDENTIFIER);
                node.IDENTIFIER = Optional.of(token.Value);
            }
            case FINDONE -> node.findOne = findone();
            default -> throw error("Expected a number, string, identifier, or findOne after operator");
        }
        return Optional.of(node);
    }

    private compareOp comparisonOperator() throws SyntaxErrorException {
        Token next = tokenManager.Peek(0).orElseThrow(
                () -> error("Expected a comparison operator"));
        compareOp operator = switch (next.Type) {
            case EQUAL -> compareOp.equal;
            case LESSTHAN -> compareOp.lessThan;
            case GREATERTHAN -> compareOp.greaterThan;
            case NOTEQUAL -> compareOp.notEqual;
            case LESSTHANEQUAL -> compareOp.lessThanEqual;
            case GREATERTHANEQUAL -> compareOp.greaterThanEqual;
            default -> throw error("Expected '=', '<', '>', '<>', '<=', or '>='");
        };
        tokenManager.MatchAndRemove(next.Type);
        return operator;
    }

    /** Requires one newline, then consumes any additional newlines. */
    private void RequireNewLine() throws SyntaxErrorException {
        require(Token.TokenTypes.NEWLINE, "Expected a newline");
        while (tokenManager.MatchAndRemove(Token.TokenTypes.NEWLINE).isPresent()) {
            // Consecutive blank lines are permitted.
        }
    }

    private Token require(Token.TokenTypes type, String message) throws SyntaxErrorException {
        return tokenManager.MatchAndRemove(type).orElseThrow(() -> error(message));
    }

    private SyntaxErrorException error(String message) {
        return new SyntaxErrorException(message,
                tokenManager.getCurrentLine(), tokenManager.getCurrentColumnNumber());
    }
}
