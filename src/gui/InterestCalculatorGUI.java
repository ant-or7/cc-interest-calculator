package gui;

import javax.swing.*;
import javax.swing.border.Border;
import javax.imageio.ImageIO;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import entity.InterestCalculation;
import entity.Transaction;

/**
 * CC Interest Calculator, designed after Apple's apps:
 *  - clarity: one accent colour (system blue), generous spacing, plain language
 *  - content first: the total interest is the biggest thing on screen; chrome stays quiet
 *  - subtle depth: soft layered shadows and hairline borders instead of heavy frames
 *  - familiar controls: grouped rows, text-style buttons, thin overlay-style scrollbars
 *
 * Only the look changed. The calculation (sorting, merging same-date rows,
 * slab days, Calculator.interest()) is the same as before.
 */
public class InterestCalculatorGUI extends JFrame {

    // Ask Java for smooth text. Has to be set before the first Swing component exists.
    static {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
    }

    // ---------- Palette: Apple "system" light-mode colours ----------
    private static final Color BG              = new Color(0xF5, 0xF5, 0xF7); // window background
    private static final Color SURFACE         = Color.WHITE;                  // cards sit on top of BG
    private static final Color LABEL           = new Color(0x1D, 0x1D, 0x1F); // primary text (not pure black)
    // Contrast notes (WCAG AA wants 4.5:1 for normal-size text):
    //   SECONDARY on BG 4.66, white on ACCENT 4.70, ACCENT_TEXT on BG 5.11, ERROR_TEXT on white 5.38
    private static final Color SECONDARY       = new Color(0x6E, 0x6E, 0x73); // secondary text
    private static final Color TERTIARY        = SECONDARY;                    // footnotes: as light as text can go and stay readable; smaller size sets them apart
    private static final Color PLACEHOLDER     = SECONDARY;
    private static final Color SEPARATOR       = new Color(0xEC, 0xEC, 0xF0); // hairlines on white
    private static final Color FIELD_FILL      = new Color(0xF2, 0xF2, 0xF7);
    private static final Color FIELD_BORDER    = new Color(0x8E, 0x8E, 0x93); // text-field edge: 3.3:1 on white (3:1 needed)
    private static final Color ACCENT          = new Color(0x00, 0x71, 0xE3); // blue fill: white text on it stays readable
    private static final Color ACCENT_TEXT     = new Color(0x00, 0x66, 0xCC); // blue used as text colour (links, + symbol)
    private static final Color ACCENT_HOVER    = new Color(0x00, 0x66, 0xCC);
    private static final Color ACCENT_PRESSED  = new Color(0x00, 0x58, 0xB0);
    private static final Color ACCENT_DISABLED = new Color(0xA9, 0xCE, 0xF7);
    private static final Color DESTRUCTIVE     = new Color(0xFF, 0x3B, 0x30); // system red (icons and rings)
    private static final Color ERROR_TEXT      = new Color(0xD7, 0x00, 0x15); // darker red for readable error text
    private static final Color DISABLED_TEXT   = new Color(0xC7, 0xC7, 0xCC);
    private static final Color SELECTION       = new Color(0xE5, 0xF1, 0xFF);
    private static final Color PILL_HOVER      = new Color(0xE8, 0xE8, 0xED);
    private static final Color PILL_PRESSED    = new Color(0xDE, 0xDE, 0xE4);

    // ---------- Typeface ----------
    // Apple's own font (SF Pro) is not on Windows, so we pick the closest one that is really
    // installed, checking once at startup. Segoe UI on Windows, Helvetica Neue on a Mac,
    // and the logical sans-serif font (always available) as the last resort.
    private static final String UI_FONT_NAME = resolveUiFontName();

