package service;

import model.*;
import enums.*;
import dao.*;
import java.util.ArrayList;
import java.time.LocalDate;
import java.sql.*;
import java.time.format.DateTimeParseException;

public class DocumentService {
	
	private ApplicationService applicationService;
	private OfferingService offeringService;
	private ProgramService programService;
	private DocumentDAO documentDao;
	
	public DocumentService(ApplicationService applicationService, OfferingService offeringService,
			ProgramService programService, DocumentDAO documentDao) {
		this.applicationService = applicationService;
		this.offeringService = offeringService;
		this.programService = programService;
		this.documentDao = documentDao;
	}
	
	public void createDocument(String appno, DocType doctype,
			LocalDate recvdate, String docref) throws SQLException{
		ApplicationModel application = this.applicationService.findByAppno(appno);
		if(application == null) {
			throw new IllegalArgumentException("application not found!");
		}
		
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException("this application has already been evaluated or is final");
		}
		
		OfferingModel offering = this.offeringService.getOfferingByOfferno(application.getOfferno());
		if(offering == null) {
			throw new IllegalArgumentException("offering not found!");
		}
		ProgramModel program = this.programService.getProgByProgCode(offering.getProgcode());
		if(program == null) {
			throw new IllegalArgumentException("program not found!");
		}
		
		ArrayList<DocType> doctypes = this.documentDao.getRequiredDocTypes(program.getProgtype());
		
		if(!doctypes.contains(doctype)) {
			throw new IllegalArgumentException("Document is not eligible for this program type!");
		}
		
		if(recvdate != null) {
			this.validateRecvdate(recvdate, application);
		}
		else {
			recvdate = LocalDate.now();
		}
		
		if(docref == null || docref.trim().equals("")) {
			throw new IllegalArgumentException("docref can't be empty");
		}
		
		docref = docref.trim();
		
		if(docref.length() > 40) {
			throw new IllegalArgumentException("docref can't be more than 40 characters");
		}
		
		DocumentModel newDoc = new DocumentModel(appno, doctype, recvdate, docref);
		boolean success;
		
