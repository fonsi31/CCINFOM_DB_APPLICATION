package dao;

import util.*;
import model.*;
import java.sql.*;
import enums.*;
import java.time.LocalDate;
import java.util.ArrayList;

public class DocumentDAO {
	
	//used by document search: joins application and applicant so searches can filter on
	//student number/name and offering
	public static final String BASE_SELECT = """
			SELECT d.*
			FROM document d
			JOIN application a ON a.appno = d.appno
			JOIN applicant ap ON ap.studno = a.studno
			""";
	
	private DBConnection dbConn;
	
	public DocumentDAO(DBConnection dbConn) {
		this.dbConn = dbConn;
	}
	
	public DocumentModel instantiateDocument(ResultSet rs) throws SQLException{
		String appno = rs.getString("appno");
		DocType doctype = DocType.fromDatabaseValue(rs.getString("doctype"));
		LocalDate recvdate = rs.getDate("recvdate").toLocalDate();
		String docref = rs.getString("docref");
		DocumentResult result = DocumentResult.fromDatabaseValue(rs.getString("result"));
		LocalDate verdate = rs.getDate("verdate") != null ? 
				rs.getDate("verdate").toLocalDate() : null;
		String verifyby = rs.getString("verifyby");
		
		String notes = rs.getString("notes");
		int revno = rs.getInt("revno");
		
		return new DocumentModel(appno, doctype, recvdate, docref, result, verdate, verifyby,
				notes, revno);
	}
	
	public boolean insertDocument(DocumentModel document) throws SQLException{
		String query = """
				INSERT into document
				(appno, doctype, recvdate, docref)
				SELECT ?, ?, ?, ?
				FROM application
				WHERE appno = ?
				AND status = 'Submitted'
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, document.getAppno());
			pstmt.setString(2, document.getDoctype().toDatabaseValue());
			pstmt.setDate(3, Date.valueOf(document.getRecvdate()));
			pstmt.setString(4, document.getDocref());
			pstmt.setString(5, document.getAppno());
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	public DocumentModel findByAppnoAndDocType(String appno, DocType doctype) throws SQLException{
		String query = """
				SELECT *
				FROM document
				WHERE appno = ?
				AND doctype = ?
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, appno);
			pstmt.setString(2, doctype.toDatabaseValue());
			
