package dao;

import util.*;
import model.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;

public class ApplicantDAO {
	
	//common SELECT for applicant searches
	//ap = applicant, c = college (joined so searches can use the college name)
	//only the applicant's columns (ap.*) are returned, so column names are never ambiguous
	public static final String BASE_SELECT = """
			SELECT ap.*
			FROM applicant ap
			JOIN college c ON c.collcode = ap.collcode
			""";
	
	private DBConnection dbConn;
	
	public ApplicantDAO(DBConnection dbConn) {
		this.dbConn = dbConn;
	}
	
	//for retrieval: builds an ApplicantModel from the current row of a BASE_SELECT result
	public ApplicantModel instantiateApplicant(ResultSet rs) throws SQLException {
		String studno = rs.getString("studno");
		String fullname = rs.getString("fullname");
		String email = rs.getString("email");
		String mobile = rs.getString("mobile"); //may be NULL
		LocalDate regdate = rs.getDate("regdate").toLocalDate();
		String collcode = rs.getString("collcode");
		String course = rs.getString("course");
		int revno = rs.getInt("revno");
		
		return new ApplicantModel(
				studno, fullname, email, mobile,
				regdate, collcode, course, revno
		);
	}
	
	//returns the applicant with this student number, or null if none exists
	public ApplicantModel retrieveApplicant(String studno) throws SQLException {
		String query = BASE_SELECT + """
				WHERE ap.studno = ?
				""";
		
		ArrayList<ApplicantModel> applicants = this.getApplicantsBy(query, studno);
		
		if(applicants.isEmpty()) {
			return null;
		}
		
		return applicants.get(0);
	}
	
	public ArrayList<ApplicantModel> retrieveAllApplicants() throws SQLException {
		String query = BASE_SELECT + """
				ORDER BY ap.studno
				""";
		
		return this.getApplicantsBy(query);
	}
	
	//runs a BASE_SELECT-based query; params are bound to the ? placeholders in order
	public ArrayList<ApplicantModel> getApplicantsBy(String query, String... params) throws SQLException {
		
		ArrayList<ApplicantModel> applicants = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			for(int i = 0; i < params.length; i++) {
				pstmt.setString(i + 1, params[i]);
			}
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					applicants.add(this.instantiateApplicant(rs));
				}
				
				return applicants;
			}
		}
	}
	
	public boolean insertApplicant(ApplicantModel applicant) throws SQLException {
		String query = """
				INSERT INTO applicant
					(studno, fullname, email, mobile, regdate, collcode, course)
				     VALUES (?, ?, ?, ?, ?, ?, ?)
				""";

		try (Connection conn = this.dbConn.connect();
			 PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setString(1, applicant.getStudno());
			pstmt.setString(2, applicant.getFullname());
			pstmt.setString(3, applicant.getEmail());

			if (applicant.getMobile() == null || applicant.getMobile().isBlank()) {
				pstmt.setNull(4, Types.VARCHAR);
			}
			else {
				pstmt.setString(4, applicant.getMobile());
			}

			pstmt.setDate(5, Date.valueOf(applicant.getRegdate()));
			pstmt.setString(6, applicant.getCollcode());
			pstmt.setString(7, applicant.getCourse());

			return pstmt.executeUpdate() == 1;
		}
	}
	

	public boolean updateApplicant(ApplicantModel applicant) throws SQLException {
		String query = """
				UPDATE applicant ap
				SET fullname = ?,
					email = ?,
					mobile = ?,
					regdate = ?,
					collcode = ?,
					course = ?,
					revno = revno + 1
				WHERE ap.studno = ?
					AND ap.revno = ?
					AND NOT EXISTS (
						SELECT 1
						FROM application a
						WHERE a.studno = ap.studno
							AND a.submitdt < ?
					)
				""";

		try (Connection conn = this.dbConn.connect();
			 PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setString(1, applicant.getFullname());
			pstmt.setString(2, applicant.getEmail());

			if (applicant.getMobile() == null || applicant.getMobile().isBlank()) {
				pstmt.setNull(3, Types.VARCHAR);
			}
			else {
				pstmt.setString(3, applicant.getMobile());
			}

			pstmt.setDate(4, Date.valueOf(applicant.getRegdate()));
			pstmt.setString(5, applicant.getCollcode());
			pstmt.setString(6, applicant.getCourse());

			pstmt.setString(7, applicant.getStudno());
			pstmt.setInt(8, applicant.getRevno());
			pstmt.setDate(9, Date.valueOf(applicant.getRegdate()));

			return pstmt.executeUpdate() == 1;
		}
	}
	

	public boolean deleteApplicant(ApplicantModel applicant) throws SQLException {
		String query = """
				DELETE FROM applicant
				WHERE studno = ?
					AND revno = ?
					AND NOT EXISTS (
						SELECT 1
						FROM application
						WHERE application.studno = applicant.studno
					)
				""";

		try (Connection conn = this.dbConn.connect();
			 PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setString(1, applicant.getStudno());
			pstmt.setInt(2, applicant.getRevno());

			return pstmt.executeUpdate() == 1;
		}
	}
	
	
	public boolean collegeExists(String collcode) throws SQLException {
		String query = """
				SELECT 1
				FROM college
				WHERE collcode = ?
				LIMIT 1
				""";

		try (Connection conn = this.dbConn.connect();
			 PreparedStatement pstmt = conn.prepareStatement(query)) {

			pstmt.setString(1, collcode);

			try (ResultSet rs = pstmt.executeQuery()) {
				return rs.next();
			}
		}
	}
	
	
}
