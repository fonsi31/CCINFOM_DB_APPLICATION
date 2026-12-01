package dao;

import util.*;
import model.*;
import enums.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;

public class OfferingDAO {
	
	//common SELECT for offering searches
	//every search field (reference, program, state, application and coverage dates)
	//is a column of offering itself, so no joins are needed
	public static final String BASE_SELECT = """
			SELECT o.*
			FROM offering o
			""";
	
	//earliest and latest submission dates of an offering's applications (null when it has none)
	public record SubmitRange(LocalDate earliest, LocalDate latest) {}
	
	private DBConnection dbConn;
	
	public OfferingDAO(DBConnection dbConn) {
		this.dbConn = dbConn;
	}
	
	//for retrieval: builds an OfferingModel from the current row of a BASE_SELECT result
	public OfferingModel instantiateOffering(ResultSet rs) throws SQLException {
		String offerno = rs.getString("offerno");
		String progcode = rs.getString("progcode");
		String title = rs.getString("title");
		
		LocalDate opendt = rs.getDate("opendt").toLocalDate();
		LocalDate closedt = rs.getDate("closedt").toLocalDate();
		LocalDate coverstart = rs.getDate("coverst").toLocalDate();
		LocalDate coverend = rs.getDate("coverend").toLocalDate();
		
		int slots = rs.getInt("slots");
		OfferingStatus status = OfferingStatus.fromDatabaseValue(rs.getString("status"));
		String remarks = rs.getString("remarks");
		int revno = rs.getInt("revno");
		
		return new OfferingModel(
				offerno, progcode, title,
				opendt, closedt, coverstart, coverend,
				slots, status, remarks, revno
		);
	}
	
	public OfferingModel retrieveOffering(String offerno) throws SQLException {
		String query = BASE_SELECT + """
				WHERE o.offerno = ?
				""";
		
		ArrayList<OfferingModel> offerings = this.getOfferingsBy(query, offerno);
		
		if(offerings.isEmpty()) {
			return null;
		}
		
		return offerings.get(0);
	}
	
	public ArrayList<OfferingModel> retrieveAllOfferings() throws SQLException {
		String query = BASE_SELECT + """
				ORDER BY o.offerno
				""";
		
		return this.getOfferingsBy(query);
	}
	
	//runs a BASE_SELECT-based query; params are bound to the ? placeholders in order
	public ArrayList<OfferingModel> getOfferingsBy(String query, String... params) throws SQLException {
		
		ArrayList<OfferingModel> offerings = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			for(int i = 0; i < params.length; i++) {
				pstmt.setString(i + 1, params[i]);
			}
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					offerings.add(this.instantiateOffering(rs));
				}
				