			try(ResultSet rs = pstmt.executeQuery()){
				if(rs.next()) {
					return this.instantiateDocument(rs);
				}
				
				return null;
			}
		}
	}
	
	public ArrayList<DocumentModel> findByAppno(String appno) throws SQLException{
		String query = """
				SELECT *
				FROM document
				WHERE appno = ?
				""";
		
		ArrayList<DocumentModel> documents = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, appno);
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					documents.add(this.instantiateDocument(rs));
				}
				
				return documents;
			}
		}
	}
	
	public ArrayList<DocType> getRequiredDocTypes(ProgramType progtype) throws SQLException{
		String query = """
				SELECT doctype
				FROM program_document
				WHERE progtype = ?
				""";
		
		ArrayList<DocType> doctypes = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, progtype.toDatabaseValue());
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					doctypes.add(DocType.fromDatabaseValue(rs.getString(1)));
				}
				
				return doctypes;
			}
		}
	}
	
	public boolean updateVerification(DocumentResult result, LocalDate verdate, String verifyby, String notes,
			String appno, DocType doctype, int revno) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			return this.updateVerification(conn, result, verdate, verifyby, notes, appno, doctype, revno);
		}
	}
	
	//same update, on a connection the caller owns (used inside the evaluation-correction transaction)
	private boolean updateVerification(Connection conn, DocumentResult result, LocalDate verdate, String verifyby,
			String notes, String appno, DocType doctype, int revno) throws SQLException{
		String query = """
				UPDATE document
				SET result = ? , verdate = ?, verifyby = ?, 
				notes = ?, revno = revno + 1
				WHERE appno = ?
				AND doctype = ?
				AND revno = ?
				AND EXISTS (
					SELECT 1 FROM application
					WHERE appno = ? and Status = 'Submitted'
				)
				""";
		
		try(PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, result.toDatabaseValue());
			pstmt.setDate(2, Date.valueOf(verdate));
			pstmt.setString(3, verifyby);
			if(notes == null) {
				pstmt.setNull(4, Types.VARCHAR);
			}
			else {
				pstmt.setString(4, notes);
			}
			pstmt.setString(5, appno);
			pstmt.setString(6, doctype.toDatabaseValue());
			pstmt.setInt(7, revno);
			pstmt.setString(8, appno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	public boolean replaceDocument(LocalDate recvdate, String docref,
			String appno, DocType doctype, int revno) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			return this.replaceDocument(conn, recvdate, docref, appno, doctype, revno);
		}
	}
	
	//same update, on a connection the caller owns (used inside the evaluation-correction transaction)
	private boolean replaceDocument(Connection conn, LocalDate recvdate, String docref,
			String appno, DocType doctype, int revno) throws SQLException{
		String query = """
				UPDATE document
				SET recvdate = ?, docref = ?, result = 'Pending',
				verdate = NULL, verifyby = NULL,
				notes = NULL, revno = revno + 1
				WHERE appno = ?
				AND doctype = ?
				AND revno = ?
				AND EXISTS(
					SELECT 1 FROM application
					WHERE appno = ?
					AND status = 'Submitted'
				)
				""";
		
		try(PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setDate(1, Date.valueOf(recvdate));
			pstmt.setString(2,  docref);
			pstmt.setString(3, appno);
			pstmt.setString(4, doctype.toDatabaseValue());
			pstmt.setInt(5, revno);
			pstmt.setString(6, appno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//deletes an erroneous category record; only while the application is still Submitted
	public boolean deleteDocument(String appno, DocType doctype, int revno) throws SQLException{
		String query = """
				DELETE FROM document
				WHERE appno = ?
				AND doctype = ?
				AND revno = ?
				AND EXISTS(
					SELECT 1 FROM application
					WHERE appno = ?
					AND status = 'Submitted'
				)
				""";
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setString(1, appno);
			pstmt.setString(2, doctype.toDatabaseValue());
			pstmt.setInt(3, revno);
			pstmt.setString(4, appno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
	//runs a search built on BASE_SELECT; params are bound in order
	public ArrayList<DocumentModel> getDocumentsBy(String query, String... params) throws SQLException{
		ArrayList<DocumentModel> documents = new ArrayList<>();
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			for(int i = 0; i < params.length; i++) {
				pstmt.setString(i + 1, params[i]);
			}
			
			try(ResultSet rs = pstmt.executeQuery()){
				while(rs.next()) {
					documents.add(this.instantiateDocument(rs));
				}
				return documents;
			}
		}
	}
	
	/*
	 * Evaluation corrections.
	 * When an application is Evaluated, its score depends on its documents. Replacing a document
	 * or changing its verification must clear that evaluation and return the application to
	 * Submitted. Both writes run in ONE transaction on ONE connection: either both succeed, or
	 * neither does and the prior valid state is kept.
	 */
	
	//replaces a document of an Evaluated application and clears the evaluation
	public boolean replaceAfterEvaluation(String appno, int appRevno, DocType doctype, int docRevno,
			LocalDate recvdate, String docref) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				if(!this.clearEvaluation(conn, appno, appRevno)
						|| !this.replaceDocument(conn, recvdate, docref, appno, doctype, docRevno)) {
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
	
	//changes the verification of a document of an Evaluated application and clears the evaluation
	public boolean reverifyAfterEvaluation(String appno, int appRevno, DocType doctype, int docRevno,
			DocumentResult result, LocalDate verdate, String verifyby, String notes) throws SQLException{
		try(Connection conn = this.dbConn.connect()){
			conn.setAutoCommit(false);
			try {
				if(!this.clearEvaluation(conn, appno, appRevno)
						|| !this.updateVerification(conn, result, verdate, verifyby, notes, appno, doctype, docRevno)) {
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
	
	//Evaluated -> Submitted with score/evaldate/evalby cleared (same rule as ApplicationDAO.resetEvalFields)
	private boolean clearEvaluation(Connection conn, String appno, int appRevno) throws SQLException{
		String query = """
				UPDATE application
				SET score = NULL, evaldate = NULL, evalby = NULL,
				status = 'Submitted', revno = revno + 1
				WHERE appno = ?
				AND revno = ?
				AND status = 'Evaluated'
				""";
		
		try(PreparedStatement pstmt = conn.prepareStatement(query)){
			pstmt.setString(1, appno);
			pstmt.setInt(2, appRevno);
			return pstmt.executeUpdate() == 1;
		}
	}
}
