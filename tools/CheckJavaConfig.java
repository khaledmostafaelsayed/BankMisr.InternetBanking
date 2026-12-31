import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathNodes;
import org.w3c.dom.Document;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/** Compare the checked-in Maven and Eclipse settings without loading project classes. */
public final class CheckJavaConfig {
    private static final String PREFS = ".settings/org.eclipse.jdt.core.prefs";

    public static void main(String[] args) {
        try {
            var xpath = XPathFactory.newDefaultInstance().newXPath();
            Document pom = readXml("pom.xml");
            XPathNodes releases = xpath.evaluateExpression(
                    "/project/properties/maven.compiler.release", pom, XPathNodes.class);
            if (releases.size() != 1) {
                throw new IllegalArgumentException("Expected exactly one maven.compiler.release in pom.xml");
            }
            String release = releases.get(0).getTextContent().strip();
            if (!release.matches("[1-9][0-9]*")) {
                throw new IllegalArgumentException("Expected a numeric maven.compiler.release in pom.xml");
            }

            XPathNodes testReleases = xpath.evaluateExpression(
                    "/project/properties/maven.compiler.testRelease", pom, XPathNodes.class);
            checkReleases(testReleases, release, "property");

            XPathNodes compilers = xpath.evaluateExpression(
                    "(/project/build/plugins | /project/build/pluginManagement/plugins)"
                            + "/plugin[normalize-space(artifactId)='maven-compiler-plugin'"
                            + " and (not(groupId) or normalize-space(groupId)='org.apache.maven.plugins')]",
                    pom, XPathNodes.class);
            for (var compiler : compilers) {
                XPathNodes overrides = xpath.evaluateExpression(
                        "(configuration | executions/execution/configuration)/*[self::release or self::testRelease]",
                        compiler, XPathNodes.class);
                checkReleases(overrides, release, "maven-compiler-plugin");
            }

            var settings = new Properties();
            try (var in = Files.newInputStream(Path.of(PREFS))) {
                settings.load(in);
            } catch (Exception e) {
                throw new IllegalArgumentException("Cannot read " + PREFS);
            }
            for (String suffix : List.of("source", "compliance", "codegen.targetPlatform")) {
                String key = "org.eclipse.jdt.core.compiler." + suffix;
                if (!release.equals(settings.getProperty(key))) {
                    throw new IllegalArgumentException("Expected Java " + release + " for " + key + " in " + PREFS);
                }
            }

            XPathNodes runtimes = xpath.evaluateExpression(
                    "/classpath/classpathentry[@kind='con' and ("
                            + "@path='org.eclipse.jdt.launching.JRE_CONTAINER' or "
                            + "starts-with(@path,'org.eclipse.jdt.launching.JRE_CONTAINER/'))]/@path",
                    readXml(".classpath"), XPathNodes.class);
            if (runtimes.size() != 1 || !runtimes.get(0).getNodeValue().endsWith("/JavaSE-" + release)) {
                throw new IllegalArgumentException("Expected exactly one JavaSE-" + release + " in .classpath");
            }
            System.out.println("Maven and Eclipse agree on Java " + release + ".");
        } catch (Exception e) {
            System.err.println(e instanceof IllegalArgumentException ? e.getMessage() : "Cannot check Java settings.");
            System.exit(1);
        }
    }

    private static void checkReleases(XPathNodes nodes, String release, String context) {
        for (var node : nodes) {
            String value = node.getTextContent().strip();
            if (!release.equals(value) && !"${maven.compiler.release}".equals(value)) {
                throw new IllegalArgumentException(
                        "Expected " + context + " " + node.getNodeName()
                                + " to match maven.compiler.release in pom.xml");
            }
        }
    }

    private static Document readXml(String file) {
        try (var in = Files.newInputStream(Path.of(file))) {
            var factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(in);
        } catch (NoSuchFileException e) {
            throw new IllegalArgumentException("Missing " + file);
        } catch (SAXParseException e) {
            // Parser messages can include file contents. Only report the location.
            String location = e.getLineNumber() > 0 && e.getColumnNumber() > 0
                    ? " at line " + e.getLineNumber() + ", column " + e.getColumnNumber() : "";
            throw new IllegalArgumentException("Cannot parse " + file + location);
        } catch (Exception e) {
            throw new IllegalArgumentException("Cannot read or parse " + file);
        }
    }
}
