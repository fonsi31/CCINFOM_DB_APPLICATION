package dao;

import util.*;
import model.*;
import java.sql.*;
import enums.*;
import java.time.LocalDate;
import java.util.ArrayList;

public class DocumentDAO {
	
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
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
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
		
		try(Connection conn = this.dbConn.connect();
			PreparedStatement pstmt = conn.prepareStatement(query)){
			
			pstmt.setDate(1, Date.valueOf(recvdate));
			pstmt.setString(2,  docref);
			pstmt.setString(3, appno);
			pstmt.setString(4, doctype.toDatabaseValue());
			pstmt.setInt(5, revno);
			pstmt.setString(6, appno);
			
			return pstmt.executeUpdate() > 0;
		}
	}
	
}


