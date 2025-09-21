package view;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class JobListView extends JPanel {

    public static final class JobRowVM {
        public final String jobCode, title, company, deadline, type;
        public JobRowVM(String jobCode, String title, String company, String deadline, String type) {
            this.jobCode = jobCode; this.title = title; this.company = company; this.deadline = deadline; this.type = type;
        }
    }

    private final JTextField txtUsername = new JTextField(12);
    private final JPasswordField txtPassword = new JPasswordField(12);
    private final JButton btnLogin = new JButton("Login");
    private final JButton btnLogout = new JButton("Logout");

    private final JLabel lblUser = new JLabel("User: Guest");
    private final JLabel lblRole = new JLabel("");
    private final JLabel lblStudy = new JLabel("");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"Code", "Title", "Company", "Deadline", "Type"}, 0
    ) { @Override public boolean isCellEditable(int r, int c) { return false; } };
    private final JTable tblJobs = new JTable(tableModel);
    private final JButton btnOpen = new JButton("View Job / Apply");

    private BiConsumer<String,String> onLogin;
    private Runnable onLogout;
    private BiConsumer<String, String> onOpenJob;

    
    public JobListView() {
        setLayout(new BorderLayout(10,10));
        setBorder(new EmptyBorder(12,12,12,12));
        
        JPanel header = new JPanel(new BorderLayout(8,8));
        JLabel title = new JLabel("Available Jobs (Open Only)");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        
        JPanel loginRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        loginRow.add(new JLabel("Username:")); loginRow.add(txtUsername);
        loginRow.add(new JLabel("Password:")); loginRow.add(txtPassword);
        loginRow.add(btnLogin); loginRow.add(btnLogout);
        loginRow.add(Box.createHorizontalStrut(16)); loginRow.add(lblUser);
        loginRow.add(Box.createHorizontalStrut(8));  loginRow.add(lblRole);
        loginRow.add(Box.createHorizontalStrut(8));  loginRow.add(lblStudy);
        
        header.add(loginRow, BorderLayout.NORTH);
        header.add(title, BorderLayout.SOUTH);
        
        tblJobs.setRowHeight(24);
        tblJobs.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane scroll = new JScrollPane(tblJobs);
        
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(btnOpen);
        
        add(header, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
        
        btnLogin.addActionListener(e -> {
            if (onLogin != null) {
                onLogin.accept(txtUsername.getText().trim(), new String(txtPassword.getPassword()));
                txtPassword.setText("");
            }
        });
        btnLogout.addActionListener(e -> { if (onLogout != null) onLogout.run(); });
        btnOpen.addActionListener(e -> {
            int row = tblJobs.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Please choose the Opening Role", "Info", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String jobCode = (String) tableModel.getValueAt(row, 0);
            String jobType = (String) tableModel.getValueAt(row, 4); // column "Type"
            if (onOpenJob != null) onOpenJob.accept(jobCode, jobType);
        });
    }
    
    // set job แต่ละ roll ตามที่ controller ส่งมา
    public void setJobs(List<String[]> rows) {
        tableModel.setRowCount(0);
        for (String[] r : rows) {
            tableModel.addRow(new Object[]{ r[0], r[1], r[2], r[3], r[4] });
        }
    }

    // set username ตามที่ controller ส่งมา
    public void setUserText(String text) { lblUser.setText("User: " + (text == null ? "Guest" : text)); }
    // set userRole ตามที่ controller ส่งมา
    public void setRoleText(String roleOrEmpty) { lblRole.setText(roleOrEmpty == null ? "" : "(" + roleOrEmpty + ")"); }
    // set Status ตามที่ controller ส่งมา
    public void setStudyStatusText(String studyOrEmpty) { lblStudy.setText(studyOrEmpty == null ? "" : ("[" + studyOrEmpty + "]")); }
    
    // map call back ให้ตรงกับ function ใน controller
    public void setOnLogin(BiConsumer<String,String> cb){ this.onLogin = cb; }
    public void setOnLogout(Runnable cb){ this.onLogout = cb; }
    public void setOnOpenJob(BiConsumer<String, String> cb){ this.onOpenJob = cb; }
    public void showMessage(String msg){ JOptionPane.showMessageDialog(this, msg, "Info", JOptionPane.INFORMATION_MESSAGE); }
}
