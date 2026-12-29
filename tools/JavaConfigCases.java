import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Exercise the configuration check as a CLI, using only synthetic project files. */
public final class JavaConfigCases {
    private static final String RELEASE = "<maven.compiler.release>17</maven.compiler.release>";
    private static final String JRE = "org.eclipse.jdt.launching.JRE_CONTAINER";
    private static final String PINNED = container(JRE + "/JavaSE-17");

    private static String container(String path) {
        return "<classpathentry kind=\"con\" path=\"" + path + "\"/>";
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("java config ");
        Path prefs = root.resolve(".settings/org.eclipse.jdt.core.prefs");
        try {
            Files.createDirectory(prefs.getParent());
            Files.writeString(prefs, """
                    org.eclipse.jdt.core.compiler.source=17
                    org.eclipse.jdt.core.compiler.compliance=17
                    org.eclipse.jdt.core.compiler.codegen.targetPlatform=17
                    """);
            check(root, "aligned", RELEASE, PINNED, 0, "agree on Java 17");
            check(root, "duplicate release", RELEASE + "<maven.compiler.release>21</maven.compiler.release>",
                    PINNED, 1, "maven.compiler.release");
            check(root, "default and pinned", RELEASE, container(JRE) + PINNED, 1, ".classpath");
            check(root, "different runtime", RELEASE, container(JRE + "/JavaSE-21"), 1, ".classpath");
            check(root, "unrelated container", RELEASE, PINNED + container(JRE + "_OTHER"),
                    0, "agree on Java 17");
            System.out.println("Passed 5 synthetic Java configuration cases.");
        } finally {
            Files.deleteIfExists(root.resolve("output.txt"));
            Files.deleteIfExists(root.resolve(".classpath"));
            Files.deleteIfExists(root.resolve("pom.xml"));
            Files.deleteIfExists(prefs);
            Files.deleteIfExists(prefs.getParent());
            Files.deleteIfExists(root);
        }
    }

    private static void check(Path root, String name, String releases, String containers,
                              int expectedExit, String expectedText) throws Exception {
        Files.writeString(root.resolve("pom.xml"),
                "<project><properties>" + releases + "</properties></project>");
        Files.writeString(root.resolve(".classpath"), "<classpath>" + containers + "</classpath>");

        // Isolate System.exit and resolve the checker before changing the working directory.
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path checker = Path.of("tools", "CheckJavaConfig.java").toAbsolutePath();
        Path output = root.resolve("output.txt");
        Process process = new ProcessBuilder(java.toString(), "-Dfile.encoding=UTF-8", checker.toString())
                .directory(root.toFile()).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor();
            throw new AssertionError("Timed out: " + name);
        }
        if (process.exitValue() != expectedExit || !Files.readString(output).contains(expectedText)) {
            throw new AssertionError("Unexpected result for " + name + " (exit " + process.exitValue() + ")");
        }
    }
}
