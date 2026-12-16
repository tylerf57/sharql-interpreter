package SharQL;

/** Signed whole-number value. */
public final class WholeNumberInterpreterDataType extends InterpreterDataType {
    private final long value;
    public WholeNumberInterpreterDataType(long value) { this.value = value; }
    public long getValue() { return value; }
    @Override public String toString() { return Long.toString(value); }
}