    private static String resolveUiFontName() {
        String[] preferred = {"SF Pro Text", "Helvetica Neue", "Segoe UI"};
        Set<String> installed = new HashSet<>();
        for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            installed.add(name.toLowerCase(Locale.ROOT));
        }
        for (String name : preferred) {
            if (installed.contains(name.toLowerCase(Locale.ROOT))) {
                return name;
            }
        }
        return Font.SANS_SERIF;
    }

    // Large text gets slightly tighter letter spacing (-0.02em); at this size default spacing looks loose.
    private static final Font FONT_TITLE   = tracked(new Font(UI_FONT_NAME, Font.BOLD, 32), -0.02f);
    private static final Font FONT_SECTION = new Font(UI_FONT_NAME, Font.BOLD, 16);
    private static final Font FONT_BODY    = new Font(UI_FONT_NAME, Font.PLAIN, 17);
    private static final Font FONT_BODY_B  = new Font(UI_FONT_NAME, Font.BOLD, 17);
    private static final Font FONT_SMALL   = new Font(UI_FONT_NAME, Font.PLAIN, 14);
    private static final Font FONT_SMALL_B = new Font(UI_FONT_NAME, Font.BOLD, 14);
    private static final Font FONT_TABLE_S = new Font(UI_FONT_NAME, Font.PLAIN, 16);
    private static final Font FONT_STAT_BIG = tracked(new Font(UI_FONT_NAME, Font.BOLD, 30), -0.02f);
    private static final Font FONT_STAT     = new Font(UI_FONT_NAME, Font.PLAIN, 21);

    private static Font tracked(Font font, float tracking) {
        return font.deriveFont(java.util.Map.of(java.awt.font.TextAttribute.TRACKING, tracking));
    }

    // ---------- Windows "Animation effects" setting (Settings > Accessibility > Visual effects) ----------
    // Java can't read it directly, so a background thread asks Windows once at startup (~0.4 s).
    // Until the answer arrives, animations stay on. When the setting is off, the Calculate button
    // keeps its colour changes but skips the grow / shine motion.
    private static volatile boolean reduceMotion = false;

    private static void detectReducedMotion() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows")) return;
        Thread t = new Thread(() -> {
            try {
                Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command",
                        "Add-Type -AssemblyName PresentationFramework; [System.Windows.SystemParameters]::ClientAreaAnimation")
                        .redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes()).trim();
                if (p.waitFor() == 0 && out.equalsIgnoreCase("False")) reduceMotion = true;
            } catch (Exception ignored) {
                // Can't tell: keep animations on.
            }
        }, "reduced-motion-check");
        t.setDaemon(true);
        t.start();
    }

    // false = 156,236.18 (1,000s)   true = 1,56,236.18 (lakh / crore style)
    // The app targets South Asian users; group large balances as 1,00,000.
    private static final boolean SOUTH_ASIAN_GROUPING = true;
    private static BufferedImage ICON_ARTWORK;
    private static boolean ICON_ARTWORK_LOOKED_UP;

    // ---------- State ----------
    private AppleTextField rateField;
    private AppleTextField endDateField;
    private JTable table;
    private DefaultTableModel tableModel;
    private IconPill removeButton;
    private AppleButton calcButton;

    private CardLayout resultCards;
    private JPanel resultHost;
    private String shownCard = CARD_EMPTY;
    private FadePanel resultFade;
    private JLabel errorMessageLabel;
    private boolean hasResult;
    private String resultInputs;      // the inputs the shown result was calculated from
    private String lastSeenInputs;    // the inputs at the last check, to ignore events that changed nothing
    private boolean inputCheckPending;
    private JLabel totalLabel;
    private JLabel finalCapitalLabel;
    private JLabel totalDaysLabel;
    private DefaultTableModel resultModel;

    // STRICT: reject dates that don't exist (e.g. 31-04-2025) instead of silently changing them.
    // STRICT needs "uuuu" (plain year); with "yyyy" it would also demand an era and reject every date.
    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final String DATE_PLACEHOLDER = "dd-MM-yyyy";

    private static final String CARD_EMPTY = "empty", CARD_RESULT = "result", CARD_ERROR = "error";
    /** How visible an out-of-date result stays: readable, but clearly not current. */
    private static final float STALE_ALPHA = 0.4f;

    public InterestCalculatorGUI() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) { }
        detectReducedMotion();

        setTitle("CC Interest Calculator");
        List<Image> appIcons = new ArrayList<>();
        for (int iconSize : new int[]{16, 32, 64, 128}) {
            Image icon = buildAppIcon(iconSize);
            if (icon != null) appIcons.add(icon);
        }
        setIconImages(appIcons);
        setSize(1080, 760);
        setMinimumSize(new Dimension(1000, 680));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout());

        calcButton = new AppleButton("Calculate interest", AppleButton.Kind.FILLED);
        calcButton.addActionListener(e -> calculate());
        calcButton.setToolTipText("Calculate simple interest using actual days and a 365-day year (Ctrl+Enter)");
        calcButton.getAccessibleContext().setAccessibleDescription(calcButton.getToolTipText());
        getRootPane().setDefaultButton(calcButton);

        // One shared grid: title + Loan terms on top, Transactions + Result below.
        // A single layout pass (no split pane, no resize listeners) keeps resizing smooth.
        add(new Dashboard(buildTitle(), buildTermsSection(), buildLeftColumn(), buildRightColumn()),
                BorderLayout.CENTER);
        installKeyboardShortcuts();

        add(buildFooter(), BorderLayout.SOUTH);

        onTextChange(rateField, this::inputsChanged);
        onTextChange(endDateField, this::inputsChanged);
        lastSeenInputs = currentInputs();
    }

    // =====================================================================
    //  Building blocks
    // =====================================================================

    /** A white rounded surface with a soft shadow and a hairline edge. */
    private static class Card extends JPanel {
        static final int S = 5;       // room reserved around the card for the shadow
        private static final int R = 14;  // corner radius

        Card(LayoutManager layout, int pad) {
            super(layout);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(S + pad, S + pad, S + pad + 1, S + pad));
        }

        // ---- Fast painting: a "nine-slice" -------------------------------------------------
        // Drawing a big anti-aliased shadow + rounded rectangle every frame is expensive (it was
        // ~75% of the time spent while resizing). Instead the card is drawn ONCE into a small image,
        // and every repaint just copies its 4 corners, stretches its 4 edges and fills the middle.
        // Example: a 600x400 card = 4 tiny corner copies + 4 thin strips + 1 flat rectangle.
        private static final int K = S + R;        // corner size (logical px)
        private static final int W0 = 2 * K + 1;   // size of the cached sample card
        private static final int H0 = 2 * K + 2;
        private static final java.util.Map<Integer, BufferedImage> SLICES = new java.util.HashMap<>();

        /** The card artwork: soft shadow, white body, hairline edge. Same look at any size. */
        private static void drawCard(Graphics2D g2, int w, int h) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int bw = w - 2 * S;
            int bh = h - 2 * S - 1;

            // Depth: four thin rings that fade outward (alpha 20, 15, 10, 5)
            g2.setStroke(new BasicStroke(1f));
            for (int i = 1; i <= 4; i++) {
                g2.setColor(new Color(0, 0, 0, 5 * (5 - i)));
                double d = i - 0.5;
                g2.draw(new RoundRectangle2D.Double(S - d, S + 1 - d, bw + 2 * d, bh + 2 * d, R + 2 * d, R + 2 * d));
            }
            g2.setColor(SURFACE);
            g2.fillRoundRect(S, S, bw, bh, R, R);
            g2.setColor(new Color(0, 0, 0, 16));
            g2.drawRoundRect(S, S, bw - 1, bh - 1, R, R);
        }

        /** The cached sample, rendered at the screen's scale (1.0, 1.25, 1.5 ...) so it stays sharp. */
        private static BufferedImage slice(double scale) {
            int key = (int) Math.round(scale * 100);
            BufferedImage img = SLICES.get(key);
            if (img == null) {
                int pw = (int) Math.ceil(W0 * scale), ph = (int) Math.ceil(H0 * scale);
                img = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = img.createGraphics();
                g.scale(pw / (double) W0, ph / (double) H0);
                drawCard(g, W0, H0);
                g.dispose();
                SLICES.put(key, img);
            }
            return img;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            int w = getWidth(), h = getHeight();
            if (w < W0 || h < H0) {            // too small for slicing: draw it directly
                drawCard(g2, w, h);
                g2.dispose();
                return;
            }
            BufferedImage img = slice(Math.max(1.0, g2.getTransform().getScaleX()));
            double fx = img.getWidth() / (double) W0, fy = img.getHeight() / (double) H0;
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

            // source cut lines (image px) and destination cut lines (component px)
            int sx1 = (int) Math.round(K * fx), sx2 = (int) Math.round((K + 1) * fx), sx3 = img.getWidth();
            int sy1 = (int) Math.round(K * fy), sy2 = (int) Math.round((K + 1) * fy), sy3 = (int) Math.round((H0 - K) * fy), sy4 = img.getHeight();
            int dx1 = K, dx2 = w - K, dy1 = K, dy2 = h - K;

            // corners (copied 1:1)
            g2.drawImage(img, 0, 0, dx1, dy1,            0, 0, sx1, sy1, null);
            g2.drawImage(img, dx2, 0, w, dy1,            sx2, 0, sx3, sy1, null);
            g2.drawImage(img, 0, dy2, dx1, h,            0, sy3, sx1, sy4, null);
            g2.drawImage(img, dx2, dy2, w, h,            sx2, sy3, sx3, sy4, null);
            // edges (a 1px-wide slice stretched along the edge)
            g2.drawImage(img, dx1, 0, dx2, dy1,          sx1, 0, sx2, sy1, null);
            g2.drawImage(img, dx1, dy2, dx2, h,          sx1, sy3, sx2, sy4, null);
            g2.drawImage(img, 0, dy1, dx1, dy2,          0, sy1, sx1, sy2, null);
            g2.drawImage(img, dx2, dy1, w, dy2,          sx2, sy1, sx3, sy2, null);
            // flat middle
            g2.setColor(SURFACE);
            g2.fillRect(dx1, dy1, dx2 - dx1, dy2 - dy1);
            g2.dispose();
        }
    }

    /**
     * The main grid. Two columns (45% / 55%) and two rows: the top row holds the title and the
     * Loan terms, the bottom row holds Transactions and Result. All four blocks are positioned
     * in one doLayout() call, so the columns always line up and a resize costs a single pass.
     */
    private static class Dashboard extends JPanel {
        private static final int SIDE = 28, GAP = 18, TOP = 22, MIN_LEFT = 420;
        private final JComponent title, terms, left, right;

        Dashboard(JComponent title, JComponent terms, JComponent left, JComponent right) {
            super(null);
            this.title = title;
            this.terms = terms;
            this.left = left;
            this.right = right;
            setOpaque(true);
            setBackground(BG);
            add(title);
            add(terms);
            add(left);
            add(right);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(2 * SIDE + GAP + MIN_LEFT + 500, TOP + terms.getPreferredSize().height + 320);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public void doLayout() {
            int w = getWidth(), h = getHeight();
            int avail = w - 2 * SIDE - GAP;
            int leftW = Math.max(MIN_LEFT, Math.round(avail * 0.45f));
            int rightW = Math.max(0, avail - leftW);
            int topH = terms.getPreferredSize().height;
            int bodyY = TOP + topH;
            int xL = SIDE, xR = SIDE + leftW + GAP;

            title.setBounds(xL, TOP, leftW, topH);
            terms.setBounds(xR, TOP, rightW, topH);
            left.setBounds(xL, bodyY, leftW, Math.max(0, h - bodyY));
            right.setBounds(xR, bodyY, rightW, Math.max(0, h - bodyY));
        }
    }

    /** One line inside a grouped card. Draws the hairline between rows, inset from the left. */
    private static class Row extends JPanel {
        private final boolean last;

        Row(boolean last) {
            super(new BorderLayout(12, 0));
            this.last = last;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (!last) {
                g.setColor(SEPARATOR);
                g.fillRect(16, getHeight() - 1, getWidth() - 16, 1);
            }
        }
    }

    /**
     * Text field with a soft filled background (6px corners), a blue focus ring and grey placeholder.
     * Two extras: an optional fixed suffix drawn inside the pill (the "%" of the rate), and a
     * "cell editor" mode where the field sits inside a selected table row.
     */
    private static class AppleTextField extends JTextField {
        private static final int ARC = 6;

        private final String placeholder;
        private final String suffix;
        private final boolean inCell;
        private final int hPad;
        private boolean invalid;   // red ring: this field is why the last Calculate failed

        void setInvalid(boolean invalid) {
            if (this.invalid != invalid) {
                this.invalid = invalid;
                repaint();
            }
        }

        AppleTextField(String text, String placeholder, int align, int hPad) {
            this(text, placeholder, align, hPad, null, false);
        }

        static AppleTextField withSuffix(String text, String placeholder, int align, int hPad, String suffix) {
            return new AppleTextField(text, placeholder, align, hPad, suffix, false);
        }

        static AppleTextField forCell(String placeholder, int align, int hPad) {
            return new AppleTextField("", placeholder, align, hPad, null, true);
        }

        static AppleTextField forCell(String placeholder, int align, int hPad,
                                      String accessibleName, String accessibleDescription) {
            AppleTextField field = new AppleTextField("", placeholder, align, hPad, null, true);
            field.getAccessibleContext().setAccessibleName(accessibleName);
            field.getAccessibleContext().setAccessibleDescription(accessibleDescription);
            return field;
        }

        private AppleTextField(String text, String placeholder, int align, int hPad, String suffix, boolean inCell) {
            super(text);
            this.placeholder = placeholder;
            this.suffix = suffix;
            this.inCell = inCell;
            this.hPad = hPad;
            setOpaque(false);
            setFont(FONT_BODY);
            setForeground(LABEL);
            setCaretColor(ACCENT);
            setSelectionColor(new Color(0, 122, 255, 60));
            setHorizontalAlignment(align);
            // Room for the suffix on the right, so typed text never runs under the "%"
            int suffixRoom = (suffix == null) ? 0 : getFontMetrics(FONT_BODY).stringWidth(suffix) + 4;
            setBorder(BorderFactory.createEmptyBorder(6, hPad, 6, hPad + suffixRoom));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e)   { repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (inCell) {
                // Inside a table: keep the row's blue highlight edge to edge, and draw a small
                // white field with a blue ring in the middle of it (not a block over the whole cell)
                int ix = 6, iy = 5;
                g2.setColor(SELECTION);
                g2.fillRect(0, 0, w, h);
                g2.setColor(SURFACE);
                g2.fillRoundRect(ix, iy, w - 2 * ix, h - 2 * iy, ARC, ARC);
                if (isFocusOwner()) {
                    g2.setColor(ACCENT);
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRoundRect(ix + 1, iy + 1, w - 2 * ix - 3, h - 2 * iy - 3, ARC - 1, ARC - 1);
                }
            } else if (invalid || isFocusOwner()) {
                g2.setColor(SURFACE);
                g2.fillRoundRect(0, 0, w, h, ARC, ARC);
                g2.setColor(invalid ? DESTRUCTIVE : ACCENT);
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, ARC - 1, ARC - 1);
            } else {
                g2.setColor(FIELD_FILL);
                g2.fillRoundRect(0, 0, w, h, ARC, ARC);
                // Hairline edge so the field's shape is visible against the white card (3.3:1)
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g2.setColor(FIELD_BORDER);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, ARC, ARC));
            }
            g2.dispose();

            super.paintComponent(g);   // the typed text

            Graphics2D p = (Graphics2D) g.create();
            p.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            p.setFont(getFont());
            FontMetrics fm = p.getFontMetrics();
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();

            if (getText().isEmpty() && placeholder != null) {
                p.setColor(PLACEHOLDER);
                Insets in = getInsets();
                int x = (getHorizontalAlignment() == SwingConstants.RIGHT)
                        ? w - in.right - fm.stringWidth(placeholder)
                        : in.left;
                p.drawString(placeholder, x, y);
            }
            if (suffix != null) {
                p.setColor(SECONDARY);
                p.drawString(suffix, w - hPad - fm.stringWidth(suffix), y);
            }
            p.dispose();
        }
    }

    /**
     * Three button styles, like Apple's:
     *  FILLED      - the one main action (solid blue)
     *  PLAIN       - a secondary action (blue text, no box)
     *  DESTRUCTIVE - removes something (red text, no box)
     */
    private static class AppleButton extends JButton {
        enum Kind { FILLED, PLAIN, DESTRUCTIVE }

        /** Empty margin around the filled button body: room for the hover "grow" without clipping. */
        static final int INSET = 4;

        private final Kind kind;
        private boolean hover;

        // ---- hover animation state (FILLED only) ----
        private float fade;                 // 0..1  colour blend from blue to the hover blue
        private double pos, vel;            // spring: 0 = rest, +1 = grown, -1 = pressed in
        private double sheenT = -1;         // seconds since hover began; -1 = no shine sweep running
        private boolean wasPressed;
        private long lastNs;
        private final Timer timer = new Timer(15, e -> step());

        // Critically damped springs (damping ratio 1.0): they settle smoothly with no overshoot.
        // stiffness = (2*pi / response)^2, damping = 2 * sqrt(stiffness)
        private static final double HOVER_K = 440, HOVER_C = 42;     // response ~0.3 s
        private static final double PRESS_K = 3950, PRESS_C = 126;   // response ~0.1 s: presses feel instant

        AppleButton(String text, Kind kind) {
            super(text);
            this.kind = kind;
            setFont(kind == Kind.FILLED ? FONT_BODY_B : FONT_BODY);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setMargin(new Insets(0, 0, 0, 0));
            setRequestFocusEnabled(false);   // a mouse click won't leave a focus ring; Tab still works
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) {
                    hover = true;
                    if (kind == Kind.FILLED && isEnabled()) {
                        if (!reduceMotion) sheenT = 0;
                        startTimer();
                    }
                    repaint();
                }
                @Override public void mouseExited(MouseEvent e) {
                    hover = false;
                    if (kind == Kind.FILLED) startTimer();
                    repaint();
                }
            });
            if (kind == Kind.FILLED) {
                getModel().addChangeListener(e -> {
                    // Respond on press, not on release: the pressed colour and shape show at once
                    boolean pressed = isPressedNow();
                    if (pressed != wasPressed) {
                        wasPressed = pressed;
                        repaint();
                    }
                    startTimer();
                });
            }
        }

        private void startTimer() {
            if (!timer.isRunning()) {
                lastNs = System.nanoTime();
                timer.start();
            }
        }

        private boolean isPressedNow() {
            return getModel().isArmed() && getModel().isPressed();
        }

        /** One animation frame: advance the spring, the colour fade and the shine. */
        private void step() {
            long now = System.nanoTime();
            double dt = Math.min(0.05, (now - lastNs) / 1e9);
            lastNs = now;

            boolean on = isEnabled();
            boolean pressed = isPressedNow();
            double target = (!on || reduceMotion) ? 0 : pressed ? -1 : hover ? 1 : 0;
            double k = pressed ? PRESS_K : HOVER_K, c = pressed ? PRESS_C : HOVER_C;

            // Small fixed sub-steps keep the stiff press spring stable even if a frame arrives late
            for (double left = dt; left > 0; left -= 0.004) {
                double h = Math.min(0.004, left);
                vel += (k * (target - pos) - c * vel) * h;
                pos += vel * h;
            }

            // Colour eases toward its goal (exponential smoothing, ~120 ms)
            float fadeGoal = (hover && on) ? 1f : 0f;
            fade += (fadeGoal - fade) * (float) Math.min(1.0, dt * 14);

            if (sheenT >= 0) { sheenT += dt; if (sheenT > 0.6) sheenT = -1; }

            boolean settled = Math.abs(target - pos) < 0.002 && Math.abs(vel) < 0.01
                    && Math.abs(fadeGoal - fade) < 0.01f && sheenT < 0;
            if (settled) {
                pos = target;
                fade = fadeGoal;
                timer.stop();
            }
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(getFont());
            boolean filled = kind == Kind.FILLED;
            int padX = filled ? 24 + INSET : 10;
            int padY = filled ? 14 + INSET : 6;
            return new Dimension(fm.stringWidth(getText()) + 2 * padX, fm.getHeight() + 2 * padY);
        }

        private static Color blend(Color a, Color b, float t) {
            t = Math.max(0f, Math.min(1f, t));
            return new Color(
                    Math.round(a.getRed()   + (b.getRed()   - a.getRed())   * t),
                    Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                    Math.round(a.getBlue()  + (b.getBlue()  - a.getBlue())  * t));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled();
            boolean pressed = isPressedNow();

            if (kind == Kind.FILLED) {
                paintFilled(g2, w, h, on, pressed);
            } else {
                Color text;
                if (on && (hover || pressed)) {
                    g2.setColor(new Color(0, 0, 0, pressed ? 20 : 10));
                    g2.fillRoundRect(0, 0, w, h, 10, 10);
                }
                Color base = (kind == Kind.DESTRUCTIVE) ? ERROR_TEXT : ACCENT_TEXT;
                text = on ? base : DISABLED_TEXT;

                if (isFocusOwner()) {
                    g2.setStroke(new BasicStroke(2f));
                    g2.setColor(new Color(0, 122, 255, 120));
                    g2.drawRoundRect(1, 1, w - 3, h - 3, 9, 9);
                }
                g2.setFont(getFont());
                g2.setColor(text);
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
            }
            g2.dispose();
        }

        /**
         * The Calculate button. On hover it does two small things at once:
         *  1. eases outward a few pixels, with no bounce (and presses inward while clicked),
         *  2. a soft diagonal shine glides across the button once.
         * With Windows animation effects turned off, only the colour changes.
         */
        private void paintFilled(Graphics2D g2, int w, int h, boolean on, boolean pressed) {
            double grow = pos * 3.0;                       // pixels added to each side (overshoot < INSET)
            double x = INSET - grow, y = INSET - grow * 0.8;
            double bw = w - 2.0 * INSET + 2 * grow, bh = h - 2.0 * INSET + 2 * grow * 0.8;
            RoundRectangle2D body = new RoundRectangle2D.Double(x, y, bw, bh, 14, 14);

            Color fill = !on ? ACCENT_DISABLED : pressed ? ACCENT_PRESSED : blend(ACCENT, ACCENT_HOVER, fade);
            g2.setColor(fill);
            g2.fill(body);

            // Shine: a soft white band, sheared into a diagonal, clipped to the button shape
            if (sheenT >= 0 && on && !reduceMotion) {
                double s = Math.min(1.0, sheenT / 0.55);
                double ease = s * s * (3 - 2 * s);                       // smoothstep: slow, fast, slow
                double cx = x - 30 + (bw + 60) * ease;
                Shape oldClip = g2.getClip();
                AffineTransform oldTx = g2.getTransform();
                g2.clip(body);
                g2.translate(cx, y + bh / 2);
                g2.shear(-0.4, 0);
                g2.setPaint(new LinearGradientPaint(-32f, 0f, 32f, 0f, new float[]{0f, 0.5f, 1f},
                        new Color[]{new Color(255, 255, 255, 0), new Color(255, 255, 255, 56), new Color(255, 255, 255, 0)}));
                g2.fillRect(-32, (int) -bh, 64, (int) (2 * bh));
                g2.setTransform(oldTx);
                g2.setClip(oldClip);
            }

            if (isFocusOwner()) {   // keyboard focus stays visible
                g2.setStroke(new BasicStroke(2f));
                g2.setColor(new Color(255, 255, 255, 210));
                g2.draw(new RoundRectangle2D.Double(x + 3, y + 3, bw - 7, bh - 7, 10, 10));
            }

            g2.setFont(getFont());
            g2.setColor(Color.WHITE);
            FontMetrics fm = g2.getFontMetrics();
            double cx = x + bw / 2, cy = y + bh / 2;
            g2.drawString(getText(), (float) (cx - fm.stringWidth(getText()) / 2.0),
                    (float) (cy - fm.getHeight() / 2.0 + fm.getAscent()));
        }
    }

    /** Compact rounded "+" / "-" button. The symbol is drawn with lines, so it is crisp at any size. */
    private static class IconPill extends JButton {
        enum Symbol { PLUS, MINUS }

        private final Symbol symbol;
        private final Color tint;
        private boolean hover;

        IconPill(Symbol symbol, Color tint, String tooltip) {
            this.symbol = symbol;
            this.tint = tint;
            setToolTipText(tooltip);
            getAccessibleContext().setAccessibleName(tooltip);
            getAccessibleContext().setAccessibleDescription(tooltip);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setMargin(new Insets(0, 0, 0, 0));
            setRequestFocusEnabled(false);
            setPreferredSize(new Dimension(40, 30));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true;  repaint(); }
                @Override public void mouseExited(MouseEvent e)  { hover = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled();
            boolean pressed = getModel().isArmed() && getModel().isPressed();

            g2.setColor(on && pressed ? PILL_PRESSED : on && hover ? PILL_HOVER : FIELD_FILL);
            g2.fillRoundRect(0, 0, w, h, h, h);   // arc = height, so the ends are fully round

            if (isFocusOwner()) {
                g2.setColor(new Color(0, 122, 255, 120));
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, h - 2, h - 2);
            }

            g2.setColor(on ? tint : DISABLED_TEXT);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float cx = w / 2f, cy = h / 2f, arm = 6f;
            g2.draw(new java.awt.geom.Line2D.Float(cx - arm, cy, cx + arm, cy));
            if (symbol == Symbol.PLUS) {
                g2.draw(new java.awt.geom.Line2D.Float(cx, cy - arm, cx, cy + arm));
            }
            g2.dispose();
        }
    }

    /** Thin, track-less scrollbar that looks like macOS overlay scrollers. */
    private static class AppleScrollBarUI extends BasicScrollBarUI {
        @Override protected JButton createDecreaseButton(int orientation) { return invisibleButton(); }
        @Override protected JButton createIncreaseButton(int orientation) { return invisibleButton(); }

        private JButton invisibleButton() {
            JButton b = new JButton();
            Dimension zero = new Dimension(0, 0);
            b.setPreferredSize(zero);
            b.setMinimumSize(zero);
            b.setMaximumSize(zero);
            return b;
        }

        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0, 0, 0, isDragging ? 110 : 64));
            if (scrollbar.getOrientation() == Adjustable.VERTICAL) {
                int d = r.width - 6;
                g2.fillRoundRect(r.x + 3, r.y + 2, d, r.height - 4, d, d);
            } else {
                int d = r.height - 6;
                g2.fillRoundRect(r.x + 2, r.y + 3, r.width - 4, d, d, d);
            }
            g2.dispose();
        }
    }

    /**
     * A panel whose whole content can be faded. Used for the result: it fades in when it first
     * appears, and dims to STALE_ALPHA when the inputs change after a calculation.
     */
    private static class FadePanel extends JPanel {
        private float alpha = 1f, goal = 1f;
        private final Timer timer = new Timer(15, e -> tick());

        FadePanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        /** Ease from the current opacity toward {@code target} (about 150 ms). */
        void fadeTo(float target) {
            goal = target;
            if (alpha != goal && !timer.isRunning()) timer.start();
        }

        /** Start fully transparent and ease in. */
        void fadeIn() {
            alpha = 0f;
            fadeTo(1f);
            repaint();
        }

        private void tick() {
            alpha += (goal - alpha) * 0.25f;
            if (Math.abs(goal - alpha) < 0.01f) {
                alpha = goal;
                timer.stop();
            }
            repaint();
        }

        // While faded, a child repainting itself (a scrolled table, a changed label) must also go
        // through paint() below, or it would flash back to full strength.
        @Override
        protected boolean isPaintingOrigin() {
            return alpha < 1f;
        }

        @Override
        public void paint(Graphics g) {
            if (alpha >= 1f) {
                super.paint(g);
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.SrcOver.derive(Math.max(0f, alpha)));
            super.paint(g2);
            g2.dispose();
        }
    }

    private static JComponent cornerFiller() {
        JPanel c = new JPanel();
        c.setBackground(SURFACE);
        c.setBorder(null);
        return c;
    }

    private static JScrollPane scroll(JComponent view) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(BorderFactory.createEmptyBorder());   // NOT null: JTable would re-add its dark outline
        sp.setViewportBorder(null);
        sp.getViewport().setBorder(null);
        sp.setCorner(JScrollPane.UPPER_RIGHT_CORNER, cornerFiller());
        sp.getViewport().setBackground(SURFACE);
        sp.setBackground(SURFACE);
        // Thin vertical bar, shown only when there are more rows than fit, so it's clear the list continues
        JScrollBar vertical = sp.getVerticalScrollBar();
        vertical.setUI(new AppleScrollBarUI());
        vertical.setOpaque(false);   // no grey track: only the rounded thumb shows
        vertical.setPreferredSize(new Dimension(10, 0));
        vertical.setUnitIncrement(16);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);   // columns always fit
        return sp;
    }

    // ---------- Table styling: no grid, hairline row separators, quiet header ----------

    private static class HeaderRenderer extends DefaultTableCellRenderer {
        private final int[] aligns;
        private final Border border;

        HeaderRenderer(int[] aligns, int pad) {
            this.aligns = aligns;
            this.border = BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, SEPARATOR),
                    BorderFactory.createEmptyBorder(0, pad, 0, pad));
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, value, false, false, row, col);
            setOpaque(true);
            setBackground(SURFACE);
            setForeground(SECONDARY);
            setFont(FONT_SMALL_B);
            setHorizontalAlignment(aligns[col]);
            setBorder(border);
            return this;
        }
    }

    private static class CellRenderer extends DefaultTableCellRenderer {
        private final int align;
        /** Table client property: the {row, column} of the cell that stopped the last Calculate. */
        static final String INVALID_CELL = "invalidCell";

        private final String placeholder;
        private final Border border;
        private final Font font;
        private boolean invalid;

        CellRenderer(int align, String placeholder, int pad, Font font) {
            this.align = align;
            this.placeholder = placeholder;
            this.font = font;
            this.border = BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, SEPARATOR),
                    BorderFactory.createEmptyBorder(0, pad, 0, pad));
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            // hasFocus is always passed as false so Swing never draws its dotted focus box
            super.getTableCellRendererComponent(t, value, sel, false, row, col);
            String text = (value == null) ? "" : value.toString();
            boolean showPlaceholder = text.trim().isEmpty() && placeholder != null;
            setText(showPlaceholder ? placeholder : text);
            setForeground(showPlaceholder ? PLACEHOLDER : LABEL);
            setFont(font);
            setHorizontalAlignment(align);
            setBorder(border);
            Object bad = t.getClientProperty(INVALID_CELL);
            invalid = bad instanceof int[] cell && cell[0] == row && cell[1] == col;
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (invalid) {   // same red ring as an invalid text field
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(DESTRUCTIVE);
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(4, 5, getWidth() - 9, getHeight() - 11, 6, 6);
                g2.dispose();
            }
        }
    }

    private static void styleTable(JTable t, int[] aligns, String[] placeholders, int rowHeight, int pad, Font font) {
        t.setFont(font);
        t.setRowHeight(rowHeight);
        t.setShowGrid(false);
        t.setIntercellSpacing(new Dimension(0, 0));
        t.setBackground(SURFACE);
        t.setForeground(LABEL);
        t.setSelectionBackground(SELECTION);
        t.setSelectionForeground(LABEL);
        t.setFillsViewportHeight(true);
        t.setBorder(null);

        JTableHeader header = t.getTableHeader();
        header.setReorderingAllowed(false);
        header.setResizingAllowed(false);
        header.setBackground(SURFACE);
        header.setBorder(null);
        header.setPreferredSize(new Dimension(0, 40));
        header.setDefaultRenderer(new HeaderRenderer(aligns, pad));

        for (int c = 0; c < aligns.length; c++) {
            t.getColumnModel().getColumn(c).setCellRenderer(new CellRenderer(aligns[c], placeholders[c], pad, font));
        }
    }

    // ---------- Small layout helpers ----------

    private JPanel transparent(LayoutManager lm) {
        JPanel p = new JPanel(lm);
        p.setOpaque(false);
        return p;
    }

    /** A panel that paints the window background itself, so it always clears stale pixels. */
    private JPanel opaque(LayoutManager lm) {
        JPanel p = new JPanel(lm);
        p.setOpaque(true);
        p.setBackground(BG);
        return p;
    }

    /** Small bold heading above a card, optionally with actions on the right. */
    private JPanel sectionHeader(String text, JComponent trailing) {
        JPanel p = transparent(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(0, Card.S + 4, 0, Card.S));
        p.setPreferredSize(new Dimension(10, 34));
        JLabel label = new JLabel(text);
        label.setFont(FONT_SECTION);
        label.setForeground(SECONDARY);
        p.add(label, BorderLayout.WEST);
        if (trailing != null) p.add(trailing, BorderLayout.EAST);
        return p;
    }

    private JLabel plainLabel(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    // =====================================================================
    //  Screen sections
    // =====================================================================

    /** Title + subtitle, centred vertically against the Loan terms card on the right. */
    private JPanel buildTitle() {
        JPanel stack = transparent(null);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        JLabel title = plainLabel("CC Interest Calculator", FONT_TITLE, LABEL);
        JLabel line1 = plainLabel("Daily simple interest on a balance", FONT_BODY, SECONDARY);
        JLabel line2 = plainLabel("that changes over time", FONT_BODY, SECONDARY);
        
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        line1.setAlignmentX(Component.LEFT_ALIGNMENT);
        line2.setAlignmentX(Component.LEFT_ALIGNMENT);
        
        stack.add(title);
        stack.add(Box.createVerticalStrut(2));
        stack.add(line1);
        stack.add(line2);
        

        JPanel host = opaque(new GridBagLayout());
        // Left edge lines up with the "Transactions" heading below (same Card.S + 4 inset)
        host.setBorder(BorderFactory.createEmptyBorder(0, Card.S + 4, 14, 0));
        GridBagConstraints gc = new GridBagConstraints();
        gc.anchor = GridBagConstraints.WEST;
        gc.weightx = 1.0;   // without a weight GridBagLayout centres the block instead of left-aligning it
        host.add(stack, gc);
        return host;
    }

    /** Header + grouped card with the annual rate and the end date. */
    private JPanel buildTermsSection() {
        JPanel terms = opaque(new BorderLayout());
        terms.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
        terms.add(sectionHeader("Loan terms", null), BorderLayout.NORTH);
        terms.add(buildTermsCard(), BorderLayout.CENTER);
        return terms;
    }

    private JComponent buildLeftColumn() {
        JPanel col = opaque(new BorderLayout());

        // Transactions: table with Add / Remove in the header. It now gets the whole column height.
        JPanel actions = transparent(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        IconPill addButton = new IconPill(IconPill.Symbol.PLUS, ACCENT_TEXT, "Add transaction (Ctrl+Shift+N)");
        removeButton = new IconPill(IconPill.Symbol.MINUS, DESTRUCTIVE, "Remove selected transaction (Delete)");
        removeButton.setEnabled(false);   // nothing to remove until a row is selected
        addButton.addActionListener(e -> addTransactionRow());
        removeButton.addActionListener(e -> removeSelectedRow());
        actions.add(addButton);
        actions.add(removeButton);

        JPanel transactions = opaque(new BorderLayout());
        transactions.add(sectionHeader("Transactions", actions), BorderLayout.NORTH);
        transactions.add(buildTransactionsCard(), BorderLayout.CENTER);

        // The main action sits at the bottom, full width
        JPanel calcRow = opaque(new BorderLayout());
        int side = Math.max(0, Card.S - AppleButton.INSET);   // button body lines up with the card edges
        calcRow.setBorder(BorderFactory.createEmptyBorder(14 - AppleButton.INSET, side, 0, side));
        calcRow.add(calcButton, BorderLayout.CENTER);

        col.add(transactions, BorderLayout.CENTER);
        col.add(calcRow, BorderLayout.SOUTH);
        return col;
    }

    private JComponent buildTermsCard() {
        Card card = new Card(new GridLayout(2, 1), 0);

        // Same size, same right edge: the "%" lives inside the rate pill instead of beside it
        rateField = AppleTextField.withSuffix("", "e.g. 12", SwingConstants.RIGHT, 10, "%");
        rateField.getAccessibleContext().setAccessibleName("Annual interest rate");
        rateField.getAccessibleContext().setAccessibleDescription("Enter the annual interest rate as a percentage.");
        rateField.setPreferredSize(new Dimension(150, 38));

        endDateField = new AppleTextField(LocalDate.now().format(FORMAT), "dd-MM-yyyy", SwingConstants.RIGHT, 10);
        endDateField.getAccessibleContext().setAccessibleName("End date");
        endDateField.getAccessibleContext().setAccessibleDescription("Enter the end date in day-month-year format. Defaults to today.");
        endDateField.setPreferredSize(new Dimension(150, 38));

        card.add(formRow("Annual rate", rateField, false));
        card.add(formRow("End date", endDateField, true));
        return card;
    }

    private JPanel formRow(String label, JComponent trailing, boolean last) {
        Row row = new Row(last);
        JLabel labelComponent = plainLabel(label, FONT_BODY, LABEL);
        labelComponent.setLabelFor(trailing);
        row.add(labelComponent, BorderLayout.WEST);
        row.add(trailing, BorderLayout.EAST);
        return row;
    }

    private JComponent buildTransactionsCard() {
        Card card = new Card(new BorderLayout(), 6);

        tableModel = new DefaultTableModel(new Object[]{"Date", "Capital change"}, 0);
        table = new JTable(tableModel);
        styleTable(table,
                new int[]{SwingConstants.LEFT, SwingConstants.RIGHT},
                new String[]{DATE_PLACEHOLDER, "e.g. 1000"},
                48, 14, FONT_BODY);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowSelectionAllowed(true);       // the whole row highlights, not one cell
        table.setColumnSelectionAllowed(false);
        table.getAccessibleContext().setAccessibleName("Transactions");
        table.getAccessibleContext().setAccessibleDescription(
                "Editable date and capital change columns. Use Tab to move between cells; Delete removes the selected row.");
        // If the user clicks somewhere else while typing in a cell, keep what they typed
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);

        // Single click edits a cell (like tapping a row in an Apple app)
        AppleTextField dateCell = AppleTextField.forCell(DATE_PLACEHOLDER, SwingConstants.LEFT, 14,
                "Transaction date", "Enter the date in day-month-year format.");
        AppleTextField amountCell = AppleTextField.forCell("e.g. 1000", SwingConstants.RIGHT, 14,
                "Capital change", "Enter the amount added to the balance on this date.");
        // Typing in a cell counts as a change right away, not only once the cell is committed
        onTextChange(dateCell, this::inputsChanged);
        onTextChange(amountCell, this::inputsChanged);
        DefaultCellEditor dateEditor = new DefaultCellEditor(dateCell);
        DefaultCellEditor amountEditor = new DefaultCellEditor(amountCell);
        dateEditor.setClickCountToStart(1);
        amountEditor.setClickCountToStart(1);
        table.getColumnModel().getColumn(0).setCellEditor(dateEditor);
        table.getColumnModel().getColumn(1).setCellEditor(amountEditor);

        // Start with one empty row; both cells show clear prompts until the user types.
        tableModel.addRow(new Object[]{"", ""});

        table.getSelectionModel().addListSelectionListener(
                e -> removeButton.setEnabled(table.getSelectedRow() >= 0));
        tableModel.addTableModelListener(e -> inputsChanged());

        card.add(scroll(table), BorderLayout.CENTER);
        return card;
    }

    private void addTransactionRow() {
        finishEditing();
        tableModel.addRow(new Object[]{"", ""});
        int last = tableModel.getRowCount() - 1;
        table.setRowSelectionInterval(last, last);
        table.scrollRectToVisible(table.getCellRect(last, 0, true));
        // Jump straight into the new row's date so the user can just start typing
        if (table.editCellAt(last, 0)) {
            Component editor = table.getEditorComponent();
            if (editor != null) editor.requestFocusInWindow();
        }
    }

    private void removeSelectedRow() {
        finishEditing();
        int row = table.getSelectedRow();
        if (row >= 0) tableModel.removeRow(row);
    }

    /** Commits whatever is being typed in a table cell, so Calculate/Add/Remove never miss it. */
    private void finishEditing() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
    }

    /** Keep the main actions usable from the keyboard as well as the pointer. */
    private void installKeyboardShortcuts() {
        InputMap windowKeys = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actions = getRootPane().getActionMap();

        windowKeys.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "calculate-interest");
        actions.put("calculate-interest", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { calculate(); }
        });

        windowKeys.put(KeyStroke.getKeyStroke(KeyEvent.VK_N,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "add-transaction");
        actions.put("add-transaction", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { addTransactionRow(); }
        });

        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove-transaction");
        table.getActionMap().put("remove-transaction", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { removeSelectedRow(); }
        });
    }

    private JComponent buildRightColumn() {
        // Keep the bottom edge of the result card level with the transactions card
        int bottomGap = (14 - AppleButton.INSET) + calcButton.getPreferredSize().height;

        JPanel col = opaque(new BorderLayout());
        col.setBorder(BorderFactory.createEmptyBorder(0, 0, bottomGap, 0));
        col.add(sectionHeader("Result", null), BorderLayout.NORTH);

        Card card = new Card(new BorderLayout(), 0);
        resultCards = new CardLayout();
        resultHost = transparent(resultCards);
        resultHost.add(buildEmptyResult(), CARD_EMPTY);
        resultHost.add(buildFilledResult(), CARD_RESULT);
        resultHost.add(buildErrorResult(), CARD_ERROR);
        card.add(resultHost, BorderLayout.CENTER);
        col.add(card, BorderLayout.CENTER);
        return col;
    }

    /** Shown before the first calculation: says what to do next, nothing else. */
    private JComponent buildEmptyResult() {
        JPanel p = transparent(new GridBagLayout());
        JPanel stack = transparent(null);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        JLabel head = plainLabel("No result yet", FONT_BODY_B, LABEL);
        head.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = plainLabel("Enter a rate and your transactions, then choose Calculate interest.", FONT_SMALL, SECONDARY);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);

        stack.add(head);
        stack.add(Box.createVerticalStrut(4));
        stack.add(hint);
        p.add(stack);
        return p;
    }

    /**
     * Shown when Calculate can't run: what is wrong and how to fix it. Shown in place of the
     * result, where the eye goes after pressing Calculate; the field at fault gets a red ring.
     */
    private JComponent buildErrorResult() {
        JPanel p = transparent(new GridBagLayout());
        JPanel stack = transparent(null);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        JLabel head = plainLabel("Can’t calculate yet", FONT_BODY_B, ERROR_TEXT);
        head.setAlignmentX(Component.CENTER_ALIGNMENT);
        errorMessageLabel = plainLabel("", FONT_BODY, LABEL);
        errorMessageLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        errorMessageLabel.setHorizontalAlignment(SwingConstants.CENTER);

        stack.add(head);
        stack.add(Box.createVerticalStrut(6));
        stack.add(errorMessageLabel);
        p.add(stack);
        return p;
    }

    /** The answer: one big number, two supporting figures, then the slab-by-slab working. */
    private JComponent buildFilledResult() {
        FadePanel p = new FadePanel(new BorderLayout());
        resultFade = p;

        totalLabel = plainLabel("0.00", FONT_STAT_BIG, LABEL);
        finalCapitalLabel = plainLabel("0.00", FONT_STAT, LABEL);
        totalDaysLabel = plainLabel("0", FONT_STAT, LABEL);
        totalLabel.setForeground(ACCENT);
        // If a value is ever wider than its column it shortens with "..." instead of overlapping
        for (JLabel l : new JLabel[]{totalLabel, finalCapitalLabel, totalDaysLabel}) {
            l.setMinimumSize(new Dimension(30, 0));
        }

        // Three figures side by side: the total gets the widest column
        JPanel summary = new JPanel(new GridBagLayout());
        summary.setOpaque(true);
        summary.setBackground(new Color(0xF2, 0xF8, 0xFF));
        summary.setBorder(BorderFactory.createEmptyBorder(20, 22, 16, 22));
        addStat(summary, 0, "Total interest", totalLabel, 1.5);
        addStat(summary, 1, "Final capital", finalCapitalLabel, 1.3);
        addStat(summary, 2, "Days", totalDaysLabel, 0.7);

        // How the total was built: one line per period with a constant balance
        resultModel = new DefaultTableModel(new Object[]{"From", "To", "Capital", "Days", "Interest"}, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable resultTable = new JTable(resultModel);
        styleTable(resultTable,
                new int[]{SwingConstants.LEFT, SwingConstants.LEFT, SwingConstants.RIGHT, SwingConstants.RIGHT, SwingConstants.RIGHT},
                new String[]{null, null, null, null, null},
                44, 8, FONT_TABLE_S);
        resultTable.setFocusable(false);
        resultTable.setRowSelectionAllowed(false);
        int[] widths = {108, 108, 112, 52, 104};
        for (int i = 0; i < widths.length; i++) {
            resultTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        JPanel breakdown = transparent(new BorderLayout());
        breakdown.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, SEPARATOR),
                BorderFactory.createEmptyBorder(0, 6, 6, 6)));
        JLabel breakdownTitle = plainLabel("Breakdown", FONT_SECTION, SECONDARY);
        breakdownTitle.setBorder(BorderFactory.createEmptyBorder(14, 16, 8, 0));
        breakdown.add(breakdownTitle, BorderLayout.NORTH);
        breakdown.add(scroll(resultTable), BorderLayout.CENTER);

        p.add(summary, BorderLayout.NORTH);
        p.add(breakdown, BorderLayout.CENTER);
        return p;
    }

    /** One column of the summary row: a small caption above a figure. */
    private void addStat(JPanel parent, int column, String caption, JLabel value, double weight) {
        JPanel tile = transparent(null);
        tile.setLayout(new BoxLayout(tile, BoxLayout.Y_AXIS));
        tile.setBorder(BorderFactory.createEmptyBorder(0, column == 0 ? 0 : 14, 0, 0));

        JLabel cap = plainLabel(caption, FONT_SMALL, SECONDARY);
        cap.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);
        tile.add(cap);
        tile.add(Box.createVerticalStrut(4));
        tile.add(value);

        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = column;
        gc.weightx = weight;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.NORTHWEST;
        parent.add(tile, gc);
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(BG);
        footer.setBorder(BorderFactory.createEmptyBorder(8, 28 + Card.S, 12, 28));

        footer.add(plainLabel("Developed by ANTOR", FONT_SMALL, TERTIARY), BorderLayout.WEST);

        AppleButton about = new AppleButton("About", AppleButton.Kind.PLAIN);
        about.addActionListener(e -> showAboutDialog());
        footer.add(about, BorderLayout.EAST);
        return footer;
    }

    // =====================================================================
    //  About window
    // =====================================================================

    private void showAboutDialog() {
        JDialog dialog = new JDialog(this, "About CC Interest Calculator", true);

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(SURFACE);
        content.setBorder(BorderFactory.createEmptyBorder(30, 48, 28, 48));

        JLabel icon = new JLabel(new ImageIcon(buildAppIcon(128)));
        JLabel name = plainLabel("CC Interest Calculator", new Font(UI_FONT_NAME, Font.BOLD, 18), LABEL);
        JLabel version = plainLabel("Version 1.0 ", FONT_SMALL, SECONDARY);
        JLabel author = plainLabel("Developed by Atik Hasan Antor", FONT_BODY, LABEL);
        JLabel portfolio = plainLabel("ant-or7.github.io/portfolio", FONT_BODY, ACCENT);
        portfolio.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        portfolio.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (Desktop.isDesktopSupported()) {
                    try {
                        Desktop.getDesktop().browse(URI.create("https://ant-or7.github.io/portfolio/"));
                    } catch (Exception ignored) { }
                }
            }
        });
        JLabel copyright = plainLabel("\u00A9 2026 Atik Hasan. All Rights Reserved.", FONT_SMALL, TERTIARY);

        for (JLabel l : new JLabel[]{icon, name, version, author, portfolio, copyright}) {
            l.setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        content.add(icon);
        content.add(Box.createVerticalStrut(14));
        content.add(name);
        content.add(Box.createVerticalStrut(2));
        content.add(version);
        content.add(Box.createVerticalStrut(20));
        content.add(author);
        content.add(Box.createVerticalStrut(2));
        content.add(portfolio);
        content.add(Box.createVerticalStrut(20));
        content.add(copyright);

        dialog.setContentPane(content);
        dialog.setResizable(false);
        dialog.pack();
        dialog.setLocationRelativeTo(this);

        // Esc closes it, as in any Apple window
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setVisible(true);
    }

    // ---------- App icon artwork: exported PNG with a vector SVG master ----------
    private static Image buildAppIcon(int size) {
        if (!ICON_ARTWORK_LOOKED_UP) {
            ICON_ARTWORK_LOOKED_UP = true;
            try (InputStream resource = InterestCalculatorGUI.class.getResourceAsStream(
                    "/assets/interest-calculator-icon.png")) {
                if (resource != null) {
                    ICON_ARTWORK = ImageIO.read(resource);
                } else {
                    File file = new File("assets", "interest-calculator-icon.png");
                    if (file.isFile()) ICON_ARTWORK = ImageIO.read(file);
                }
            } catch (IOException ignored) { }
        }
        if (ICON_ARTWORK == null) return null;

        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D downsample = img.createGraphics();
        downsample.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        downsample.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        downsample.drawImage(ICON_ARTWORK, 0, 0, size, size, null);
        downsample.dispose();
        return img;
    }

    // =====================================================================
    //  Core logic (same calculation as before)
    // =====================================================================

    // ---------- Result panel states: empty / result / error ----------

    private void showCard(String name) {
        resultCards.show(resultHost, name);
        shownCard = name;
    }

    /** Shows the message in the result panel. Wraps long messages; user text is escaped. */
    private void showErrorMessage(String message) {
        String safe = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        errorMessageLabel.setText("<html><div style='text-align:center; width:340px'>" + safe + "</div></html>");
        errorMessageLabel.getAccessibleContext().setAccessibleName("Can't calculate yet. " + message);
        showCard(CARD_ERROR);
    }

    /** A loan-terms field is wrong: red ring on it, focus there so the user can fix it straight away. */
    private void fail(AppleTextField field, String message) {
        field.setInvalid(true);
        field.requestFocusInWindow();
        showErrorMessage(message);
    }

    /** A transaction cell is wrong: red ring on that cell, and its row selected and scrolled into view. */
    private void failCell(int row, int col, String message) {
        table.putClientProperty(CellRenderer.INVALID_CELL, new int[]{row, col});
        table.setRowSelectionInterval(row, row);
        table.scrollRectToVisible(table.getCellRect(row, col, true));
        table.repaint();
        table.requestFocusInWindow();
        showErrorMessage(message);
    }

    private void clearInvalidMarks() {
        rateField.setInvalid(false);
        endDateField.setInvalid(false);
        if (table.getClientProperty(CellRenderer.INVALID_CELL) != null) {
            table.putClientProperty(CellRenderer.INVALID_CELL, null);
            table.repaint();
        }
    }

    // ---------- Noticing edits after a calculation ----------

    private static void onTextChange(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e)  { action.run(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e)  { action.run(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { action.run(); }
        });
    }

    /** Everything the result depends on, as one string, including text still being typed in a cell. */
    private String currentInputs() {
        StringBuilder sb = new StringBuilder()
                .append(rateField.getText().trim()).append('\u0001')
                .append(endDateField.getText().trim());
        for (int r = 0; r < tableModel.getRowCount(); r++) {
            sb.append('\u0002');
            for (int c = 0; c < tableModel.getColumnCount(); c++) {
                String value = cellText(tableModel.getValueAt(r, c));
                if (table.isEditing() && table.getEditingRow() == r && table.getEditingColumn() == c
                        && table.getEditorComponent() instanceof JTextField editor) {
                    value = editor.getText().trim();
                }
                sb.append('\u0001').append(value);
            }
        }
        return sb.toString();
    }

    /**
     * Called on every edit. The check runs once, after the current event, so the brief
     * "cleared then refilled" step Swing does when a cell editor opens doesn't count as a change.
     */
    private void inputsChanged() {
        if (resultHost == null || inputCheckPending) return;   // window still being built, or a check is queued
        inputCheckPending = true;
        SwingUtilities.invokeLater(() -> {
            inputCheckPending = false;
            String now = currentInputs();
            if (now.equals(lastSeenInputs)) return;
            lastSeenInputs = now;

            // The user is fixing things: the old error no longer applies
            clearInvalidMarks();
            if (CARD_ERROR.equals(shownCard)) showCard(hasResult ? CARD_RESULT : CARD_EMPTY);

            // An old result stays readable but dims until Calculate is pressed again.
            // Undoing the edit brings it back to full strength.
            if (hasResult) resultFade.fadeTo(now.equals(resultInputs) ? 1f : STALE_ALPHA);
        });
    }

    /** 156236.18 -> "156,236.18" (or "1,56,236.18" when SOUTH_ASIAN_GROUPING is true). */
    private static String money(BigDecimal value) {
        String plain = value.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
        int dot = plain.indexOf('.');
        String whole = plain.substring(0, dot);
        String fraction = plain.substring(dot);

        StringBuilder grouped = new StringBuilder();
        for (int i = 0; i < whole.length(); i++) {
            grouped.append(whole.charAt(i));
            int remaining = whole.length() - i - 1;   // digits still to come after this one
            boolean comma;
            if (SOUTH_ASIAN_GROUPING) {
                // last 3 digits together, then pairs: 12,34,56,789
                comma = remaining == 3 || (remaining > 3 && (remaining - 3) % 2 == 0);
            } else {
                comma = remaining > 0 && remaining % 3 == 0;
            }
            if (comma) grouped.append(',');
        }
        String sign = (value.signum() < 0 && !plain.equals("0.00")) ? "-" : "";
        return sign + grouped + fraction;
    }

    /** Parses user input as an exact decimal. Commas are allowed: "1,00,000" -> 100000. */
    private static BigDecimal parseNumber(String text) {
        return new BigDecimal(text.trim().replace(",", ""));
    }

    /** A table cell's text; null-safe so an empty cell never causes a crash. */
    private static String cellText(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    /**
     * Messages follow one style: say what is wrong in plain words, then how to fix it,
     * with an example. Transaction problems name the row (counted from 1, top to bottom).
     */
    private void calculate() {
        finishEditing();
        clearInvalidMarks();
        lastSeenInputs = currentInputs();   // nothing below edits the inputs

        String rateText = rateField.getText().trim();
        if (rateText.isEmpty()) {
            fail(rateField, "Enter the annual rate, for example 12.");
            return;
        }
        BigDecimal rate;
        try {
            rate = parseNumber(rateText);
        } catch (NumberFormatException ex) {
            fail(rateField, "The annual rate must be a number, for example 12 or 7.5.");
            return;
        }
        if (rate.signum() < 0) {
            fail(rateField, "The annual rate can’t be negative.");
            return;
        }

        String endDateText = endDateField.getText().trim();
        if (endDateText.isEmpty()) {
            fail(endDateField, "Enter the end date as dd-MM-yyyy, for example 31-03-2026.");
            return;
        }
        LocalDate endDate;
        try {
            endDate = LocalDate.parse(endDateText, FORMAT);
        } catch (DateTimeParseException ex) {
            fail(endDateField, "The end date “" + endDateText + "” isn’t a real date. "
                    + "Use dd-MM-yyyy, for example 30-04-2025.");
            return;
        }

        int rowCount = tableModel.getRowCount();
        if (rowCount == 0) {
            showErrorMessage("Add at least one transaction with the + button.");
            return;
        }

        // Read and validate every row, in whatever order the user typed them
        List<Transaction> transactions = new ArrayList<>();
        LocalDate lastTransactionDate = null;

        for (int i = 0; i < rowCount; i++) {
            String row = "Row " + (i + 1) + ": ";
            String dateStr = cellText(tableModel.getValueAt(i, 0));
            String capStr = cellText(tableModel.getValueAt(i, 1));

            if (dateStr.isEmpty()) {
                failCell(i, 0, row + "enter the date as dd-MM-yyyy, for example 01-01-2026.");
                return;
            }
            LocalDate transactionDate;
            try {
                transactionDate = LocalDate.parse(dateStr, FORMAT);
            } catch (DateTimeParseException ex) {
                failCell(i, 0, row + "“" + dateStr + "” isn’t a real date. "
                        + "Use dd-MM-yyyy, for example 30-04-2025.");
                return;
            }
            if (capStr.isEmpty()) {
                failCell(i, 1, row + "enter the capital change, for example 1000.");
                return;
            }
            BigDecimal change;
            try {
                change = parseNumber(capStr);
            } catch (NumberFormatException ex) {
                failCell(i, 1, row + "the capital change must be a number, for example 1000.");
                return;
            }
            if (change.signum() < 0) {
                failCell(i, 1, row + "the capital change can’t be negative.");
                return;
            }
            transactions.add(new Transaction(transactionDate, change));
            if (lastTransactionDate == null || transactionDate.isAfter(lastTransactionDate)) {
                lastTransactionDate = transactionDate;
            }
        }

        if (endDate.isBefore(lastTransactionDate)) {
            fail(endDateField, "The end date must be on or after the last transaction date ("
                    + lastTransactionDate.format(FORMAT) + ").");
            return;
        }

        InterestCalculation calculation;
        try {
            calculation = InterestCalculation.calculate(transactions, endDate, rate);
        } catch (RuntimeException ex) {
            showErrorMessage("Something went wrong: " + ex.getMessage());
            return;
        }

        resultModel.setRowCount(0);
        for (InterestCalculation.Slab slab : calculation.getSlabs()) {
            resultModel.addRow(new Object[]{
                    slab.getStartDate().format(FORMAT), slab.getEndDate().format(FORMAT),
                    money(slab.getCapital()), slab.getDays(), money(slab.getInterest())});
        }
        totalLabel.setText(money(calculation.getTotalInterest()));
        finalCapitalLabel.setText(money(calculation.getFinalCapital()));
        totalDaysLabel.setText(String.valueOf(calculation.getTotalDays()));

        boolean wasShowingResult = CARD_RESULT.equals(shownCard);
        hasResult = true;
        resultInputs = lastSeenInputs;
        showCard(CARD_RESULT);
        if (wasShowingResult) {
            resultFade.fadeTo(1f);   // an out-of-date result comes back to full strength
        } else {
            resultFade.fadeIn();     // first appearance (or after an error): ease in
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new InterestCalculatorGUI().setVisible(true));
    }
}
