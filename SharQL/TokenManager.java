package SharQL;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Owns a snapshot of the token stream; lookahead never consumes input. */
public class TokenManager {
    private final List<Token> tokens;
    private int position;

    public TokenManager(List<Token> tokens) {
        Objects.requireNonNull(tokens, "tokens");
        this.tokens = new ArrayList<>(tokens);
        for (Token token : this.tokens) {
            Objects.requireNonNull(token, "tokens must not contain null");
        }
    }

    public Optional<Token> Peek(int offset) {
        if (offset < 0 || offset >= tokens.size() - position) {
            return Optional.empty();
        }
        return Optional.of(tokens.get(position + offset));
    }

    public Optional<Token> MatchAndRemove(Token.TokenTypes type) {
        Optional<Token> next = Peek(0);
        if (next.isPresent() && next.get().Type == type) {
            position++;
            return next;
        }
        return Optional.empty();
    }

    public boolean nextTwoTokensMatch(Token.TokenTypes first, Token.TokenTypes second) {
        return Peek(0).map(t -> t.Type == first).orElse(false)
                && Peek(1).map(t -> t.Type == second).orElse(false);
    }

    public boolean Done() {
        return position == tokens.size();
    }

    // At EOF, preserve the last known location for useful syntax diagnostics.
    // An entirely empty input begins at line 1, column 0, like the lexer.
    public int getCurrentLine() {
        return currentOrLast().map(t -> t.LineNumber).orElse(1);
    }

    public int getCurrentColumnNumber() {
        return currentOrLast().map(t -> t.ColumnNumber).orElse(0);
    }

    private Optional<Token> currentOrLast() {
        return tokens.isEmpty() ? Optional.empty()
                : Optional.of(tokens.get(Math.min(position, tokens.size() - 1)));
    }
}
