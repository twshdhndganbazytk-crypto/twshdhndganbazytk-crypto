package com.tak1.ownertool;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Beginner-friendly RTL Persian Desktop GUI for TAK1 Owners:
 * - Step 1: Enter password -> One-click "Create My Key & Auto-Register in App"
 * - Step 2: Enter user's phone -> Click "Create Activation Code" -> Copy & Send
 * - Never writes private key into Android code or GitHub.
 */
public final class Tak1OwnerGui extends JFrame {

    private static final Color BG_LIGHT = new Color(246, 248, 252);
    private static final Color CARD_BG = Color.WHITE;
    private static final Color PRIMARY_BLUE = new Color(37, 99, 235);
    private static final Color SUCCESS_GREEN = new Color(22, 133, 72);
    private static final Color WARN_ORANGE = new Color(180, 95, 10);
    private static final Color DANGER_RED = new Color(185, 38, 38);

    private final Path defaultKeyPath = Paths.get("keys", "owner-key-v1.enc").toAbsolutePath().normalize();
    private Path detectedProjectRoot = Tak1OwnerCore.findAndroidProjectRoot(Paths.get("").toAbsolutePath());

    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel topKeyBannerLabel = new JLabel("", SwingConstants.RIGHT);
    private final JLabel topSyncBannerLabel = new JLabel("", SwingConstants.RIGHT);

    // Tab 1: Setup & Owner Key (Beginner friendly)
    private final JTextField keyPathField = new JTextField(defaultKeyPath.toString(), 28);
    private final JPasswordField passField = new JPasswordField(20);
    private final JButton setupMainBtn = new JButton("ساخت کلید من و ثبت خودکار در برنامه");
    private final JButton unlockExistingBtn = new JButton("باز کردن کلید با رمز");
    private final JButton resyncAndroidBtn = new JButton("ثبت مجدد کلید عمومی در برنامه اندروید");
    private final JButton backupBtn = new JButton("ذخیره کپی پشتیبان (Backup)");

    // Tab 2: Issue Code (Daily usage)
    private final JTextField customerPhoneField = new JTextField(18);
    private final JTextArea generatedCodeArea = new JTextArea(3, 46);
    private final JTextArea userMessageArea = new JTextArea(5, 46);

    // Tab 3: Verify Code
    private final JTextField verifyPhoneField = new JTextField(18);
    private final JTextArea verifyCodeArea = new JTextArea(3, 46);
    private final JTextArea verifyResultArea = new JTextArea(4, 46);

    private Tak1OwnerCore.OwnerKeyBundle activeBundle = null;

    public Tak1OwnerGui() {
        super("برنامه ساخت کد فعال‌سازی هوش مصنوعی همراه تک۱ (مخصوص مالک)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(820, 720);
        setMinimumSize(new Dimension(720, 620));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_LIGHT);
        setLayout(new BorderLayout(10, 10));

        add(buildHeaderBanner(), BorderLayout.NORTH);

        tabs.setFont(uiFont(Font.BOLD, 14));
        tabs.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tabs.addTab("۱. راه‌اندازی و کلید من", buildSetupTab());
        tabs.addTab("۲. ساخت کد برای کاربر", buildIssueTab());
        tabs.addTab("۳. تست کد", buildVerifyTab());

        // If key already exists on disk, open straight on Unlock/Setup or remember cleanly
        if (Files.isRegularFile(defaultKeyPath)) {
            unlockExistingBtn.setBackground(PRIMARY_BLUE);
        }

        add(tabs, BorderLayout.CENTER);
        applyRtlRecursively(this);
        refreshStatusBanners();
    }