		try {
			success = this.documentDao.insertDocument(newDoc);
			if(!success) {
				throw new IllegalStateException(
						"Application was changed by another user (No longer Submitted). Please reload");
			}
		}
		catch(SQLIntegrityConstraintViolationException e) {
			throw new IllegalArgumentException("This applicant has already submitted this document!");
		}
	}

	public void verifyDocument(DocumentModel document,
			DocumentResult result, String verifyby, String notes) throws SQLException{
		if (result != DocumentResult.ACCEPTED && result != DocumentResult.REJECTED) {
			throw new IllegalArgumentException("Verification result should be accepted or rejected");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(document.getAppno());
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		
		if (application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException("this application has already been evaluated or is final");
		}
		
		LocalDate verdate = LocalDate.now();
		
		if(verdate.isBefore(document.getRecvdate())) {
			throw new IllegalArgumentException("verdate can't precede recvdate");
		}
		
		if(verifyby == null) {
			throw new IllegalArgumentException("verifyby is required");
		}
		verifyby = verifyby.trim();
		
		if(verifyby.equals("")) {
			throw new IllegalArgumentException("verifyby can't be empty");
		}
		
		if(verifyby.length() > 100) {
			throw new IllegalArgumentException("verifyby can't be more than 100 characters");
		}
		
		if(result == DocumentResult.REJECTED) {
			if(notes == null) {
				throw new IllegalArgumentException("Notes are required for rejected documents");
			}
			notes = notes.trim();
			if(notes.equals("")) {
				throw new IllegalArgumentException("Notes can't be empty for rejected documents");
			}
		}
		
		if (notes != null) {
			notes = notes.trim();
			if(notes.length() > 255) {
				throw new IllegalArgumentException("Notes can't be more than 255 characters");
			}
			else if (notes.equals("")) {
				notes = null;
			}
		}
		
		boolean success = this.documentDao.updateVerification(result, verdate, verifyby, 
				notes, document.getAppno(), document.getDoctype(), document.getRevno());
		
		if(!success) {
			throw new IllegalArgumentException(
					"The document or the application have been edited. Please reload.");
		}
	}
	
	public void replaceDocument(DocumentModel document, 
			LocalDate newRecvdate, String newDocref) throws SQLException{
		if(document == null) {
			throw new IllegalArgumentException("No document supplied");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(document.getAppno());
		
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		
		if (application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException("this application has already been evaluated or is final");
		}
		
		if(newRecvdate == null) {
			newRecvdate = LocalDate.now();
		}
	
		this.validateRecvdate(newRecvdate, application);
		
		if(newDocref == null) {
			throw new IllegalArgumentException("docref is required");
		}
		
		newDocref = newDocref.trim();
		
		if(newDocref.equals("")) {
			throw new IllegalArgumentException("docref can't be empty");
		}
		
		if(newDocref.length() > 40) {
			throw new IllegalArgumentException("docref should be at most 40 characters");
		}
		
		boolean success = this.documentDao.replaceDocument(newRecvdate, newDocref,
				document.getAppno(), document.getDoctype(), document.getRevno());
		
		if(!success) {
			throw new IllegalStateException(
				"Document or application has been edited by another user. Please reload");
		}
	}
	
	public void validateRecvdate(LocalDate recvdate, ApplicationModel application) {
		if(recvdate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("New recvdate can't be in the future");
		}
		
		if(recvdate.isBefore(application.getSubmitdt())) {
			throw new IllegalArgumentException("document recvdate can't precede application submitdt");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Deletion
	//---------------------------------------------------------------------------------
	
	//removes an erroneous category record; only while the application is Submitted
	//(evidence behind an evaluation, or attached to a final application, is kept)
	public void deleteDocument(DocumentModel document) throws SQLException{
		if(document == null) {
			throw new IllegalArgumentException("No document supplied");
		}
		
		ApplicationModel application = this.requireApplication(document.getAppno());
		
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException(
					"Cannot delete: documents can only be deleted while the application is Submitted (current status: "
					+ application.getStatus().toDatabaseValue() + ")");
		}
		
		if(!this.documentDao.deleteDocument(document.getAppno(), document.getDoctype(), document.getRevno())) {
			throw new IllegalStateException(
					"Document or application has been edited by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Evaluation corrections (application is Evaluated)
	// Changing evidence behind an evaluation clears that evaluation and returns the
	// application to Submitted, in one transaction (see DocumentDAO).
	//---------------------------------------------------------------------------------
	
	public void replaceDocumentWithCorrection(DocumentModel document,
			LocalDate newRecvdate, String newDocref) throws SQLException{
		if(document == null) {
			throw new IllegalArgumentException("No document supplied");
		}
		
		ApplicationModel application = this.requireEvaluated(document.getAppno());
		
		if(newRecvdate == null) {
			newRecvdate = LocalDate.now();
		}
		this.validateRecvdate(newRecvdate, application);
		newDocref = this.cleanDocref(newDocref);
		
		boolean success = this.documentDao.replaceAfterEvaluation(
				application.getAppno(), application.getRevno(),
				document.getDoctype(), document.getRevno(), newRecvdate, newDocref);
		
		if(!success) {
			throw new IllegalStateException(
					"Document or application has been edited by another user. Nothing was changed. Please reload");
		}
	}
	
	public void verifyDocumentWithCorrection(DocumentModel document,
			DocumentResult result, String verifyby, String notes) throws SQLException{
		if(document == null) {
			throw new IllegalArgumentException("No document supplied");
		}
		if(result != DocumentResult.ACCEPTED && result != DocumentResult.REJECTED) {
			throw new IllegalArgumentException("Verification result should be accepted or rejected");
		}
		
		ApplicationModel application = this.requireEvaluated(document.getAppno());
		
		LocalDate verdate = LocalDate.now();
		if(verdate.isBefore(document.getRecvdate())) {
			throw new IllegalArgumentException("verdate can't precede recvdate");
		}
		
		verifyby = this.cleanVerifyby(verifyby);
		notes = this.cleanNotes(result, notes);
		
		boolean success = this.documentDao.reverifyAfterEvaluation(
				application.getAppno(), application.getRevno(),
				document.getDoctype(), document.getRevno(), result, verdate, verifyby, notes);
		
		if(!success) {
			throw new IllegalStateException(
					"Document or application has been edited by another user. Nothing was changed. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Retrieval and search
	//---------------------------------------------------------------------------------
	
	public DocumentModel findDocument(String appno, DocType doctype) throws SQLException{
		if(appno == null || appno.trim().isEmpty() || doctype == null) {
			return null;
		}
		return this.documentDao.findByAppnoAndDocType(appno.trim(), doctype);
	}
	
	public ArrayList<DocumentModel> getDocumentsOf(String appno) throws SQLException{
		if(appno == null || appno.trim().isEmpty()) {
			return new ArrayList<>();
		}
		return this.documentDao.findByAppno(appno.trim());
	}
	
	//program model (FirstAward/Renewal) of the application's offering
	public ProgramType getProgramType(ApplicationModel application) throws SQLException{
		OfferingModel offering = this.offeringService.getOfferingByOfferno(application.getOfferno());
		if(offering == null) {
			throw new IllegalStateException("offering not found!");
		}
		ProgramModel program = this.programService.getProgByProgCode(offering.getProgcode());
		if(program == null) {
			throw new IllegalStateException("program not found!");
		}
		return program.getProgtype();
	}
	
	//document categories required by the application's program model
	public ArrayList<DocType> getRequiredDocTypes(ApplicationModel application) throws SQLException{
		return this.documentDao.getRequiredDocTypes(this.getProgramType(application));
	}
	
	/*
	 * Search modes:
	 * 1 application (appno)          5 document reference (partial)
	 * 2 category                     6 current result
	 * 3 student (studno or name)     7 received date range
	 * 4 offering (offerno)           8 verification date range
	 */
	public ArrayList<DocumentModel> getDocumentsBy(
			int mode, String identifier, String from, String to) throws SQLException{
		
		String query;
		
		if(mode != 7 && mode != 8) {
			if(identifier == null || identifier.trim().isEmpty()) {
				throw new IllegalArgumentException("Search value cannot be empty");
			}
			identifier = identifier.trim();
		}
		
		switch(mode) {
		case 1: //by application
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.appno = ?
					ORDER BY d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, identifier);
			
		case 2: //by category; fromDatabaseValue rejects unknown categories
			String doctype = DocType.fromDatabaseValue(identifier).toDatabaseValue();
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.doctype = ?
					ORDER BY d.appno
					""";
			return this.documentDao.getDocumentsBy(query, doctype);
			
		case 3: //by student number or name (partial)
			query = DocumentDAO.BASE_SELECT + """
					WHERE a.studno = ?
					OR ap.fullname LIKE ?
					ORDER BY d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, identifier, "%" + identifier + "%");
			
		case 4: //by offering
			query = DocumentDAO.BASE_SELECT + """
					WHERE a.offerno = ?
					ORDER BY d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, identifier);
			
		case 5: //by document reference (partial; references are not globally unique)
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.docref LIKE ?
					ORDER BY d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, "%" + identifier + "%");
			
		case 6: //by current result
			String result = DocumentResult.fromDatabaseValue(identifier).toDatabaseValue();
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.result = ?
					ORDER BY d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, result);
			
		case 7: //by received date range
			this.validateDateRange(from, to);
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.recvdate BETWEEN ? AND ?
					ORDER BY d.recvdate, d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, from.trim(), to.trim());
			
		case 8: //by verification date range (Pending documents have no verdate, so never match)
			this.validateDateRange(from, to);
			query = DocumentDAO.BASE_SELECT + """
					WHERE d.verdate BETWEEN ? AND ?
					ORDER BY d.verdate, d.appno, d.doctype
					""";
			return this.documentDao.getDocumentsBy(query, from.trim(), to.trim());
			
		default:
			throw new IllegalArgumentException("Invalid search mode!");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Helpers
	//---------------------------------------------------------------------------------
	
	private ApplicationModel requireApplication(String appno) throws SQLException{
		ApplicationModel application = this.applicationService.findByAppno(appno);
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		return application;
	}
	
	private ApplicationModel requireEvaluated(String appno) throws SQLException{
		ApplicationModel application = this.requireApplication(appno);
		if(application.getStatus() != ApplicationStatus.EVALUATED) {
			throw new IllegalArgumentException(
					"Evaluation correction only applies to Evaluated applications (current status: "
					+ application.getStatus().toDatabaseValue() + ")");
		}
		return application;
	}
	
	private String cleanDocref(String docref) {
		if(docref == null || docref.trim().isEmpty()) {
			throw new IllegalArgumentException("docref can't be empty");
		}
		docref = docref.trim();
		if(docref.length() > 40) {
			throw new IllegalArgumentException("docref should be at most 40 characters");
		}
		return docref;
	}
	
	private String cleanVerifyby(String verifyby) {
		if(verifyby == null || verifyby.trim().isEmpty()) {
			throw new IllegalArgumentException("verifyby can't be empty");
		}
		verifyby = verifyby.trim();
		if(verifyby.length() > 100) {
			throw new IllegalArgumentException("verifyby can't be more than 100 characters");
		}
		return verifyby;
	}
	
	//notes: required for Rejected, optional for Accepted (blank -> null), at most 255
	private String cleanNotes(DocumentResult result, String notes) {
		if(notes != null) {
			notes = notes.trim();
			if(notes.isEmpty()) {
				notes = null;
			}
		}
		if(result == DocumentResult.REJECTED && notes == null) {
			throw new IllegalArgumentException("Notes are required for rejected documents");
		}
		if(notes != null && notes.length() > 255) {
			throw new IllegalArgumentException("Notes can't be more than 255 characters");
		}
		return notes;
	}
	
	private void validateDateRange(String from, String to) {
		LocalDate start;
		LocalDate end;
		try {
			start = LocalDate.parse(from.trim());
			end = LocalDate.parse(to.trim());
		}
		catch(NullPointerException | DateTimeParseException e) {
			throw new IllegalArgumentException("Dates must use the format YYYY-MM-DD");
		}
		if(end.isBefore(start)) {
			throw new IllegalArgumentException("End date cannot be before start date");
		}
	}
}
