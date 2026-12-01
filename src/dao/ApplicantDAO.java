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
	
	//---------------------------------------------------------------------------------
	// Colleges (an applicant's collcode must exist in college)
	//---------------------------------------------------------------------------------
	
	//current name of a college, or null when the code doesn't exist
	public String getCollegeName(String collcode) throws SQLException {
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement("SELECT collname FROM college WHERE collcode = ?")){
			
			pstmt.setString(1, collcode);
			
			try(ResultSet rs = pstmt.executeQuery()){
				return rs.next() ? rs.getString("collname") : null;
			}
		}
	}
	
	//---------------------------------------------------------------------------------
	// Create
	//---------------------------------------------------------------------------------
	
	/*
	 * Registers an applicant (revno defaults to 1). When newCollegeName is not null, the college
	 * is created first in the same transaction. A duplicate studno throws
	 * SQLIntegrityConstraintViolationException.
	 */
	public void insertApplicant(ApplicantModel applicant, String newCollegeName) throws SQLException {
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				if(newCollegeName != null) {
					try(PreparedStatement pstmt = conn.prepareStatement(
							"INSERT INTO college (collcode, collname) VALUES (?, ?)")){
						pstmt.setString(1, applicant.getCollcode());
						pstmt.setString(2, newCollegeName);
						pstmt.executeUpdate();
					}
				}
				
				try(PreparedStatement pstmt = conn.prepareStatement("""
						INSERT INTO applicant (studno, fullname, email, mobile, regdate, collcode, course)
						VALUES (?, ?, ?, ?, ?, ?, ?)
						""")){
					pstmt.setString(1, applicant.getStudno());
					pstmt.setString(2, applicant.getFullname());
					pstmt.setString(3, applicant.getEmail());
					if(applicant.getMobile() == null) {
						pstmt.setNull(4, Types.VARCHAR);
					}
					else {
						pstmt.setString(4, applicant.getMobile());
					}
					pstmt.setDate(5, Date.valueOf(applicant.getRegdate()));
					pstmt.setString(6, applicant.getCollcode());
					pstmt.setString(7, applicant.getCourse());
					pstmt.executeUpdate();
				}
				
				conn.commit();
			}
			catch(SQLException e) {
				conn.rollback();
				throw e;
			}
		}
	}
	
	//---------------------------------------------------------------------------------
	// Update
	//---------------------------------------------------------------------------------
	
	/*
	 * Saves corrected profile values with the applicant row locked.
	 * updated: new values plus the revno the user loaded (studno never changes).
	 * The registration date can't be moved after any of the applicant's submission dates; the check
	 * runs after the lock, and a new application for this applicant waits on the lock (foreign key).
	 * Returns false when stale; throws IllegalArgumentException when the new regdate is too late.
	 */
	public boolean updateApplicant(ApplicantModel updated) throws SQLException {
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				//lock the applicant row and compare revno
				try(PreparedStatement pstmt = conn.prepareStatement(
						"SELECT revno FROM applicant WHERE studno = ? FOR UPDATE")){
					pstmt.setString(1, updated.getStudno());
					try(ResultSet rs = pstmt.executeQuery()){
						if(!rs.next() || rs.getInt("revno") != updated.getRevno()) {
							conn.rollback();
							return false;
						}
					}
				}
				
				//earliest submission of this applicant (NULL when there are none)
				try(PreparedStatement pstmt = conn.prepareStatement(
						"SELECT MIN(submitdt) AS earliest FROM application WHERE studno = ?")){
					pstmt.setString(1, updated.getStudno());
					try(ResultSet rs = pstmt.executeQuery()){
						rs.next();
						Date earliest = rs.getDate("earliest");
						if(earliest != null && updated.getRegdate().isAfter(earliest.toLocalDate())) {
							conn.rollback();
							throw new IllegalArgumentException(
									"Registration date can't be after the applicant's earliest submission ("
									+ earliest.toLocalDate() + ")");
						}
					}
				}
				
				try(PreparedStatement pstmt = conn.prepareStatement("""
						UPDATE applicant
						SET fullname = ?, email = ?, mobile = ?, regdate = ?, collcode = ?, course = ?,
						revno = revno + 1
						WHERE studno = ?
						AND revno = ?
						""")){
					pstmt.setString(1, updated.getFullname());
					pstmt.setString(2, updated.getEmail());
					if(updated.getMobile() == null) {
						pstmt.setNull(3, Types.VARCHAR);
					}
					else {
						pstmt.setString(3, updated.getMobile());
					}
					pstmt.setDate(4, Date.valueOf(updated.getRegdate()));
					pstmt.setString(5, updated.getCollcode());
					pstmt.setString(6, updated.getCourse());
					pstmt.setString(7, updated.getStudno());
					pstmt.setInt(8, updated.getRevno());
					
					if(pstmt.executeUpdate() == 0) {
						conn.rollback();
						return false;
					}
				}
				
				conn.commit();
				return true;
			}
			catch(SQLException e) {
				conn.rollback();
				throw e;
			}
		}
	}
	
	//---------------------------------------------------------------------------------
	// Delete
	//---------------------------------------------------------------------------------
	
	//number of applications (any status) of an applicant
	public int countApplications(String studno) throws SQLException {
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement("SELECT COUNT(*) FROM application WHERE studno = ?")){
			
			pstmt.setString(1, studno);
			
			try(ResultSet rs = pstmt.executeQuery()){
				rs.next();
				return rs.getInt(1);
			}
		}
	}
	
	//deletes an erroneous registration; an applicant with applications is blocked by the
	//application foreign key, which throws SQLIntegrityConstraintViolationException
	public boolean deleteApplicant(String studno, int revno) throws SQLException {
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement("DELETE FROM applicant WHERE studno = ? AND revno = ?")){
			
			pstmt.setString(1, studno);
			pstmt.setInt(2, revno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
}