    private JPanel buildHeaderBanner() {
        JPanel banner = new JPanel();
        banner.setLayout(new BoxLayout(banner, BoxLayout.Y_AXIS));
        banner.setBackground(CARD_BG);
        banner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(220, 226, 236)),
                BorderFactory.createEmptyBorder(14, 18, 14, 18)
        ));

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);

        JLabel title = new JLabel("ابزار ساده و آفلاین مالک TAK1", SwingConstants.RIGHT);
        title.setFont(uiFont(Font.BOLD, 18));
        title.setForeground(new Color(17, 24, 39));

        JButton guideBtn = styledSecondaryButton("راهنمای تصویری ساده");
        guideBtn.addActionListener(e -> openVisualGuide());

        titleRow.add(title, BorderLayout.EAST);
        titleRow.add(guideBtn, BorderLayout.WEST);

        topKeyBannerLabel.setFont(uiFont(Font.BOLD, 13));
        topSyncBannerLabel.setFont(uiFont(Font.PLAIN, 13));

        banner.add(titleRow);
        banner.add(Box.createVerticalStrut(8));
        banner.add(topKeyBannerLabel);
        banner.add(Box.createVerticalStrut(4));
        banner.add(topSyncBannerLabel);
        return banner;
    }

    private JPanel buildSetupTab() {
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(BG_LIGHT);
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        // Safety warning box
        JPanel warnBox = cardPanel(new Color(254, 242, 242), new Color(252, 165, 165));
        JLabel warnText = new JLabel("<html><div style='text-align:right'><b>نکته مهم امنیتی:</b> کلید خصوصی شما فقط با رمز خودتان داخل پوشه این ابزار ذخیره می‌شود و <b>هرگز</b> وارد فایل برنامه اندروید (APK) یا گیت‌هاب نمی‌شود. یک نسخه پشتیبان در فلش یا جای امن نگه دارید.</div></html>");
        warnText.setFont(uiFont(Font.PLAIN, 13));
        warnText.setForeground(DANGER_RED);
        warnBox.add(warnText);
        root.add(warnBox);
        root.add(Box.createVerticalStrut(12));

        // Step 1 Card: Password + One-click action
        JPanel mainCard = cardPanel(CARD_BG, new Color(216, 224, 238));
        JLabel stepTitle = new JLabel("قدم اول: رمز عبور دلخواهتان را بنویسید (حداقل ۶ حرف/عدد)");
        stepTitle.setFont(uiFont(Font.BOLD, 15));
        stepTitle.setAlignmentX(Component.RIGHT_ALIGNMENT);
        mainCard.add(stepTitle);
        mainCard.add(Box.createVerticalStrut(6));

        JLabel stepSub = new JLabel("اگر بار اول است، رمز را بنویسید و دکمه سبز رنگ زیر را بزنید تا کلید ساخته و خودکار در برنامه ثبت شود.");
        stepSub.setFont(uiFont(Font.PLAIN, 13));
        stepSub.setForeground(new Color(75, 85, 99));
        stepSub.setAlignmentX(Component.RIGHT_ALIGNMENT);
        mainCard.add(stepSub);
        mainCard.add(Box.createVerticalStrut(10));

        JPanel passRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        passRow.setOpaque(false);
        JLabel passLbl = new JLabel("رمز عبور شما:");
        passLbl.setFont(uiFont(Font.BOLD, 13));
        passField.setFont(uiFont(Font.PLAIN, 14));
        char defaultEcho = passField.getEchoChar();
        JCheckBox showPassCheck = new JCheckBox("نمایش رمز");
        showPassCheck.setOpaque(false);
        showPassCheck.setFont(uiFont(Font.PLAIN, 12));
        showPassCheck.addActionListener(e -> passField.setEchoChar(showPassCheck.isSelected() ? (char) 0 : defaultEcho));

        passRow.add(passLbl);
        passRow.add(passField);
        passRow.add(showPassCheck);
        mainCard.add(passRow);
        mainCard.add(Box.createVerticalStrut(10));

        JPanel primaryBtnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        primaryBtnRow.setOpaque(false);

        setupMainBtn.setFont(uiFont(Font.BOLD, 14));
        setupMainBtn.setBackground(SUCCESS_GREEN);
        setupMainBtn.setForeground(Color.WHITE);
        setupMainBtn.setFocusPainted(false);
        setupMainBtn.setPreferredSize(new Dimension(310, 44));
        setupMainBtn.addActionListener(e -> oneClickCreateAndSync());

        unlockExistingBtn.setFont(uiFont(Font.BOLD, 14));
        unlockExistingBtn.setBackground(PRIMARY_BLUE);
        unlockExistingBtn.setForeground(Color.WHITE);
        unlockExistingBtn.setFocusPainted(false);
        unlockExistingBtn.setPreferredSize(new Dimension(210, 44));
        unlockExistingBtn.addActionListener(e -> loadExistingKey());

        primaryBtnRow.add(setupMainBtn);
        primaryBtnRow.add(unlockExistingBtn);
        mainCard.add(primaryBtnRow);

        root.add(mainCard);
        root.add(Box.createVerticalStrut(12));

        // Advanced / Maintenance compact card
        JPanel toolsCard = cardPanel(CARD_BG, new Color(216, 224, 238));
        JLabel toolsTitle = new JLabel("بکاپ و همگام‌سازی خودکار با برنامه اندروید");
        toolsTitle.setFont(uiFont(Font.BOLD, 14));
        toolsCard.add(toolsTitle);
        toolsCard.add(Box.createVerticalStrut(8));

        JPanel pathRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        pathRow.setOpaque(false);
        JLabel pathLbl = new JLabel("محل فایل کلید:");
        pathLbl.setFont(uiFont(Font.PLAIN, 12));
        keyPathField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JButton browseBtn = styledSecondaryButton("تغییر مسیر...");
        browseBtn.addActionListener(e -> chooseKeyFile());
        pathRow.add(pathLbl);
        pathRow.add(keyPathField);
        pathRow.add(browseBtn);
        toolsCard.add(pathRow);

        JPanel extraBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        extraBtns.setOpaque(false);
        resyncAndroidBtn.setFont(uiFont(Font.BOLD, 13));
        resyncAndroidBtn.addActionListener(e -> syncPublicKeyNow());
        backupBtn.setFont(uiFont(Font.BOLD, 13));
        backupBtn.addActionListener(e -> backupKeyFile());
        extraBtns.add(resyncAndroidBtn);
        extraBtns.add(backupBtn);
        toolsCard.add(extraBtns);

        root.add(toolsCard);
        return root;
    }

    private JPanel buildIssueTab() {
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(BG_LIGHT);
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel inputCard = cardPanel(CARD_BG, new Color(216, 224, 238));
        JLabel lbl = new JLabel("شماره موبایل کاربری که درخواست فعال‌سازی داده است را وارد کنید:");
        lbl.setFont(uiFont(Font.BOLD, 14));
        inputCard.add(lbl);
        inputCard.add(Box.createVerticalStrut(8));

        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        row.setOpaque(false);
        customerPhoneField.setFont(uiFont(Font.BOLD, 15));
        JLabel hint = new JLabel("(مثلاً 09123456789)");
        hint.setFont(uiFont(Font.PLAIN, 12));
        hint.setForeground(new Color(107, 114, 128));

        JButton genCodeBtn = new JButton("ساخت کد فعال‌سازی اختصاصی");
        genCodeBtn.setFont(uiFont(Font.BOLD, 14));
        genCodeBtn.setBackground(PRIMARY_BLUE);
        genCodeBtn.setForeground(Color.WHITE);
        genCodeBtn.setFocusPainted(false);
        genCodeBtn.setPreferredSize(new Dimension(240, 42));
        genCodeBtn.addActionListener(e -> issueToken());

        row.add(customerPhoneField);
        row.add(hint);
        row.add(genCodeBtn);
        inputCard.add(row);
        root.add(inputCard);
        root.add(Box.createVerticalStrut(12));

        JPanel outputCard = cardPanel(CARD_BG, new Color(216, 224, 238));
        JLabel codeLbl = new JLabel("کد فعال‌سازی تولیدشده:");
        codeLbl.setFont(uiFont(Font.BOLD, 13));
        outputCard.add(codeLbl);
        generatedCodeArea.setEditable(false);
        generatedCodeArea.setLineWrap(true);
        generatedCodeArea.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
        outputCard.add(new JScrollPane(generatedCodeArea));

        JButton copyCodeBtn = styledSecondaryButton("کپی فقط کد");
        copyCodeBtn.addActionListener(e -> {
            copyToClipboard(generatedCodeArea.getText());
            JOptionPane.showMessageDialog(this, "کد کپی شد! حالا می‌توانید برای کاربر بفرستید.");
        });
        outputCard.add(Box.createVerticalStrut(6));
        outputCard.add(copyCodeBtn);
        outputCard.add(Box.createVerticalStrut(12));

        JLabel msgLbl = new JLabel("متن آماده برای ارسال به کاربر در ایمیل یا پشتیبانی:");
        msgLbl.setFont(uiFont(Font.BOLD, 13));
        outputCard.add(msgLbl);
        userMessageArea.setEditable(false);
        userMessageArea.setLineWrap(true);
        userMessageArea.setFont(uiFont(Font.PLAIN, 13));
        outputCard.add(new JScrollPane(userMessageArea));

        JButton copyMsgBtn = new JButton("کپی پیام کامل برای ارسال به کاربر");
        copyMsgBtn.setFont(uiFont(Font.BOLD, 13));
        copyMsgBtn.setBackground(SUCCESS_GREEN);
        copyMsgBtn.setForeground(Color.WHITE);
        copyMsgBtn.setFocusPainted(false);
        copyMsgBtn.addActionListener(e -> {
            copyToClipboard(userMessageArea.getText());
            JOptionPane.showMessageDialog(this, "متن کامل پیام کپی شد!");
        });
        outputCard.add(Box.createVerticalStrut(6));
        outputCard.add(copyMsgBtn);

        root.add(outputCard);
        return root;
    }

    private JPanel buildVerifyTab() {
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(BG_LIGHT);
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel card = cardPanel(CARD_BG, new Color(216, 224, 238));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        row.setOpaque(false);
        JLabel lbl = new JLabel("شماره موبایل کاربر:");
        lbl.setFont(uiFont(Font.BOLD, 13));
        verifyPhoneField.setFont(uiFont(Font.PLAIN, 14));
        row.add(lbl);
        row.add(verifyPhoneField);
        card.add(row);

        JLabel codeLbl = new JLabel("کد فعال‌سازی:");
        codeLbl.setFont(uiFont(Font.BOLD, 13));
        card.add(codeLbl);
        verifyCodeArea.setLineWrap(true);
        verifyCodeArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        card.add(new JScrollPane(verifyCodeArea));

        JButton verifyBtn = new JButton("بررسی اعتبار کد");
        verifyBtn.setFont(uiFont(Font.BOLD, 13));
        verifyBtn.setBackground(PRIMARY_BLUE);
        verifyBtn.setForeground(Color.WHITE);
        verifyBtn.addActionListener(e -> runOfflineVerify());
        card.add(Box.createVerticalStrut(8));
        card.add(verifyBtn);
        card.add(Box.createVerticalStrut(10));

        verifyResultArea.setEditable(false);
        verifyResultArea.setLineWrap(true);
        verifyResultArea.setFont(uiFont(Font.PLAIN, 13));
        card.add(new JScrollPane(verifyResultArea));

        root.add(card);
        return root;
    }

    private void oneClickCreateAndSync() {
        try {
            char[] pass = passField.getPassword();
            if (pass == null || pass.length < 6) {
                JOptionPane.showMessageDialog(
                        this,
                        "لطفاً ابتدا در کادر «رمز عبور شما» یک رمز با حداقل ۶ کاراکتر وارد کنید.",
                        "نیاز به رمز عبور",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }
            Path target = Paths.get(keyPathField.getText().trim());
            if (Files.exists(target)) {
                int confirm = JOptionPane.showConfirmDialog(
                        this,
                        "شما از قبل یک کلید دارید!\nاگر کلید جدید بسازید، کدهای قبلی دیگر کار نمی‌کنند.\nآیا واقعاً کلید جدید ساخته شود؟ (برای استفاده از کلید قبلی، دکمه آبی «باز کردن کلید با رمز» را بزنید)",
                        "هشدار: کلید قبلی وجود دارد",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE
                );
                if (confirm != JOptionPane.YES_OPTION) return;
            }

            activeBundle = Tak1OwnerCore.generateOwnerKeyPair(1);
            Tak1OwnerCore.saveEncryptedKeyBundle(activeBundle, target, pass);

            String syncMsg = tryAutoSyncAndroid(activeBundle.publicKeyX509Base64());
            refreshStatusBanners();

            JOptionPane.showMessageDialog(
                    this,
                    "تبریک! کلید اختصاصی شما با موفقیت ساخته شد.\n\n" + syncMsg +
                            "\n\nحالا به تب «۲. ساخت کد برای کاربر» بروید و برای کاربران کد بسازید.\n(کلید خصوصی شما فقط به صورت رمزنگاری‌شده در همین ویندوز ذخیره شده است)",
                    "انجام شد",
                    JOptionPane.INFORMATION_MESSAGE
            );
            tabs.setSelectedIndex(1);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "خطا: " + ex.getMessage(), "خطا", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void loadExistingKey() {
        try {
            char[] pass = passField.getPassword();
            Path source = Paths.get(keyPathField.getText().trim());
            if (!Files.exists(source)) {
                JOptionPane.showMessageDialog(
                        this,
                        "هنوز هیچ کلیدی نساخته‌اید. دکمه سبز رنگ «ساخت کلید من و ثبت خودکار در برنامه» را بزنید.",
                        "کلیدی پیدا نشد",
                        JOptionPane.INFORMATION_MESSAGE
                );
                return;
            }
            activeBundle = Tak1OwnerCore.loadEncryptedKeyBundle(source, pass);
            refreshStatusBanners();
            JOptionPane.showMessageDialog(
                    this,
                    "کلید شما باز شد! حالا می‌توانید در تب «۲. ساخت کد برای کاربر» کد فعال‌سازی تولید کنید.",
                    "آماده استفاده",
                    JOptionPane.INFORMATION_MESSAGE
            );
            tabs.setSelectedIndex(1);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "رمز عبور اشتباه است یا فایل کلید باز نشد.\nجزئیات: " + ex.getMessage(),
                    "خطا در باز کردن کلید",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    private void syncPublicKeyNow() {
        try {
            String pubB64;
            if (activeBundle != null) {
                pubB64 = activeBundle.publicKeyX509Base64();
            } else {
                Path src = Paths.get(keyPathField.getText().trim());
                pubB64 = Tak1OwnerCore.extractPublicKeyFromKeyFile(src);
            }
            String result = tryAutoSyncAndroid(pubB64);
            refreshStatusBanners();
            JOptionPane.showMessageDialog(this, result, "نتیجه همگام‌سازی", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "خطا در همگام‌سازی: " + ex.getMessage(), "خطا", JOptionPane.ERROR_MESSAGE);
        }
    }

    private String tryAutoSyncAndroid(String publicKeyBase64) throws Exception {
        if (detectedProjectRoot == null) {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("پوشه اصلی پروژه اندروید (همراه تک۱) را انتخاب کنید");
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                Path chosen = chooser.getSelectedFile().toPath();
                if (Files.isRegularFile(Tak1OwnerCore.resolveRegistryFile(chosen))) {
                    detectedProjectRoot = chosen;
                }
            }
        }
        if (detectedProjectRoot == null) {
            copyToClipboard(publicKeyBase64);
            return "پوشه پروژه اندروید در کنار این ابزار پیدا نشد، اما کلید عمومی در حافظه (Clipboard) کپی شد.";
        }
        Path registryFile = Tak1OwnerCore.resolveRegistryFile(detectedProjectRoot);
        Tak1OwnerCore.syncPublicKeyToRegistryFile(registryFile, publicKeyBase64);
        return "کلید عمومی با موفقیت و به‌صورت خودکار در فایل اندروید ثبت و تأیید شد:\n" + registryFile.getFileName();
    }

    private void chooseKeyFile() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(keyPathField.getText()));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            keyPathField.setText(fc.getSelectedFile().getAbsolutePath());
            refreshStatusBanners();
        }
    }

    private void backupKeyFile() {
        try {
            Path src = Paths.get(keyPathField.getText().trim());
            if (!Files.exists(src)) {
                JOptionPane.showMessageDialog(this, "ابتدا کلید خود را بسازید.");
                return;
            }
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File("tak1-owner-key-backup.enc"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                Files.copy(src, fc.getSelectedFile().toPath(), StandardCopyOption.REPLACE_EXISTING);
                JOptionPane.showMessageDialog(this, "کپی پشتیبان با موفقیت ذخیره شد. آن را در جای امن نگه دارید.");
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "خطا در بکاپ: " + ex.getMessage(), "خطا", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void issueToken() {
        if (activeBundle == null) {
            Path keyPath = Paths.get(keyPathField.getText().trim());
            if (Files.exists(keyPath)) {
                JOptionPane.showMessageDialog(
                        this,
                        "برای امنیت، ابتدا به تب «۱. راه‌اندازی و کلید من» بروید، رمزتان را وارد کنید و «باز کردن کلید با رمز» را بزنید."
                );
            } else {
                JOptionPane.showMessageDialog(
                        this,
                        "هنوز کلیدتان را نساخته‌اید! در تب «۱. راه‌اندازی و کلید من»، رمزتان را بنویسید و دکمه سبز را بزنید."
                );
            }
            tabs.setSelectedIndex(0);
            return;
        }
        try {
            String rawPhone = customerPhoneField.getText();
            String normalized = Tak1OwnerCore.normalizeIranMobile(rawPhone);
            if (normalized == null) {
                JOptionPane.showMessageDialog(this, "شماره موبایل واردشده معتبر نیست (مثال: 09123456789).");
                return;
            }
            String code = Tak1OwnerCore.signActivationToken(activeBundle, rawPhone);
            generatedCodeArea.setText(code);
            String localPhone = "0" + normalized.substring(2);
            userMessageArea.setText(
                    "سلام، درخواست فعال‌سازی هوش مصنوعی TAK1 برای شماره " + localPhone + " تأیید شد.\n\n" +
                    "کد فعال‌سازی اختصاصی شما:\n" + code + "\n\n" +
                    "برای فعال‌سازی، در برنامه همراه تک۱ وارد بخش هوش مصنوعی شوید و همین شماره تلفن و کد بالا را وارد کنید."
            );
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "خطا در صدور کد: " + ex.getMessage(), "خطا", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runOfflineVerify() {
        try {
            java.security.interfaces.ECPublicKey pubKey = null;
            if (activeBundle != null) {
                pubKey = activeBundle.publicKey;
            } else if (detectedProjectRoot != null) {
                String embedded = Tak1OwnerCore.readEmbeddedPublicKeyFromRegistry(
                        Tak1OwnerCore.resolveRegistryFile(detectedProjectRoot)
                );
                pubKey = Tak1OwnerCore.decodePublicKeyBase64(embedded);
            }
            if (pubKey == null) {
                JOptionPane.showMessageDialog(this, "ابتدا کلید خود را باز کنید.");
                return;
            }
            Tak1OwnerCore.VerificationOutcome res = Tak1OwnerCore.verifyToken(
                    pubKey,
                    verifyPhoneField.getText(),
                    verifyCodeArea.getText()
            );
            verifyResultArea.setText(
                    "نتیجه: " + (res.valid ? "کد کاملاً معتبر است" : "نامعتبر") + "\n" +
                    "شماره: " + res.normalizedPhone + "\n" +
                    "شناسه کد: " + res.tokenId + "\n" +
                    "توضیح: " + res.message
            );
        } catch (Exception ex) {
            verifyResultArea.setText("خطا در بررسی: " + ex.getMessage());
        }
    }

    private void refreshStatusBanners() {
        Path keyPath = Paths.get(keyPathField.getText().trim());
        boolean keyExistsOnDisk = Files.isRegularFile(keyPath);

        if (activeBundle != null) {
            topKeyBannerLabel.setText("وضعیت کلید مالک: باز و آماده ساخت کد");
            topKeyBannerLabel.setForeground(SUCCESS_GREEN);
        } else if (keyExistsOnDisk) {
            topKeyBannerLabel.setText("وضعیت کلید مالک: فایل کلید روی سیستم هست (برای شروع، رمز را بزنید و باز کنید)");
            topKeyBannerLabel.setForeground(WARN_ORANGE);
        } else {
            topKeyBannerLabel.setText("وضعیت کلید مالک: هنوز کلیدی ساخته نشده است (یک رمز بنویسید و دکمه سبز را بزنید)");
            topKeyBannerLabel.setForeground(PRIMARY_BLUE);
        }

        if (detectedProjectRoot == null) {
            topSyncBannerLabel.setText("پروژه اندروید: در این مسیر پیدا نشد");
            topSyncBannerLabel.setForeground(WARN_ORANGE);
            return;
        }
        try {
            String embeddedPub = Tak1OwnerCore.readEmbeddedPublicKeyFromRegistry(
                    Tak1OwnerCore.resolveRegistryFile(detectedProjectRoot)
            );
            String diskPub = keyExistsOnDisk ? Tak1OwnerCore.extractPublicKeyFromKeyFile(keyPath) : null;
            if (diskPub != null && diskPub.equals(embeddedPub)) {
                topSyncBannerLabel.setText("وضعیت اتصال به برنامه اندروید: کلید عمومی در برنامه ثبت و هماهنگ است ✓");
                topSyncBannerLabel.setForeground(SUCCESS_GREEN);
            } else if (diskPub != null) {
                topSyncBannerLabel.setText("وضعیت اتصال به برنامه اندروید: کلید شما هنوز به برنامه منتقل نشده! دکمه «ثبت مجدد کلید عمومی» را بزنید.");
                topSyncBannerLabel.setForeground(DANGER_RED);
            } else {
                topSyncBannerLabel.setText("وضعیت اتصال به برنامه اندروید: آماده دریافت کلید عمومی پس از ساخت کلید");
                topSyncBannerLabel.setForeground(new Color(75, 85, 99));
            }
        } catch (Exception e) {
            topSyncBannerLabel.setText("وضعیت اتصال به برنامه اندروید: خطا در خواندن فایل تنظیمات");
            topSyncBannerLabel.setForeground(WARN_ORANGE);
        }
    }

    private void openVisualGuide() {
        try {
            Path guide = Paths.get("GUIDE.html").toAbsolutePath().normalize();
            if (!Files.exists(guide) && detectedProjectRoot != null) {
                guide = detectedProjectRoot.resolve("tools/tak1-owner-keygen/GUIDE.html");
            }
            if (Files.exists(guide) && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(guide.toUri());
            } else {
                JOptionPane.showMessageDialog(this, "فایل راهنما در مسیر زیر است:\n" + guide);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "فایل GUIDE.html را با مرورگر باز کنید.");
        }
    }

    private void copyToClipboard(String text) {
        if (text == null || text.isBlank()) return;
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text.trim()), null);
    }

    private static JPanel cardPanel(Color bg, Color border) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(bg);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border, 1),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)
        ));
        p.setAlignmentX(Component.RIGHT_ALIGNMENT);
        return p;
    }

    private static JButton styledSecondaryButton(String text) {
        JButton b = new JButton(text);
        b.setFont(uiFont(Font.BOLD, 12));
        b.setFocusPainted(false);
        return b;
    }

    private static Font uiFont(int style, int size) {
        return new Font("Tahoma", style, size);
    }

    private static void applyRtlRecursively(Component comp) {
        comp.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        if (comp instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                applyRtlRecursively(child);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}
            new Tak1OwnerGui().setVisible(true);
        });
    }
}
