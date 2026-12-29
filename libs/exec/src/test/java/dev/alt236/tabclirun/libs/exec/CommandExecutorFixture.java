package dev.alt236.tabclirun.libs.exec;

public class CommandExecutorFixture {
    public static void main(String[] args) throws Exception {
        if ("await".equals(args[0])) {
            java.nio.file.Files.writeString(java.nio.file.Path.of(args[1]), "started");
            new java.util.concurrent.CountDownLatch(1).await();
            return;
        }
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
