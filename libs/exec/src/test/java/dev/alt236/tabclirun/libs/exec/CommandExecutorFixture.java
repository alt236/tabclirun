package dev.alt236.tabclirun.libs.exec;

public class CommandExecutorFixture {
    public static void main(String[] args) {
        if ("stdout".equals(args[0])) {
            System.out.println("fixture-stdout");
            return;
        }

        System.out.println("fixture-stdout");
        System.err.println("fixture-stderr");

        if ("nonzero".equals(args[0])) {
            System.exit(7);
        }
    }
}
