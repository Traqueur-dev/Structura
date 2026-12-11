package fr.traqueur.structura;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.Properties;
import java.util.Scanner;
import java.util.logging.Logger;

/**
 * Checks GitHub for a newer release of Structura.
 *
 * <p>Structura no longer calls this on its own: loading the library makes no network request. A
 * dependency manager (Maven Central, Dependabot, Renovate) is the place to learn about new versions.</p>
 *
 * @deprecated a library should not reach the network on its own; this class will be removed in 3.0.0
 */
@Deprecated(since = "2.11.2", forRemoval = true)
public class Updater {

    private static final String VERSION_PROPERTY_FILE = "structura.properties";
    private static final URL URL_LATEST_RELEASE;
    private static final Logger LOGGER = Logger.getLogger("Structura");

    static {
        try {
            URL_LATEST_RELEASE = URI.create("https://api.github.com/repos/Traqueur-dev/Structura/releases/latest").toURL();
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Private constructor to prevent instantiation
     */
    private Updater() {}

    /**
     * Check if the plugin is up to date and log a warning if it's not
     */
    public static void checkUpdates() {
        String latest = Updater.fetchLatestVersion();
        if (latest != null && isOlder(getVersion(), latest)) {
            LOGGER.warning("The framework is not up to date, the latest version is " + latest);
        }
    }

    /**
     * Get the version of the plugin
     * @return The version of the plugin
     */
    public static String getVersion() {
        Properties prop = new Properties();
        try {
            prop.load(Updater.class.getClassLoader().getResourceAsStream(VERSION_PROPERTY_FILE));
            return prop.getProperty("version");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Check if the plugin is up to date
     * @return True if the plugin is up to date, false otherwise
     */
    public static boolean isUpToDate() {
        String latest = fetchLatestVersion();
        // A failed check is not a reason to call the framework outdated.
        return latest == null || !isOlder(getVersion(), latest);
    }

    /**
     * Compares two versions as versions, not as strings: a {@code v} prefix is ignored ({@code v2.9.0}
     * is the release tag of {@code 2.9.0}) and a local version newer than the published release (a
     * version published before its GitHub release, a snapshot) is not outdated.
     *
     * @return true when {@code current} is strictly older than {@code latest}
     */
    static boolean isOlder(String current, String latest) {
        int[] a = numbers(current);
        int[] b = numbers(latest);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return x < y;
            }
        }
        return false;
    }

    private static int[] numbers(String version) {
        String clean = version == null ? "" : version.trim().replaceFirst("^[vV]", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\d+(\\.\\d+)*").matcher(clean);
        if (!m.find()) {
            return new int[0];
        }
        return java.util.Arrays.stream(m.group().split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    /**
     * Get the latest version of the plugin
     * @return The latest version of the plugin
     */
    public static String fetchLatestVersion() {
        try {
            String responseString = getString();
            int tagNameIndex = responseString.indexOf("\"tag_name\"");
            int start = responseString.indexOf('\"', tagNameIndex + 10) + 1;
            int end = responseString.indexOf('\"', start);
            return responseString.substring(start, end);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Get the latest version of the plugin
     * @return The latest version of the plugin
     */
    private static String getString() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) Updater.URL_LATEST_RELEASE.openConnection();
        connection.setRequestMethod("GET");

        StringBuilder response = new StringBuilder();
        try (Scanner scanner = new Scanner(connection.getInputStream())) {
            while (scanner.hasNext()) {
                response.append(scanner.nextLine());
            }
        } finally {
            connection.disconnect();
        }

        return response.toString();
    }
}