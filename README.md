# SharQL interpreter

A Java course project that tokenizes a query language, parses it into a syntax tree and executes it against typed tables in memory. Queries can filter rows and follow references across tables.

## Run the demo and tests

Use JDK 25 and a POSIX shell.

```sh
mkdir -p build
javac -d build SharQL/*.java SharQL/AST/*.java *SelfTest.java
java -cp build SharQL.InterpreterDemo
for test in *SelfTest.java; do java -cp build "${test%.java}" || exit 1; done
```

Pass a source file to the demo to run a custom program. [Query examples](Assignment8SelfTest.java) include filtering, nested references and invalid inputs.
