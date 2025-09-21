package model;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * NORMAL jobs — only GRADUATED candidates can apply
 * In-memory only: read CSV once at startup; never write back to CSV.
 */
public class NormalApplicationModel {

    // ===== DTOs exposed to controller =====
    public static final class JobInfo {
        public final String jobCode, title, companyName, deadlineIso, jobType, status, description;
        public JobInfo(String jobCode, String title, String companyName,
                       String deadlineIso, String jobType, String status, String description) {
            this.jobCode = jobCode; this.title = title; this.companyName = companyName;
            this.deadlineIso = deadlineIso; this.jobType = jobType; this.status = status; this.description = description;
        }
    }
    public static final class ApplyResult {
        public final boolean success;
        public final String message;
        public final String applicationCode;
        public ApplyResult(boolean success, String message, String applicationCode) {
            this.success = success; this.message = message; this.applicationCode = applicationCode;
        }
        public static ApplyResult ok(String appCode){ return new ApplyResult(true, "Application successful", appCode); }
        public static ApplyResult fail(String msg){ return new ApplyResult(false, msg, null); }
    }

    // ===== constants & data files =====
    private static final Path DATA_DIR = Paths.get("data");
    private static final String F_COMPANIES = "companies.csv";
    private static final String F_JOBS       = "jobs.csv";
    private static final String F_CANDIDATES = "candidates.csv";

    private static final String TYPE_NORMAL   = "NORMAL";
    private static final String STATUS_OPEN   = "OPEN";
    private static final String STATUS_CLOSED = "CLOSED";
    private static final String STUDY_GRAD    = "GRADUATED";

    // ===== internal row models =====
    private static final class JobRow {
        String jobCode, title, description, companyCode, deadlineIso, status, jobType;
    }
    private static final class CandidateRow {
        String candidateCode, firstName, lastName, email, studyStatus;
    }
    private static final class ApplicationRec {
        String applicationCode, jobCode, candidateCode, appliedAtIso;
    }

    // ===== in-memory caches =====
    private Map<String,String> companyName;                // companyCode -> name
    private Map<String, CandidateRow> candidatesByCode;    // candidateCode -> row
    private Map<String, JobRow> jobsByCode;                // jobCode -> row (mutable status)
    private final List<ApplicationRec> applicationsInMemory = new ArrayList<>();
    private final Set<String> generatedAppCodes = new HashSet<>();
    private boolean loaded = false;

    // ===== public APIs =====

    // เรียกดูข้อมูลงานจากตาม status ของงาน
    public List<JobInfo> listJobsByStatus(String statusFilter) {
        ensureLoaded();
        return jobsByCode.values().stream()
                .filter(j -> TYPE_NORMAL.equals(j.jobType))
                .filter(j -> j.status.equals(statusFilter))
                .sorted(Comparator.comparing(j -> Instant.parse(j.deadlineIso)))
                .map(this::toInfo)
                .collect(Collectors.toList());
    }

    // เรียกดูรายละเอียดของงานสำหรับการแสดงในหน้า applyView
    public Optional<JobInfo> getJob(String jobCode) {
        ensureLoaded();
        JobRow j = jobsByCode.get(jobCode);
        if (j == null || !TYPE_NORMAL.equals(j.jobType)) return Optional.empty();
        return Optional.of(toInfo(j));
    }

    // function สำหรับการ handle การสมัครงานของ User
    public ApplyResult apply(String jobCode, String candidateCode) {
        ensureLoaded();

        JobRow job = jobsByCode.get(jobCode);
        if (job == null) return ApplyResult.fail("Job record not found");
        if (!TYPE_NORMAL.equals(job.jobType)) return ApplyResult.fail("This position is not a normal job");
        if (!STATUS_OPEN.equals(job.status)) return ApplyResult.fail("This position is already closed");
        if (Instant.now().isAfter(Instant.parse(job.deadlineIso))) return ApplyResult.fail("The application deadline has passed");

        CandidateRow cand = candidatesByCode.get(candidateCode);
        if (cand == null) return ApplyResult.fail("Candidate record not found");
        if (!STUDY_GRAD.equals(cand.studyStatus)) return ApplyResult.fail("Normal jobs are only for graduated candidates");

        // success -> mutate in-memory state only
        String appCode = generateUnique8Digit();
        ApplicationRec rec = new ApplicationRec();
        rec.applicationCode = appCode;
        rec.jobCode = job.jobCode;
        rec.candidateCode = cand.candidateCode;
        rec.appliedAtIso = Instant.now().toString();
        applicationsInMemory.add(rec);

        job.status = STATUS_CLOSED; // close in memory

        return ApplyResult.ok(appCode);
    }

    // ===== helpers =====
    private JobInfo toInfo(JobRow j) {
        return new JobInfo(
                j.jobCode, j.title,
                companyName.getOrDefault(j.companyCode, "-"),
                j.deadlineIso, j.jobType, j.status, j.description
        );
    }

    private synchronized void ensureLoaded() {
        if (loaded) return;

        // companies
        companyName = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(DATA_DIR.resolve(F_COMPANIES), StandardCharsets.UTF_8)) {
            String line; boolean header=true;
            while ((line = br.readLine()) != null) {
                if (header) { header=false; continue; }
                if (line.isBlank()) continue;
                String[] c = split(line);
                companyName.put(c[0], c[1]); // companyCode -> name
            }
        } catch (IOException e) { throw new RuntimeException("Failed to read companies.csv", e); }

        // candidates
        candidatesByCode = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(DATA_DIR.resolve(F_CANDIDATES), StandardCharsets.UTF_8)) {
            String line; boolean header=true;
            while ((line = br.readLine()) != null) {
                if (header) { header=false; continue; }
                if (line.isBlank()) continue;
                String[] c = split(line);
                CandidateRow r = new CandidateRow();
                r.candidateCode=c[0]; r.firstName=c[1]; r.lastName=c[2]; r.email=c[3]; r.studyStatus=c[4];
                candidatesByCode.put(r.candidateCode, r);
            }
        } catch (IOException e) { throw new RuntimeException("Failed to read candidates.csv", e); }

        // jobs
        jobsByCode = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(DATA_DIR.resolve(F_JOBS), StandardCharsets.UTF_8)) {
            String line; boolean header=true;
            while ((line = br.readLine()) != null) {
                if (header) { header=false; continue; }
                if (line.isBlank()) continue;
                String[] c = split(line);
                JobRow j = new JobRow();
                j.jobCode=c[0]; j.title=c[1]; j.description=c[2]; j.companyCode=c[3];
                j.deadlineIso=c[4]; j.status=c[5]; j.jobType=c[6];
                jobsByCode.put(j.jobCode, j);
            }
        } catch (IOException e) { throw new RuntimeException("Failed to read jobs.csv", e); }

        loaded = true;
    }

    private static String[] split(String line) {
        String[] a = line.split(",", -1);
        for (int i = 0; i < a.length; i++) a[i] = a[i].trim();
        return a;
    }

    private String generateUnique8Digit() {
        Random rnd = new Random();
        for (int i=0; i<200000; i++) {
            int n = 10000000 + rnd.nextInt(90000000);
            String code = String.valueOf(n);
            if (generatedAppCodes.add(code)) return code;
        }
        throw new IllegalStateException("Unable to generate unique 8-digit application code");
    }
}
