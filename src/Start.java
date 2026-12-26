import javax.swing.SwingUtilities;
import gui.InterestCalculatorGUI;
import updates.UpdateChecker;

public class Start {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            InterestCalculatorGUI window = new InterestCalculatorGUI();
            window.setVisible(true);
            UpdateChecker.checkOnStartup(window);
        });
    }
}