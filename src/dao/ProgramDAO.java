package dao;

import util.*;
import model.*;
import java.sql.*;
import java.util.ArrayList;
import enums.*;
import java.math.BigDecimal;

public class ProgramDAO {
	
	//common SELECT for program retrieval
	//joins the subtype tables so both FirstAward (entrymin, incomecp)
	//and Renewal (minunits, maxgpa) values are available,
	//and the agency table so searches can filter by agency name
	public static final String BASE_SELECT = """
			SELECT p.progcode, p.progname, p.agencode, p.progtype, p.active, p.revno,
			       fap.entrymin, fap.incomecp,
			       rp.minunits, rp.maxgpa
			FROM program p
			JOIN agency a
			     ON p.agencode = a.agencode
			LEFT JOIN first_award_program fap
			     ON p.progcode = fap.progcode
			LEFT JOIN renewal_program rp
			     ON p.progcode = rp.progcode
			""";
	
	private DBConnection dbConn;
	
	public ProgramDAO(DBConnection dbConn) {
		this.dbConn = dbConn;
	}
	
	//for retrieval: builds a ProgramModel from the current row of a BASE_SELECT result
	public ProgramModel instantiateProgram(ResultSet rs) throws SQLException {
		String progcode = rs.getString("progcode");
		String progname = rs.getString("progname");
		String agencode = rs.getString("agencode");
		ProgramType progtype = ProgramType.fromDatabaseValue(rs.getString("progtype"));
		
		int active = rs.getInt("active");
		int revno = rs.getInt("revno");
		
		//subtype values are NULL for the other program type
		BigDecimal entrymin = rs.getBigDecimal("entrymin");
		BigDecimal incomecp = rs.getBigDecimal("incomecp");
		Integer minunits = rs.getObject("minunits", Integer.class);
		BigDecimal maxgpa = rs.getBigDecimal("maxgpa");
		
		return new ProgramModel(
				progcode, progname, agencode, progtype,
				entrymin, incomecp, minunits, maxgpa,
				active, revno
		);
	}
	
	public ProgramModel retrieveProg(String progcode) throws SQLException{
		String query = BASE_SELECT + """
				WHERE p.progcode = ?
				""";
		
		ArrayList<ProgramModel> programs = this.getProgramsBy(query, progcode);
		
		if(programs.isEmpty()) {
			return null;
		}
		
		return programs.get(0);
	}
	
