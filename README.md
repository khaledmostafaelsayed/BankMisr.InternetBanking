# BankMisr.InternetBanking

A Java 17 portfolio project that separates Selenium page objects from TestNG scenarios. Start with the [Maven build](pom.xml) to see the compiler target, dependencies and plugin versions.

## Project map

| Location | Purpose |
| --- | --- |
| [BaseTest](src/main/java/com/base/BaseTest.java) | Shared test base |
| [Page objects](src/main/java/com/pages/) | Login and local transfer pages |
| [Test suite](src/test/java/com/tests/Local_Transfer_TestSuite.java) | TestNG scenarios for the local transfer flow |
| [Utilities](src/main/java/com/utils/) | Reporting and screenshot helpers |

## Check Java settings offline

From the repository root, use JDK 17 or newer to run the [configuration check](tools/CheckJavaConfig.java).

```sh
java tools/CheckJavaConfig.java
```

It compares the numeric `maven.compiler.release` in the POM with the source, compliance and target levels in [Eclipse compiler settings](.settings/org.eclipse.jdt.core.prefs) and the single JavaSE runtime in [.classpath](.classpath). The current files print `Maven and Eclipse agree on Java 17.`

The optional `maven.compiler.testRelease` property must match the project release. The same rule applies to `release` and `testRelease` in the `maven-compiler-plugin` under `build/plugins` and `build/pluginManagement/plugins`. The checker inspects both the plugin configuration and every declared execution, even if its goal never runs. Use the same number or `${maven.compiler.release}`. The checker does not resolve other properties or inheritance.

A mismatch or missing file exits with status 1 and identifies the setting or file to inspect. For a missing `pom.xml` or `.classpath`, the checker names the missing file. For malformed XML it shows the line and column when available, without printing the XML or the absolute path. The check reads the committed configuration directly. It does not resolve Maven profiles, check the installed JDK version or launch a browser.

To test the checker itself, run the [configuration regression cases](tools/JavaConfigCases.java) from the repository root.

```sh
java tools/JavaConfigCases.java
```

The runner creates a temporary project, checks the exit code and message for each case, and removes its fixtures. It covers matching settings, duplicate Maven releases, a default JRE alongside a pinned runtime, a mismatched runtime, an unrelated Eclipse container, release settings for application and test code, and diagnostics for missing or malformed XML files. Expect `Passed 20 synthetic Java configuration cases.` on success.

## Inspect the build offline

From the repository root, start `jshell --execution local` with a JDK 17 installation. Paste the following lines to read the compiler target and direct dependency versions from the local POM. This runs without Maven, dependency downloads or a browser.

```java
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
var factory = DocumentBuilderFactory.newInstance();
factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
var pom = factory.newDocumentBuilder().parse(new File("pom.xml"));
var xpath = XPathFactory.newInstance().newXPath();
System.out.println("Java " + xpath.evaluate("/project/properties/maven.compiler.release", pom));
for (String id : List.of("selenium-java", "testng", "extentreports")) {
    String path = "/project/dependencies/dependency[artifactId='" + id + "']/version";
    System.out.println(id + " " + xpath.evaluate(path, pom));
}
```

The current POM declares Java 17, Selenium 4.39.0, TestNG 7.11.0 (provided scope) and ExtentReports 5.1.1. Type `/exit` to leave JShell.

[BaseTest](src/main/java/com/base/BaseTest.java) imports TestNG annotations and `ITestResult` from the main source set. The `provided` scope puts TestNG on the main compile and test classpaths without adding it as a transitive runtime dependency.

## Run the synthetic amount checks

From the repository root with JDK 17, run the [standalone cases](src/test/java/com/tests/offline/TransferAmountCases.java) directly.

```sh
java src/test/java/com/tests/offline/TransferAmountCases.java
```

The example accepts positive amounts written with ASCII digits and an optional decimal point followed by one or two digits. Leading zeros are allowed if the value is positive. The checks reject signs, missing whole digits, non-ASCII digits, whitespace, grouping separators and scientific notation. These rules apply only to the synthetic fixtures. They make no claims about bank policy.

In addition to the 23 named cases, the runner checks every one- and two-digit fraction with whole parts `0` and `7`. This covers both zero and positive amounts, including `0.00` (invalid) and `7.00` (valid). It also checks that appending a third decimal digit of zero is rejected, even for values like `7.500`.

The command prints `Passed 23 synthetic amount cases and fraction checks.` on success and exits with an error naming the failing case on a mismatch. It uses only the JDK and never starts Selenium. Other offline tests can reuse `TransferAmountCases.cases()`.

## Safe review

Treat the UI suite as potentially live. Maven's offline flag only controls dependency resolution. It does not prevent WebDriver from connecting to a remote site. Keep offline reviews to static checks and isolated tests with synthetic data. Never include credentials, customer data, screenshots or generated reports in a contribution.
