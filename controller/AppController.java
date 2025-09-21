package controller;

import model.CoopApplicationModel;
import model.NormalApplicationModel;
import view.JobApplyView;
import view.JobListView;

import javax.swing.*;

import java.awt.*;
import java.awt.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AppController: View <-> Model, Login/Logout, open job details, apply
 * - Uses CSV under /data
 * - Uses models: CoopApplicationModel, NormalApplicationModel
 * - Hosts a single JFrame with CardLayout (LIST/APPLY) to switch pages without new windows
 */
public class AppController {

    private final CoopApplicationModel coopModel = new CoopApplicationModel();
    private final NormalApplicationModel normalModel = new NormalApplicationModel();

    private final JobListView listView;   // JPanel
    private final JobApplyView applyView; // JPanel

    // Single main frame + CardLayout inside controller (no extra view files)
    private final JFrame mainFrame;
    private final CardLayout cards;
    private final JPanel root;

    // ==== session state ====
    private static final class UserRecord {
        String username, password, role; // ADMIN / CANDIDATE
        String candidateCode;            // null/empty if ADMIN
    }
    private static final class CandidateRecord {
        String candidateCode, firstName, lastName, email, studyStatus; // ENROLLED / GRADUATED
    }

    private final Map<String, UserRecord> userByUsername = new HashMap<>();
    private final Map<String, CandidateRecord> candidateByCode = new HashMap<>();

    private UserRecord currentUser;           // null = guest
    private CandidateRecord currentCandidate; // only when role = CANDIDATE

    private String currentJobCode;

    private final DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    public AppController(JobListView listView, JobApplyView applyView) {
        this.listView = listView;
        this.applyView = applyView;

        // Build main frame here (controller owns it)
        mainFrame = new JFrame("Job Application System");
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        mainFrame.setSize(980, 640);
        mainFrame.setLocationRelativeTo(null);

        cards = new CardLayout();
        root = new JPanel(cards);
        root.add(listView, "LIST");
        root.add(applyView, "APPLY");
        mainFrame.setContentPane(root);

        // Load CSVs
        loadUsersCsv();
        loadCandidatesCsv();

        // Wire List View callbacks
        listView.setOnLogin(this::handleLogin);
        listView.setOnLogout(this::handleLogout);
        listView.setOnOpenJob(this::openJobDetail);

        // Wire Apply View callbacks
        applyView.setOnApply(this::handleApplyFromView);
        applyView.setOnBack(this::backToList);

        SwingUtilities.invokeLater(() -> {
            mainFrame.setVisible(true);
            showJobList();
            showList(); // default page
        });
    }

    // ====================== list page (open only) ======================
    // เรียกดูข้อมูลงานจาก model ทั้ง 2
    private void showJobList() {
        // Controller เป็นคนกำหนดเงื่อนไขเอง
        var normal = normalModel.listJobsByStatus("OPEN"); // คืนเป็น JobInfo (ของ model ข้างใน)
        var coop   = coopModel.listJobsByStatus("OPEN");
    
        var all = new java.util.ArrayList<Object>();
        all.addAll(normal);
        all.addAll(coop);
    
        // เรียงตาม deadline (ISO-8601)
        all.sort(Comparator.comparing(o -> {
            String iso = (o instanceof NormalApplicationModel.JobInfo)
                    ? ((NormalApplicationModel.JobInfo)o).deadlineIso
                    : ((CoopApplicationModel.JobInfo)o).deadlineIso;
            return iso;
        }));
    
        // แปลงเป็น payload กลางแบบไม่ผูก Model: List<String[]>
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (Object o : all) {
            if (o instanceof NormalApplicationModel.JobInfo j) {
                rows.add(new String[]{ j.jobCode, j.title, j.companyName, dtFmt.format(java.time.Instant.parse(j.deadlineIso)), j.jobType });
            } else if (o instanceof CoopApplicationModel.JobInfo j) {
                rows.add(new String[]{ j.jobCode, j.title, j.companyName, dtFmt.format(java.time.Instant.parse(j.deadlineIso)), j.jobType });
            }
        }
    
        // ส่งให้ View แบบ decoupled
        listView.setJobs(rows);
    
        // อัปเดตแถบ user/role/study
        listView.setUserText(currentUser == null ? "Guest" : currentUser.username);
        listView.setRoleText(currentUser == null ? "" : currentUser.role);
        String studyText = null;
        if (currentUser != null && "CANDIDATE".equalsIgnoreCase(currentUser.role) && currentCandidate != null) {
            studyText = "ENROLLED".equalsIgnoreCase(currentCandidate.studyStatus) ? "Currently Enrolled" : "Graduated";
        }
        listView.setStudyStatusText(studyText);
    }
    