	public ArrayList<ProgramModel> retrieveAllPrograms() throws SQLException{
		String query = BASE_SELECT + """
				ORDER BY p.progcode
				""";
		
		ArrayList<ProgramModel> programs = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query);
			ResultSet rs = pstmt.executeQuery()){
			
			while(rs.next()) {
				programs.add(this.instantiateProgram(rs));
			}
		}
		
		return programs;
	}
	
	public ArrayList<ProgramModel> getProgramsBy(String query, String identifier) throws SQLException{
		
		ArrayList<ProgramModel> programs = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, identifier);
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					programs.add(this.instantiateProgram(rs));
				}
				
				return programs;
			}
		}
	}
	
	//---------------------------------------------------------------------------------
	// Agencies (a program's agencode must exist in agency)
	//---------------------------------------------------------------------------------
	
	//current name of an agency, or null when the code doesn't exist
	public String getAgencyName(String agencode) throws SQLException{
		String query = """
				SELECT agenname
				FROM agency
				WHERE agencode = ?
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, agencode);
			
			try(ResultSet rs = pstmt.executeQuery()){
				return rs.next() ? rs.getString("agenname") : null;
			}
		}
	}
	
	//---------------------------------------------------------------------------------
	// Create
	//---------------------------------------------------------------------------------
	
	/*
	 * Inserts the program row and its subtype row (first_award_program or renewal_program)
	 * in ONE transaction. When newAgencyName is not null, the agency is created first
	 * in the same transaction.
	 * A duplicate progcode (or agencode) throws SQLIntegrityConstraintViolationException.
	 */
	public void insertProgram(ProgramModel program, String newAgencyName) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				if(newAgencyName != null) {
					try(PreparedStatement pstmt = conn.prepareStatement(
							"INSERT INTO agency (agencode, agenname) VALUES (?, ?)")){
						pstmt.setString(1, program.getAgencode());
						pstmt.setString(2, newAgencyName);
						pstmt.executeUpdate();
					}
				}
				
				try(PreparedStatement pstmt = conn.prepareStatement(
						"INSERT INTO program (progcode, progname, agencode, progtype) VALUES (?, ?, ?, ?)")){
					pstmt.setString(1, program.getProgcode());
					pstmt.setString(2, program.getProgname());
					pstmt.setString(3, program.getAgencode());
					pstmt.setString(4, program.getProgtype().toDatabaseValue());
					pstmt.executeUpdate();
				}
				
				this.insertSubtype(conn, program);
				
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
	 * Saves name, agency, model and thresholds in ONE transaction, with the program row locked.
	 * updated: new values plus the revno the user loaded.
	 * typeChanged: blocked once the program has offerings (subtype row is moved to the other table).
	 * thresholdsChanged: blocked while any application under the program is Submitted or Evaluated.
	 * Returns false when stale (revno changed or program deleted).
	 * Throws IllegalArgumentException when a rule blocks the change.
	 */
	public boolean updateProgram(ProgramModel updated, boolean typeChanged, boolean thresholdsChanged) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				//lock the program row and compare revno (stale check before doing any work)
				if(!this.lockAndCheckRevno(conn, updated.getProgcode(), updated.getRevno())) {
					conn.rollback();
					return false;
				}
				
				if(typeChanged && this.countOfferings(conn, updated.getProgcode()) > 0) {
					conn.rollback();
					throw new IllegalArgumentException(
							"Cannot change the program model: the program already has offerings");
				}
				
				if(thresholdsChanged && this.countPendingApplications(conn, updated.getProgcode()) > 0) {
					conn.rollback();
					throw new IllegalArgumentException(
							"Cannot change thresholds while applications under this program are Submitted or Evaluated");
				}
				
				try(PreparedStatement pstmt = conn.prepareStatement("""
						UPDATE program
						SET progname = ?, agencode = ?, progtype = ?, revno = revno + 1
						WHERE progcode = ?
						AND revno = ?
						""")){
					pstmt.setString(1, updated.getProgname());
					pstmt.setString(2, updated.getAgencode());
					pstmt.setString(3, updated.getProgtype().toDatabaseValue());
					pstmt.setString(4, updated.getProgcode());
					pstmt.setInt(5, updated.getRevno());
					
					if(pstmt.executeUpdate() == 0) {
						conn.rollback();
						return false;
					}
				}
				
				if(typeChanged) {
					//move the thresholds to the other subtype table
					this.deleteSubtypes(conn, updated.getProgcode());
					this.insertSubtype(conn, updated);
				}
				else if(thresholdsChanged) {
					this.updateSubtype(conn, updated);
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
	
	//activation 1 / deactivation 0 (deactivating only stops NEW offerings; existing ones continue)
	public boolean setActive(String progcode, int revno, int active) throws SQLException{
		String query = """
				UPDATE program
				SET active = ?, revno = revno + 1
				WHERE progcode = ?
				AND revno = ?
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setInt(1, active);
			pstmt.setString(2, progcode);
			pstmt.setInt(3, revno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//---------------------------------------------------------------------------------
	// Delete
	//---------------------------------------------------------------------------------
	
	/*
	 * Deletes the subtype row and the program row in ONE transaction, only when the program
	 * has no offerings. Returns false when stale; throws IllegalArgumentException when it has offerings.
	 */
	public boolean deleteProgram(String progcode, int revno) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				if(!this.lockAndCheckRevno(conn, progcode, revno)) {
					conn.rollback();
					return false;
				}
				
				//the lock also makes a concurrent createOffering for this program wait (foreign key check)
				if(this.countOfferings(conn, progcode) > 0) {
					conn.rollback();
					throw new IllegalArgumentException("Cannot delete: the program has offerings");
				}
				
				this.deleteSubtypes(conn, progcode);
				
				try(PreparedStatement pstmt = conn.prepareStatement(
						"DELETE FROM program WHERE progcode = ? AND revno = ?")){
					pstmt.setString(1, progcode);
					pstmt.setInt(2, revno);
					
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
	// Transaction helpers (run on the caller's connection)
	//---------------------------------------------------------------------------------
	
	//locks the program row; true only when it exists and still has the expected revno
	private boolean lockAndCheckRevno(Connection conn, String progcode, int revno) throws SQLException{
		try(PreparedStatement pstmt = conn.prepareStatement(
				"SELECT revno FROM program WHERE progcode = ? FOR UPDATE")){
			pstmt.setString(1, progcode);
			try(ResultSet rs = pstmt.executeQuery()){
				return rs.next() && rs.getInt("revno") == revno;
			}
		}
	}
	
	private int countOfferings(Connection conn, String progcode) throws SQLException{
		try(PreparedStatement pstmt = conn.prepareStatement(
				"SELECT COUNT(*) FROM offering WHERE progcode = ?")){
			pstmt.setString(1, progcode);
			try(ResultSet rs = pstmt.executeQuery()){
				rs.next();
				return rs.getInt(1);
			}
		}
	}
	
	//applications under the program's offerings that still depend on its current thresholds
	private int countPendingApplications(Connection conn, String progcode) throws SQLException{
		try(PreparedStatement pstmt = conn.prepareStatement("""
				SELECT COUNT(*)
				FROM application a
				JOIN offering o ON o.offerno = a.offerno
				WHERE o.progcode = ?
				AND a.status IN ('Submitted', 'Evaluated')
				""")){
			pstmt.setString(1, progcode);
			try(ResultSet rs = pstmt.executeQuery()){
				rs.next();
				return rs.getInt(1);
			}
		}
	}
	
	private void insertSubtype(Connection conn, ProgramModel program) throws SQLException{
		if(program.getProgtype() == ProgramType.FIRSTAWARD) {
			try(PreparedStatement pstmt = conn.prepareStatement(
					"INSERT INTO first_award_program (progcode, entrymin, incomecp) VALUES (?, ?, ?)")){
				pstmt.setString(1, program.getProgcode());
				pstmt.setBigDecimal(2, program.getEntrymin());
				pstmt.setBigDecimal(3, program.getIncomecp());
				pstmt.executeUpdate();
			}
		}
		else {
			try(PreparedStatement pstmt = conn.prepareStatement(
					"INSERT INTO renewal_program (progcode, minunits, maxgpa) VALUES (?, ?, ?)")){
				pstmt.setString(1, program.getProgcode());
				pstmt.setInt(2, program.getMinunits());
				pstmt.setBigDecimal(3, program.getMaxgpa());
				pstmt.executeUpdate();
			}
		}
	}
	
	private void updateSubtype(Connection conn, ProgramModel program) throws SQLException{
		if(program.getProgtype() == ProgramType.FIRSTAWARD) {
			try(PreparedStatement pstmt = conn.prepareStatement(
					"UPDATE first_award_program SET entrymin = ?, incomecp = ? WHERE progcode = ?")){
				pstmt.setBigDecimal(1, program.getEntrymin());
				pstmt.setBigDecimal(2, program.getIncomecp());
				pstmt.setString(3, program.getProgcode());
				pstmt.executeUpdate();
			}
		}
		else {
			try(PreparedStatement pstmt = conn.prepareStatement(
					"UPDATE renewal_program SET minunits = ?, maxgpa = ? WHERE progcode = ?")){
				pstmt.setInt(1, program.getMinunits());
				pstmt.setBigDecimal(2, program.getMaxgpa());
				pstmt.setString(3, program.getProgcode());
				pstmt.executeUpdate();
			}
		}
	}
	
	private void deleteSubtypes(Connection conn, String progcode) throws SQLException{
		try(PreparedStatement pstmt = conn.prepareStatement(
				"DELETE FROM first_award_program WHERE progcode = ?")){
			pstmt.setString(1, progcode);
			pstmt.executeUpdate();
		}
		try(PreparedStatement pstmt = conn.prepareStatement(
				"DELETE FROM renewal_program WHERE progcode = ?")){
			pstmt.setString(1, progcode);
			pstmt.executeUpdate();
		}
	}
}
