package SharQL;

import java.math.BigDecimal;
import java.util.Objects;

/** Decimal value stored exactly, avoiding binary floating-point rounding. */
public final class DecimalNumberInterpreterDataType extends InterpreterDataType {
    private final BigDecimal value;
    public DecimalNumberInterpreterDataType(BigDecimal value) {
        this.value = Objects.requireNonNull(value, "Decimal value must not be null");
    }
    public DecimalNumberInterpreterDataType(String value) { this(new BigDecimal(value)); }
    public DecimalNumberInterpreterDataType(double value) { this(BigDecimal.valueOf(value)); }
    public BigDecimal getValue() { return value; }
    @Override public String toString() { return value.toPlainString(); }
}
