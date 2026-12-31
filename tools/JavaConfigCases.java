import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import javax.tools.ToolProvider;

/** Exercise the configuration check as a CLI, using only synthetic project files. */
public final class JavaConfigCases {
    private static final String RELEASE = "<maven.compiler.release>17</maven.compiler.release>";
    private static final String JRE = "org.eclipse.jdt.launching.JRE_CONTAINER";
    private static final String PINNED = container(JRE + "/JavaSE-17");

    private static String compilerPlugin(String release) {
        return compilerPlugin("release", release);
    }

    private static String compilerPlugin(String setting, String value) {
        return "<plugins><plugin><artifactId>maven-compiler-plugin</artifactId>"
                + "<configuration><" + setting + ">" + value + "</" + setting + "></configuration>"
                + "</plugin></plugins>";
    }

    private static String execution(String plugin, String goal, String setting, String value) {
        return "<plugins><plugin><artifactId>" + plugin + "</artifactId>"
                + "<executions><execution><id>default-" + goal + "</id><goals><goal>" + goal + "</goal></goals>"
                + "<configuration><" + setting + ">" + value + "</" + setting + "></configuration>"
                + "</execution></executions></plugin></plugins>";
    }

    private static String container(String path) {
        return "<classpathentry kind=\"con\" path=\"" + path + "\"/>";
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("java config ");
        Path prefs = root.resolve(".settings/org.eclipse.jdt.core.prefs");
        try {
            // Compile only the standalone checker once, outside the project build.
            var compiler = ToolProvider.getSystemJavaCompiler();
            if (compiler == null) {
                throw new IllegalStateException("Run the configuration cases with a JDK.");
            }
            Path checker = Path.of("tools", "CheckJavaConfig.java");
            if (compiler.run(null, null, null, "-proc:none", "-classpath", root.toString(),
                    "-d", root.toString(), checker.toString()) != 0) {
                throw new AssertionError("Could not compile CheckJavaConfig.java");
            }
            Files.createDirectory(prefs.getParent());
            Files.writeString(prefs, """
                    org.eclipse.jdt.core.compiler.source=17
                    org.eclipse.jdt.core.compiler.compliance=17
                    org.eclipse.jdt.core.compiler.codegen.targetPlatform=17
                    """);
            runChecker(root, "missing POM", 1, "Missing pom.xml");
            check(root, "aligned", RELEASE, PINNED, 0, "agree on Java 17");
            check(root, "duplicate release", RELEASE + "<maven.compiler.release>21</maven.compiler.release>",
                    PINNED, 1, "maven.compiler.release");
            check(root, "default and pinned", RELEASE, container(JRE) + PINNED, 1, ".classpath");
            check(root, "different runtime", RELEASE, container(JRE + "/JavaSE-21"), 1, ".classpath");
            check(root, "unrelated container", RELEASE, PINNED + container(JRE + "_OTHER"),
                    0, "agree on Java 17");
            check(root, "compiler override", RELEASE, PINNED, 1, "maven-compiler-plugin", compilerPlugin("21"));
            check(root, "managed override", RELEASE, PINNED, 1, "maven-compiler-plugin",
                    "<pluginManagement>" + compilerPlugin("21") + "</pluginManagement>");
            check(root, "property reference", RELEASE, PINNED, 0, "agree on Java 17",
                    compilerPlugin("${maven.compiler.release}"));
            check(root, "matching literal", RELEASE, PINNED, 0, "agree on Java 17", compilerPlugin("17"));
            check(root, "test release mismatch",
                    RELEASE + "<maven.compiler.testRelease>21</maven.compiler.testRelease>",
                    PINNED, 1, "maven.compiler.testRelease");
            check(root, "test release reference",
                    RELEASE + "<maven.compiler.testRelease>${maven.compiler.release}</maven.compiler.testRelease>",
                    PINNED, 0, "agree on Java 17");
            check(root, "test compiler override", RELEASE, PINNED, 1, "maven-compiler-plugin testRelease",
                    compilerPlugin("testRelease", "21"));
            check(root, "managed test compiler override", RELEASE, PINNED, 1, "maven-compiler-plugin",
                    "<pluginManagement>" + compilerPlugin("testRelease", "21") + "</pluginManagement>");
            check(root, "compile execution override", RELEASE, PINNED, 1, "maven-compiler-plugin release",
                    execution("maven-compiler-plugin", "compile", "release", "21"));
            check(root, "managed test execution override", RELEASE, PINNED, 1, "maven-compiler-plugin testRelease",
                    "<pluginManagement>" + execution("maven-compiler-plugin", "testCompile", "testRelease", "21")
                            + "</pluginManagement>");
            check(root, "aligned execution", RELEASE, PINNED, 0, "agree on Java 17",
                    execution("maven-compiler-plugin", "compile", "release", "${maven.compiler.release}"));
            check(root, "unrelated execution", RELEASE, PINNED, 0, "agree on Java 17",
                    execution("other-plugin", "compile", "release", "21"));
            check(root, "broken POM", RELEASE + "\n<fixture-marker>", PINNED, 1,
                    "Cannot parse pom.xml at line 2, column ");
            check(root, "broken classpath", RELEASE, PINNED + "\n<fixture-marker>", 1,
                    "Cannot parse .classpath at line 2, column ");
            System.out.println("Passed 20 synthetic Java configuration cases.");
        } finally {
            Files.deleteIfExists(root.resolve("CheckJavaConfig.class"));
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
        check(root, name, releases, containers, expectedExit, expectedText, "");
    }

    private static void check(Path root, String name, String releases, String containers,
                              int expectedExit, String expectedText, String build) throws Exception {
        Files.writeString(root.resolve("pom.xml"),
                "<project><properties>" + releases + "</properties><build>" + build + "</build></project>");
        Files.writeString(root.resolve(".classpath"), "<classpath>" + containers + "</classpath>");

        runChecker(root, name, expectedExit, expectedText);
    }

    private static void runChecker(Path root, String name, int expectedExit, String expectedText) throws Exception {
        // Keep each CLI invocation isolated so System.exit only ends that case.
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path output = root.resolve("output.txt");
        Process process = new ProcessBuilder(java.toString(), "-Dfile.encoding=UTF-8",
                "-cp", root.toString(), "CheckJavaConfig")
                .directory(root.toFile()).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor();
            throw new AssertionError("Timed out: " + name);
        }
        String message = Files.readString(output);
        if (message.contains("fixture-marker") || message.contains(root.toString())) {
            throw new AssertionError("Unexpected fixture details for " + name);
        }
        if (process.exitValue() != expectedExit || !message.contains(expectedText)) {
            throw new AssertionError("Unexpected result for " + name + " (exit " + process.exitValue() + ")");
        }
    }
}
