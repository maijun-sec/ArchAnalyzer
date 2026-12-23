package com.example.overloads;

/** The caller that reaches every overload of the sample. */
public class Caller {

    public String run() {
        Printer printer = new Printer();
        Formatter formatter = new Formatter();
        StringBuilder out = new StringBuilder();
        out.append(printer.print(1));
        out.append(printer.print(2L));
        out.append(printer.print("three"));
        out.append(printer.print(new Object()));
        out.append(formatter.format("four", 4));
        out.append(formatter.format(5, "five"));
        out.append(new Box(6).describe());
        out.append(new Box("seven").describe());
        Holder holder = new Holder();
        int[] numbers = { 1, 2, 3 };
        out.append(holder.hold(numbers));
        return out.toString();
    }
}