				return offerings;
			}
		}
	}
	
	//latest offerno issued in the given year (format OF + year + 3 digits, e.g. OF2025034)
	//returns null when no offering has been created that year yet
	public String getLatestOfferno(int year) throws SQLException {
		String query = """
				SELECT offerno
				FROM offering
				WHERE offerno LIKE ?
				ORDER BY offerno DESC
				LIMIT 1
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, "OF" + year + "%");
			
			try(ResultSet rs = pstmt.executeQuery()){
				if(rs.next()) {
					return rs.getString("offerno");
				}
				return null;
			}
		}
	}
	
	//inserts a Planned offering, only if its program is still active (check and write in one statement)
	//returns false when the program is inactive or missing; a reused offerno throws
	//SQLIntegrityConstraintViolationException
	public boolean insertOffering(OfferingModel offering) throws SQLException {
		String query = """
				INSERT INTO offering
				(offerno, progcode, title, opendt, closedt, coverst, coverend, slots, remarks)
				SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?
				FROM program
				WHERE progcode = ?
				AND active = 1
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offering.getOfferno());
			pstmt.setString(2, offering.getProgcode());
			pstmt.setString(3, offering.getTitle());
			pstmt.setDate(4, Date.valueOf(offering.getOpendt()));
			pstmt.setDate(5, Date.valueOf(offering.getClosedt()));
			pstmt.setDate(6, Date.valueOf(offering.getCoverstart()));
			pstmt.setDate(7, Date.valueOf(offering.getCoverend()));
			pstmt.setInt(8, offering.getSlots());
			if(offering.getRemarks() == null) {
				pstmt.setNull(9, Types.VARCHAR);
			}
			else {
				pstmt.setString(9, offering.getRemarks());
			}
			pstmt.setString(10, offering.getProgcode());
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//Planned -> Open, only while today is inside the application window and the program is active
	public boolean openOffering(String offerno, int revno, LocalDate today) throws SQLException {
		String query = """
				UPDATE offering
				SET status = 'Open', revno = revno + 1
				WHERE offerno = ?
				AND revno = ?
				AND status = 'Planned'
				AND ? BETWEEN opendt AND closedt
				AND EXISTS(
					SELECT 1 FROM program
					WHERE program.progcode = offering.progcode
					AND program.active = 1
				)
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offerno);
			pstmt.setInt(2, revno);
			pstmt.setDate(3, Date.valueOf(today));
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//Open -> Closed (intake ends; existing submissions keep being processed)
	public boolean closeOffering(String offerno, int revno) throws SQLException {
		String query = """
				UPDATE offering
				SET status = 'Closed', revno = revno + 1
				WHERE offerno = ?
				AND revno = ?
				AND status = 'Open'
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offerno);
			pstmt.setInt(2, revno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//Planned / Open / Closed -> Cancelled, saving the reason in remarks
	public boolean cancelOffering(String offerno, int revno, String reason) throws SQLException {
		String query = """
				UPDATE offering
				SET status = 'Cancelled', remarks = ?, revno = revno + 1
				WHERE offerno = ?
				AND revno = ?
				AND status IN ('Planned', 'Open', 'Closed')
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, reason);
			pstmt.setString(2, offerno);
			pstmt.setInt(3, revno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//deletes an erroneous Planned offering; an offering with applications is blocked by the
	//application foreign key (ON DELETE RESTRICT), which throws SQLIntegrityConstraintViolationException
	public boolean deleteOffering(String offerno, int revno) throws SQLException {
		String query = """
				DELETE FROM offering
				WHERE offerno = ?
				AND revno = ?
				AND status = 'Planned'
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offerno);
			pstmt.setInt(2, revno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	public SubmitRange getSubmitDateRange(String offerno) throws SQLException{
		String query = """
				SELECT MIN(submitdt) as earliest,
				MAX(submitdt) as latest
				FROM application
				WHERE offerno = ?
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offerno);
			try(ResultSet rs = pstmt.executeQuery()){
				rs.next();
				
				Date earliestSql = rs.getDate("earliest");
				Date latestSql = rs.getDate("latest");
				
				LocalDate earliest = (earliestSql == null) ? null: earliestSql.toLocalDate();
				LocalDate latest = (latestSql == null) ? null: latestSql.toLocalDate();
				
				return new SubmitRange(earliest, latest);
			}
				
		}
	}
	
	public boolean updateOffering(OfferingModel updated) throws SQLException{
		String lock_query = """
				SELECT slots
				FROM offering
				where offerno = ?
				FOR UPDATE
				""";
		
		String query = """
				UPDATE offering
				SET title = ?, opendt = ?,
				closedt = ?, coverst = ?,
				coverend = ?, slots = ?,
				remarks = ?, revno = revno + 1
				WHERE offerno = ? 
				AND revno = ?
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(lock_query)){
			conn.setAutoCommit(false);
			
			pstmt.setString(1, updated.getOfferno());
			try(ResultSet rs = pstmt.executeQuery()){
				if(!rs.next()) {
					conn.rollback();
					throw new IllegalStateException("Offering is deleted.");
				}
				
				int approvedApplications;
				try {
					approvedApplications = this.getApprovedApplications(updated.getOfferno());
				}
				catch(SQLException e) {
					conn.rollback();
					throw e;
				}
				
				if(updated.getSlots() < approvedApplications) {
					conn.rollback();
					throw new IllegalArgumentException("slots can't be fewer than approved applications");
				}
				try(PreparedStatement pstmt2 = conn.prepareStatement(query)){
					pstmt2.setString(1, updated.getTitle());
					pstmt2.setDate(2, Date.valueOf(updated.getOpendt()));
					pstmt2.setDate(3, Date.valueOf(updated.getClosedt()));
					pstmt2.setDate(4, Date.valueOf(updated.getCoverstart()));
					pstmt2.setDate(5, Date.valueOf(updated.getCoverend()));
					pstmt2.setInt(6, updated.getSlots());
					if(updated.getRemarks() == null) {
						pstmt2.setNull(7, Types.VARCHAR);
					}
					else {
						pstmt2.setString(7, updated.getRemarks());
					}
					pstmt2.setString(8, updated.getOfferno());
					pstmt2.setInt(9, updated.getRevno());
					
					boolean success = (pstmt2.executeUpdate() > 0);
					if(success) {
						conn.commit();
						return true;
					}
					conn.rollback();
					return false;
				}
			}
			
		}
	}
	
	public int getApprovedApplications(String offerno) throws SQLException{
		String query = """
				SELECT COUNT(*) as approved_applications
				FROM application
				WHERE offerno = ?
				AND status = 'Approved'
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, offerno);
			try(ResultSet rs = pstmt.executeQuery()){
				rs.next();
				
				return rs.getInt("approved_applications");
			}
				
		}
	}
}
