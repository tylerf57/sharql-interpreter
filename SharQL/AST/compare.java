package SharQL.AST;

import java.util.Optional;

/** Reconstructed from the EBNF and the public fields used by supplied tests. */
public class compare {
    public String left;
    public compareOp thecompareOp;
    public Optional<String> NUMBER = Optional.empty();
    public Optional<String> STRINGLITERAL = Optional.empty();
    public Optional<String> IDENTIFIER = Optional.empty();
    public Optional<findOne> findOne = Optional.empty();
}
