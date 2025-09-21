package view;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.BiConsumer;

public class JobApplyView extends JPanel {

    public interface ApplyHandler {
        void accept(String jobCode, String jobType, String email);
    }

    private final JLabel lblJobCode = new JLabel("-");
    private final JLabel lblTitle = new JLabel("-");
    private final JTextArea txtDescription = new JTextArea();
    private final JLabel lblCompany = new JLabel("-");
    private final JLabel lblDeadline = new JLabel("-");
    private final JLabel lblType = new JLabel("-");
    private final JLabel lblStatus = new JLabel("-");
    private final JTextField txtEmail = new JTextField(22);

    private String expectedEmail;
    private final JButton btnBack = new JButton("Back");
    private final JButton btnApply = new JButton("Apply");

    // private BiConsumer<String, String> onApply;
    private Runnable onBack;
    private ApplyHandler onApply;

    public JobApplyView() {
        setLayout(new BorderLayout(10,10));
        setBorder(new EmptyBorder(12,12,12,12));

        JLabel header = new JLabel("Job Details");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 18f));
        add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(10,10));

        JPanel left = new JPanel(new BorderLayout(6,6));
        lblTitle.setFont(lblTitle.getFont().deriveFont(Font.BOLD, 16f));
        left.add(lblTitle, BorderLayout.NORTH);

        txtDescription.setEditable(false);
        txtDescription.setLineWrap(true);
        txtDescription.setWrapStyleWord(true);
        left.add(new JScrollPane(txtDescription), BorderLayout.CENTER);

        JPanel right = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4,4,4,4);
        gc.anchor = GridBagConstraints.WEST;
        gc.gridx = 0; gc.gridy = 0;

        right.add(new JLabel("Job Code:"), gc); gc.gridx=1; right.add(lblJobCode, gc);
        gc.gridx=0; gc.gridy++;
        right.add(new JLabel("Company:"), gc); gc.gridx=1; right.add(lblCompany, gc);
        gc.gridx=0; gc.gridy++;
        right.add(new JLabel("Deadline:"), gc); gc.gridx=1; right.add(lblDeadline, gc);
        gc.gridx=0; gc.gridy++;
        right.add(new JLabel("Job Type:"), gc); gc.gridx=1; right.add(lblType, gc);
        gc.gridx=0; gc.gridy++;
        right.add(new JLabel("Status:"), gc); gc.gridx=1; right.add(lblStatus, gc);
        gc.gridx=0; gc.gridy++;
        right.add(new JLabel("Applicant Email:"), gc); gc.gridx=1; right.add(txtEmail, gc);

        center.add(left, BorderLayout.CENTER);
        center.add(right, BorderLayout.EAST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(btnBack);
        actions.add(btnApply);

        add(center, BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);

        btnBack.addActionListener(e -> { if (onBack != null) onBack.run(); });
        btnApply.addActionListener(e -> {
            String email = txtEmail.getText().trim();
            if (!isValidEmail(email)) {
                JOptionPane.showMessageDialog(this, "Please enter a valid email", "Warning", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (expectedEmail != null && !expectedEmail.equalsIgnoreCase(email)) {
                JOptionPane.showMessageDialog(this, "This email does not match your account", "Warning", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (onApply != null) {
                String jobCode = lblJobCode.getText();
                String jobType = lblType.getText(); // <<-- เอาประเภทจาก label ที่แสดงอยู่
                onApply.accept(jobCode, jobType, email);
            }
        });    
    }

    // function สำหรับ set ข้อมูลรายละเอียดของงานตามที่ user ส่งมา
    public void setJob(String jobCode, String title, String description,
                       String company, String deadline, String type, String status) {
        lblJobCode.setText(jobCode == null ? "-" : jobCode);
        lblTitle.setText(title == null ? "-" : title);
        txtDescription.setText(description == null ? "" : description);
        lblCompany.setText(company == null ? "-" : company);
        lblDeadline.setText(deadline == null ? "-" : deadline);
        lblType.setText(type == null ? "-" : type);
        lblStatus.setText(status == null ? "-" : status);
        txtEmail.setText("");
    }

    // map call back ให้ตรงกับ function ใน controller เพื่อให้ handle ข้อมูลของ user และการสมัคร

    public void setOnApply(ApplyHandler cb) { this.onApply = cb; }

    public void setOnBack(Runnable r) { this.onBack = r; }

    public void showMessage(String msg){ JOptionPane.showMessageDialog(this, msg, "Info", JOptionPane.INFORMATION_MESSAGE); }

    public void setExpectedEmail(String email){
        this.expectedEmail = email;
    }

    private boolean isValidEmail(String email) {
        if (email == null || email.isEmpty()) return false;
        return email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    }
}
