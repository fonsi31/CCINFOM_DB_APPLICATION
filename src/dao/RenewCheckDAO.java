package dao;

import util.*;
import model.*;
import enums.*;
import java.sql.*;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.ArrayList;

public class RenewCheckDAO {
	
	//used by renewal-check search: joins application, applicant and offering so searches can filter
	//on student and on the selected program
	public static final String BASE_SELECT = """
			SELECT c.*
			FROM renewcheck c
			JOIN application a ON a.appno = c.appno
			JOIN applicant ap ON ap.studno = a.studno
			JOIN offering o ON o.offerno = a.offerno
			""";

	private DBConnection dbConn;

	public RenewCheckDAO(DBConnection dbConn) {
		this.dbConn = dbConn;
	}

	public RenewCheckModel instantiateRenewCheck(ResultSet rs) throws SQLException{
		String checkno = rs.getString("checkno");
		String appno = rs.getString("appno");
		String awardref = rs.getString("awardref");
		int units = rs.getInt("units");
		BigDecimal gpa = rs.getBigDecimal("gpa");
		LocalDate checkdt = rs.getDate("checkdt").toLocalDate();	//NOT NULL column
		String checkby = rs.getString("checkby");
		RenewalResult result = RenewalResult.fromDatabaseValue(rs.getString("result"));
		String notes = rs.getString("notes");						//null when there are no notes
		int revno = rs.getInt("revno");

		return new RenewCheckModel(checkno, appno, awardref, units, gpa, checkdt,
				checkby, result, notes, revno);
	}

	//inserts only if the application is still Submitted (the check and the write happen in one statement)
	//returns false when the application is no longer Submitted (or does not exist)
	//a second check for the same appno, or a reused checkno, throws SQLIntegrityConstraintViolationException
	public boolean insertRenewCheck(RenewCheckModel check) throws SQLException{
		String query = """
				INSERT INTO renewcheck
				(checkno, appno, awardref, units, gpa, checkdt, checkby, result, notes)
				SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?
				FROM application
				WHERE appno = ?
				AND status = 'Submitted'
				""";

		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){

			pstmt.setString(1, check.getCheckno());
			pstmt.setString(2, check.getAppno());
			pstmt.setString(3, check.getAwardref());
			pstmt.setInt(4, check.getUnits());
			pstmt.setBigDecimal(5, check.getGpa());
			pstmt.setDate(6, Date.valueOf(check.getCheckdt()));
			pstmt.setString(7, check.getCheckby());
			pstmt.setString(8, check.getResult().toDatabaseValue());
			if(check.getNotes() == null) {
				pstmt.setNull(9, Types.VARCHAR);
			}
			else {
				pstmt.setString(9, check.getNotes());
			}
			pstmt.setString(10, check.getAppno());

			return pstmt.executeUpdate() > 0;
		}
	}

	//an application has at most one check (appno is UNIQUE), so this returns one check or null
	public RenewCheckModel findByAppno(String appno) throws SQLException{
		String query = """
				SELECT *
				FROM renewcheck
				WHERE appno = ?
				""";

		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){

			pstmt.setString(1, appno);

			try(ResultSet rs = pstmt.executeQuery()){
				if(rs.next()) {
					return this.instantiateRenewCheck(rs);
				}
				return null;
			}
		}
	}

	public RenewCheckModel findByCheckno(String checkno) throws SQLException{
		String query = """
				SELECT *
				FROM renewcheck
				WHERE checkno = ?
				""";

		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){

			pstmt.setString(1, checkno);

			try(ResultSet rs = pstmt.executeQuery()){
				if(rs.next()) {
					return this.instantiateRenewCheck(rs);
				}
				return null;
			}
		}
	}

	//latest checkno issued in the given year (format RC + year + 4 digits, e.g. RC20250121)
	//returns null when no check has been issued that year yet
	public String getLatestCheckno(int year) throws SQLException{
		String query = """
				SELECT checkno
				FROM renewcheck
				WHERE checkno LIKE ?
				ORDER BY checkno DESC
				LIMIT 1
				""";

		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){

			pstmt.setString(1, "RC" + year + "%");

			try(ResultSet rs = pstmt.executeQuery()){
				if(rs.next()) {
					return rs.getString("checkno");
				}
				return null;
			}
		}
	}
	
	private boolean updateRenewCheck(Connection conn, RenewCheckModel check) throws SQLException{
		String query = """
				UPDATE renewcheck
				SET awardref = ?, units = ?,
				gpa = ?, checkdt = ?,
				checkby = ?, result = ?,
				notes = ?, revno = revno + 1
				WHERE checkno = ?
				AND revno = ?
				AND EXISTS(
					SELECT 1 FROM application
					WHERE appno = ?
					AND status = 'Submitted'
				)
				""";
		
		try(PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, check.getAwardref());
			pstmt.setInt(2, check.getUnits());
			pstmt.setBigDecimal(3, check.getGpa());
			pstmt.setDate(4, Date.valueOf(check.getCheckdt()));
			pstmt.setString(5, check.getCheckby());
			pstmt.setString(6, check.getResult().toDatabaseValue());
			if(check.getNotes() == null) {
				pstmt.setNull(7, Types.VARCHAR);
			}
			else {
				pstmt.setString(7, check.getNotes());
			}
			pstmt.setString(8, check.getCheckno());
			pstmt.setInt(9, check.getRevno());
			pstmt.setString(10, check.getAppno());
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	public boolean updateRenewCheck(RenewCheckModel check) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			return this.updateRenewCheck(conn, check);
		}
	}
	
	public boolean editAfterEvaluation(RenewCheckModel check, ApplicationModel application) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				boolean success = this.clearEvaluation(conn, application);
				if(!success) {
					conn.rollback();
					return false;
				}
				
				success = this.updateRenewCheck(conn, check);
				if(!success) {
					conn.rollback();
					return false;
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
	
	private boolean clearEvaluation(Connection conn, ApplicationModel application) throws SQLException{
		String query = """
				UPDATE application
				SET score = NULL,
				evaldate = NULL,
				evalby = NULL,
				status = 'Submitted',
				revno = revno + 1
				WHERE appno = ?
				AND status = 'Evaluated'
				AND revno = ?
				""";
		
		try(PreparedStatement pstmt = conn.prepareStatement(query)){
			pstmt.setString(1, application.getAppno());
			pstmt.setInt(2, application.getRevno());
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//removes an erroneous check; only while the application is still Submitted
	//returns false when the check changed (stale revno) or the application left Submitted
	public boolean deleteRenewCheck(RenewCheckModel check) throws SQLException{
		String query = """
				DELETE FROM renewcheck
				WHERE checkno = ?
				AND revno = ?
				AND EXISTS(
					SELECT 1 FROM application
					WHERE appno = ?
					AND status = 'Submitted'
				)
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, check.getCheckno());
			pstmt.setInt(2, check.getRevno());
			pstmt.setString(3, check.getAppno());
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//runs a search built on BASE_SELECT; params are bound in order
	public ArrayList<RenewCheckModel> getChecksBy(String query, String... params) throws SQLException{
		ArrayList<RenewCheckModel> checks = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			for(int i = 0; i < params.length; i++) {
				pstmt.setString(i + 1, params[i]);
			}
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					checks.add(this.instantiateRenewCheck(rs));
				}
				return checks;
			}
		}
	}
}