    private void showList()  { cards.show(root, "LIST"); }
    private void showApply() { cards.show(root, "APPLY"); }

    
    // function สำหรับ handle การ login
    private void handleLogin(String username, String password) {
        if (username == null || username.isBlank() || password == null) {
            listView.showMessage("Please enter Username and Password");
            return;
        }
        var u = userByUsername.get(username.toLowerCase());
        if (u == null || !Objects.equals(password, u.password)) {
            listView.showMessage("Login failed");
            return;
        }
        currentUser = u;
        currentCandidate = null;
        if ("CANDIDATE".equalsIgnoreCase(u.role) && u.candidateCode != null && !u.candidateCode.isBlank()) {
            currentCandidate = candidateByCode.get(u.candidateCode);
        }
        listView.showMessage("Welcome " + currentUser.username);
        showJobList();
        showList();
    }

    // function สำหรับ handle การ logout
    private void handleLogout() {
        currentUser = null;
        currentCandidate = null;
        listView.showMessage("Logged out");
        showJobList();
        showList();
    }

    // ใช้สำหรับ hadnlde openJobDetail จาก JobApplyView
    private void openJobDetail(String jobCode, String jobType) {
        currentJobCode = jobCode;
        if ("NORMAL".equalsIgnoreCase(jobType)) {
            var opt = normalModel.getJob(jobCode);
            if (opt.isPresent()) {
                var j = opt.get();
                applyView.setJob(j.jobCode, j.title, j.description, j.companyName,
                        dtFmt.format(Instant.parse(j.deadlineIso)), j.jobType, j.status);

                applyView.setExpectedEmail(currentCandidate != null ? currentCandidate.email : null);
                showApply();
                return;
            }
        } else if ("COOP".equalsIgnoreCase(jobType)) {
            var opt = coopModel.getJob(jobCode);
            if (opt.isPresent()) {
                var j = opt.get();
                applyView.setJob(j.jobCode, j.title, j.description, j.companyName,
                        dtFmt.format(Instant.parse(j.deadlineIso)), j.jobType, j.status);

                applyView.setExpectedEmail(currentCandidate != null ? currentCandidate.email : null);
                showApply();
                return;
            }
        }

        listView.showMessage("Selected job not found");
    }

    // ใช้สำหรับ handle การกรอก email ในการสมัครงานของผู้ใช้
    private void handleApplyFromView(String jobCode, String jobType, String emailFromView) {
        // validate email
        if (emailFromView == null || !emailFromView.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            applyView.showMessage("Invalid email address");
            return;
        }
        // must be logged in as candidate
        if (currentUser == null || !"CANDIDATE".equalsIgnoreCase(currentUser.role) || currentCandidate == null) {
            applyView.showMessage("Please log in with a candidate account");
            return;
        }
        java.time.Instant now = java.time.Instant.now();
        String appliedAtText = dtFmt.format(now);
        if ("NORMAL".equalsIgnoreCase(jobType)) {
            var res = normalModel.apply(jobCode, currentCandidate.candidateCode);
            applyView.showMessage(
                res.success
                    ? "Application successful (" + res.applicationCode + ") at " + appliedAtText
                    : res.message + " at " + appliedAtText
            );
            if (res.success) backToList();
            return;
        } else if ("COOP".equalsIgnoreCase(jobType)) {
            var res = coopModel.apply(jobCode, currentCandidate.candidateCode);
            applyView.showMessage(
                res.success
                    ? "Application successful (" + res.applicationCode + ") at " + appliedAtText
                    : res.message + " at " + appliedAtText
            );
            if (res.success) backToList();
            return;
        }
        
        
    }

    // redirect user กลับไปยัง JobListView
    private void backToList() {
        // refresh list (applied job becomes CLOSED and disappears)
        showJobList();
        showList();
    }

    // โหลดข้อมูล user จาก users.csv
    private void loadUsersCsv() {
        Path f = Paths.get("data").resolve("users.csv");
        try (var br = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            String line; boolean header = true;
            while ((line = br.readLine()) != null) {
                if (header) { header = false; continue; }
                if (line.isBlank()) continue;
                String[] c = split(line);
                // username,password,role,candidateCode
                UserRecord u = new UserRecord();
                u.username = c[0];
                u.password = c[1];
                u.role = c[2];
                u.candidateCode = (c.length > 3 && !c[3].isBlank()) ? c[3] : null;
                userByUsername.put(u.username.toLowerCase(), u);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read data/users.csv: " + f.toAbsolutePath(), e);
        }
    }

    // โหลดข้อมูล candidate จาก candidate.csv 
    private void loadCandidatesCsv() {
        Path f = Paths.get("data").resolve("candidates.csv");
        try (var br = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            String line; boolean header = true;
            while ((line = br.readLine()) != null) {
                if (header) { header = false; continue; }
                if (line.isBlank()) continue;
                String[] c = split(line);
                // candidateCode,firstName,lastName,email,studyStatus
                CandidateRecord r = new CandidateRecord();
                r.candidateCode = c[0];
                r.firstName = c[1];
                r.lastName = c[2];
                r.email = c[3];
                r.studyStatus = c[4];
                candidateByCode.put(r.candidateCode, r);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read data/candidates.csv: " + f.toAbsolutePath(), e);
        }
    }

    // ====================== utils ======================
    private static String[] split(String line) {
        String[] a = line.split(",", -1);
        for (int i = 0; i < a.length; i++) a[i] = a[i].trim();
        return a;
    }
}
