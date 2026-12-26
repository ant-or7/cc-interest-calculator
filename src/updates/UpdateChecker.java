package updates;

import java.awt.Desktop;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public final class UpdateChecker {
    public static final String CURRENT_VERSION = "1.0.0";
    // Set this to the GitHub owner and repository, for example "owner/repository".
    private static final String GITHUB_REPOSITORY = "ant-or7/cc-interest-calculator";
    private static final Pattern TAG = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");

    private UpdateChecker() {}

    public static void checkOnStartup(JFrame parent) {
        if (GITHUB_REPOSITORY.isBlank()) return;
        URI endpoint = URI.create("https://api.github.com/repos/" + GITHUB_REPOSITORY + "/releases/latest");
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(12))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CC-Interest-Calculator/" + CURRENT_VERSION)
                .GET().build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) return;
                    Matcher tag = TAG.matcher(response.body());
                    if (!tag.find()) return;
                    String latest = tag.group(1);
                    if (isNewer(latest, CURRENT_VERSION)) {
                        SwingUtilities.invokeLater(() -> showUpdate(parent, latest));
                    }
                })
                .exceptionally(error -> null);
    }

    static boolean isNewer(String candidate, String current) {
        String[] a = candidate.replaceFirst("^[vV]", "").split("\\.", -1);
        String[] b = current.replaceFirst("^[vV]", "").split("\\.", -1);
        if (a.length != 3 || b.length != 3) return false;
        try {
            for (int i = 0; i < 3; i++) {
                int left = Integer.parseInt(a[i]);
                int right = Integer.parseInt(b[i]);
                if (left < 0 || right < 0) return false;
                if (left != right) return left > right;
            }
        } catch (NumberFormatException ignored) {
            return false;
        }
        return false;
    }

    private static void showUpdate(JFrame parent, String latest) {
        int choice = JOptionPane.showConfirmDialog(parent,
                "Version " + latest + " is available. Open the release page to download it?",
                "Update available", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) return;
        try {
            Desktop.getDesktop().browse(URI.create("https://github.com/" + GITHUB_REPOSITORY + "/releases/latest"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(parent, "Could not open the release page.",
                    "Update", JOptionPane.INFORMATION_MESSAGE);
        }
    }
}