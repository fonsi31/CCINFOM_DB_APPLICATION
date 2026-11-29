
package dao;

import util.DBConnection;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import dao.ReportDAO.ApplicantParticipationRow;

public class ReportDAO {

    private DBConnection dbConn;

    public ReportDAO(DBConnection dbConn) {
        this.dbConn = dbConn;
    }

	public record ApplicantParticipationRow(String studno, String fullname, String collcode,
											long totalSubmissions, long distinctPrograms){
												
	}
	
public record OfferingApplicationsRow(String offerno, String title, String progcode, String progtype,
					long totalApplications, LocalDate earliestSubmission, LocalDate latestSubmission){
						
}

	public record EvaluationSummaryRow(String progcode,String progname,String status,
									   long evaluatedCount, long applicantCount,
									   double averageScore, double minimumScore, 
									   double maximumScore) {
										   
	}
	
	public record DocumentVerificationRow(String doctype, String result,
	     long documentCount, long applicationCount, long applicantCount,
         LocalDate earliestReceipt,LocalDate latestReceipt){

	}
	
	/*=========================================
	                 REPORT 1
	=========================================*/	
	
	//preserves zero-activity parent record, uses LEFT JOIN to include applicants with zero submissions
    public ArrayList<ApplicantParticipationRow> getApplicantSubmissionParticipation(
													LocalDate start, LocalDate end,
													String studentNumber, String name,
													String collegeCode, int minimum) throws SQLException {

        String query = """
			SELECT a.studno, a.fullname, a.collcode,
				COUNT(ap.appno) AS total_submissions,
				COUNT(DISTINCT o.progcode) AS distinct_programs
			FROM applicant a
			LEFT JOIN application ap
				ON a.studno = ap.studno
				AND ap.submitdt BETWEEN ? AND ?
			LEFT JOIN offering o
				ON ap.offerno = o.offerno
			WHERE a.regdate <= ?
				AND (? = '' OR a.studno = ?)
				AND (? = '' OR a.fullname LIKE CONCAT('%', ?, '%'))
				AND (? = '' OR a.collcode = ?)
			GROUP BY a.studno, a.fullname, a.collcode
			HAVING COUNT(ap.appno) >= ?
			ORDER BY total_submissions DESC, a.studno
            """;

        ArrayList<ApplicantParticipationRow> rows = new ArrayList<>();

        try (Connection conn = dbConn.connect();
             PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setDate(1, Date.valueOf(start));
			pstmt.setDate(2, Date.valueOf(end));
			pstmt.setDate(3, Date.valueOf(end));

			pstmt.setString(4, studentNumber);
			pstmt.setString(5, studentNumber);
			pstmt.setString(6, name);
			pstmt.setString(7, name);
			pstmt.setString(8, collegeCode);
			pstmt.setString(9, collegeCode);
			pstmt.setInt(10, minimum);
			
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
					rows.add(new ApplicantParticipationRow(
						rs.getString("studno"),
						rs.getString("fullname"),
						rs.getString("collcode"),
						rs.getLong("total_submissions"),
						rs.getLong("distinct_programs")
					));
                }
            }
        }

        return rows;
    }
	
	/*=========================================
	                 REPORT 2
	=========================================*/	
	
	//preserves zero-activity parent record, uses LEFT JOIN to include offerings that don't have applications
	public ArrayList<OfferingApplicationsRow> getApplicationsReceivedByOffering(
			LocalDate start, LocalDate end, String offeringRef,
			String programCode, String model, int minimum) throws SQLException {

		String query = """
			SELECT o.offerno, o.title, o.progcode, p.progtype,
				COUNT(a.appno) AS total_applications,
				MIN(a.submitdt) AS earliest_submission,
				MAX(a.submitdt) AS latest_submission
			FROM offering o
			JOIN program p ON o.progcode = p.progcode
			LEFT JOIN application a
				ON o.offerno = a.offerno
				AND a.submitdt BETWEEN ? AND ?
			WHERE (? = '' OR o.offerno = ?)
				AND (? = '' OR o.progcode = ?)
				AND (? = 'All' OR p.progtype = ?)
			GROUP BY o.offerno, o.title, o.progcode, p.progtype
			HAVING COUNT(a.appno) >= ?
			ORDER BY total_applications DESC, o.offerno
			""";

		ArrayList<OfferingApplicationsRow> rows = new ArrayList<>();

		try (Connection conn = dbConn.connect();
			 PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setDate(1, Date.valueOf(start));
			pstmt.setDate(2, Date.valueOf(end));
			pstmt.setString(3, offeringRef);
			pstmt.setString(4, offeringRef);
			pstmt.setString(5, programCode);
			pstmt.setString(6, programCode);
			pstmt.setString(7, model);
			pstmt.setString(8, model);
			pstmt.setInt(9, minimum);

			try (ResultSet rs = pstmt.executeQuery()) {
				while (rs.next()) {
					Date earliest = rs.getDate("earliest_submission");
					Date latest = rs.getDate("latest_submission");

					rows.add(new OfferingApplicationsRow(
						rs.getString("offerno"),
						rs.getString("title"),
						rs.getString("progcode"),
						rs.getString("progtype"),
						rs.getLong("total_applications"),
						earliest == null ? null : earliest.toLocalDate(),
						latest == null ? null : latest.toLocalDate()
					));
				}
			}
		}

		return rows;
	}

	
	/*=========================================
	                 REPORT 3
	=========================================*/
	
	// group SAVED EVALUATIONS by program, and CURRENT APPLICATION STATUS
	public ArrayList<EvaluationSummaryRow> getApplicationEvaluationSummary(LocalDate start, LocalDate end, String programCode, String model, 
	String status, int minimum) throws SQLException {
		
		String query = """
            SELECT p.progcode, p.progname, a.status,
                COUNT(a.appno) AS evaluated_count,
                COUNT(DISTINCT a.studno) AS applicant_count,
                ROUND(AVG(a.score), 2) AS average_score,
                MIN(a.score) AS minimum_score,
                MAX(a.score) AS maximum_score
            FROM application a
            JOIN offering o ON a.offerno = o.offerno
            JOIN program p ON o.progcode = p.progcode
            WHERE a.evaldate BETWEEN ? AND ?
                AND a.score IS NOT NULL
                AND (? = '' OR p.progcode = ?)
                AND (? = 'All' OR p.progtype = ?)
                AND (? = 'All' OR a.status = ?)
            GROUP BY p.progcode, p.progname, a.status
            HAVING COUNT(a.appno) >= ?
            ORDER BY evaluated_count DESC, p.progcode, a.status
		""";
		
		ArrayList<EvaluationSummaryRow> rows = new ArrayList<>();

        try (Connection conn = dbConn.connect();
             PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setDate(1, Date.valueOf(start));
            pstmt.setDate(2, Date.valueOf(end));
            pstmt.setString(3, programCode);
            pstmt.setString(4, programCode);
            pstmt.setString(5, model);
            pstmt.setString(6, model);
            pstmt.setString(7, status);
            pstmt.setString(8, status);
            pstmt.setInt(9, minimum);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new EvaluationSummaryRow(
                        rs.getString("progcode"),
                        rs.getString("progname"),
                        rs.getString("status"),
                        rs.getLong("evaluated_count"),
                        rs.getLong("applicant_count"),
                        rs.getDouble("average_score"),
                        rs.getDouble("minimum_score"),
                        rs.getDouble("maximum_score")
                    ));
                }
            }
        }
		
		return rows;
	}

	/*=========================================
	                 REPORT 4
	=========================================*/

    //groups received documents by category and current verification result
    public ArrayList<DocumentVerificationRow> getDocumentSubmissionsByVerificationResult(
            LocalDate start, LocalDate end, String category,
            String result, String applicationRef, int minimum) throws SQLException {

        String query = """
            SELECT d.doctype, d.result,
                COUNT(*) AS document_count,
                COUNT(DISTINCT d.appno) AS application_count,
                COUNT(DISTINCT a.studno) AS applicant_count,
                MIN(d.recvdate) AS earliest_receipt,
                MAX(d.recvdate) AS latest_receipt
            FROM document d
            JOIN application a ON d.appno = a.appno
            WHERE d.recvdate BETWEEN ? AND ?
                AND (? = 'All' OR d.doctype = ?)
                AND (? = 'All' OR d.result = ?)
                AND (? = '' OR d.appno = ?)
            GROUP BY d.doctype, d.result
            HAVING COUNT(*) >= ?
            ORDER BY document_count DESC, d.doctype, d.result
            """;

        ArrayList<DocumentVerificationRow> rows = new ArrayList<>();

        try (Connection conn = dbConn.connect();
             PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setDate(1, Date.valueOf(start));
            pstmt.setDate(2, Date.valueOf(end));
            pstmt.setString(3, category);
            pstmt.setString(4, category);
            pstmt.setString(5, result);
            pstmt.setString(6, result);
            pstmt.setString(7, applicationRef);
            pstmt.setString(8, applicationRef);
            pstmt.setInt(9, minimum);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new DocumentVerificationRow(
                        rs.getString("doctype"),
                        rs.getString("result"),
                        rs.getLong("document_count"),
                        rs.getLong("application_count"),
                        rs.getLong("applicant_count"),
                        rs.getDate("earliest_receipt").toLocalDate(),
                        rs.getDate("latest_receipt").toLocalDate()
                    ));
                }
            }
        }

        return rows;
    }
}
